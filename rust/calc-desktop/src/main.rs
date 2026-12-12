use std::env;
use std::fs;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::{TcpListener, TcpStream};
use std::path::{Component, Path, PathBuf};
use std::process::{Child, ChildStdin, ChildStdout, Command, Stdio};
use std::sync::{Arc, Mutex};
use std::thread;

use serde::Deserialize;

#[derive(Deserialize)]
struct GraphReq {
    op: String,
    payload: serde_json::Value,
}

#[derive(Deserialize)]
struct SympyReq {
    kind: String,
    #[serde(default)]
    a: String,
    #[serde(default)]
    b: String,
    #[serde(default)]
    c: String,
    #[serde(default)]
    d: String,
}

struct PyWorker {
    child: Child,
    stdin: ChildStdin,
    stdout: BufReader<ChildStdout>,
}

impl PyWorker {
    fn spawn(py_dir: &Path) -> Result<Self, String> {
        let script = r#"
import sys, json, api
for line in sys.stdin:
    line = line.strip()
    if not line:
        continue
    try:
        req = json.loads(line)
        res = api.run_limited(
            req.get("kind", ""),
            req.get("a", ""),
            req.get("b", ""),
            req.get("c", ""),
            req.get("d", ""),
            22,
        )
        if isinstance(res, str):
            sys.stdout.write(res + "\n")
        else:
            sys.stdout.write(json.dumps(res) + "\n")
    except Exception as e:
        sys.stdout.write(json.dumps({"ok": False, "error": str(e)}) + "\n")
    sys.stdout.flush()
"#;
        let mut child = Command::new("python3")
            .arg("-u")
            .arg("-c")
            .arg(script)
            .env("PYTHONPATH", py_dir)
            .stdin(Stdio::piped())
            .stdout(Stdio::piped())
            .stderr(Stdio::inherit())
            .spawn()
            .map_err(|e| format!("Failed to spawn python3: {}", e))?;

        let stdin = child.stdin.take().ok_or("Missing python stdin")?;
        let stdout = BufReader::new(child.stdout.take().ok_or("Missing python stdout")?);
        Ok(Self { child, stdin, stdout })
    }

    fn call(&mut self, req_json: &str) -> Result<String, String> {
        writeln!(self.stdin, "{}", req_json).map_err(|e| format!("Write to python failed: {}", e))?;
        self.stdin.flush().map_err(|e| format!("Flush to python failed: {}", e))?;
        let mut line = String::new();
        let n = self
            .stdout
            .read_line(&mut line)
            .map_err(|e| format!("Read from python failed: {}", e))?;
        if n == 0 {
            let _ = self.child.kill();
            return Err("Python worker exited".to_string());
        }
        Ok(line.trim_end().to_string())
    }
}

fn call_sympy(worker_lock: &Mutex<Option<PyWorker>>, py_dir: &Path, req: &SympyReq) -> String {
    let payload = serde_json::json!({
        "kind": req.kind,
        "a": req.a,
        "b": req.b,
        "c": req.c,
        "d": req.d,
    })
    .to_string();

    let mut guard = worker_lock.lock().unwrap();
    if guard.is_none() {
        match PyWorker::spawn(py_dir) {
            Ok(w) => *guard = Some(w),
            Err(e) => {
                return serde_json::json!({"ok": false, "error": e}).to_string();
            }
        }
    }

    if let Some(w) = guard.as_mut() {
        if let Ok(resp) = w.call(&payload) {
            return resp;
        }
    }
    // Respawn once on broken pipe
    *guard = None;
    match PyWorker::spawn(py_dir) {
        Ok(mut w) => {
            let res = w
                .call(&payload)
                .unwrap_or_else(|e| serde_json::json!({"ok": false, "error": e}).to_string());
            *guard = Some(w);
            res
        }
        Err(e) => serde_json::json!({"ok": false, "error": e}).to_string(),
    }
}

fn mime_type(path: &Path) -> &'static str {
    match path.extension().and_then(|s| s.to_str()).unwrap_or("") {
        "html" => "text/html; charset=utf-8",
        "js" | "mjs" => "application/javascript; charset=utf-8",
        "css" => "text/css; charset=utf-8",
        "json" => "application/json; charset=utf-8",
        "svg" => "image/svg+xml",
        "woff2" => "font/woff2",
        "woff" => "font/woff",
        "ttf" => "font/ttf",
        "png" => "image/png",
        "wasm" => "application/wasm",
        _ => "application/octet-stream",
    }
}

fn sanitize_rel_path(raw: &str) -> Option<PathBuf> {
    let clean = raw.split('?').next().unwrap_or(raw).trim_start_matches('/');
    let rel = if clean.is_empty() { "index.html" } else { clean };
    let mut out = PathBuf::new();
    for comp in Path::new(rel).components() {
        match comp {
            Component::Normal(p) => out.push(p),
            Component::CurDir => {}
            _ => return None,
        }
    }
    Some(out)
}

fn write_response(stream: &mut TcpStream, status: &str, content_type: &str, body: &[u8]) {
    let header = format!(
        "HTTP/1.1 {}\r\nContent-Type: {}\r\nContent-Length: {}\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: Content-Type\r\nConnection: close\r\n\r\n",
        status,
        content_type,
        body.len()
    );
    let _ = stream.write_all(header.as_bytes());
    let _ = stream.write_all(body);
    let _ = stream.flush();
}

fn handle_client(
    mut stream: TcpStream,
    assets_dir: &Path,
    py_dir: &Path,
    py_worker: &Mutex<Option<PyWorker>>,
) {
    let mut reader = BufReader::new(match stream.try_clone() {
        Ok(s) => s,
        Err(_) => return,
    });

    let mut request_line = String::new();
    if reader.read_line(&mut request_line).unwrap_or(0) == 0 {
        return;
    }
    let parts: Vec<&str> = request_line.trim_end().split_whitespace().collect();
    if parts.len() < 2 {
        return;
    }
    let method = parts[0];
    let target = parts[1];

    let mut content_length: usize = 0;
    loop {
        let mut line = String::new();
        if reader.read_line(&mut line).unwrap_or(0) == 0 {
            break;
        }
        let trimmed = line.trim();
        if trimmed.is_empty() {
            break;
        }
        if let Some((k, v)) = trimmed.split_once(':') {
            if k.eq_ignore_ascii_case("content-length") {
                content_length = v.trim().parse().unwrap_or(0);
            }
        }
    }

    if method == "OPTIONS" {
        write_response(&mut stream, "204 No Content", "text/plain", b"");
        return;
    }

    let mut body = vec![0u8; content_length.min(4 * 1024 * 1024)];
    if content_length > 0 && content_length <= body.len() {
        if reader.read_exact(&mut body).is_err() {
            write_response(&mut stream, "400 Bad Request", "application/json", br#"{"ok":false,"error":"incomplete body"}"#);
            return;
        }
    }

    if method == "POST" && target == "/api/graph" {
        match serde_json::from_slice::<GraphReq>(&body) {
            Ok(req) => {
                let payload_str = match &req.payload {
                    serde_json::Value::String(s) => s.clone(),
                    other => other.to_string(),
                };
                let out = calc_core::dispatch(&req.op, &payload_str);
                write_response(&mut stream, "200 OK", "application/json; charset=utf-8", out.as_bytes());
            }
            Err(e) => {
                let msg = serde_json::json!({"ok": false, "error": format!("Bad JSON: {}", e)}).to_string();
                write_response(&mut stream, "400 Bad Request", "application/json; charset=utf-8", msg.as_bytes());
            }
        }
        return;
    }

    if method == "POST" && target == "/api/sympy" {
        match serde_json::from_slice::<SympyReq>(&body) {
            Ok(req) => {
                let out = call_sympy(py_worker, py_dir, &req);
                write_response(&mut stream, "200 OK", "application/json; charset=utf-8", out.as_bytes());
            }
            Err(e) => {
                let msg = serde_json::json!({"ok": false, "error": format!("Bad JSON: {}", e)}).to_string();
                write_response(&mut stream, "400 Bad Request", "application/json; charset=utf-8", msg.as_bytes());
            }
        }
        return;
    }

    if method == "GET" {
        if let Some(rel) = sanitize_rel_path(target) {
            let full = assets_dir.join(&rel);
            if full.is_file() {
                if let Ok(bytes) = fs::read(&full) {
                    write_response(&mut stream, "200 OK", mime_type(&full), &bytes);
                    return;
                }
            }
        }
        write_response(&mut stream, "404 Not Found", "text/plain", b"Not Found");
        return;
    }

    write_response(&mut stream, "405 Method Not Allowed", "text/plain", b"Method Not Allowed");
}

fn main() {
    let port: u16 = env::var("CALC_PORT")
        .ok()
        .and_then(|v| v.parse().ok())
        .unwrap_or(8765);
    let assets_dir = PathBuf::from(
        env::var("CALC_ASSETS").unwrap_or_else(|_| "../app/src/main/assets".to_string()),
    );
    let py_dir = PathBuf::from(
        env::var("CALC_PY").unwrap_or_else(|_| "../app/src/main/python".to_string()),
    );

    let addr = format!("127.0.0.1:{}", port);
    let listener = TcpListener::bind(&addr).expect("Failed to bind TCP listener");
    println!("calc-desktop listening on http://{}", addr);

    let py_worker = Arc::new(Mutex::new(None::<PyWorker>));
    let assets_dir = Arc::new(assets_dir);
    let py_dir = Arc::new(py_dir);

    for stream in listener.incoming() {
        match stream {
            Ok(s) => {
                let assets = Arc::clone(&assets_dir);
                let py = Arc::clone(&py_dir);
                let worker = Arc::clone(&py_worker);
                thread::spawn(move || {
                    handle_client(s, &assets, &py, &worker);
                });
            }
            Err(e) => {
                eprintln!("Accept error: {}", e);
            }
        }
    }
}

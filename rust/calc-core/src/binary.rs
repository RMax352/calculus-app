use crate::control::{self, BodeData, EvalControlInput, NyquistData, PhaseGridData};
use crate::graph2d::{self, Eval2dInput, Eval2dOutput};
use crate::graph3d::{self, Eval3dGridOutput, Eval3dInput};

pub const MAGIC: [u8; 4] = *b"CGBN";
pub const FORMAT_VERSION: u8 = 1;

pub const STATUS_OK: u8 = 0;
pub const STATUS_ERROR: u8 = 1;

pub const OP_EVAL2D: u8 = 1;
pub const OP_EVAL3D: u8 = 2;
pub const OP_EVAL_CONTROL: u8 = 3;

pub const CONTROL_MODE_BODE: u8 = 1;
pub const CONTROL_MODE_NYQUIST: u8 = 2;
pub const CONTROL_MODE_PHASE: u8 = 3;

pub const PHASE_VEC_MODE_EXPLICIT: u8 = 0;
pub const PHASE_VEC_MODE_GRID: u8 = 1;

#[inline]
fn write_header(buf: &mut Vec<u8>, status: u8) {
    buf.extend_from_slice(&MAGIC);
    buf.push(FORMAT_VERSION);
    buf.push(status);
}

#[inline]
fn write_u32(buf: &mut Vec<u8>, v: u32) {
    buf.extend_from_slice(&v.to_le_bytes());
}

#[inline]
fn write_f32(buf: &mut Vec<u8>, v: f32) {
    buf.extend_from_slice(&v.to_le_bytes());
}

#[inline]
fn write_f64(buf: &mut Vec<u8>, v: f64) {
    buf.extend_from_slice(&v.to_le_bytes());
}

#[inline]
fn write_str(buf: &mut Vec<u8>, s: &str) {
    let bytes = s.as_bytes();
    write_u32(buf, bytes.len() as u32);
    buf.extend_from_slice(bytes);
}

fn write_segments_f32(buf: &mut Vec<u8>, segments: &[Vec<[f64; 2]>]) {
    write_u32(buf, segments.len() as u32);
    for seg in segments {
        write_u32(buf, seg.len() as u32);
        for pt in seg {
            write_f32(buf, pt[0] as f32);
            write_f32(buf, pt[1] as f32);
        }
    }
}

pub fn encode_error(msg: &str) -> Vec<u8> {
    let bytes = msg.as_bytes();
    let mut buf = Vec::with_capacity(6 + 4 + bytes.len());
    write_header(&mut buf, STATUS_ERROR);
    write_u32(&mut buf, bytes.len() as u32);
    buf.extend_from_slice(bytes);
    buf
}

pub fn encode_eval2d(out: &Eval2dOutput) -> Vec<u8> {
    // Estimate capacity to avoid reallocations
    let mut est = 6 + 1 + 4 + 4;
    for c in &out.curves {
        est += 16 + c.id.len();
        for s in &c.segments {
            est += 4 + s.len() * 8;
        }
        for s in &c.deriv_segments {
            est += 4 + s.len() * 8;
        }
        if let Some(p) = &c.integral_poly {
            est += 4 + p.len() * 8;
        }
        est += c.critical_points.len() * 28;
    }
    est += out.intersections.len() * 32;

    let mut buf = Vec::with_capacity(est);
    write_header(&mut buf, STATUS_OK);
    buf.push(OP_EVAL2D);

    write_u32(&mut buf, out.curves.len() as u32);
    for curve in &out.curves {
        write_str(&mut buf, &curve.id);
        match &curve.error {
            Some(err) => {
                buf.push(1);
                write_str(&mut buf, err);
            }
            None => buf.push(0),
        }
        write_segments_f32(&mut buf, &curve.segments);
        write_segments_f32(&mut buf, &curve.deriv_segments);
        match &curve.integral_poly {
            Some(poly) => {
                buf.push(1);
                write_u32(&mut buf, poly.len() as u32);
                for pt in poly {
                    write_f32(&mut buf, pt[0] as f32);
                    write_f32(&mut buf, pt[1] as f32);
                }
            }
            None => buf.push(0),
        }
        write_u32(&mut buf, curve.critical_points.len() as u32);
        for cp in &curve.critical_points {
            write_str(&mut buf, &cp.kind);
            write_f64(&mut buf, cp.x);
            write_f64(&mut buf, cp.y);
        }
    }

    write_u32(&mut buf, out.intersections.len() as u32);
    for inter in &out.intersections {
        write_f64(&mut buf, inter.x);
        write_f64(&mut buf, inter.y);
        write_str(&mut buf, &inter.a);
        write_str(&mut buf, &inter.b);
    }

    buf
}

pub fn encode_eval3d_grid(out: &Eval3dGridOutput) -> Vec<u8> {
    let mut buf = Vec::with_capacity(6 + 1 + 8 + 48 + out.z_values.len() * 4);
    write_header(&mut buf, STATUS_OK);
    buf.push(OP_EVAL3D);

    write_u32(&mut buf, out.nx as u32);
    write_u32(&mut buf, out.ny as u32);
    write_f64(&mut buf, out.x_min);
    write_f64(&mut buf, out.x_max);
    write_f64(&mut buf, out.y_min);
    write_f64(&mut buf, out.y_max);
    write_f64(&mut buf, out.z_min);
    write_f64(&mut buf, out.z_max);
    for &z in &out.z_values {
        write_f32(&mut buf, z);
    }
    buf
}

pub fn encode_control_bode(bode: &BodeData) -> Vec<u8> {
    let n = bode.freq.len().min(bode.mag_db.len()).min(bode.phase_deg.len());
    let mut buf = Vec::with_capacity(6 + 1 + 1 + 4 + n * 12);
    write_header(&mut buf, STATUS_OK);
    buf.push(OP_EVAL_CONTROL);
    buf.push(CONTROL_MODE_BODE);

    write_u32(&mut buf, n as u32);
    for &w in &bode.freq[..n] {
        write_f32(&mut buf, w as f32);
    }
    for &m in &bode.mag_db[..n] {
        write_f32(&mut buf, m as f32);
    }
    for &p in &bode.phase_deg[..n] {
        write_f32(&mut buf, p as f32);
    }
    buf
}

pub fn encode_control_nyquist(nyq: &NyquistData) -> Vec<u8> {
    let n = nyq.freq.len().min(nyq.points.len());
    let mut buf = Vec::with_capacity(6 + 1 + 1 + 4 + n * 12);
    write_header(&mut buf, STATUS_OK);
    buf.push(OP_EVAL_CONTROL);
    buf.push(CONTROL_MODE_NYQUIST);

    write_u32(&mut buf, n as u32);
    for &w in &nyq.freq[..n] {
        write_f32(&mut buf, w as f32);
    }
    for pt in &nyq.points[..n] {
        write_f32(&mut buf, pt[0] as f32);
        write_f32(&mut buf, pt[1] as f32);
    }
    buf
}

pub fn encode_control_phase_grid(phase: &PhaseGridData) -> Vec<u8> {
    let traj_pts: usize = phase.trajectories.iter().map(|t| t.len()).sum();
    let est = 6 + 1 + 1 + 4 + phase.trajectories.len() * 4 + traj_pts * 8 + 1 + 4 + 16 + phase.grid_vectors.len() * 8;
    let mut buf = Vec::with_capacity(est);
    write_header(&mut buf, STATUS_OK);
    buf.push(OP_EVAL_CONTROL);
    buf.push(CONTROL_MODE_PHASE);

    write_segments_f32(&mut buf, &phase.trajectories);

    buf.push(PHASE_VEC_MODE_GRID);
    write_u32(&mut buf, phase.v_grid as u32);
    write_f32(&mut buf, phase.x_min as f32);
    write_f32(&mut buf, phase.x_max as f32);
    write_f32(&mut buf, phase.y_min as f32);
    write_f32(&mut buf, phase.y_max as f32);
    for v in &phase.grid_vectors {
        write_f32(&mut buf, v[0]);
        write_f32(&mut buf, v[1]);
    }
    buf
}

pub fn dispatch_binary(op: &str, payload_json: &str) -> Vec<u8> {
    match op {
        "eval2d" => match serde_json::from_str::<Eval2dInput>(payload_json) {
            Ok(input) => {
                let out = graph2d::eval_2d(input);
                encode_eval2d(&out)
            }
            Err(e) => encode_error(&format!("Invalid eval2d payload: {}", e)),
        },
        "eval3d" => match serde_json::from_str::<Eval3dInput>(payload_json) {
            Ok(input) => match graph3d::eval_3d_grid(input) {
                Ok(out) => encode_eval3d_grid(&out),
                Err(e) => encode_error(&e),
            },
            Err(e) => encode_error(&format!("Invalid eval3d payload: {}", e)),
        },
        "evalControl" => match serde_json::from_str::<EvalControlInput>(payload_json) {
            Ok(input) => match input.kind.as_str() {
                "bode" => match control::eval_bode(&input.num, &input.den) {
                    Ok(bode) => encode_control_bode(&bode),
                    Err(e) => encode_error(&e),
                },
                "nyquist" => match control::eval_nyquist(&input.num, &input.den) {
                    Ok(nyq) => encode_control_nyquist(&nyq),
                    Err(e) => encode_error(&e),
                },
                "phase" => match control::eval_phase_grid(
                    &input.dx,
                    &input.dy,
                    &input.params,
                    input.x_min,
                    input.x_max,
                    input.y_min,
                    input.y_max,
                ) {
                    Ok(phase) => encode_control_phase_grid(&phase),
                    Err(e) => encode_error(&e),
                },
                other => encode_error(&format!("Unknown control kind '{}'", other)),
            },
            Err(e) => encode_error(&format!("Invalid evalControl payload: {}", e)),
        },
        other => encode_error(&format!("Unsupported binary op '{}'", other)),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    struct Reader<'a> {
        data: &'a [u8],
        pos: usize,
    }

    impl<'a> Reader<'a> {
        fn new(data: &'a [u8]) -> Self {
            Self { data, pos: 0 }
        }

        fn remaining(&self) -> usize {
            self.data.len().saturating_sub(self.pos)
        }

        fn read_u8(&mut self) -> Result<u8, &'static str> {
            if self.remaining() < 1 {
                return Err("truncated u8");
            }
            let b = self.data[self.pos];
            self.pos += 1;
            Ok(b)
        }

        fn read_u32(&mut self) -> Result<u32, &'static str> {
            if self.remaining() < 4 {
                return Err("truncated u32");
            }
            let v = u32::from_le_bytes(self.data[self.pos..self.pos + 4].try_into().unwrap());
            self.pos += 4;
            Ok(v)
        }

        fn read_f32(&mut self) -> Result<f32, &'static str> {
            if self.remaining() < 4 {
                return Err("truncated f32");
            }
            let v = f32::from_le_bytes(self.data[self.pos..self.pos + 4].try_into().unwrap());
            self.pos += 4;
            Ok(v)
        }

        fn read_f64(&mut self) -> Result<f64, &'static str> {
            if self.remaining() < 8 {
                return Err("truncated f64");
            }
            let v = f64::from_le_bytes(self.data[self.pos..self.pos + 8].try_into().unwrap());
            self.pos += 8;
            Ok(v)
        }

        fn read_str(&mut self) -> Result<String, &'static str> {
            let len = self.read_u32()? as usize;
            if self.remaining() < len {
                return Err("truncated str");
            }
            let s = std::str::from_utf8(&self.data[self.pos..self.pos + len])
                .map_err(|_| "invalid utf8")?
                .to_string();
            self.pos += len;
            Ok(s)
        }

        fn read_header(&mut self) -> Result<u8, &'static str> {
            if self.remaining() < 6 {
                return Err("truncated header");
            }
            if self.data[self.pos..self.pos + 4] != MAGIC {
                return Err("bad magic");
            }
            self.pos += 4;
            let ver = self.read_u8()?;
            if ver != FORMAT_VERSION {
                return Err("bad version");
            }
            self.read_u8()
        }

        fn read_segments(&mut self) -> Result<Vec<Vec<[f32; 2]>>, &'static str> {
            let seg_count = self.read_u32()? as usize;
            let mut segs = Vec::with_capacity(seg_count.min(1024));
            for _ in 0..seg_count {
                let pt_count = self.read_u32()? as usize;
                if self.remaining() < pt_count.saturating_mul(8) {
                    return Err("truncated segment points");
                }
                let mut pts = Vec::with_capacity(pt_count);
                for _ in 0..pt_count {
                    pts.push([self.read_f32()?, self.read_f32()?]);
                }
                segs.push(pts);
            }
            Ok(segs)
        }
    }

    fn decode_error_envelope(bytes: &[u8]) -> Result<String, &'static str> {
        let mut r = Reader::new(bytes);
        let status = r.read_header()?;
        if status != STATUS_ERROR {
            return Err("expected error status");
        }
        r.read_str()
    }

    #[test]
    fn test_error_envelope_round_trip_and_truncation() {
        let bytes = encode_error("Invalid expression: sin(");
        assert_eq!(decode_error_envelope(&bytes).unwrap(), "Invalid expression: sin(");

        // Every strict prefix of an error envelope must be rejected
        for prefix_len in 0..bytes.len() {
            assert!(
                decode_error_envelope(&bytes[..prefix_len]).is_err(),
                "prefix len {} should fail",
                prefix_len
            );
        }

        // Unknown op produces valid error envelope
        let unknown = dispatch_binary("evalScalar", "{}");
        let msg = decode_error_envelope(&unknown).unwrap();
        assert!(msg.contains("Unsupported binary op"));
    }

    #[test]
    fn test_eval2d_binary_round_trip_empty_and_critical_precision() {
        let payload = r#"{
            "exprs": [
                {"id":"f1","expr":"x^2 - 4x + 3","mode":"cart","showDeriv":true,"integral":{"a":1.0,"b":3.0}},
                {"id":"f2","expr":"x + 3","mode":"cart","showDeriv":false,"integral":null},
                {"id":"bad","expr":"sin(","mode":"cart","showDeriv":false,"integral":null}
            ],
            "params": {},
            "xMin": -2.0, "xMax": 6.0, "yMin": -5.0, "yMax": 12.0, "samples": 200
        }"#;
        let bytes = dispatch_binary("eval2d", payload);
        let mut r = Reader::new(&bytes);
        assert_eq!(r.read_header().unwrap(), STATUS_OK);
        assert_eq!(r.read_u8().unwrap(), OP_EVAL2D);

        let curve_count = r.read_u32().unwrap();
        assert_eq!(curve_count, 3);

        // Curve 0: f1
        assert_eq!(r.read_str().unwrap(), "f1");
        assert_eq!(r.read_u8().unwrap(), 0); // no error
        let segs0 = r.read_segments().unwrap();
        assert!(!segs0.is_empty());
        let deriv0 = r.read_segments().unwrap();
        assert!(!deriv0.is_empty());
        assert_eq!(r.read_u8().unwrap(), 1); // has integral poly
        let poly_len = r.read_u32().unwrap() as usize;
        assert!(poly_len >= 3);
        for _ in 0..poly_len {
            let _ = r.read_f32().unwrap();
            let _ = r.read_f32().unwrap();
        }
        let cp_count = r.read_u32().unwrap();
        let mut found_root_1 = false;
        let mut found_min_2 = false;
        for _ in 0..cp_count {
            let kind = r.read_str().unwrap();
            let x = r.read_f64().unwrap();
            let _y = r.read_f64().unwrap();
            if kind == "root" && (x - 1.0).abs() < 1e-7 {
                found_root_1 = true;
            }
            if kind == "min" && (x - 2.0).abs() < 1e-7 {
                found_min_2 = true;
            }
        }
        assert!(found_root_1, "missing f64 root at x=1");
        assert!(found_min_2, "missing f64 min at x=2");

        // Curve 1: f2
        assert_eq!(r.read_str().unwrap(), "f2");
        assert_eq!(r.read_u8().unwrap(), 0);
        assert!(!r.read_segments().unwrap().is_empty());
        assert!(r.read_segments().unwrap().is_empty());
        assert_eq!(r.read_u8().unwrap(), 0); // no integral
        let cp1 = r.read_u32().unwrap();
        for _ in 0..cp1 {
            let _ = r.read_str().unwrap();
            let _ = r.read_f64().unwrap();
            let _ = r.read_f64().unwrap();
        }

        // Curve 2: bad (empty segments + error message)
        assert_eq!(r.read_str().unwrap(), "bad");
        assert_eq!(r.read_u8().unwrap(), 1);
        assert!(!r.read_str().unwrap().is_empty());
        assert!(r.read_segments().unwrap().is_empty());
        assert!(r.read_segments().unwrap().is_empty());
        assert_eq!(r.read_u8().unwrap(), 0);
        assert_eq!(r.read_u32().unwrap(), 0);

        // Intersections (f64 precision at x=0 and x=5)
        let int_count = r.read_u32().unwrap();
        let mut ix = Vec::new();
        for _ in 0..int_count {
            let x = r.read_f64().unwrap();
            let _y = r.read_f64().unwrap();
            let _a = r.read_str().unwrap();
            let _b = r.read_str().unwrap();
            ix.push(x);
        }
        assert!(ix.iter().any(|&x| x.abs() < 1e-7));
        assert!(ix.iter().any(|&x| (x - 5.0).abs() < 1e-7));
        assert_eq!(r.remaining(), 0);
    }

    #[test]
    fn test_eval3d_binary_round_trip_and_nan_preservation() {
        let payload = r#"{
            "expr": "sqrt(-1 - x^2 - y^2)",
            "params": {},
            "xMin": -2.0, "xMax": 2.0, "yMin": -3.0, "yMax": 3.0, "grid": 5
        }"#;
        let bytes = dispatch_binary("eval3d", payload);
        let mut r = Reader::new(&bytes);
        assert_eq!(r.read_header().unwrap(), STATUS_OK);
        assert_eq!(r.read_u8().unwrap(), OP_EVAL3D);
        assert_eq!(r.read_u32().unwrap(), 5);
        assert_eq!(r.read_u32().unwrap(), 5);
        assert_eq!(r.read_f64().unwrap(), -2.0);
        assert_eq!(r.read_f64().unwrap(), 2.0);
        assert_eq!(r.read_f64().unwrap(), -3.0);
        assert_eq!(r.read_f64().unwrap(), 3.0);
        assert_eq!(r.read_f64().unwrap(), 0.0);
        assert_eq!(r.read_f64().unwrap(), 0.0);
        for _ in 0..25 {
            assert!(r.read_f32().unwrap().is_nan());
        }
        assert_eq!(r.remaining(), 0);
    }

    #[test]
    fn test_eval_control_binary_modes_and_nan_singularities() {
        // Bode singularity (den = [0]) preserves NaN phases
        let bode_bytes = dispatch_binary("evalControl", r#"{"kind":"bode","num":[1.0],"den":[0.0]}"#);
        let mut rb = Reader::new(&bode_bytes);
        assert_eq!(rb.read_header().unwrap(), STATUS_OK);
        assert_eq!(rb.read_u8().unwrap(), OP_EVAL_CONTROL);
        assert_eq!(rb.read_u8().unwrap(), CONTROL_MODE_BODE);
        let n_bode = rb.read_u32().unwrap() as usize;
        assert_eq!(n_bode, 200);
        for _ in 0..n_bode { assert!(rb.read_f32().unwrap() > 0.0); }
        for _ in 0..n_bode { assert!((rb.read_f32().unwrap() + 300.0).abs() < 1e-3); }
        for _ in 0..n_bode { assert!(rb.read_f32().unwrap().is_nan()); }
        assert_eq!(rb.remaining(), 0);

        // Nyquist singularity preserves NaN pairs without duplicating re/im
        let nyq_bytes = dispatch_binary("evalControl", r#"{"kind":"nyquist","num":[1.0],"den":[0.0]}"#);
        let mut rn = Reader::new(&nyq_bytes);
        assert_eq!(rn.read_header().unwrap(), STATUS_OK);
        assert_eq!(rn.read_u8().unwrap(), OP_EVAL_CONTROL);
        assert_eq!(rn.read_u8().unwrap(), CONTROL_MODE_NYQUIST);
        let n_nyq = rn.read_u32().unwrap() as usize;
        assert_eq!(n_nyq, 240);
        for _ in 0..n_nyq { assert!(rn.read_f32().unwrap() > 0.0); }
        for _ in 0..n_nyq {
            assert!(rn.read_f32().unwrap().is_nan());
            assert!(rn.read_f32().unwrap().is_nan());
        }
        assert_eq!(rn.remaining(), 0);

        // Phase portrait
        let phase_bytes = dispatch_binary(
            "evalControl",
            r#"{"kind":"phase","dx":"-y","dy":"x","xMin":-2.0,"xMax":2.0,"yMin":-2.0,"yMax":2.0}"#,
        );
        let mut rp = Reader::new(&phase_bytes);
        assert_eq!(rp.read_header().unwrap(), STATUS_OK);
        assert_eq!(rp.read_u8().unwrap(), OP_EVAL_CONTROL);
        assert_eq!(rp.read_u8().unwrap(), CONTROL_MODE_PHASE);
        let trajs = rp.read_segments().unwrap();
        assert_eq!(trajs.len(), 36);
        assert_eq!(rp.read_u8().unwrap(), PHASE_VEC_MODE_GRID);
        let vg = rp.read_u32().unwrap() as usize;
        assert_eq!(vg, 12);
        let _ = rp.read_f32().unwrap();
        let _ = rp.read_f32().unwrap();
        let _ = rp.read_f32().unwrap();
        let _ = rp.read_f32().unwrap();
        for _ in 0..(vg * vg) {
            assert!(rp.read_f32().unwrap().is_finite());
            assert!(rp.read_f32().unwrap().is_finite());
        }
        assert_eq!(rp.remaining(), 0);
    }

    #[test]
    fn test_binary_payload_size_targets() {
        // 1. Two-curve Cartesian eval2d (360 samples) <= 15 KB
        let eval2d_payload = r#"{
            "exprs": [
                {"id":"c1","expr":"sin(x) + 0.5*cos(2*x)","mode":"cart","showDeriv":true,"integral":{"a":-2.0,"b":2.0}},
                {"id":"c2","expr":"x^2 / 4 - 1","mode":"cart","showDeriv":false,"integral":null}
            ],
            "params": {},
            "xMin": -8.0, "xMax": 8.0, "yMin": -6.0, "yMax": 6.0, "samples": 360
        }"#;
        let eval2d_json_len = crate::dispatch("eval2d", eval2d_payload).len();
        let eval2d_bin_len = dispatch_binary("eval2d", eval2d_payload).len();
        assert!(
            eval2d_bin_len <= 15 * 1024,
            "2-curve eval2d binary {} bytes > 15 KB (JSON was {} bytes)",
            eval2d_bin_len,
            eval2d_json_len
        );

        // 2. 32x32 eval3d < 5 KB
        let eval3d_payload = r#"{
            "expr": "sin(x) * cos(y)",
            "params": {},
            "xMin": -3.0, "xMax": 3.0, "yMin": -3.0, "yMax": 3.0, "grid": 32
        }"#;
        let eval3d_json_len = crate::dispatch("eval3d", eval3d_payload).len();
        let eval3d_bin_len = dispatch_binary("eval3d", eval3d_payload).len();
        assert!(
            eval3d_bin_len < 5 * 1024,
            "32x32 eval3d binary {} bytes >= 5 KB (JSON was {} bytes)",
            eval3d_bin_len,
            eval3d_json_len
        );

        // 3. Nyquist < 3 KB
        let nyq_payload = r#"{"kind":"nyquist","num":[1.0],"den":[1.0, 2.0, 1.0]}"#;
        let nyq_json_len = crate::dispatch("evalControl", nyq_payload).len();
        let nyq_bin_len = dispatch_binary("evalControl", nyq_payload).len();
        assert!(
            nyq_bin_len < 3 * 1024,
            "Nyquist binary {} bytes >= 3 KB (JSON was {} bytes)",
            nyq_bin_len,
            nyq_json_len
        );

        // 4. Phase portrait < 25 KB
        let phase_payload = r#"{"kind":"phase","dx":"-y","dy":"x","xMin":-5.0,"xMax":5.0,"yMin":-5.0,"yMax":5.0}"#;
        let phase_json_len = crate::dispatch("evalControl", phase_payload).len();
        let phase_bin_len = dispatch_binary("evalControl", phase_payload).len();
        assert!(
            phase_bin_len < 25 * 1024,
            "Phase binary {} bytes >= 25 KB (JSON was {} bytes)",
            phase_bin_len,
            phase_json_len
        );

        eprintln!(
            "[BINARY BENCH] eval2d(2-curve): {} B -> {} B ({:.2} KB) | eval3d(32x32): {} B -> {} B ({:.2} KB) | nyquist: {} B -> {} B ({:.2} KB) | phase: {} B -> {} B ({:.2} KB)",
            eval2d_json_len, eval2d_bin_len, eval2d_bin_len as f64 / 1024.0,
            eval3d_json_len, eval3d_bin_len, eval3d_bin_len as f64 / 1024.0,
            nyq_json_len, nyq_bin_len, nyq_bin_len as f64 / 1024.0,
            phase_json_len, phase_bin_len, phase_bin_len as f64 / 1024.0
        );
    }
}

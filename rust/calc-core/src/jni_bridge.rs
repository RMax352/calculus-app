use std::collections::HashMap;

#[cfg(feature = "android")]
use std::panic::{self, AssertUnwindSafe};

#[cfg(feature = "android")]
use jni::objects::{JClass, JString};
#[cfg(feature = "android")]
use jni::sys::{jbyteArray, jint, jstring};
#[cfg(feature = "android")]
use jni::JNIEnv;

use crate::scalar::{eval_scalar, EvalScalarInput, EvalScalarOutput};

#[cfg(feature = "android")]
const FALLBACK_EVAL_ERR_JSON: &str = r#"{"ok":false,"error":"JNI string allocation failed"}"#;
#[cfg(feature = "android")]
const FALLBACK_SCALAR_ERR_JSON: &str =
    r#"{"ok":false,"value":null,"formatted":"","error":"JNI string allocation failed"}"#;

pub fn eval_error_json(msg: impl Into<String>) -> String {
    crate::err_json(msg)
}

pub fn eval_scalar_error_json(msg: impl Into<String>) -> String {
    let out = EvalScalarOutput {
        ok: false,
        value: None,
        formatted: String::new(),
        error: Some(msg.into()),
    };
    serde_json::to_string(&out).unwrap_or_else(|_| {
        r#"{"ok":false,"value":null,"formatted":"","error":"serialization error"}"#.to_string()
    })
}

pub fn dispatch_eval(op: Result<String, String>, payload_json: Result<String, String>) -> String {
    let op_str = match op {
        Ok(s) => s,
        Err(e) => return eval_error_json(format!("Invalid JNI argument 'op': {}", e)),
    };
    let payload_str = match payload_json {
        Ok(s) => s,
        Err(e) => return eval_error_json(format!("Invalid JNI argument 'payloadJson': {}", e)),
    };
    crate::dispatch(&op_str, &payload_str)
}

pub fn dispatch_eval_binary(
    op: Result<String, String>,
    payload_json: Result<String, String>,
) -> Vec<u8> {
    let op_str = match op {
        Ok(s) => s,
        Err(e) => return crate::binary::encode_error(&format!("Invalid JNI argument 'op': {}", e)),
    };
    let payload_str = match payload_json {
        Ok(s) => s,
        Err(e) => {
            return crate::binary::encode_error(&format!(
                "Invalid JNI argument 'payloadJson': {}",
                e
            ));
        }
    };
    crate::binary::dispatch_binary(&op_str, &payload_str)
}

pub fn dispatch_eval_scalar(
    expr: Result<String, String>,
    angle_mode: Result<String, String>,
    notation: Result<String, String>,
    precision: i32,
) -> String {
    let expr_str = match expr {
        Ok(s) => s,
        Err(e) => return eval_scalar_error_json(format!("Invalid JNI argument 'expr': {}", e)),
    };
    let angle_str = match angle_mode {
        Ok(s) => s,
        Err(e) => {
            return eval_scalar_error_json(format!("Invalid JNI argument 'angleMode': {}", e));
        }
    };
    let notation_str = match notation {
        Ok(s) => s,
        Err(e) => return eval_scalar_error_json(format!("Invalid JNI argument 'notation': {}", e)),
    };
    let prec = if precision < 0 { 0 } else { precision as usize };

    let out = eval_scalar(EvalScalarInput {
        expr: expr_str,
        angle_mode: angle_str,
        notation: notation_str,
        precision: prec,
        params: HashMap::new(),
    });
    serde_json::to_string(&out).unwrap_or_else(|e| eval_scalar_error_json(e.to_string()))
}

#[cfg(feature = "android")]
fn clear_pending_exception(env: &mut JNIEnv) {
    if env.exception_check().unwrap_or(false) {
        let _ = env.exception_clear();
    }
}

#[cfg(feature = "android")]
fn read_jstring(env: &mut JNIEnv, input: &JString, name: &str) -> Result<String, String> {
    if input.is_null() {
        clear_pending_exception(env);
        return Err(format!("null JString for '{}'", name));
    }
    match env.get_string(input) {
        Ok(s) => Ok(s.into()),
        Err(e) => {
            clear_pending_exception(env);
            Err(format!("JNI get_string failed for '{}': {}", name, e))
        }
    }
}

#[cfg(feature = "android")]
fn into_jstring(env: &mut JNIEnv, text: String, fallback_json: &str) -> jstring {
    clear_pending_exception(env);
    match env.new_string(&text) {
        Ok(js) => js.into_raw(),
        Err(_) => {
            clear_pending_exception(env);
            match env.new_string(fallback_json) {
                Ok(js) => js.into_raw(),
                Err(_) => {
                    clear_pending_exception(env);
                    std::ptr::null_mut()
                }
            }
        }
    }
}

#[cfg(feature = "android")]
fn into_jbytearray(env: &mut JNIEnv, bytes: &[u8]) -> jbyteArray {
    clear_pending_exception(env);
    match env.byte_array_from_slice(bytes) {
        Ok(arr) => arr.into_raw(),
        Err(_) => {
            clear_pending_exception(env);
            let fallback = crate::binary::encode_error("JNI byte array allocation failed");
            match env.byte_array_from_slice(&fallback) {
                Ok(arr) => arr.into_raw(),
                Err(_) => {
                    clear_pending_exception(env);
                    std::ptr::null_mut()
                }
            }
        }
    }
}

#[cfg(feature = "android")]
#[no_mangle]
pub extern "system" fn Java_com_ahmed_calculus_RustCore_eval(
    mut env: JNIEnv,
    _class: JClass,
    op: JString,
    payload_json: JString,
) -> jstring {
    let result = panic::catch_unwind(AssertUnwindSafe(|| {
        let op_res = read_jstring(&mut env, &op, "op");
        let payload_res = read_jstring(&mut env, &payload_json, "payloadJson");
        dispatch_eval(op_res, payload_res)
    }));

    let out_str = match result {
        Ok(s) => s,
        Err(_) => eval_error_json("Rust panic in RustCore.eval"),
    };

    into_jstring(&mut env, out_str, FALLBACK_EVAL_ERR_JSON)
}

#[cfg(feature = "android")]
#[no_mangle]
pub extern "system" fn Java_com_ahmed_calculus_RustCore_evalBinary(
    mut env: JNIEnv,
    _class: JClass,
    op: JString,
    payload_json: JString,
) -> jbyteArray {
    let result = panic::catch_unwind(AssertUnwindSafe(|| {
        let op_res = read_jstring(&mut env, &op, "op");
        let payload_res = read_jstring(&mut env, &payload_json, "payloadJson");
        dispatch_eval_binary(op_res, payload_res)
    }));

    let out_bytes = match result {
        Ok(bytes) => bytes,
        Err(_) => crate::binary::encode_error("Rust panic in RustCore.evalBinary"),
    };

    into_jbytearray(&mut env, &out_bytes)
}

#[cfg(feature = "android")]
#[no_mangle]
pub extern "system" fn Java_com_ahmed_calculus_RustCore_evalScalar(
    mut env: JNIEnv,
    _class: JClass,
    expr: JString,
    angle_mode: JString,
    notation: JString,
    precision: jint,
) -> jstring {
    let result = panic::catch_unwind(AssertUnwindSafe(|| {
        let expr_res = read_jstring(&mut env, &expr, "expr");
        let angle_res = read_jstring(&mut env, &angle_mode, "angleMode");
        let notation_res = read_jstring(&mut env, &notation, "notation");
        dispatch_eval_scalar(expr_res, angle_res, notation_res, precision)
    }));

    let out_str = match result {
        Ok(s) => s,
        Err(_) => eval_scalar_error_json("Rust panic in RustCore.evalScalar"),
    };

    into_jstring(&mut env, out_str, FALLBACK_SCALAR_ERR_JSON)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_eval_error_json_formats_valid_json() {
        let raw = eval_error_json("bad \"input\"\nline");
        let v: serde_json::Value = serde_json::from_str(&raw).unwrap();
        assert_eq!(v["ok"], false);
        assert_eq!(v["error"], "bad \"input\"\nline");
    }

    #[test]
    fn test_eval_scalar_error_json_matches_scalar_schema() {
        let raw = eval_scalar_error_json("JNI failure");
        let v: serde_json::Value = serde_json::from_str(&raw).unwrap();
        assert_eq!(v["ok"], false);
        assert!(v["value"].is_null());
        assert_eq!(v["formatted"], "");
        assert_eq!(v["error"], "JNI failure");
    }

    #[test]
    fn test_dispatch_eval_handles_jni_string_errors_without_empty_dispatch() {
        let bad_op = dispatch_eval(
            Err("null JString".to_string()),
            Ok(r#"{"expr":"1+1"}"#.to_string()),
        );
        let v1: serde_json::Value = serde_json::from_str(&bad_op).unwrap();
        assert_eq!(v1["ok"], false);
        assert!(v1["error"].as_str().unwrap().contains("op"));
        assert!(!v1["error"].as_str().unwrap().contains("Unknown op ''"));

        let bad_payload = dispatch_eval(
            Ok("evalScalar".to_string()),
            Err("UTF-8 error".to_string()),
        );
        let v2: serde_json::Value = serde_json::from_str(&bad_payload).unwrap();
        assert_eq!(v2["ok"], false);
        assert!(v2["error"].as_str().unwrap().contains("payloadJson"));

        let ok_res = dispatch_eval(
            Ok("evalScalar".to_string()),
            Ok(r#"{"expr":"2+3","angleMode":"rad","notation":"normal","precision":6}"#.to_string()),
        );
        let v3: serde_json::Value = serde_json::from_str(&ok_res).unwrap();
        assert_eq!(v3["ok"], true);
        assert_eq!(v3["formatted"], "5");
    }

    #[test]
    fn test_dispatch_eval_scalar_handles_jni_errors_and_precision() {
        let bad_expr = dispatch_eval_scalar(
            Err("null expr".to_string()),
            Ok("rad".to_string()),
            Ok("normal".to_string()),
            10,
        );
        let v1: serde_json::Value = serde_json::from_str(&bad_expr).unwrap();
        assert_eq!(v1["ok"], false);
        assert!(v1["value"].is_null());
        assert_eq!(v1["formatted"], "");
        assert!(v1["error"].as_str().unwrap().contains("expr"));

        let bad_angle = dispatch_eval_scalar(
            Ok("1+1".to_string()),
            Err("bad angle".to_string()),
            Ok("normal".to_string()),
            10,
        );
        let v2: serde_json::Value = serde_json::from_str(&bad_angle).unwrap();
        assert_eq!(v2["ok"], false);
        assert!(v2["error"].as_str().unwrap().contains("angleMode"));

        let bad_notation = dispatch_eval_scalar(
            Ok("1+1".to_string()),
            Ok("rad".to_string()),
            Err("bad notation".to_string()),
            10,
        );
        let v3: serde_json::Value = serde_json::from_str(&bad_notation).unwrap();
        assert_eq!(v3["ok"], false);
        assert!(v3["error"].as_str().unwrap().contains("notation"));

        let neg_prec = dispatch_eval_scalar(
            Ok("1/3".to_string()),
            Ok("rad".to_string()),
            Ok("normal".to_string()),
            -5,
        );
        let v4: serde_json::Value = serde_json::from_str(&neg_prec).unwrap();
        assert_eq!(v4["ok"], true);
        assert_eq!(v4["formatted"], "0.33");
    }

    #[test]
    fn test_dispatch_eval_binary_handles_jni_errors_and_valid_ops() {
        let bad_op = dispatch_eval_binary(
            Err("null JString".to_string()),
            Ok("{}".to_string()),
        );
        assert_eq!(&bad_op[0..4], &crate::binary::MAGIC);
        assert_eq!(bad_op[4], crate::binary::FORMAT_VERSION);
        assert_eq!(bad_op[5], crate::binary::STATUS_ERROR);

        let bad_payload = dispatch_eval_binary(
            Ok("eval3d".to_string()),
            Err("UTF-8 error".to_string()),
        );
        assert_eq!(bad_payload[5], crate::binary::STATUS_ERROR);

        let ok_3d = dispatch_eval_binary(
            Ok("eval3d".to_string()),
            Ok(r#"{"expr":"x+y","params":{},"xMin":-1.0,"xMax":1.0,"yMin":-1.0,"yMax":1.0,"grid":4}"#.to_string()),
        );
        assert_eq!(&ok_3d[0..4], &crate::binary::MAGIC);
        assert_eq!(ok_3d[4], crate::binary::FORMAT_VERSION);
        assert_eq!(ok_3d[5], crate::binary::STATUS_OK);
        assert_eq!(ok_3d[6], crate::binary::OP_EVAL3D);
    }
}

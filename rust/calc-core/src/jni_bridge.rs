#![cfg(feature = "android")]

use std::collections::HashMap;
use std::panic::{self, AssertUnwindSafe};
use jni::objects::{JClass, JString};
use jni::sys::{jint, jstring};
use jni::JNIEnv;

#[no_mangle]
pub extern "system" fn Java_com_ahmed_calculus_RustCore_eval(
    mut env: JNIEnv,
    _class: JClass,
    op: JString,
    payload_json: JString,
) -> jstring {
    let result = panic::catch_unwind(AssertUnwindSafe(|| {
        let op_str: String = env
            .get_string(&op)
            .map(|s| s.into())
            .unwrap_or_default();
        let payload_str: String = env
            .get_string(&payload_json)
            .map(|s| s.into())
            .unwrap_or_default();
        crate::dispatch(&op_str, &payload_str)
    }));

    let out_str = match result {
        Ok(s) => s,
        Err(_) => r#"{"ok":false,"error":"Rust panic in RustCore.eval"}"#.to_string(),
    };

    match env.new_string(out_str) {
        Ok(js) => js.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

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
        let expr_str: String = env
            .get_string(&expr)
            .map(|s| s.into())
            .unwrap_or_default();
        let angle_str: String = env
            .get_string(&angle_mode)
            .map(|s| s.into())
            .unwrap_or_default();
        let notation_str: String = env
            .get_string(&notation)
            .map(|s| s.into())
            .unwrap_or_default();
        let prec = if precision < 0 { 0 } else { precision as usize };

        let out = crate::scalar::eval_scalar(crate::scalar::EvalScalarInput {
            expr: expr_str,
            angle_mode: angle_str,
            notation: notation_str,
            precision: prec,
            params: HashMap::new(),
        });
        serde_json::to_string(&out).unwrap_or_else(|e| crate::err_json(e.to_string()))
    }));

    let out_str = match result {
        Ok(s) => s,
        Err(_) => {
            r#"{"ok":false,"value":null,"formatted":"","error":"Rust panic in RustCore.evalScalar"}"#
                .to_string()
        }
    };

    match env.new_string(out_str) {
        Ok(js) => js.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

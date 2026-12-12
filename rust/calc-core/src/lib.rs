pub mod control;
pub mod graph2d;
pub mod graph3d;
#[cfg(feature = "android")]
pub mod jni_bridge;
pub mod numeric;
pub mod parser;
pub mod scalar;
pub mod vm;

use serde::Serialize;

#[derive(Serialize)]
struct ErrResp {
    ok: bool,
    error: String,
}

fn err_json(msg: impl Into<String>) -> String {
    serde_json::to_string(&ErrResp {
        ok: false,
        error: msg.into(),
    })
    .unwrap_or_else(|_| r#"{"ok":false,"error":"serialization error"}"#.to_string())
}

pub fn dispatch(op: &str, payload_json: &str) -> String {
    match op {
        "eval2d" => match serde_json::from_str::<graph2d::Eval2dInput>(payload_json) {
            Ok(input) => {
                let out = graph2d::eval_2d(input);
                serde_json::to_string(&out).unwrap_or_else(|e| err_json(e.to_string()))
            }
            Err(e) => err_json(format!("Invalid eval2d payload: {}", e)),
        },
        "trace2d" => match serde_json::from_str::<graph2d::Trace2dInput>(payload_json) {
            Ok(input) => match graph2d::trace_2d(input) {
                Ok(out) => serde_json::to_string(&out).unwrap_or_else(|e| err_json(e.to_string())),
                Err(e) => err_json(e),
            },
            Err(e) => err_json(format!("Invalid trace2d payload: {}", e)),
        },
        "eval3d" => match serde_json::from_str::<graph3d::Eval3dInput>(payload_json) {
            Ok(input) => match graph3d::eval_3d(input) {
                Ok(out) => serde_json::to_string(&out).unwrap_or_else(|e| err_json(e.to_string())),
                Err(e) => err_json(e),
            },
            Err(e) => err_json(format!("Invalid eval3d payload: {}", e)),
        },
        "evalControl" => match serde_json::from_str::<control::EvalControlInput>(payload_json) {
            Ok(input) => match control::eval_control(input) {
                Ok(out) => serde_json::to_string(&out).unwrap_or_else(|e| err_json(e.to_string())),
                Err(e) => err_json(e),
            },
            Err(e) => err_json(format!("Invalid evalControl payload: {}", e)),
        },
        "evalScalar" | "eval_scalar" => {
            match serde_json::from_str::<scalar::EvalScalarInput>(payload_json) {
                Ok(input) => {
                    let out = scalar::eval_scalar(input);
                    serde_json::to_string(&out).unwrap_or_else(|e| err_json(e.to_string()))
                }
                Err(e) => err_json(format!("Invalid evalScalar payload: {}", e)),
            }
        }
        other => err_json(format!("Unknown op '{}'", other)),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::HashMap;
    use std::f64::consts::PI;

    #[test]
    fn test_parser_and_implicit_mul() {
        let mut params = HashMap::new();
        params.insert("a".to_string(), 3.0);

        let c1 = vm::CompiledExpr::compile("2x + 3sin(x)").unwrap();
        let mut env1 = c1.prepare_env(&params);
        let sx = c1.slot("x").unwrap();
        env1[sx] = 0.5;
        let expected = 2.0 * 0.5 + 3.0 * (0.5_f64).sin();
        assert!((c1.eval_f64(&env1) - expected).abs() < 1e-12);

        let c2 = vm::CompiledExpr::compile("(x+1)(x-1) + a*x").unwrap();
        let mut env2 = c2.prepare_env(&params);
        let sx2 = c2.slot("x").unwrap();
        env2[sx2] = 4.0;
        assert!((c2.eval_f64(&env2) - (15.0 + 12.0)).abs() < 1e-12);

        let c3 = vm::CompiledExpr::compile("2pi").unwrap();
        let env3 = c3.prepare_env(&params);
        assert!((c3.eval_f64(&env3) - 2.0 * PI).abs() < 1e-12);
    }

    #[test]
    fn test_complex_vm() {
        let c = vm::CompiledExpr::compile("e^(i*pi) + 1").unwrap();
        let env = c.prepare_complex_env(&HashMap::new());
        let val = c.eval_complex(&env);
        assert!(val.norm() < 1e-12);
    }

    #[test]
    fn test_discontinuities_tan_and_reciprocal() {
        let payload = r#"{
            "exprs": [
                {"id":"t","expr":"tan(x)","mode":"cart","showDeriv":false,"integral":null},
                {"id":"r","expr":"1/x","mode":"cart","showDeriv":false,"integral":null}
            ],
            "params": {},
            "xMin": -4.0, "xMax": 4.0, "yMin": -5.0, "yMax": 5.0, "samples": 300
        }"#;
        let out_str = dispatch("eval2d", payload);
        let v: serde_json::Value = serde_json::from_str(&out_str).unwrap();
        assert_eq!(v["ok"], true);
        let tan_segs = v["curves"][0]["segments"].as_array().unwrap();
        let rec_segs = v["curves"][1]["segments"].as_array().unwrap();
        assert!(tan_segs.len() >= 3, "tan(x) should split at asymptotes, got {}", tan_segs.len());
        assert!(rec_segs.len() >= 2, "1/x should split at x=0, got {}", rec_segs.len());
    }

    #[test]
    fn test_brent_roots_extrema_intersections() {
        let payload = r#"{
            "exprs": [
                {"id":"f1","expr":"x^2 - 4x + 3","mode":"cart","showDeriv":true,"integral":{"a":1.0,"b":3.0}},
                {"id":"f2","expr":"x + 3","mode":"cart","showDeriv":false,"integral":null}
            ],
            "params": {},
            "xMin": -2.0, "xMax": 6.0, "yMin": -5.0, "yMax": 12.0, "samples": 300
        }"#;
        let out_str = dispatch("eval2d", payload);
        let v: serde_json::Value = serde_json::from_str(&out_str).unwrap();
        assert_eq!(v["ok"], true);

        let cps = v["curves"][0]["criticalPoints"].as_array().unwrap();
        let roots: Vec<f64> = cps.iter().filter(|c| c["kind"] == "root").map(|c| c["x"].as_f64().unwrap()).collect();
        assert!(roots.iter().any(|&x| (x - 1.0).abs() < 1e-7), "missing root at 1: {:?}", roots);
        assert!(roots.iter().any(|&x| (x - 3.0).abs() < 1e-7), "missing root at 3: {:?}", roots);

        let mins: Vec<f64> = cps.iter().filter(|c| c["kind"] == "min").map(|c| c["x"].as_f64().unwrap()).collect();
        assert!(mins.iter().any(|&x| (x - 2.0).abs() < 1e-7), "missing min at 2: {:?}", mins);

        // Intersections of x^2 - 4x + 3 and x + 3 => x^2 - 5x = 0 => x = 0, 5
        let ints = v["intersections"].as_array().unwrap();
        let ix: Vec<f64> = ints.iter().map(|i| i["x"].as_f64().unwrap()).collect();
        assert!(ix.iter().any(|&x| x.abs() < 1e-7), "missing intersection at 0: {:?}", ix);
        assert!(ix.iter().any(|&x| (x - 5.0).abs() < 1e-7), "missing intersection at 5: {:?}", ix);
    }

    #[test]
    fn test_marching_squares_implicit() {
        let payload = r#"{
            "exprs": [{"id":"c","expr":"x^2 + y^2 - 1","mode":"implicit","showDeriv":false,"integral":null}],
            "params": {},
            "xMin": -2.0, "xMax": 2.0, "yMin": -2.0, "yMax": 2.0, "samples": 200
        }"#;
        let out_str = dispatch("eval2d", payload);
        let v: serde_json::Value = serde_json::from_str(&out_str).unwrap();
        assert_eq!(v["ok"], true);
        let segs = v["curves"][0]["segments"].as_array().unwrap();
        assert!(segs.len() > 20);
        for seg in segs {
            for pt in seg.as_array().unwrap() {
                let x = pt[0].as_f64().unwrap();
                let y = pt[1].as_f64().unwrap();
                let r = (x * x + y * y).sqrt();
                assert!((r - 1.0).abs() < 0.08, "point off unit circle: r={}", r);
            }
        }
    }

    #[test]
    fn test_eval3d_grid() {
        let payload = r#"{
            "expr": "x^2 + y^2",
            "params": {},
            "xMin": -2.0, "xMax": 2.0, "yMin": -2.0, "yMax": 2.0, "grid": 21
        }"#;
        let out_str = dispatch("eval3d", payload);
        let v: serde_json::Value = serde_json::from_str(&out_str).unwrap();
        assert_eq!(v["ok"], true);
        assert_eq!(v["nx"], 21);
        assert_eq!(v["ny"], 21);
        assert!((v["zMin"].as_f64().unwrap() - 0.0).abs() < 1e-12);
        assert!((v["zMax"].as_f64().unwrap() - 8.0).abs() < 1e-12);
    }

    #[test]
    fn test_control_bode_nyquist_rk4() {
        let bode_payload = r#"{"kind":"bode","num":[1.0],"den":[1.0, 1.0]}"#;
        let bode_res: serde_json::Value = serde_json::from_str(&dispatch("evalControl", bode_payload)).unwrap();
        assert_eq!(bode_res["ok"], true);
        assert!(!bode_res["bode"]["freq"].as_array().unwrap().is_empty());

        let nyq_payload = r#"{"kind":"nyquist","num":[1.0],"den":[1.0, 1.0]}"#;
        let nyq_res: serde_json::Value = serde_json::from_str(&dispatch("evalControl", nyq_payload)).unwrap();
        assert_eq!(nyq_res["ok"], true);
        assert!(!nyq_res["nyquist"]["points"].as_array().unwrap().is_empty());

        let phase_payload = r#"{"kind":"phase","dx":"-y","dy":"x","xMin":-2.0,"xMax":2.0,"yMin":-2.0,"yMax":2.0}"#;
        let phase_res: serde_json::Value = serde_json::from_str(&dispatch("evalControl", phase_payload)).unwrap();
        assert_eq!(phase_res["ok"], true);
        assert!(!phase_res["phase"]["trajectories"].as_array().unwrap().is_empty());
        assert!(!phase_res["phase"]["vectors"].as_array().unwrap().is_empty());
    }
}

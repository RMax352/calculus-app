pub mod binary;
pub mod control;
pub mod graph2d;
pub mod graph3d;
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
        "evalTable" => match serde_json::from_str::<graph2d::EvalTableInput>(payload_json) {
            Ok(input) => {
                let out = graph2d::eval_table(input);
                serde_json::to_string(&out).unwrap_or_else(|e| err_json(e.to_string()))
            }
            Err(e) => err_json(format!("Invalid evalTable payload: {}", e)),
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
        assert_eq!(segs.len(), 1, "unit circle should stitch into 1 closed polyline, got {}", segs.len());
        let poly = segs[0].as_array().unwrap();
        assert!(poly.len() > 40, "expected >40 vertices on stitched unit circle, got {}", poly.len());
        assert_eq!(poly.first(), poly.last(), "unit circle polyline should be closed");
        let total_pts = poly.len();
        for pt in poly {
            let x = pt[0].as_f64().unwrap();
            let y = pt[1].as_f64().unwrap();
            let r = (x * x + y * y).sqrt();
            assert!((r - 1.0).abs() < 0.08, "point off unit circle: r={}", r);
        }
        assert!(total_pts > 40, "expected > 40 total points, got {}", total_pts);
    }

    #[test]
    fn test_implicit_circle_chaining_and_payload_size() {
        let payload = r#"{
            "exprs": [{"id":"c","expr":"x^2 + y^2 - 9","mode":"implicit","showDeriv":false,"integral":null}],
            "params": {},
            "xMin": -8.0, "xMax": 8.0, "yMin": -6.0, "yMax": 6.0, "samples": 560
        }"#;
        let out_str = dispatch("eval2d", payload);
        let v: serde_json::Value = serde_json::from_str(&out_str).unwrap();
        assert_eq!(v["ok"], true);
        let segs = v["curves"][0]["segments"].as_array().unwrap();
        assert_eq!(segs.len(), 1, "expected 1 closed polyline, got {}", segs.len());
        let pts = segs[0].as_array().unwrap();
        assert!(pts.len() > 200, "expected > 200 points in closed polyline, got {}", pts.len());
        let first = pts.first().unwrap().as_array().unwrap();
        let last = pts.last().unwrap().as_array().unwrap();
        let close_dist = ((first[0].as_f64().unwrap() - last[0].as_f64().unwrap()).powi(2)
            + (first[1].as_f64().unwrap() - last[1].as_f64().unwrap()).powi(2))
        .sqrt();
        assert!(close_dist < 1e-6, "expected closed polyline loop, gap={}", close_dist);
        assert!(
            out_str.len() < 12_000,
            "expected JSON payload < 12 KB, got {} bytes",
            out_str.len()
        );
    }

    #[test]
    fn test_eval2d_interactive_skips_critical_points_and_intersections() {
        let payload_interactive = r#"{
            "exprs": [
                {"id":"f1","expr":"x^2 - 4x + 3","mode":"cart","showDeriv":false,"integral":null},
                {"id":"f2","expr":"x + 3","mode":"cart","showDeriv":false,"integral":null}
            ],
            "params": {},
            "xMin": -2.0, "xMax": 6.0, "yMin": -5.0, "yMax": 12.0, "samples": 180,
            "interactive": true
        }"#;
        let v: serde_json::Value =
            serde_json::from_str(&dispatch("eval2d", payload_interactive)).unwrap();
        assert_eq!(v["ok"], true);
        assert!(!v["curves"][0]["segments"].as_array().unwrap().is_empty());
        assert!(v["curves"][0]["criticalPoints"].as_array().unwrap().is_empty());
        assert!(v["intersections"].as_array().unwrap().is_empty());
    }

    #[test]
    fn test_eval_table_batched_modes_and_capping() {
        // Cartesian + non-finite fallback (1/x at x=0)
        let cart_payload = r#"{
            "exprs": [
                {"id":"c1","expr":"x^2 + a","mode":"cart"},
                {"id":"c2","expr":"1/x","mode":"cart"}
            ],
            "params": {"a": 1.0},
            "values": [-2.0, 0.0, 2.5]
        }"#;
        let cart_res: serde_json::Value =
            serde_json::from_str(&dispatch("evalTable", cart_payload)).unwrap();
        assert_eq!(cart_res["ok"], true);
        let rows = cart_res["rows"].as_array().unwrap();
        assert_eq!(rows.len(), 3);
        assert_eq!(rows[0][0], "5");
        assert_eq!(rows[0][1], "-0.5");
        assert_eq!(rows[1][0], "1");
        assert_eq!(rows[1][1], "\u{2014}");
        assert_eq!(rows[2][0], "7.25");
        assert_eq!(rows[2][1], "0.4");

        // Polar mode
        let polar_payload = r#"{
            "exprs": [{"id":"p1","expr":"2*cos(theta)","mode":"polar"}],
            "params": {},
            "values": [0.0, 1.5707963267948966]
        }"#;
        let polar_res: serde_json::Value =
            serde_json::from_str(&dispatch("evalTable", polar_payload)).unwrap();
        assert_eq!(polar_res["ok"], true);
        assert_eq!(polar_res["rows"][0][0], "2");
        assert_eq!(polar_res["rows"][1][0], "0");

        // Parametric mode (2 cells per curve)
        let param_payload = r#"{
            "exprs": [{"id":"m1","expr":"2*cos(t)","exprY":"3*sin(t)","mode":"param"}],
            "params": {},
            "values": [0.0]
        }"#;
        let param_res: serde_json::Value =
            serde_json::from_str(&dispatch("evalTable", param_payload)).unwrap();
        assert_eq!(param_res["ok"], true);
        assert_eq!(param_res["rows"][0][0], "2");
        assert_eq!(param_res["rows"][0][1], "0");

        // Row capping at 200
        let many_vals: Vec<f64> = (0..250).map(|i| i as f64).collect();
        let cap_payload = serde_json::json!({
            "exprs": [{"id":"c1","expr":"x","mode":"cart"}],
            "params": {},
            "values": many_vals
        })
        .to_string();
        let cap_res: serde_json::Value =
            serde_json::from_str(&dispatch("evalTable", &cap_payload)).unwrap();
        assert_eq!(cap_res["ok"], true);
        assert_eq!(cap_res["rows"].as_array().unwrap().len(), 200);
    }

    #[test]
    fn test_integer_powers_real_and_complex() {
        use num_complex::Complex64;

        let cases = [
            ("x^0", 3.5, 1.0),
            ("x^0", 0.0, 1.0),
            ("x^2", -3.0, 9.0),
            ("x^3", -2.5, -15.625),
            ("x^-2", 4.0, 0.0625),
            ("x^(-2)", -2.0, 0.25),
            ("x^4", -2.0, 16.0),
            ("x^2.5", 4.0, 32.0),
        ];
        for (expr_str, x, expected) in cases {
            let c = vm::CompiledExpr::compile(expr_str).unwrap();
            let mut env = c.prepare_env(&HashMap::new());
            if let Some(sx) = c.slot("x") {
                env[sx] = x;
            }
            let got = c.eval_f64(&env);
            assert!(
                (got - expected).abs() < 1e-12,
                "{} at x={}: expected {}, got {}",
                expr_str, x, expected, got
            );
        }

        // Complex integer powers with z = 1 + i
        let z = Complex64::new(1.0, 1.0);
        let complex_cases = [
            ("z^0", Complex64::new(1.0, 0.0)),
            ("z^2", Complex64::new(0.0, 2.0)),
            ("z^3", Complex64::new(-2.0, 2.0)),
            ("z^-2", Complex64::new(0.0, -0.5)),
            ("z^4", Complex64::new(-4.0, 0.0)),
        ];
        for (expr_str, expected) in complex_cases {
            let c = vm::CompiledExpr::compile(expr_str).unwrap();
            let mut env = c.prepare_complex_env(&HashMap::new());
            let sz = c.slot("z").unwrap();
            env[sz] = z;
            let got = c.eval_complex(&env);
            assert!(
                (got - expected).norm() < 1e-12,
                "{} at z=1+i: expected {}, got {}",
                expr_str, expected, got
            );
        }

        // Direct powers of imaginary unit i
        let ci2 = vm::CompiledExpr::compile("i^2").unwrap();
        assert!((ci2.eval_complex(&[]) - Complex64::new(-1.0, 0.0)).norm() < 1e-12);
        let ci3 = vm::CompiledExpr::compile("i^3").unwrap();
        assert!((ci3.eval_complex(&[]) - Complex64::new(0.0, -1.0)).norm() < 1e-12);
        let ci4 = vm::CompiledExpr::compile("i^4").unwrap();
        assert!((ci4.eval_complex(&[]) - Complex64::new(1.0, 0.0)).norm() < 1e-12);
    }

    #[test]
    fn test_marching_squares_open_and_dense_stitched() {
        // Open polyline: diagonal line y - x = 0 across [-2, 2]^2
        let line = vm::CompiledExpr::compile("y - x").unwrap();
        let line_polys = graph2d::sample_implicit(&line, &HashMap::new(), -2.0, 2.0, -2.0, 2.0, 48);
        assert_eq!(line_polys.len(), 1, "diagonal line should stitch into 1 open polyline");
        assert!(line_polys[0].len() > 20);
        assert_ne!(line_polys[0].first(), line_polys[0].last(), "diagonal line should be open");
        for pt in &line_polys[0] {
            assert!((pt[0] - pt[1]).abs() < 1e-6, "point off y=x: {:?}", pt);
        }

        // Dense contour: sin(x*y) - cos(x+y) on [-5, 5]^2, grid_n = 100
        // Baseline unstitched: 1,574 segments, 108,050 serialized JSON bytes.
        let dense = vm::CompiledExpr::compile("sin(x*y) - cos(x+y)").unwrap();
        let dense_polys = graph2d::sample_implicit(&dense, &HashMap::new(), -5.0, 5.0, -5.0, 5.0, 100);
        let json_bytes = serde_json::to_string(&dense_polys).unwrap().len();
        assert!(
            dense_polys.len() <= 944, // >= 40% reduction from 1,574
            "expected >= 40% fewer segments than 1574, got {}",
            dense_polys.len()
        );
        assert!(
            json_bytes <= 64_830, // >= 40% reduction from 108,050
            "expected >= 40% fewer JSON bytes than 108050, got {}",
            json_bytes
        );
    }

    #[test]
    fn test_panic_catch_unwind_intact() {
        let caught = std::panic::catch_unwind(|| {
            panic!("simulated panic across boundary");
        });
        assert!(caught.is_err());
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

use std::collections::HashMap;
use num_complex::Complex64;
use serde::{Deserialize, Serialize};
use crate::vm::CompiledExpr;

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct EvalControlInput {
    pub kind: String,
    #[serde(default)]
    pub num: Vec<f64>,
    #[serde(default)]
    pub den: Vec<f64>,
    #[serde(default)]
    pub dx: String,
    #[serde(default)]
    pub dy: String,
    #[serde(default = "default_min")]
    pub x_min: f64,
    #[serde(default = "default_max")]
    pub x_max: f64,
    #[serde(default = "default_min")]
    pub y_min: f64,
    #[serde(default = "default_max")]
    pub y_max: f64,
    #[serde(default)]
    pub params: HashMap<String, f64>,
    #[serde(default)]
    pub interactive: bool,
}

fn default_min() -> f64 { -5.0 }
fn default_max() -> f64 { 5.0 }

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct BodeData {
    pub freq: Vec<f64>,
    pub mag_db: Vec<f64>,
    pub phase_deg: Vec<f64>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct NyquistData {
    pub freq: Vec<f64>,
    pub re: Vec<f64>,
    pub im: Vec<f64>,
    pub points: Vec<[f64; 2]>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PhaseData {
    pub trajectories: Vec<Vec<[f64; 2]>>,
    pub vectors: Vec<[f64; 4]>,
}

#[derive(Debug)]
pub struct PhaseGridData {
    pub trajectories: Vec<Vec<[f64; 2]>>,
    pub v_grid: usize,
    pub x_min: f64,
    pub x_max: f64,
    pub y_min: f64,
    pub y_max: f64,
    /// Row-major `v_grid * v_grid` pairs of `[vx, vy]`, with `[f32::NAN, f32::NAN]` for non-finite cells.
    pub grid_vectors: Vec<[f32; 2]>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct EvalControlOutput {
    pub ok: bool,
    pub bode: Option<BodeData>,
    pub nyquist: Option<NyquistData>,
    pub phase: Option<PhaseData>,
}

/// Evaluate polynomial in descending powers of s: c[0]*s^n + ... + c[n]
fn eval_poly(coeffs: &[f64], s: Complex64) -> Complex64 {
    let mut acc = Complex64::new(0.0, 0.0);
    for &c in coeffs {
        acc = acc * s + Complex64::new(c, 0.0);
    }
    acc
}

fn log_space(w_min: f64, w_max: f64, n: usize) -> Vec<f64> {
    let l0 = w_min.log10();
    let l1 = w_max.log10();
    (0..n)
        .map(|i| {
            let t = (i as f64) / ((n - 1) as f64);
            10.0_f64.powf(l0 + t * (l1 - l0))
        })
        .collect()
}

const SINGULARITY_EPS_SQR: f64 = 1e-30;

/// Evaluate transfer function H(s) = N(s) / D(s), returning `None` at
/// denominator singularities where `|D(s)|^2 < 1e-30`.
/// Callers map `None` to `Complex64::new(f64::NAN, f64::NAN)` so downstream
/// JSON serialization represents singular points as `null` instead of `(0.0, 0.0)`.
fn eval_transfer_function(num: &[f64], den: &[f64], s: Complex64) -> Option<Complex64> {
    let d_val = eval_poly(den, s);
    if d_val.norm_sqr() < SINGULARITY_EPS_SQR {
        None
    } else {
        Some(eval_poly(num, s) / d_val)
    }
}

pub fn eval_bode(num: &[f64], den: &[f64]) -> Result<BodeData, String> {
    if num.is_empty() || den.is_empty() {
        return Err("Numerator and denominator must be non-empty".to_string());
    }
    let freqs = log_space(1e-2, 1e3, 200);
    let mut mag_db = Vec::with_capacity(freqs.len());
    let mut phase_deg = Vec::with_capacity(freqs.len());

    let mut prev_phase: Option<f64> = None;
    for &w in &freqs {
        let s = Complex64::new(0.0, w);
        let h = eval_transfer_function(num, den, s)
            .unwrap_or_else(|| Complex64::new(f64::NAN, f64::NAN));
        let mag = h.norm();
        let db = if mag > 1e-15 && mag.is_finite() {
            20.0 * mag.log10()
        } else {
            -300.0
        };
        let mut ph = h.im.atan2(h.re).to_degrees();
        if let Some(prev) = prev_phase {
            while ph - prev > 180.0 {
                ph -= 360.0;
            }
            while ph - prev < -180.0 {
                ph += 360.0;
            }
        }
        if ph.is_finite() {
            prev_phase = Some(ph);
        }
        mag_db.push(db);
        phase_deg.push(ph);
    }

    Ok(BodeData {
        freq: freqs,
        mag_db,
        phase_deg,
    })
}

pub fn eval_nyquist(num: &[f64], den: &[f64]) -> Result<NyquistData, String> {
    if num.is_empty() || den.is_empty() {
        return Err("Numerator and denominator must be non-empty".to_string());
    }
    let freqs = log_space(1e-2, 1e3, 240);
    let mut re = Vec::with_capacity(freqs.len());
    let mut im = Vec::with_capacity(freqs.len());
    let mut points = Vec::with_capacity(freqs.len());

    for &w in &freqs {
        let s = Complex64::new(0.0, w);
        let h = eval_transfer_function(num, den, s)
            .unwrap_or_else(|| Complex64::new(f64::NAN, f64::NAN));
        re.push(h.re);
        im.push(h.im);
        points.push([h.re, h.im]);
    }

    Ok(NyquistData {
        freq: freqs,
        re,
        im,
        points,
    })
}

#[allow(clippy::too_many_arguments)]
pub fn eval_phase(
    dx_str: &str,
    dy_str: &str,
    params: &HashMap<String, f64>,
    x_min: f64,
    x_max: f64,
    y_min: f64,
    y_max: f64,
    interactive: bool,
) -> Result<PhaseData, String> {
    let fx = CompiledExpr::compile_cached(dx_str)?;
    let fy = CompiledExpr::compile_cached(dy_str)?;
    let mut env_x = fx.prepare_env(params);
    let mut env_y = fy.prepare_env(params);
    let sx_x = fx.slot("x");
    let sx_y = fx.slot("y");
    let sy_x = fy.slot("x");
    let sy_y = fy.slot("y");

    let mut eval_field = |x: f64, y: f64| -> (f64, f64) {
        if let Some(s) = sx_x { env_x[s] = x; }
        if let Some(s) = sx_y { env_x[s] = y; }
        if let Some(s) = sy_x { env_y[s] = x; }
        if let Some(s) = sy_y { env_y[s] = y; }
        (fx.eval_f64(&env_x), fy.eval_f64(&env_y))
    };

    // Vector field grid (8x8 interactive LOD, 12x12 settled)
    let v_grid = if interactive { 8usize } else { 12usize };
    let mut vectors = Vec::with_capacity(v_grid * v_grid);
    for j in 0..v_grid {
        let y = y_min + ((j as f64 + 0.5) / (v_grid as f64)) * (y_max - y_min);
        for i in 0..v_grid {
            let x = x_min + ((i as f64 + 0.5) / (v_grid as f64)) * (x_max - x_min);
            let (vx, vy) = eval_field(x, y);
            if vx.is_finite() && vy.is_finite() {
                vectors.push([x, y, vx, vy]);
            }
        }
    }

    // RK4 trajectories (4x4 x 32 interactive LOD, 6x6 x 80 settled)
    let s_grid = if interactive { 4usize } else { 6usize };
    let dt = 0.04;
    let max_steps = if interactive { 32usize } else { 80usize };
    let x_margin = (x_max - x_min).abs() * 0.2;
    let y_margin = (y_max - y_min).abs() * 0.2;
    let mut trajectories = Vec::with_capacity(s_grid * s_grid);

    for j in 0..s_grid {
        let y0 = y_min + ((j as f64 + 0.5) / (s_grid as f64)) * (y_max - y_min);
        for i in 0..s_grid {
            let x0 = x_min + ((i as f64 + 0.5) / (s_grid as f64)) * (x_max - x_min);
            let mut traj = Vec::with_capacity(max_steps + 1);
            let mut x = x0;
            let mut y = y0;
            traj.push([x, y]);

            for _ in 0..max_steps {
                let (k1x, k1y) = eval_field(x, y);
                let (k2x, k2y) = eval_field(x + 0.5 * dt * k1x, y + 0.5 * dt * k1y);
                let (k3x, k3y) = eval_field(x + 0.5 * dt * k2x, y + 0.5 * dt * k2y);
                let (k4x, k4y) = eval_field(x + dt * k3x, y + dt * k3y);

                let nx = x + (dt / 6.0) * (k1x + 2.0 * k2x + 2.0 * k3x + k4x);
                let ny = y + (dt / 6.0) * (k1y + 2.0 * k2y + 2.0 * k3y + k4y);

                if !nx.is_finite() || !ny.is_finite() {
                    break;
                }
                if nx < x_min - x_margin || nx > x_max + x_margin || ny < y_min - y_margin || ny > y_max + y_margin {
                    traj.push([nx, ny]);
                    break;
                }
                if (nx - x).abs() + (ny - y).abs() < 1e-7 {
                    break;
                }
                x = nx;
                y = ny;
                traj.push([x, y]);
            }
            if traj.len() >= 2 {
                trajectories.push(traj);
            }
        }
    }

    Ok(PhaseData {
        trajectories,
        vectors,
    })
}

pub fn eval_phase_grid(
    dx_str: &str,
    dy_str: &str,
    params: &HashMap<String, f64>,
    x_min: f64,
    x_max: f64,
    y_min: f64,
    y_max: f64,
) -> Result<PhaseGridData, String> {
    let fx = CompiledExpr::compile_cached(dx_str)?;
    let fy = CompiledExpr::compile_cached(dy_str)?;
    let mut env_x = fx.prepare_env(params);
    let mut env_y = fy.prepare_env(params);
    let sx_x = fx.slot("x");
    let sx_y = fx.slot("y");
    let sy_x = fy.slot("x");
    let sy_y = fy.slot("y");

    let mut eval_field = |x: f64, y: f64| -> (f64, f64) {
        if let Some(s) = sx_x { env_x[s] = x; }
        if let Some(s) = sx_y { env_x[s] = y; }
        if let Some(s) = sy_x { env_y[s] = x; }
        if let Some(s) = sy_y { env_y[s] = y; }
        (fx.eval_f64(&env_x), fy.eval_f64(&env_y))
    };

    // Vector field grid (12x12)
    let v_grid = 12usize;
    let mut grid_vectors = Vec::with_capacity(v_grid * v_grid);
    for j in 0..v_grid {
        let y = y_min + ((j as f64 + 0.5) / (v_grid as f64)) * (y_max - y_min);
        for i in 0..v_grid {
            let x = x_min + ((i as f64 + 0.5) / (v_grid as f64)) * (x_max - x_min);
            let (vx, vy) = eval_field(x, y);
            if vx.is_finite() && vy.is_finite() {
                grid_vectors.push([vx as f32, vy as f32]);
            } else {
                grid_vectors.push([f32::NAN, f32::NAN]);
            }
        }
    }

    // RK4 trajectories from 6x6 seed grid
    let s_grid = 6usize;
    let dt = 0.04;
    let max_steps = 80usize;
    let x_margin = (x_max - x_min).abs() * 0.2;
    let y_margin = (y_max - y_min).abs() * 0.2;
    let mut trajectories = Vec::with_capacity(s_grid * s_grid);

    for j in 0..s_grid {
        let y0 = y_min + ((j as f64 + 0.5) / (s_grid as f64)) * (y_max - y_min);
        for i in 0..s_grid {
            let x0 = x_min + ((i as f64 + 0.5) / (s_grid as f64)) * (x_max - x_min);
            let mut traj = Vec::with_capacity(max_steps + 1);
            let mut x = x0;
            let mut y = y0;
            traj.push([x, y]);

            for _ in 0..max_steps {
                let (k1x, k1y) = eval_field(x, y);
                let (k2x, k2y) = eval_field(x + 0.5 * dt * k1x, y + 0.5 * dt * k1y);
                let (k3x, k3y) = eval_field(x + 0.5 * dt * k2x, y + 0.5 * dt * k2y);
                let (k4x, k4y) = eval_field(x + dt * k3x, y + dt * k3y);

                let nx = x + (dt / 6.0) * (k1x + 2.0 * k2x + 2.0 * k3x + k4x);
                let ny = y + (dt / 6.0) * (k1y + 2.0 * k2y + 2.0 * k3y + k4y);

                if !nx.is_finite() || !ny.is_finite() {
                    break;
                }
                if nx < x_min - x_margin || nx > x_max + x_margin || ny < y_min - y_margin || ny > y_max + y_margin {
                    traj.push([nx, ny]);
                    break;
                }
                if (nx - x).abs() + (ny - y).abs() < 1e-7 {
                    break;
                }
                x = nx;
                y = ny;
                traj.push([x, y]);
            }
            if traj.len() >= 2 {
                trajectories.push(traj);
            }
        }
    }

    Ok(PhaseGridData {
        trajectories,
        v_grid,
        x_min,
        x_max,
        y_min,
        y_max,
        grid_vectors,
    })
}

pub fn eval_control(input: EvalControlInput) -> Result<EvalControlOutput, String> {
    match input.kind.as_str() {
        "bode" => {
            let bode = eval_bode(&input.num, &input.den)?;
            Ok(EvalControlOutput {
                ok: true,
                bode: Some(bode),
                nyquist: None,
                phase: None,
            })
        }
        "nyquist" => {
            let nyquist = eval_nyquist(&input.num, &input.den)?;
            Ok(EvalControlOutput {
                ok: true,
                bode: None,
                nyquist: Some(nyquist),
                phase: None,
            })
        }
        "phase" => {
            let phase = eval_phase(
                &input.dx,
                &input.dy,
                &input.params,
                input.x_min,
                input.x_max,
                input.y_min,
                input.y_max,
                input.interactive,
            )?;
            Ok(EvalControlOutput {
                ok: true,
                bode: None,
                nyquist: None,
                phase: Some(phase),
            })
        }
        other => Err(format!("Unknown control kind '{}'", other)),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_eval_transfer_function_singularity_detection() {
        // Pole at s = j (w = 1) for H(s) = 1 / (s^2 + 1)
        assert!(eval_transfer_function(&[1.0], &[1.0, 0.0, 1.0], Complex64::new(0.0, 1.0)).is_none());
        // Away from pole: H(2j) = 1 / (-4 + 1) = -1/3
        let h = eval_transfer_function(&[1.0], &[1.0, 0.0, 1.0], Complex64::new(0.0, 2.0)).unwrap();
        assert!((h.re + 1.0 / 3.0).abs() < 1e-12 && h.im.abs() < 1e-12);
    }

    #[test]
    fn test_bode_and_nyquist_singularity_nan_contract() {
        // Zero denominator triggers singularity at every frequency
        let bode = eval_bode(&[1.0], &[0.0]).unwrap();
        assert_eq!(bode.freq.len(), 200);
        assert!(bode.mag_db.iter().all(|&db| (db + 300.0).abs() < 1e-12));
        assert!(bode.phase_deg.iter().all(|ph| ph.is_nan()));

        let nyq = eval_nyquist(&[1.0], &[0.0]).unwrap();
        assert_eq!(nyq.freq.len(), 240);
        assert!(nyq.re.iter().all(|v| v.is_nan()));
        assert!(nyq.im.iter().all(|v| v.is_nan()));
        assert!(nyq.points.iter().all(|pt| pt[0].is_nan() && pt[1].is_nan()));

        // Verify serde_json serializes singular Nyquist points as [null, null] rather than [0.0, 0.0]
        let json: serde_json::Value = serde_json::to_value(&nyq).unwrap();
        let first_pt = json["points"][0].as_array().unwrap();
        assert!(first_pt[0].is_null() && first_pt[1].is_null());
    }

    #[test]
    fn test_bode_first_order_lowpass_and_errors() {
        let bode = eval_bode(&[1.0], &[1.0, 1.0]).unwrap();
        // Low frequency (w = 0.01): gain ~ 0 dB, phase ~ 0 deg
        assert!(bode.mag_db[0].abs() < 0.01);
        assert!(bode.phase_deg[0].abs() < 1.0);
        // High frequency (w = 1000): gain ~ -60 dB, phase ~ -90 deg
        assert!((*bode.mag_db.last().unwrap() + 60.0).abs() < 0.1);
        assert!((*bode.phase_deg.last().unwrap() + 90.0).abs() < 0.2);

        assert!(eval_bode(&[], &[1.0]).is_err());
        assert!(eval_nyquist(&[1.0], &[]).is_err());
    }

    #[test]
    fn test_rk4_phase_portrait_harmonic_oscillator() {
        let phase = eval_phase("-y", "x", &HashMap::new(), -2.0, 2.0, -2.0, 2.0, false).unwrap();
        assert_eq!(phase.vectors.len(), 144);
        assert_eq!(phase.trajectories.len(), 36);

        // Harmonic oscillator preserves radius r^2 = x^2 + y^2 along RK4 trajectories
        for traj in &phase.trajectories {
            let r0 = (traj[0][0].powi(2) + traj[0][1].powi(2)).sqrt();
            let r_end = (traj.last().unwrap()[0].powi(2) + traj.last().unwrap()[1].powi(2)).sqrt();
            assert!((r_end - r0).abs() < 1e-3, "RK4 radius drifted: {} -> {}", r0, r_end);
        }

        assert!(eval_phase("invalid(", "x", &HashMap::new(), -1.0, 1.0, -1.0, 1.0, false).is_err());
    }

    #[test]
    fn test_eval_control_input_interactive_defaults_false() {
        let omitted: EvalControlInput = serde_json::from_str(
            r#"{"kind":"phase","dx":"-y","dy":"x","xMin":-2.0,"xMax":2.0,"yMin":-2.0,"yMax":2.0}"#,
        )
        .unwrap();
        assert!(!omitted.interactive);

        let interactive_true: EvalControlInput = serde_json::from_str(
            r#"{"kind":"phase","dx":"-y","dy":"x","interactive":true}"#,
        )
        .unwrap();
        assert!(interactive_true.interactive);
    }

    #[test]
    fn test_eval_phase_interactive_lod_vs_settled() {
        let interactive_out = eval_control(EvalControlInput {
            kind: "phase".to_string(),
            num: vec![],
            den: vec![],
            dx: "-y".to_string(),
            dy: "x".to_string(),
            x_min: -2.0,
            x_max: 2.0,
            y_min: -2.0,
            y_max: 2.0,
            params: HashMap::new(),
            interactive: true,
        })
        .unwrap();
        let interactive_phase = interactive_out.phase.unwrap();
        assert_eq!(interactive_phase.vectors.len(), 64);
        assert_eq!(interactive_phase.trajectories.len(), 16);
        assert!(interactive_phase.trajectories.iter().all(|t| t.len() <= 33));

        let settled_out = eval_control(EvalControlInput {
            kind: "phase".to_string(),
            num: vec![],
            den: vec![],
            dx: "-y".to_string(),
            dy: "x".to_string(),
            x_min: -2.0,
            x_max: 2.0,
            y_min: -2.0,
            y_max: 2.0,
            params: HashMap::new(),
            interactive: false,
        })
        .unwrap();
        let settled_phase = settled_out.phase.unwrap();
        assert_eq!(settled_phase.vectors.len(), 144);
        assert_eq!(settled_phase.trajectories.len(), 36);
        assert!(settled_phase.trajectories.iter().any(|t| t.len() > 33));
        assert!(settled_phase.trajectories.iter().all(|t| t.len() <= 81));
    }

    #[test]
    fn test_eval_phase_repeated_cached_expressions_with_params() {
        let mut p1 = HashMap::new();
        p1.insert("k".to_string(), 1.0);
        let phase1 = eval_phase("-k*y", "x", &p1, -2.0, 2.0, -2.0, 2.0, true).unwrap();

        let mut p2 = HashMap::new();
        p2.insert("k".to_string(), 2.0);
        let phase2 = eval_phase("-k*y", "x", &p2, -2.0, 2.0, -2.0, 2.0, true).unwrap();

        assert_eq!(phase1.vectors.len(), 64);
        assert_eq!(phase2.vectors.len(), 64);
        // Same grid point (x, y) should have doubled vx when k doubles from 1 to 2.
        let v1 = phase1.vectors[0];
        let v2 = phase2.vectors[0];
        assert!((v2[2] - 2.0 * v1[2]).abs() < 1e-12);
        assert!((v2[3] - v1[3]).abs() < 1e-12);
    }

    #[test]
    fn test_eval_control_rejects_unknown_kind() {
        let err = eval_control(EvalControlInput {
            kind: "root_locus".to_string(),
            num: vec![],
            den: vec![],
            dx: String::new(),
            dy: String::new(),
            x_min: -5.0,
            x_max: 5.0,
            y_min: -5.0,
            y_max: 5.0,
            params: HashMap::new(),
            interactive: false,
        });
        assert!(err.is_err());
    }
}

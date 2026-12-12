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
        let n_val = eval_poly(num, s);
        let d_val = eval_poly(den, s);
        let h = if d_val.norm_sqr() < 1e-30 {
            Complex64::new(f64::NAN, f64::NAN)
        } else {
            n_val / d_val
        };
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
        let d_val = eval_poly(den, s);
        let h = if d_val.norm_sqr() < 1e-30 {
            Complex64::new(0.0, 0.0)
        } else {
            eval_poly(num, s) / d_val
        };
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

pub fn eval_phase(
    dx_str: &str,
    dy_str: &str,
    params: &HashMap<String, f64>,
    x_min: f64,
    x_max: f64,
    y_min: f64,
    y_max: f64,
) -> Result<PhaseData, String> {
    let fx = CompiledExpr::compile(dx_str)?;
    let fy = CompiledExpr::compile(dy_str)?;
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

    Ok(PhaseData {
        trajectories,
        vectors,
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

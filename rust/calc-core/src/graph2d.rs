use std::collections::{HashMap, VecDeque};
use std::f64::consts::TAU;
use std::sync::Arc;
use serde::{Deserialize, Serialize};

use crate::numeric::{self, CriticalPoint, Intersection};
use crate::vm::CompiledExpr;

#[derive(Debug, Deserialize)]
pub struct IntegralRange {
    pub a: f64,
    pub b: f64,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ExprSpec {
    pub id: String,
    pub expr: String,
    #[serde(default = "default_mode")]
    pub mode: String,
    #[serde(default)]
    pub expr_y: String,
    #[serde(default)]
    pub show_deriv: bool,
    #[serde(default)]
    pub integral: Option<IntegralRange>,
    #[serde(default)]
    pub t_min: Option<f64>,
    #[serde(default)]
    pub t_max: Option<f64>,
}

fn default_mode() -> String {
    "cart".to_string()
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Eval2dInput {
    pub exprs: Vec<ExprSpec>,
    #[serde(default)]
    pub params: HashMap<String, f64>,
    pub x_min: f64,
    pub x_max: f64,
    pub y_min: f64,
    pub y_max: f64,
    #[serde(default = "default_samples")]
    pub samples: usize,
    #[serde(default)]
    pub interactive: bool,
}

fn default_samples() -> usize {
    400
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurveOutput {
    pub id: String,
    pub segments: Vec<Vec<[f64; 2]>>,
    pub deriv_segments: Vec<Vec<[f64; 2]>>,
    pub integral_poly: Option<Vec<[f64; 2]>>,
    pub critical_points: Vec<CriticalPoint>,
    pub error: Option<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Eval2dOutput {
    pub ok: bool,
    pub curves: Vec<CurveOutput>,
    pub intersections: Vec<Intersection>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Trace2dInput {
    pub expr: String,
    #[serde(default = "default_mode")]
    pub mode: String,
    #[serde(default)]
    pub expr_y: String,
    #[serde(default)]
    pub params: HashMap<String, f64>,
    pub x: f64,
    pub x_min: f64,
    pub x_max: f64,
    #[serde(default)]
    pub snap_points: Vec<CriticalPoint>,
    #[serde(default)]
    pub snap_radius: f64,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Trace2dOutput {
    pub ok: bool,
    pub x: f64,
    pub y: f64,
    pub dy: Option<f64>,
    pub snapped: Option<CriticalPoint>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TableCurveSpec {
    #[serde(default)]
    pub id: String,
    pub expr: String,
    #[serde(default = "default_mode")]
    pub mode: String,
    #[serde(default)]
    pub expr_y: String,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct EvalTableInput {
    pub exprs: Vec<TableCurveSpec>,
    #[serde(default)]
    pub params: HashMap<String, f64>,
    pub values: Vec<f64>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct EvalTableOutput {
    pub ok: bool,
    pub rows: Vec<Vec<String>>,
}

fn first_slot(expr: &CompiledExpr, candidates: &[&str]) -> Option<usize> {
    for c in candidates {
        if let Some(s) = expr.slot(c) {
            return Some(s);
        }
    }
    None
}

/// Adaptive 1D sampler with discontinuity and asymptote splitting.
fn sample_cartesian<F>(
    mut f: F,
    x_min: f64,
    x_max: f64,
    y_min: f64,
    y_max: f64,
    samples: usize,
) -> Vec<Vec<[f64; 2]>>
where
    F: FnMut(f64) -> f64,
{
    let n = samples.clamp(32, 4096);
    let dx = (x_max - x_min) / (n as f64);
    let y_span = (y_max - y_min).abs().max(1.0);
    let y_clip = y_span * 6.0;
    let jump_thresh = y_span * 0.45;

    let mut segments: Vec<Vec<[f64; 2]>> = Vec::new();
    let mut current: Vec<[f64; 2]> = Vec::new();

    #[allow(clippy::too_many_arguments)]
    fn push_interval<F: FnMut(f64) -> f64>(
        f: &mut F,
        x0: f64,
        y0: f64,
        x1: f64,
        y1: f64,
        y_min: f64,
        y_max: f64,
        y_clip: f64,
        jump_thresh: f64,
        depth: u8,
        segments: &mut Vec<Vec<[f64; 2]>>,
        current: &mut Vec<[f64; 2]>,
    ) {
        let valid0 = y0.is_finite() && y0 >= y_min - y_clip && y0 <= y_max + y_clip;
        let valid1 = y1.is_finite() && y1 >= y_min - y_clip && y1 <= y_max + y_clip;

        if !valid0 || !valid1 {
            if depth < 4 && (y0.is_finite() || y1.is_finite()) {
                let xm = 0.5 * (x0 + x1);
                let ym = f(xm);
                push_interval(f, x0, y0, xm, ym, y_min, y_max, y_clip, jump_thresh, depth + 1, segments, current);
                push_interval(f, xm, ym, x1, y1, y_min, y_max, y_clip, jump_thresh, depth + 1, segments, current);
            } else if !current.is_empty() {
                if current.len() >= 2 {
                    segments.push(std::mem::take(current));
                } else {
                    current.clear();
                }
            }
            return;
        }

        let dy = (y1 - y0).abs();
        if dy > jump_thresh {
            if depth < 5 {
                let xm = 0.5 * (x0 + x1);
                let ym = f(xm);
                // Check if midpoint shows smooth monotonic transition or a jump/asymptote
                let min_y = y0.min(y1);
                let max_y = y0.max(y1);
                let is_between = ym.is_finite() && ym >= min_y && ym <= max_y;
                if !is_between && depth >= 2 {
                    // Asymptote (e.g. tan(x), 1/x) where ym shoots outside [y0, y1]
                    if current.len() >= 2 {
                        segments.push(std::mem::take(current));
                    } else {
                        current.clear();
                    }
                    current.push([x1, y1]);
                    return;
                }
                push_interval(f, x0, y0, xm, ym, y_min, y_max, y_clip, jump_thresh, depth + 1, segments, current);
                push_interval(f, xm, ym, x1, y1, y_min, y_max, y_clip, jump_thresh, depth + 1, segments, current);
                return;
            } else {
                // Discontinuity at max depth (e.g., floor(x), tan(x), 1/x)
                if current.len() >= 2 {
                    segments.push(std::mem::take(current));
                } else {
                    current.clear();
                }
                current.push([x1, y1]);
                return;
            }
        }

        if current.is_empty() {
            current.push([x0, y0]);
        }
        current.push([x1, y1]);
    }

    let mut x0 = x_min;
    let mut y0 = f(x0);
    if y0.is_finite() && y0 >= y_min - y_clip && y0 <= y_max + y_clip {
        current.push([x0, y0]);
    }

    for i in 1..=n {
        let x1 = x_min + (i as f64) * dx;
        let y1 = f(x1);
        push_interval(
            &mut f,
            x0,
            y0,
            x1,
            y1,
            y_min,
            y_max,
            y_clip,
            jump_thresh,
            0,
            &mut segments,
            &mut current,
        );
        x0 = x1;
        y0 = y1;
    }

    if current.len() >= 2 {
        segments.push(current);
    }
    segments
}

fn sample_polar(
    expr: &CompiledExpr,
    env: &mut [f64],
    theta_slot: Option<usize>,
    t_min: f64,
    t_max: f64,
    samples: usize,
) -> Vec<Vec<[f64; 2]>> {
    let n = samples.clamp(64, 4096);
    let dt = (t_max - t_min) / (n as f64);
    let mut segments = Vec::new();
    let mut current: Vec<[f64; 2]> = Vec::new();

    for i in 0..=n {
        let th = t_min + (i as f64) * dt;
        let r = numeric::eval_at(expr, env, theta_slot, th);
        if r.is_finite() && r.abs() < 1e6 {
            let x = r * th.cos();
            let y = r * th.sin();
            if let Some(prev) = current.last() {
                let dist = ((x - prev[0]).powi(2) + (y - prev[1]).powi(2)).sqrt();
                if dist > 100.0 && (r.abs() > 50.0) {
                    if current.len() >= 2 {
                        segments.push(std::mem::take(&mut current));
                    } else {
                        current.clear();
                    }
                }
            }
            current.push([x, y]);
        } else if current.len() >= 2 {
            segments.push(std::mem::take(&mut current));
        } else {
            current.clear();
        }
    }
    if current.len() >= 2 {
        segments.push(current);
    }
    segments
}

#[allow(clippy::too_many_arguments)]
fn sample_param(
    expr_x: &CompiledExpr,
    env_x: &mut [f64],
    slot_x: Option<usize>,
    expr_y: &CompiledExpr,
    env_y: &mut [f64],
    slot_y: Option<usize>,
    t_min: f64,
    t_max: f64,
    samples: usize,
) -> Vec<Vec<[f64; 2]>> {
    let n = samples.clamp(64, 4096);
    let dt = (t_max - t_min) / (n as f64);
    let mut segments = Vec::new();
    let mut current: Vec<[f64; 2]> = Vec::new();

    for i in 0..=n {
        let t = t_min + (i as f64) * dt;
        let x = numeric::eval_at(expr_x, env_x, slot_x, t);
        let y = numeric::eval_at(expr_y, env_y, slot_y, t);
        if x.is_finite() && y.is_finite() && x.abs() < 1e6 && y.abs() < 1e6 {
            current.push([x, y]);
        } else if current.len() >= 2 {
            segments.push(std::mem::take(&mut current));
        } else {
            current.clear();
        }
    }
    if current.len() >= 2 {
        segments.push(current);
    }
    segments
}

/// Marching Squares for implicit F(x, y) = 0.
pub fn sample_implicit(
    expr: &CompiledExpr,
    params: &HashMap<String, f64>,
    x_min: f64,
    x_max: f64,
    y_min: f64,
    y_max: f64,
    grid_n: usize,
) -> Vec<Vec<[f64; 2]>> {
    let n = grid_n.clamp(24, 200);
    let dx = (x_max - x_min) / (n as f64);
    let dy = (y_max - y_min) / (n as f64);

    let mut env = expr.prepare_env(params);
    let x_slot = expr.slot("x");
    let y_slot = expr.slot("y");

    let stride = n + 1;
    let mut vals = vec![0.0f64; stride * stride];
    for j in 0..=n {
        let y = y_min + (j as f64) * dy;
        if let Some(ys) = y_slot {
            env[ys] = y;
        }
        for i in 0..=n {
            let x = x_min + (i as f64) * dx;
            if let Some(xs) = x_slot {
                env[xs] = x;
            }
            vals[j * stride + i] = expr.eval_f64(&env);
        }
    }

    #[inline]
    fn interp(p1: [f64; 2], p2: [f64; 2], v1: f64, v2: f64) -> [f64; 2] {
        let denom = v2 - v1;
        let t = if denom.abs() < 1e-15 {
            0.5
        } else {
            (-v1 / denom).clamp(0.0, 1.0)
        };
        [p1[0] + t * (p2[0] - p1[0]), p1[1] + t * (p2[1] - p1[1])]
    }

    let mut raw_segs: Vec<([f64; 2], [f64; 2])> = Vec::new();
    for j in 0..n {
        let y0 = y_min + (j as f64) * dy;
        let y1 = y0 + dy;
        for i in 0..n {
            let x0 = x_min + (i as f64) * dx;
            let x1 = x0 + dx;

            let v0 = vals[j * stride + i];           // bottom-left (0)
            let v1 = vals[j * stride + (i + 1)];     // bottom-right (1)
            let v2 = vals[(j + 1) * stride + (i + 1)]; // top-right (2)
            let v3 = vals[(j + 1) * stride + i];     // top-left (3)

            if !v0.is_finite() || !v1.is_finite() || !v2.is_finite() || !v3.is_finite() {
                continue;
            }

            let mut idx = 0u8;
            if v0 > 0.0 { idx |= 1; }
            if v1 > 0.0 { idx |= 2; }
            if v2 > 0.0 { idx |= 4; }
            if v3 > 0.0 { idx |= 8; }

            if idx == 0 || idx == 15 {
                continue;
            }

            let p0 = [x0, y0];
            let p1 = [x1, y0];
            let p2 = [x1, y1];
            let p3 = [x0, y1];

            // Edges: 0=bottom(p0-p1), 1=right(p1-p2), 2=top(p2-p3), 3=left(p3-p0)
            let e0 = || interp(p0, p1, v0, v1);
            let e1 = || interp(p1, p2, v1, v2);
            let e2 = || interp(p2, p3, v2, v3);
            let e3 = || interp(p3, p0, v3, v0);

            match idx {
                1 | 14 => raw_segs.push((e3(), e0())),
                2 | 13 => raw_segs.push((e0(), e1())),
                3 | 12 => raw_segs.push((e3(), e1())),
                4 | 11 => raw_segs.push((e1(), e2())),
                5 => {
                    let center = 0.25 * (v0 + v1 + v2 + v3);
                    if center > 0.0 {
                        raw_segs.push((e3(), e2()));
                        raw_segs.push((e0(), e1()));
                    } else {
                        raw_segs.push((e3(), e0()));
                        raw_segs.push((e1(), e2()));
                    }
                }
                6 | 9 => raw_segs.push((e0(), e2())),
                7 | 8 => raw_segs.push((e2(), e3())),
                10 => {
                    let center = 0.25 * (v0 + v1 + v2 + v3);
                    if center > 0.0 {
                        raw_segs.push((e0(), e3()));
                        raw_segs.push((e2(), e1()));
                    } else {
                        raw_segs.push((e0(), e1()));
                        raw_segs.push((e2(), e3()));
                    }
                }
                _ => {}
            }
        }
    }

    if raw_segs.is_empty() {
        return Vec::new();
    }

    // Quantize cell edge coordinates relative to cell size to match shared endpoints
    let inv_qx = 1e6 / dx.abs().max(1e-12);
    let inv_qy = 1e6 / dy.abs().max(1e-12);
    let quantize = |p: [f64; 2]| -> (i64, i64) {
        (
            ((p[0] - x_min) * inv_qx).round() as i64,
            ((p[1] - y_min) * inv_qy).round() as i64,
        )
    };

    type QuantizedKey = (i64, i64);
    type QuantizedSeg = ([f64; 2], [f64; 2], QuantizedKey, QuantizedKey);

    let mut segs: Vec<QuantizedSeg> = Vec::with_capacity(raw_segs.len());
    let mut adj: HashMap<QuantizedKey, Vec<usize>> = HashMap::with_capacity(raw_segs.len() * 2);

    for (a, b) in raw_segs {
        let ka = quantize(a);
        let kb = quantize(b);
        if ka == kb {
            continue;
        }
        let seg_idx = segs.len();
        segs.push((a, b, ka, kb));
        adj.entry(ka).or_default().push(seg_idx);
        adj.entry(kb).or_default().push(seg_idx);
    }

    let mut used = vec![false; segs.len()];
    let mut polylines: Vec<Vec<[f64; 2]>> = Vec::new();

    let trace_polyline = |start_idx: usize,
                          start_from_a: bool,
                          segs: &[QuantizedSeg],
                          adj: &HashMap<QuantizedKey, Vec<usize>>,
                          used: &mut [bool]|
     -> Vec<[f64; 2]> {
        used[start_idx] = true;
        let (a, b, ka, kb) = segs[start_idx];
        let (mut head_key, mut tail_key, mut pts) = if start_from_a {
            let mut d = VecDeque::with_capacity(16);
            d.push_back(a);
            d.push_back(b);
            (ka, kb, d)
        } else {
            let mut d = VecDeque::with_capacity(16);
            d.push_back(b);
            d.push_back(a);
            (kb, ka, d)
        };

        // Extend forward from tail_key
        loop {
            let next = adj
                .get(&tail_key)
                .and_then(|list| list.iter().copied().find(|&idx| !used[idx]));
            let Some(next_idx) = next else { break };
            used[next_idx] = true;
            let (na, nb, nka, nkb) = segs[next_idx];
            if nka == tail_key {
                pts.push_back(nb);
                tail_key = nkb;
            } else {
                pts.push_back(na);
                tail_key = nka;
            }
            if tail_key == head_key {
                break;
            }
        }

        // Extend backward from head_key if not already closed
        if tail_key != head_key {
            loop {
                let next = adj
                    .get(&head_key)
                    .and_then(|list| list.iter().copied().find(|&idx| !used[idx]));
                let Some(next_idx) = next else { break };
                used[next_idx] = true;
                let (na, nb, nka, nkb) = segs[next_idx];
                if nkb == head_key {
                    pts.push_front(na);
                    head_key = nka;
                } else {
                    pts.push_front(nb);
                    head_key = nkb;
                }
                if head_key == tail_key {
                    break;
                }
            }
        }

        pts.into_iter().collect()
    };

    // Pass 1: start from open endpoints (degree == 1) for clean open curves
    for idx in 0..segs.len() {
        if used[idx] {
            continue;
        }
        let (_, _, ka, kb) = segs[idx];
        let deg_a = adj.get(&ka).map_or(0, Vec::len);
        let deg_b = adj.get(&kb).map_or(0, Vec::len);
        if deg_a == 1 {
            polylines.push(trace_polyline(idx, true, &segs, &adj, &mut used));
        } else if deg_b == 1 {
            polylines.push(trace_polyline(idx, false, &segs, &adj, &mut used));
        }
    }

    // Pass 2: remaining unused segments form closed loops or junctions
    for idx in 0..segs.len() {
        if used[idx] {
            continue;
        }
        polylines.push(trace_polyline(idx, true, &segs, &adj, &mut used));
    }

    polylines
}

fn build_integral_poly(
    expr: &CompiledExpr,
    env: &mut [f64],
    x_slot: Option<usize>,
    a: f64,
    b: f64,
) -> Option<Vec<[f64; 2]>> {
    if !a.is_finite() || !b.is_finite() || (b - a).abs() < 1e-12 {
        return None;
    }
    let (lo, hi) = if a <= b { (a, b) } else { (b, a) };
    let steps = 128usize;
    let dx = (hi - lo) / (steps as f64);
    let mut poly = Vec::with_capacity(steps + 3);
    poly.push([lo, 0.0]);
    for i in 0..=steps {
        let x = lo + (i as f64) * dx;
        let y = numeric::eval_at(expr, env, x_slot, x);
        if y.is_finite() {
            poly.push([x, y]);
        }
    }
    poly.push([hi, 0.0]);
    Some(poly)
}

pub fn eval_2d(input: Eval2dInput) -> Eval2dOutput {
    type CompiledCartCurve = (String, Arc<CompiledExpr>, Vec<f64>, Option<usize>);
    let mut curves = Vec::with_capacity(input.exprs.len());
    let mut compiled_carts: Vec<CompiledCartCurve> = Vec::new();

    for spec in &input.exprs {
        match spec.mode.as_str() {
            "cart" => match CompiledExpr::compile_cached(&spec.expr) {
                Ok(compiled) => {
                    let mut env = compiled.prepare_env(&input.params);
                    let x_slot = compiled.slot("x");
                    let segments = sample_cartesian(
                        |x| numeric::eval_at(&compiled, &mut env, x_slot, x),
                        input.x_min,
                        input.x_max,
                        input.y_min,
                        input.y_max,
                        input.samples,
                    );

                    let deriv_segments = if spec.show_deriv {
                        let h = ((input.x_max - input.x_min).abs() * 1e-5).clamp(1e-7, 1e-3);
                        sample_cartesian(
                            |x| numeric::deriv1(&compiled, &mut env, x_slot, x, h),
                            input.x_min,
                            input.x_max,
                            input.y_min,
                            input.y_max,
                            input.samples,
                        )
                    } else {
                        Vec::new()
                    };

                    let integral_poly = spec.integral.as_ref().and_then(|rng| {
                        build_integral_poly(&compiled, &mut env, x_slot, rng.a, rng.b)
                    });

                    let critical_points = if input.interactive {
                        Vec::new()
                    } else {
                        numeric::find_critical_points(
                            &compiled,
                            &mut env,
                            x_slot,
                            input.x_min,
                            input.x_max,
                            input.y_min,
                            input.y_max,
                        )
                    };

                    if !input.interactive {
                        compiled_carts.push((spec.id.clone(), compiled, env, x_slot));
                    }
                    curves.push(CurveOutput {
                        id: spec.id.clone(),
                        segments,
                        deriv_segments,
                        integral_poly,
                        critical_points,
                        error: None,
                    });
                }
                Err(e) => {
                    curves.push(CurveOutput {
                        id: spec.id.clone(),
                        segments: Vec::new(),
                        deriv_segments: Vec::new(),
                        integral_poly: None,
                        critical_points: Vec::new(),
                        error: Some(e),
                    });
                }
            },
            "polar" => match CompiledExpr::compile_cached(&spec.expr) {
                Ok(compiled) => {
                    let mut env = compiled.prepare_env(&input.params);
                    let theta_slot = first_slot(&compiled, &["theta", "t", "x"]);
                    let t_min = spec.t_min.unwrap_or(0.0);
                    let t_max = spec.t_max.unwrap_or(TAU);
                    let segments = sample_polar(&compiled, &mut env, theta_slot, t_min, t_max, input.samples);
                    curves.push(CurveOutput {
                        id: spec.id.clone(),
                        segments,
                        deriv_segments: Vec::new(),
                        integral_poly: None,
                        critical_points: Vec::new(),
                        error: None,
                    });
                }
                Err(e) => {
                    curves.push(CurveOutput {
                        id: spec.id.clone(),
                        segments: Vec::new(),
                        deriv_segments: Vec::new(),
                        integral_poly: None,
                        critical_points: Vec::new(),
                        error: Some(e),
                    });
                }
            },
            "param" => {
                let res_x = CompiledExpr::compile_cached(&spec.expr);
                let res_y = CompiledExpr::compile_cached(&spec.expr_y);
                match (res_x, res_y) {
                    (Ok(cx), Ok(cy)) => {
                        let mut env_x = cx.prepare_env(&input.params);
                        let mut env_y = cy.prepare_env(&input.params);
                        let sx = first_slot(&cx, &["t", "x"]);
                        let sy = first_slot(&cy, &["t", "x"]);
                        let t_min = spec.t_min.unwrap_or(0.0);
                        let t_max = spec.t_max.unwrap_or(TAU);
                        let segments = sample_param(&cx, &mut env_x, sx, &cy, &mut env_y, sy, t_min, t_max, input.samples);
                        curves.push(CurveOutput {
                            id: spec.id.clone(),
                            segments,
                            deriv_segments: Vec::new(),
                            integral_poly: None,
                            critical_points: Vec::new(),
                            error: None,
                        });
                    }
                    (Err(e), _) | (_, Err(e)) => {
                        curves.push(CurveOutput {
                            id: spec.id.clone(),
                            segments: Vec::new(),
                            deriv_segments: Vec::new(),
                            integral_poly: None,
                            critical_points: Vec::new(),
                            error: Some(e),
                        });
                    }
                }
            }
            "implicit" => match CompiledExpr::compile_cached(&spec.expr) {
                Ok(compiled) => {
                    let grid_n = (input.samples / 4).clamp(48, 160);
                    let segments = sample_implicit(
                        &compiled,
                        &input.params,
                        input.x_min,
                        input.x_max,
                        input.y_min,
                        input.y_max,
                        grid_n,
                    );
                    curves.push(CurveOutput {
                        id: spec.id.clone(),
                        segments,
                        deriv_segments: Vec::new(),
                        integral_poly: None,
                        critical_points: Vec::new(),
                        error: None,
                    });
                }
                Err(e) => {
                    curves.push(CurveOutput {
                        id: spec.id.clone(),
                        segments: Vec::new(),
                        deriv_segments: Vec::new(),
                        integral_poly: None,
                        critical_points: Vec::new(),
                        error: Some(e),
                    });
                }
            },
            other => {
                curves.push(CurveOutput {
                    id: spec.id.clone(),
                    segments: Vec::new(),
                    deriv_segments: Vec::new(),
                    integral_poly: None,
                    critical_points: Vec::new(),
                    error: Some(format!("Unknown mode '{}'", other)),
                });
            }
        }
    }

    let mut intersections = Vec::new();
    if !input.interactive {
        for i in 0..compiled_carts.len() {
            for j in (i + 1)..compiled_carts.len() {
                let (id_a, expr_a, env_a, slot_a) = &compiled_carts[i];
                let (id_b, expr_b, env_b, slot_b) = &compiled_carts[j];
                let mut ea = env_a.clone();
                let mut eb = env_b.clone();
                let mut found = numeric::find_intersections(
                    id_a,
                    expr_a,
                    &mut ea,
                    *slot_a,
                    id_b,
                    expr_b,
                    &mut eb,
                    *slot_b,
                    input.x_min,
                    input.x_max,
                    input.y_min,
                    input.y_max,
                );
                intersections.append(&mut found);
            }
        }
    }

    Eval2dOutput {
        ok: true,
        curves,
        intersections,
    }
}

pub fn trace_2d(input: Trace2dInput) -> Result<Trace2dOutput, String> {
    let snapped = numeric::snap_to_critical(input.x, &input.snap_points, input.snap_radius);
    let eval_x = snapped.as_ref().map(|p| p.x).unwrap_or(input.x);

    match input.mode.as_str() {
        "cart" => {
            let expr = CompiledExpr::compile_cached(&input.expr)?;
            let mut env = expr.prepare_env(&input.params);
            let x_slot = expr.slot("x");
            let y = snapped
                .as_ref()
                .map(|p| p.y)
                .unwrap_or_else(|| numeric::eval_at(&expr, &mut env, x_slot, eval_x));
            let h = ((input.x_max - input.x_min).abs() * 1e-5).clamp(1e-7, 1e-3);
            let dy_val = numeric::deriv1(&expr, &mut env, x_slot, eval_x, h);
            Ok(Trace2dOutput {
                ok: true,
                x: eval_x,
                y,
                dy: if dy_val.is_finite() { Some(dy_val) } else { None },
                snapped,
            })
        }
        "polar" => {
            let expr = CompiledExpr::compile_cached(&input.expr)?;
            let mut env = expr.prepare_env(&input.params);
            let th_slot = first_slot(&expr, &["theta", "t", "x"]);
            let r = numeric::eval_at(&expr, &mut env, th_slot, eval_x);
            let px = r * eval_x.cos();
            let py = r * eval_x.sin();
            Ok(Trace2dOutput {
                ok: true,
                x: px,
                y: py,
                dy: None,
                snapped,
            })
        }
        "param" => {
            let cx = CompiledExpr::compile_cached(&input.expr)?;
            let cy = CompiledExpr::compile_cached(&input.expr_y)?;
            let mut env_x = cx.prepare_env(&input.params);
            let mut env_y = cy.prepare_env(&input.params);
            let sx = first_slot(&cx, &["t", "x"]);
            let sy = first_slot(&cy, &["t", "x"]);
            let px = numeric::eval_at(&cx, &mut env_x, sx, eval_x);
            let py = numeric::eval_at(&cy, &mut env_y, sy, eval_x);
            let h = 1e-5;
            let dx = numeric::deriv1(&cx, &mut env_x, sx, eval_x, h);
            let dy = numeric::deriv1(&cy, &mut env_y, sy, eval_x, h);
            let slope = if dx.abs() > 1e-12 && dy.is_finite() && dx.is_finite() {
                Some(dy / dx)
            } else {
                None
            };
            Ok(Trace2dOutput {
                ok: true,
                x: px,
                y: py,
                dy: slope,
                snapped,
            })
        }
        other => Err(format!("Unsupported trace mode '{}'", other)),
    }
}

fn format_table_value(v: f64) -> String {
    if !v.is_finite() {
        return "\u{2014}".to_string();
    }
    if v.abs() < 1e-11 {
        return "0".to_string();
    }
    let av = v.abs();
    if av >= 1e6 || av < 1e-4 {
        format!("{:.4e}", v)
    } else if (v - v.round()).abs() < 1e-9 && av < 1e9 {
        format!("{}", v.round() as i64)
    } else {
        let s = format!("{:.4}", v);
        let trimmed = s.trim_end_matches('0').trim_end_matches('.');
        if trimmed == "-0" || trimmed.is_empty() {
            "0".to_string()
        } else {
            trimmed.to_string()
        }
    }
}

enum CompiledTableCurve {
    Cart {
        expr: Arc<CompiledExpr>,
        env: Vec<f64>,
        x_slot: Option<usize>,
    },
    Polar {
        expr: Arc<CompiledExpr>,
        env: Vec<f64>,
        slots: [Option<usize>; 3],
    },
    Param {
        cx: Arc<CompiledExpr>,
        env_x: Vec<f64>,
        sx: Option<usize>,
        cy: Arc<CompiledExpr>,
        env_y: Vec<f64>,
        sy: Option<usize>,
    },
    Invalid {
        cols: usize,
    },
}

pub fn eval_table(input: EvalTableInput) -> EvalTableOutput {
    let n_rows = input.values.len().min(200);
    let mut compiled_curves = Vec::with_capacity(input.exprs.len());
    let mut total_cols = 0usize;

    for spec in &input.exprs {
        match spec.mode.as_str() {
            "cart" => {
                total_cols += 1;
                match CompiledExpr::compile_cached(&spec.expr) {
                    Ok(expr) => {
                        let env = expr.prepare_env(&input.params);
                        let x_slot = expr.slot("x");
                        compiled_curves.push(CompiledTableCurve::Cart { expr, env, x_slot });
                    }
                    Err(_) => compiled_curves.push(CompiledTableCurve::Invalid { cols: 1 }),
                }
            }
            "polar" => {
                total_cols += 1;
                match CompiledExpr::compile_cached(&spec.expr) {
                    Ok(expr) => {
                        let env = expr.prepare_env(&input.params);
                        let slots = [expr.slot("theta"), expr.slot("t"), expr.slot("x")];
                        compiled_curves.push(CompiledTableCurve::Polar { expr, env, slots });
                    }
                    Err(_) => compiled_curves.push(CompiledTableCurve::Invalid { cols: 1 }),
                }
            }
            "param" => {
                total_cols += 2;
                match (
                    CompiledExpr::compile_cached(&spec.expr),
                    CompiledExpr::compile_cached(&spec.expr_y),
                ) {
                    (Ok(cx), Ok(cy)) => {
                        let env_x = cx.prepare_env(&input.params);
                        let env_y = cy.prepare_env(&input.params);
                        let sx = first_slot(&cx, &["t", "x"]);
                        let sy = first_slot(&cy, &["t", "x"]);
                        compiled_curves.push(CompiledTableCurve::Param {
                            cx,
                            env_x,
                            sx,
                            cy,
                            env_y,
                            sy,
                        });
                    }
                    _ => compiled_curves.push(CompiledTableCurve::Invalid { cols: 2 }),
                }
            }
            _ => {
                total_cols += 1;
                compiled_curves.push(CompiledTableCurve::Invalid { cols: 1 });
            }
        }
    }

    let mut rows = Vec::with_capacity(n_rows);
    for &p_val in &input.values[..n_rows] {
        let mut cells = Vec::with_capacity(total_cols);
        for curve in &mut compiled_curves {
            match curve {
                CompiledTableCurve::Cart { expr, env, x_slot } => {
                    let y = numeric::eval_at(expr, env, *x_slot, p_val);
                    cells.push(format_table_value(y));
                }
                CompiledTableCurve::Polar { expr, env, slots } => {
                    for slot in slots.iter().flatten() {
                        env[*slot] = p_val;
                    }
                    let r = expr.eval_f64(env);
                    cells.push(format_table_value(r));
                }
                CompiledTableCurve::Param {
                    cx,
                    env_x,
                    sx,
                    cy,
                    env_y,
                    sy,
                } => {
                    let x = numeric::eval_at(cx, env_x, *sx, p_val);
                    let y = numeric::eval_at(cy, env_y, *sy, p_val);
                    cells.push(format_table_value(x));
                    cells.push(format_table_value(y));
                }
                CompiledTableCurve::Invalid { cols } => {
                    for _ in 0..*cols {
                        cells.push("\u{2014}".to_string());
                    }
                }
            }
        }
        rows.push(cells);
    }

    EvalTableOutput { ok: true, rows }
}

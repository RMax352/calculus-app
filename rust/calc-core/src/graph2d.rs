use std::collections::HashMap;
use std::f64::consts::TAU;
use std::sync::Arc;
use serde::{Deserialize, Serialize};

use crate::numeric::{self, CriticalPoint, CurveRef, Intersection, PlotBounds};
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

impl CurveOutput {
    pub fn error(id: impl Into<String>, error: impl Into<String>) -> Self {
        Self {
            id: id.into(),
            segments: Vec::new(),
            deriv_segments: Vec::new(),
            integral_poly: None,
            critical_points: Vec::new(),
            error: Some(error.into()),
        }
    }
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
    #[serde(default)]
    pub y: Option<f64>,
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
    #[serde(skip_serializing_if = "Option::is_none")]
    pub param: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub r: Option<f64>,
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

fn flush_segment(segments: &mut Vec<Vec<[f64; 2]>>, current: &mut Vec<[f64; 2]>) {
    if current.len() >= 2 {
        segments.push(std::mem::take(current));
    } else {
        current.clear();
    }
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
                flush_segment(segments, current);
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
                    flush_segment(segments, current);
                    current.push([x1, y1]);
                    return;
                }
                push_interval(f, x0, y0, xm, ym, y_min, y_max, y_clip, jump_thresh, depth + 1, segments, current);
                push_interval(f, xm, ym, x1, y1, y_min, y_max, y_clip, jump_thresh, depth + 1, segments, current);
                return;
            } else {
                // Discontinuity at max depth (e.g., floor(x), tan(x), 1/x)
                flush_segment(segments, current);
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
                    flush_segment(&mut segments, &mut current);
                }
            }
            current.push([x, y]);
        } else {
            flush_segment(&mut segments, &mut current);
        }
    }
    flush_segment(&mut segments, &mut current);
    segments
}

struct ParamAxis<'a> {
    expr: &'a CompiledExpr,
    env: &'a mut [f64],
    slot: Option<usize>,
}

struct ParamRange {
    t_min: f64,
    t_max: f64,
    samples: usize,
}

fn sample_param(
    x_axis: ParamAxis<'_>,
    y_axis: ParamAxis<'_>,
    range: ParamRange,
) -> Vec<Vec<[f64; 2]>> {
    let n = range.samples.clamp(64, 4096);
    let dt = (range.t_max - range.t_min) / (n as f64);
    let mut segments = Vec::new();
    let mut current: Vec<[f64; 2]> = Vec::new();

    for i in 0..=n {
        let t = range.t_min + (i as f64) * dt;
        let x = numeric::eval_at(x_axis.expr, x_axis.env, x_axis.slot, t);
        let y = numeric::eval_at(y_axis.expr, y_axis.env, y_axis.slot, t);
        if x.is_finite() && y.is_finite() && x.abs() < 1e6 && y.abs() < 1e6 {
            current.push([x, y]);
        } else {
            flush_segment(&mut segments, &mut current);
        }
    }
    flush_segment(&mut segments, &mut current);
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
    fn interp_t(v1: f64, v2: f64) -> f64 {
        let denom = v2 - v1;
        if denom.abs() < 1e-15 {
            0.5
        } else {
            (-v1 / denom).clamp(0.0, 1.0)
        }
    }

    #[inline]
    fn pack_edge(kind: u8, col: usize, row: usize) -> u32 {
        ((kind as u32) << 20) | ((row as u32) << 10) | (col as u32)
    }

    struct EdgeNode {
        pt: [f64; 2],
        nbrs: [u32; 2],
        deg: u8,
    }

    let mut edge_map: HashMap<u32, u32> = HashMap::with_capacity(n * 4);
    let mut nodes: Vec<EdgeNode> = Vec::with_capacity(n * 4);

    #[allow(clippy::too_many_arguments)]
    fn get_or_insert_edge(
        kind: u8,
        col: usize,
        row: usize,
        stride: usize,
        x_min: f64,
        y_min: f64,
        dx: f64,
        dy: f64,
        vals: &[f64],
        edge_map: &mut HashMap<u32, u32>,
        nodes: &mut Vec<EdgeNode>,
    ) -> u32 {
        let key = pack_edge(kind, col, row);
        if let Some(&id) = edge_map.get(&key) {
            return id;
        }
        let pt = if kind == 0 {
            // Horizontal edge between (col, row) and (col + 1, row)
            let v1 = vals[row * stride + col];
            let v2 = vals[row * stride + (col + 1)];
            let t = interp_t(v1, v2);
            [x_min + ((col as f64) + t) * dx, y_min + (row as f64) * dy]
        } else {
            // Vertical edge between (col, row) and (col, row + 1)
            let v1 = vals[row * stride + col];
            let v2 = vals[(row + 1) * stride + col];
            let t = interp_t(v1, v2);
            [x_min + (col as f64) * dx, y_min + ((row as f64) + t) * dy]
        };
        let id = nodes.len() as u32;
        nodes.push(EdgeNode {
            pt,
            nbrs: [u32::MAX; 2],
            deg: 0,
        });
        edge_map.insert(key, id);
        id
    }

    let mut add_seg = |e_a: (u8, usize, usize), e_b: (u8, usize, usize)| {
        let id_a = get_or_insert_edge(
            e_a.0, e_a.1, e_a.2, stride, x_min, y_min, dx, dy, &vals, &mut edge_map, &mut nodes,
        );
        let id_b = get_or_insert_edge(
            e_b.0, e_b.1, e_b.2, stride, x_min, y_min, dx, dy, &vals, &mut edge_map, &mut nodes,
        );
        if id_a == id_b {
            return;
        }
        let na = &mut nodes[id_a as usize];
        if (na.deg as usize) < 2 {
            na.nbrs[na.deg as usize] = id_b;
            na.deg += 1;
        }
        let nb = &mut nodes[id_b as usize];
        if (nb.deg as usize) < 2 {
            nb.nbrs[nb.deg as usize] = id_a;
            nb.deg += 1;
        }
    };

    for j in 0..n {
        for i in 0..n {
            let v0 = vals[j * stride + i];             // bottom-left (0)
            let v1 = vals[j * stride + (i + 1)];       // bottom-right (1)
            let v2 = vals[(j + 1) * stride + (i + 1)]; // top-right (2)
            let v3 = vals[(j + 1) * stride + i];       // top-left (3)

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

            // Canonical grid edges: 0=horizontal (col, row), 1=vertical (col, row)
            // Cell edges: e0=bottom(0,i,j), e1=right(1,i+1,j), e2=top(0,i,j+1), e3=left(1,i,j)
            let e0 = (0u8, i, j);
            let e1 = (1u8, i + 1, j);
            let e2 = (0u8, i, j + 1);
            let e3 = (1u8, i, j);

            match idx {
                1 | 14 => add_seg(e3, e0),
                2 | 13 => add_seg(e0, e1),
                3 | 12 => add_seg(e3, e1),
                4 | 11 => add_seg(e1, e2),
                5 => {
                    let center = 0.25 * (v0 + v1 + v2 + v3);
                    if center > 0.0 {
                        add_seg(e3, e2);
                        add_seg(e0, e1);
                    } else {
                        add_seg(e3, e0);
                        add_seg(e1, e2);
                    }
                }
                6 | 9 => add_seg(e0, e2),
                7 | 8 => add_seg(e2, e3),
                10 => {
                    let center = 0.25 * (v0 + v1 + v2 + v3);
                    if center > 0.0 {
                        add_seg(e0, e3);
                        add_seg(e2, e1);
                    } else {
                        add_seg(e0, e1);
                        add_seg(e2, e3);
                    }
                }
                _ => {}
            }
        }
    }

    let mut visited = vec![false; nodes.len()];
    let mut polylines: Vec<Vec<[f64; 2]>> = Vec::new();

    // Pass 1: trace open polylines starting from degree-1 boundary/terminal nodes.
    for start in 0..nodes.len() {
        if visited[start] || nodes[start].deg != 1 {
            continue;
        }
        let mut poly = Vec::new();
        let mut prev = u32::MAX;
        let mut curr = start as u32;
        loop {
            visited[curr as usize] = true;
            let node = &nodes[curr as usize];
            poly.push(node.pt);
            let mut next = u32::MAX;
            for &cand in node.nbrs.iter().take(node.deg as usize) {
                if cand != prev && !visited[cand as usize] {
                    next = cand;
                    break;
                }
            }
            if next == u32::MAX {
                break;
            }
            prev = curr;
            curr = next;
        }
        if poly.len() >= 2 {
            polylines.push(poly);
        }
    }

    // Pass 2: trace closed contour loops from remaining unvisited degree-2 nodes.
    for start in 0..nodes.len() {
        if visited[start] || nodes[start].deg == 0 {
            continue;
        }
        let mut poly = Vec::new();
        let mut prev = u32::MAX;
        let mut curr = start as u32;
        loop {
            visited[curr as usize] = true;
            let node = &nodes[curr as usize];
            poly.push(node.pt);
            let mut next = u32::MAX;
            for &cand in node.nbrs.iter().take(node.deg as usize) {
                if cand != prev && !visited[cand as usize] {
                    next = cand;
                    break;
                }
            }
            if next == u32::MAX {
                break;
            }
            prev = curr;
            curr = next;
        }
        let last_node = &nodes[curr as usize];
        let closes = (0..(last_node.deg as usize)).any(|k| last_node.nbrs[k] == start as u32);
        if closes && poly.len() >= 3 {
            poly.push(nodes[start].pt);
        }
        if poly.len() >= 2 {
            polylines.push(poly);
        }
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
                    curves.push(CurveOutput::error(spec.id.clone(), e));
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
                    curves.push(CurveOutput::error(spec.id.clone(), e));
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
                        let segments = sample_param(
                            ParamAxis { expr: &cx, env: &mut env_x, slot: sx },
                            ParamAxis { expr: &cy, env: &mut env_y, slot: sy },
                            ParamRange { t_min, t_max, samples: input.samples },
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
                    (Err(e), _) | (_, Err(e)) => {
                        curves.push(CurveOutput::error(spec.id.clone(), e));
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
                    curves.push(CurveOutput::error(spec.id.clone(), e));
                }
            },
            other => {
                curves.push(CurveOutput::error(
                    spec.id.clone(),
                    format!("Unknown mode '{}'", other),
                ));
            }
        }
    }

    let bounds = PlotBounds {
        x_min: input.x_min,
        x_max: input.x_max,
        y_min: input.y_min,
        y_max: input.y_max,
    };
    let mut intersections = Vec::new();
    if !input.interactive {
        for i in 0..compiled_carts.len() {
            for j in (i + 1)..compiled_carts.len() {
                let (id_a, expr_a, env_a, slot_a) = &compiled_carts[i];
                let (id_b, expr_b, env_b, slot_b) = &compiled_carts[j];
                let mut ea = env_a.clone();
                let mut eb = env_b.clone();
                let mut found = numeric::find_intersections(
                    CurveRef { id: id_a, expr: expr_a, env: &mut ea, slot: *slot_a },
                    CurveRef { id: id_b, expr: expr_b, env: &mut eb, slot: *slot_b },
                    bounds,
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
                param: None,
                r: None,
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
                param: if eval_x.is_finite() { Some(eval_x) } else { None },
                r: if r.is_finite() { Some(r) } else { None },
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
                param: if eval_x.is_finite() { Some(eval_x) } else { None },
                r: None,
            })
        }
        "implicit" => trace_implicit(&input),
        other => Err(format!("Unsupported trace mode '{}'", other)),
    }
}

#[inline]
fn eval_xy(
    expr: &CompiledExpr,
    env: &mut [f64],
    x_slot: Option<usize>,
    y_slot: Option<usize>,
    x: f64,
    y: f64,
) -> f64 {
    if let Some(xs) = x_slot {
        env[xs] = x;
    }
    if let Some(ys) = y_slot {
        env[ys] = y;
    }
    expr.eval_f64(env)
}

fn implicit_grad(
    expr: &CompiledExpr,
    env: &mut [f64],
    x_slot: Option<usize>,
    y_slot: Option<usize>,
    x: f64,
    y: f64,
    h: f64,
) -> (f64, f64) {
    let fx = (eval_xy(expr, env, x_slot, y_slot, x + h, y)
        - eval_xy(expr, env, x_slot, y_slot, x - h, y))
        / (2.0 * h);
    let fy = (eval_xy(expr, env, x_slot, y_slot, x, y + h)
        - eval_xy(expr, env, x_slot, y_slot, x, y - h))
        / (2.0 * h);
    (fx, fy)
}

fn trace_implicit(input: &Trace2dInput) -> Result<Trace2dOutput, String> {
    let expr = CompiledExpr::compile_cached(&input.expr)?;
    let mut env = expr.prepare_env(&input.params);
    let x_slot = expr.slot("x");
    let y_slot = expr.slot("y");

    let raw_x = input.x;
    let raw_y = input.y.unwrap_or(0.0);
    if !raw_x.is_finite() || !raw_y.is_finite() {
        return Err("Invalid implicit trace seed".to_string());
    }

    // For multi-valued implicit curves, only snap in 2D Euclidean distance to avoid jumping branches.
    let mut snapped: Option<CriticalPoint> = None;
    if input.snap_radius > 0.0 && !input.snap_points.is_empty() {
        let mut best_d = input.snap_radius;
        for pt in &input.snap_points {
            let d = (pt.x - raw_x).hypot(pt.y - raw_y);
            if d <= best_d {
                best_d = d;
                snapped = Some(pt.clone());
            }
        }
    }

    let seed_x = snapped.as_ref().map(|p| p.x).unwrap_or(raw_x);
    let seed_y = snapped.as_ref().map(|p| p.y).unwrap_or(raw_y);

    let span = (input.x_max - input.x_min).abs().max(1e-3);
    let h = (span * 1e-6).clamp(1e-7, 1e-4);
    let max_step = (span * 0.1).max(0.25);
    let max_drift = (span * 0.2).max(0.5);

    let mut x = seed_x;
    let mut y = seed_y;
    let f_seed = eval_xy(&expr, &mut env, x_slot, y_slot, x, y);
    if !f_seed.is_finite() {
        return Ok(Trace2dOutput {
            ok: true,
            x: seed_x,
            y: seed_y,
            dy: None,
            snapped,
            param: None,
            r: None,
        });
    }

    let mut f_cur = f_seed;
    let mut singular = false;

    const MAX_ITERS: usize = 16;
    const DAMPING: [f64; 5] = [1.0, 0.5, 0.25, 0.125, 0.0625];

    for _ in 0..MAX_ITERS {
        if f_cur.abs() <= 1e-12 {
            break;
        }
        let (fx, fy) = implicit_grad(&expr, &mut env, x_slot, y_slot, x, y, h);
        let grad_sq = fx * fx + fy * fy;
        if !fx.is_finite() || !fy.is_finite() || grad_sq < 1e-18 {
            singular = true;
            break;
        }

        let mut step_x = -f_cur * fx / grad_sq;
        let mut step_y = -f_cur * fy / grad_sq;
        let step_len = step_x.hypot(step_y);
        if !step_len.is_finite() {
            singular = true;
            break;
        }
        if step_len > max_step {
            let scale = max_step / step_len;
            step_x *= scale;
            step_y *= scale;
        }

        let mut accepted = false;
        for &alpha in &DAMPING {
            let nx = x + alpha * step_x;
            let ny = y + alpha * step_y;
            if !nx.is_finite() || !ny.is_finite() {
                continue;
            }
            if (nx - seed_x).hypot(ny - seed_y) > max_drift {
                continue;
            }
            let nf = eval_xy(&expr, &mut env, x_slot, y_slot, nx, ny);
            if nf.is_finite() && nf.abs() < f_cur.abs() {
                x = nx;
                y = ny;
                f_cur = nf;
                accepted = true;
                break;
            }
        }
        if !accepted {
            break;
        }
    }

    let drift = (x - seed_x).hypot(y - seed_y);
    let converged = !singular
        && x.is_finite()
        && y.is_finite()
        && f_cur.is_finite()
        && drift <= max_drift
        && (f_cur.abs() <= 1e-6 || (f_cur.abs() < f_seed.abs() && f_cur.abs() <= 1e-4));

    if !converged {
        return Ok(Trace2dOutput {
            ok: true,
            x: seed_x,
            y: seed_y,
            dy: None,
            snapped,
            param: None,
            r: None,
        });
    }

    let (fx, fy) = implicit_grad(&expr, &mut env, x_slot, y_slot, x, y, h);
    let grad_norm = fx.hypot(fy);
    let dy = if fx.is_finite()
        && fy.is_finite()
        && grad_norm > 1e-9
        && fy.abs() > 1e-9
        && fy.abs() > grad_norm * 1e-7
    {
        let slope = -fx / fy;
        if slope.is_finite() && slope.abs() <= 1e8 {
            Some(if slope.abs() < 1e-12 { 0.0 } else { slope })
        } else {
            None
        }
    } else {
        None
    };

    Ok(Trace2dOutput {
        ok: true,
        x,
        y,
        dy,
        snapped,
        param: None,
        r: None,
    })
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

#[cfg(test)]
mod tests {
    use super::*;

    fn spec(id: &str, expr: &str, mode: &str) -> ExprSpec {
        ExprSpec {
            id: id.to_string(),
            expr: expr.to_string(),
            mode: mode.to_string(),
            expr_y: String::new(),
            show_deriv: false,
            integral: None,
            t_min: None,
            t_max: None,
        }
    }

    #[test]
    fn test_discontinuity_splitting_cartesian() {
        let out = eval_2d(Eval2dInput {
            exprs: vec![
                spec("tan", "tan(x)", "cart"),
                spec("inv", "1/x", "cart"),
                spec("step", "5*floor(x)", "cart"),
            ],
            params: HashMap::new(),
            x_min: -4.0,
            x_max: 4.0,
            y_min: -5.0,
            y_max: 5.0,
            samples: 300,
            interactive: false,
        });
        assert!(out.ok);
        assert!(out.curves[0].segments.len() >= 3);
        assert!(out.curves[1].segments.len() >= 2);
        assert!(out.curves[2].segments.len() >= 4);
    }

    #[test]
    fn test_polar_and_parametric_sampling() {
        let mut param_spec = spec("circle", "cos(t)", "param");
        param_spec.expr_y = "sin(t)".to_string();

        let out = eval_2d(Eval2dInput {
            exprs: vec![spec("polar_circle", "2", "polar"), param_spec],
            params: HashMap::new(),
            x_min: -3.0,
            x_max: 3.0,
            y_min: -3.0,
            y_max: 3.0,
            samples: 120,
            interactive: false,
        });
        assert!(out.ok);
        assert_eq!(out.curves[0].segments.len(), 1);
        for pt in &out.curves[0].segments[0] {
            let r = (pt[0] * pt[0] + pt[1] * pt[1]).sqrt();
            assert!((r - 2.0).abs() < 1e-9);
        }
        assert_eq!(out.curves[1].segments.len(), 1);
        for pt in &out.curves[1].segments[0] {
            let r = (pt[0] * pt[0] + pt[1] * pt[1]).sqrt();
            assert!((r - 1.0).abs() < 1e-9);
        }
    }

    #[test]
    fn test_marching_squares_circle_and_hyperbola() {
        let circle = CompiledExpr::compile("x^2 + y^2 - 1").unwrap();
        let segs = sample_implicit(&circle, &HashMap::new(), -2.0, 2.0, -2.0, 2.0, 64);
        assert_eq!(segs.len(), 1);
        assert!(segs[0].len() > 20);
        for pt in &segs[0] {
            let r = (pt[0] * pt[0] + pt[1] * pt[1]).sqrt();
            assert!((r - 1.0).abs() < 0.08);
        }

        let hyperbola = CompiledExpr::compile("x*y - 0.25").unwrap();
        let hsegs = sample_implicit(&hyperbola, &HashMap::new(), -2.0, 2.0, -2.0, 2.0, 64);
        assert_eq!(hsegs.len(), 2);
        let total_pts: usize = hsegs.iter().map(Vec::len).sum();
        assert!(total_pts > 20);
    }

    #[test]
    fn test_eval2d_curve_error_outputs() {
        let mut bad_param = spec("p_err", "cos(t)", "param");
        bad_param.expr_y = "sin(".to_string();

        let out = eval_2d(Eval2dInput {
            exprs: vec![
                spec("c_err", "2+*3", "cart"),
                spec("pol_err", "", "polar"),
                bad_param,
                spec("imp_err", "(x+y", "implicit"),
                spec("unk", "x", "bogus"),
            ],
            params: HashMap::new(),
            x_min: -2.0,
            x_max: 2.0,
            y_min: -2.0,
            y_max: 2.0,
            samples: 100,
            interactive: false,
        });
        assert!(out.ok);
        for curve in &out.curves {
            assert!(curve.error.is_some(), "expected error for {}", curve.id);
            assert!(curve.segments.is_empty());
        }
    }

    #[test]
    fn test_trace2d_modes_and_snapping() {
        let cart = trace_2d(Trace2dInput {
            expr: "x^2".to_string(),
            mode: "cart".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 1.98,
            y: None,
            x_min: -5.0,
            x_max: 5.0,
            snap_points: vec![CriticalPoint { kind: "root".into(), x: 2.0, y: 4.0 }],
            snap_radius: 0.1,
        })
        .unwrap();
        assert_eq!(cart.x, 2.0);
        assert_eq!(cart.y, 4.0);
        assert!((cart.dy.unwrap() - 4.0).abs() < 1e-4);
        assert!(cart.snapped.is_some());

        let param = trace_2d(Trace2dInput {
            expr: "t".to_string(),
            mode: "param".to_string(),
            expr_y: "t^2".to_string(),
            params: HashMap::new(),
            x: 3.0,
            y: None,
            x_min: 0.0,
            x_max: 5.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!((param.x - 3.0).abs() < 1e-12);
        assert!((param.y - 9.0).abs() < 1e-12);
        assert!((param.dy.unwrap() - 6.0).abs() < 1e-4);

        let implicit = trace_2d(Trace2dInput {
            expr: "(x^2 + y^2) - (9)".to_string(),
            mode: "implicit".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 1.82,
            y: Some(2.43),
            x_min: -8.0,
            x_max: 8.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!(implicit.ok);
        let residual = (implicit.x * implicit.x + implicit.y * implicit.y - 9.0).abs();
        assert!(residual < 1e-6, "expected residual < 1e-6, got {residual}");
        let dy = implicit.dy.expect("expected finite slope on circle");
        assert!((dy - (-0.75)).abs() < 0.05, "expected dy near -0.75, got {dy}");

        let err = trace_2d(Trace2dInput {
            expr: "x".to_string(),
            mode: "unknown_mode".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 0.0,
            y: None,
            x_min: -1.0,
            x_max: 1.0,
            snap_points: vec![],
            snap_radius: 0.0,
        });
        assert!(err.is_err());
    }

    #[test]
    fn test_trace2d_implicit_edge_cases_and_backwards_compat() {
        // Exact point (1.8, 2.4) on circle x^2 + y^2 = 9 -> dy = -x/y = -0.75
        let exact_circle = trace_2d(Trace2dInput {
            expr: "(x^2 + y^2) - (9)".to_string(),
            mode: "implicit".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 1.8,
            y: Some(2.4),
            x_min: -8.0,
            x_max: 8.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!((exact_circle.x * exact_circle.x + exact_circle.y * exact_circle.y - 9.0).abs() < 1e-9);
        assert!((exact_circle.dy.unwrap() - (-0.75)).abs() < 1e-6);

        // Vertical tangent at (3, 0) on x^2 + y^2 = 9 -> finite coords and dy = None
        let vertical = trace_2d(Trace2dInput {
            expr: "(x^2 + y^2) - (9)".to_string(),
            mode: "implicit".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 3.04,
            y: Some(0.0),
            x_min: -8.0,
            x_max: 8.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!(vertical.x.is_finite() && vertical.y.is_finite());
        assert!((vertical.x - 3.0).abs() < 1e-6);
        assert!(vertical.y.abs() < 1e-6);
        assert!(vertical.dy.is_none());

        // Singular point at origin (0, 0) on lemniscate (x^2+y^2)^2 - 8*(x^2-y^2)
        let singular = trace_2d(Trace2dInput {
            expr: "((x^2+y^2)^2)-(8*(x^2-y^2))".to_string(),
            mode: "implicit".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 0.0,
            y: Some(0.0),
            x_min: -8.0,
            x_max: 8.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!(singular.x.is_finite() && singular.y.is_finite());
        assert!(singular.dy.is_none());

        // Upper vs lower branch on lemniscate stays on touched branch
        let upper = trace_2d(Trace2dInput {
            expr: "((x^2+y^2)^2)-(8*(x^2-y^2))".to_string(),
            mode: "implicit".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 2.0,
            y: Some(0.95),
            x_min: -8.0,
            x_max: 8.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        let lower = trace_2d(Trace2dInput {
            expr: "((x^2+y^2)^2)-(8*(x^2-y^2))".to_string(),
            mode: "implicit".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 2.0,
            y: Some(-0.95),
            x_min: -8.0,
            x_max: 8.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!(upper.y > 0.5);
        assert!(lower.y < -0.5);
        assert!(upper.dy.is_some());
        assert!(lower.dy.is_some());

        // No real zero set -> falls back to seed point and dy = None
        let no_root = trace_2d(Trace2dInput {
            expr: "x^2 + y^2 + 1".to_string(),
            mode: "implicit".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 1.5,
            y: Some(-2.0),
            x_min: -8.0,
            x_max: 8.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert_eq!(no_root.x, 1.5);
        assert_eq!(no_root.y, -2.0);
        assert!(no_root.dy.is_none());

        // JSON payload without "y" deserializes with y: None for backwards compatibility
        let json = r#"{"expr":"x^2","mode":"cart","x":2.0,"xMin":-5.0,"xMax":5.0}"#;
        let parsed: Trace2dInput = serde_json::from_str(json).unwrap();
        assert!(parsed.y.is_none());
    }

    #[test]
    fn test_trace2d_polar_and_param_return_parameter_and_signed_radius() {
        // Polar with negative signed r: r(theta) = 2*cos(3*theta) at theta = pi/3 -> r = -2
        let theta = std::f64::consts::FRAC_PI_3;
        let polar = trace_2d(Trace2dInput {
            expr: "2*cos(3*theta)".to_string(),
            mode: "polar".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: theta,
            y: None,
            x_min: -5.0,
            x_max: 5.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!(polar.ok);
        assert!((polar.param.expect("expected polar param theta") - theta).abs() < 1e-12);
        assert!((polar.r.expect("expected polar signed r") - (-2.0)).abs() < 1e-12);
        assert!((polar.x - (-2.0 * theta.cos())).abs() < 1e-12);
        assert!((polar.y - (-2.0 * theta.sin())).abs() < 1e-12);
        assert!(polar.dy.is_none());

        let polar_json = serde_json::to_string(&polar).unwrap();
        assert!(polar_json.contains("\"param\":"));
        assert!(polar_json.contains("\"r\":"));

        // Parametric: x(t) = 2*t, y(t) = t^2 at t = 3 -> x = 6, y = 9, dy/dx = 3
        let param = trace_2d(Trace2dInput {
            expr: "2*t".to_string(),
            mode: "param".to_string(),
            expr_y: "t^2".to_string(),
            params: HashMap::new(),
            x: 3.0,
            y: None,
            x_min: 0.0,
            x_max: 5.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!(param.ok);
        assert!((param.param.expect("expected parametric t") - 3.0).abs() < 1e-12);
        assert!(param.r.is_none());
        assert!((param.x - 6.0).abs() < 1e-12);
        assert!((param.y - 9.0).abs() < 1e-12);
        assert!((param.dy.expect("expected parametric dy/dx") - 3.0).abs() < 1e-4);

        let param_json = serde_json::to_string(&param).unwrap();
        assert!(param_json.contains("\"param\":3.0"));
        assert!(!param_json.contains("\"r\":"));

        // Cartesian output omits optional param and r for backwards-compatible JSON
        let cart = trace_2d(Trace2dInput {
            expr: "x^2".to_string(),
            mode: "cart".to_string(),
            expr_y: String::new(),
            params: HashMap::new(),
            x: 2.0,
            y: None,
            x_min: -5.0,
            x_max: 5.0,
            snap_points: vec![],
            snap_radius: 0.0,
        })
        .unwrap();
        assert!(cart.param.is_none());
        assert!(cart.r.is_none());
        let cart_json = serde_json::to_string(&cart).unwrap();
        assert!(!cart_json.contains("\"param\""));
        assert!(!cart_json.contains("\"r\""));
    }
}

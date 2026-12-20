use serde::{Deserialize, Serialize};
use crate::vm::CompiledExpr;

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CriticalPoint {
    pub kind: String,
    pub x: f64,
    pub y: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Intersection {
    pub x: f64,
    pub y: f64,
    pub a: String,
    pub b: String,
}

#[inline]
pub fn eval_at(expr: &CompiledExpr, env: &mut [f64], x_slot: Option<usize>, x: f64) -> f64 {
    if let Some(slot) = x_slot {
        env[slot] = x;
    }
    expr.eval_f64(env)
}

#[inline]
pub fn deriv1(expr: &CompiledExpr, env: &mut [f64], x_slot: Option<usize>, x: f64, h: f64) -> f64 {
    let fp = eval_at(expr, env, x_slot, x + h);
    let fm = eval_at(expr, env, x_slot, x - h);
    (fp - fm) / (2.0 * h)
}

#[inline]
pub fn deriv2(expr: &CompiledExpr, env: &mut [f64], x_slot: Option<usize>, x: f64, h: f64) -> f64 {
    let fp = eval_at(expr, env, x_slot, x + h);
    let f0 = eval_at(expr, env, x_slot, x);
    let fm = eval_at(expr, env, x_slot, x - h);
    (fp - 2.0 * f0 + fm) / (h * h)
}

/// Brent's root-finding method on a bracket [a, b] where f(a)*f(b) <= 0.
pub fn brent_root<F>(mut f: F, mut a: f64, mut b: f64, tol: f64, max_iter: usize) -> Option<f64>
where
    F: FnMut(f64) -> f64,
{
    let mut fa = f(a);
    let mut fb = f(b);
    if !fa.is_finite() || !fb.is_finite() {
        return None;
    }
    if fa == 0.0 {
        return Some(a);
    }
    if fb == 0.0 {
        return Some(b);
    }
    if fa * fb > 0.0 {
        return None;
    }

    let mut c = a;
    let mut fc = fa;
    let mut d = b - a;
    let mut e = d;

    for _ in 0..max_iter {
        if fb * fc > 0.0 {
            c = a;
            fc = fa;
            d = b - a;
            e = d;
        }
        if fc.abs() < fb.abs() {
            a = b;
            b = c;
            c = a;
            fa = fb;
            fb = fc;
            fc = fa;
        }

        let tol1 = 2.0 * f64::EPSILON * b.abs() + 0.5 * tol;
        let xm = 0.5 * (c - b);

        if xm.abs() <= tol1 || fb == 0.0 {
            return Some(b);
        }

        if e.abs() >= tol1 && fa.abs() > fb.abs() {
            let s = fb / fa;
            let (p, q) = if (a - c).abs() < f64::EPSILON {
                let p = 2.0 * xm * s;
                let q = 1.0 - s;
                (p, q)
            } else {
                let q = fa / fc;
                let r = fb / fc;
                let p = s * (2.0 * xm * q * (q - r) - (b - a) * (r - 1.0));
                let q = (q - 1.0) * (r - 1.0) * (s - 1.0);
                (p, q)
            };
            let (p, q) = if p > 0.0 { (p, -q) } else { (-p, q) };
            let s_val = e;
            e = d;
            if 2.0 * p < 3.0 * xm * q - (tol1 * q).abs() && p < (0.5 * s_val * q).abs() {
                d = p / q;
            } else {
                d = xm;
                e = d;
            }
        } else {
            d = xm;
            e = d;
        }

        a = b;
        fa = fb;
        if d.abs() > tol1 {
            b += d;
        } else {
            b += if xm >= 0.0 { tol1 } else { -tol1 };
        }
        fb = f(b);
        if !fb.is_finite() {
            return None;
        }
    }
    Some(b)
}

fn dedup_push(points: &mut Vec<CriticalPoint>, kind: &str, x: f64, y: f64, min_sep: f64) {
    if !x.is_finite() || !y.is_finite() {
        return;
    }
    if let Some(last) = points.iter().find(|p| p.kind == kind && (p.x - x).abs() < min_sep) {
        let _ = last;
        return;
    }
    points.push(CriticalPoint {
        kind: kind.to_string(),
        x,
        y,
    });
}

pub struct CurveRef<'a> {
    pub id: &'a str,
    pub expr: &'a CompiledExpr,
    pub env: &'a mut [f64],
    pub slot: Option<usize>,
}

#[derive(Debug, Clone, Copy)]
pub struct PlotBounds {
    pub x_min: f64,
    pub x_max: f64,
    pub y_min: f64,
    pub y_max: f64,
}

struct ScanConfig {
    x_min: f64,
    x_start: f64,
    dx: f64,
    step_end: usize,
    tol: f64,
    max_jump: Option<f64>,
    include_zero_endpoint: bool,
}

fn scan_bracket_roots<F>(cfg: &ScanConfig, mut f: F) -> Vec<f64>
where
    F: FnMut(f64) -> f64,
{
    let mut roots = Vec::new();
    let mut prev_x = cfg.x_start;
    let mut prev_v = f(prev_x);
    for i in 1..=cfg.step_end {
        let cur_x = cfg.x_min + (i as f64) * cfg.dx;
        if cur_x <= prev_x {
            continue;
        }
        let cur_v = f(cur_x);

        if cfg.include_zero_endpoint && prev_v.is_finite() && prev_v.abs() < 1e-10 {
            roots.push(prev_x);
        } else if prev_v.is_finite()
            && cur_v.is_finite()
            && prev_v * cur_v <= 0.0
            && cfg.max_jump.is_none_or(|limit| (cur_v - prev_v).abs() < limit)
        {
            if let Some(rx) = brent_root(&mut f, prev_x, cur_x, cfg.tol, 64) {
                roots.push(rx);
            }
        }
        prev_x = cur_x;
        prev_v = cur_v;
    }
    roots
}

pub fn find_critical_points(
    expr: &CompiledExpr,
    env: &mut [f64],
    x_slot: Option<usize>,
    x_min: f64,
    x_max: f64,
    y_min: f64,
    y_max: f64,
) -> Vec<CriticalPoint> {
    let mut out = Vec::new();
    let span = (x_max - x_min).abs();
    if span <= 0.0 || !span.is_finite() {
        return out;
    }
    let y_span = (y_max - y_min).abs().max(1.0);
    let n = 160usize;
    let dx = span / (n as f64);
    let h = (span * 1e-5).clamp(1e-7, 1e-3);
    let tol = (span * 1e-10).clamp(1e-12, 1e-8);
    let min_sep = span * 1e-4;

    // 1. Roots: f(x) = 0
    let root_cfg = ScanConfig {
        x_min,
        x_start: x_min,
        dx,
        step_end: n,
        tol,
        max_jump: Some(10.0 * y_span),
        include_zero_endpoint: true,
    };
    let root_xs = scan_bracket_roots(&root_cfg, |x| eval_at(expr, env, x_slot, x));
    for rx in root_xs {
        let ry = eval_at(expr, env, x_slot, rx);
        if ry.is_finite() && ry.abs() < 1e-4 {
            dedup_push(&mut out, "root", rx, 0.0, min_sep);
        }
    }

    // 2. Extrema: f'(x) = 0
    let extrema_cfg = ScanConfig {
        x_min,
        x_start: x_min + h,
        dx,
        step_end: n - 1,
        tol,
        max_jump: None,
        include_zero_endpoint: false,
    };
    let extrema_xs = scan_bracket_roots(&extrema_cfg, |x| deriv1(expr, env, x_slot, x, h));
    for ex in extrema_xs {
        let d1 = deriv1(expr, env, x_slot, ex, h);
        let ey = eval_at(expr, env, x_slot, ex);
        let d2 = deriv2(expr, env, x_slot, ex, h);
        if d1.is_finite() && d1.abs() < 1e-3 && ey.is_finite() && d2.is_finite() && d2.abs() > 1e-7 {
            let kind = if d2 > 0.0 { "min" } else { "max" };
            dedup_push(&mut out, kind, ex, ey, min_sep);
        }
    }

    // 3. Inflection points: f''(x) = 0
    let infl_cfg = ScanConfig {
        x_min,
        x_start: x_min + 2.0 * h,
        dx,
        step_end: n - 1,
        tol,
        max_jump: None,
        include_zero_endpoint: false,
    };
    let infl_xs = scan_bracket_roots(&infl_cfg, |x| deriv2(expr, env, x_slot, x, h));
    for ix in infl_xs {
        let d2 = deriv2(expr, env, x_slot, ix, h);
        let iy = eval_at(expr, env, x_slot, ix);
        if d2.is_finite() && d2.abs() < 1e-2 && iy.is_finite() {
            // Verify sign actually changes around ix
            let left = deriv2(expr, env, x_slot, ix - 2.0 * h, h);
            let right = deriv2(expr, env, x_slot, ix + 2.0 * h, h);
            if left.is_finite() && right.is_finite() && left * right < 0.0 {
                dedup_push(&mut out, "inflection", ix, iy, min_sep);
            }
        }
    }

    out
}

#[allow(clippy::too_many_arguments)]
pub fn find_intersections(
    curve_a: CurveRef<'_>,
    curve_b: CurveRef<'_>,
    bounds: PlotBounds,
) -> Vec<Intersection> {
    let mut out = Vec::new();
    let span = (bounds.x_max - bounds.x_min).abs();
    if span <= 0.0 || !span.is_finite() {
        return out;
    }
    let y_span = (bounds.y_max - bounds.y_min).abs().max(1.0);
    let n = 180usize;
    let dx = span / (n as f64);
    let tol = (span * 1e-10).clamp(1e-12, 1e-8);
    let min_sep = span * 1e-4;

    let cfg = ScanConfig {
        x_min: bounds.x_min,
        x_start: bounds.x_min,
        dx,
        step_end: n,
        tol,
        max_jump: Some(10.0 * y_span),
        include_zero_endpoint: false,
    };
    let xs = scan_bracket_roots(&cfg, |x| {
        eval_at(curve_a.expr, curve_a.env, curve_a.slot, x)
            - eval_at(curve_b.expr, curve_b.env, curve_b.slot, x)
    });
    for ix in xs {
        let ya = eval_at(curve_a.expr, curve_a.env, curve_a.slot, ix);
        let yb = eval_at(curve_b.expr, curve_b.env, curve_b.slot, ix);
        if ya.is_finite()
            && yb.is_finite()
            && (ya - yb).abs() < 1e-4
            && !out.iter().any(|p: &Intersection| (p.x - ix).abs() < min_sep)
        {
            out.push(Intersection {
                x: ix,
                y: 0.5 * (ya + yb),
                a: curve_a.id.to_string(),
                b: curve_b.id.to_string(),
            });
        }
    }
    out
}

pub fn snap_to_critical(
    x: f64,
    snap_points: &[CriticalPoint],
    snap_radius: f64,
) -> Option<CriticalPoint> {
    if snap_radius <= 0.0 || !x.is_finite() {
        return None;
    }
    let mut best: Option<&CriticalPoint> = None;
    let mut best_dist = snap_radius;
    for pt in snap_points {
        let d = (pt.x - x).abs();
        if d <= best_dist {
            best_dist = d;
            best = Some(pt);
        }
    }
    best.cloned()
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::HashMap;

    #[test]
    fn test_brent_root_basic_and_edge_cases() {
        let r = brent_root(|x| x * x - 2.0, 1.0, 2.0, 1e-12, 64).unwrap();
        assert!((r - 2.0_f64.sqrt()).abs() < 1e-10);

        // Endpoint roots
        assert_eq!(brent_root(|x| x - 1.0, 1.0, 3.0, 1e-12, 64), Some(1.0));
        assert_eq!(brent_root(|x| x - 3.0, 1.0, 3.0, 1e-12, 64), Some(3.0));

        // Same sign bracket returns None
        assert!(brent_root(|x| x * x + 1.0, -2.0, 2.0, 1e-12, 64).is_none());

        // Non-finite endpoint returns None
        assert!(brent_root(|x| 1.0 / x, 0.0, 1.0, 1e-12, 64).is_none());
    }

    #[test]
    fn test_deriv1_and_deriv2_accuracy() {
        let expr = CompiledExpr::compile("x^3 - 2*x").unwrap();
        let mut env = expr.prepare_env(&HashMap::new());
        let slot = expr.slot("x");
        // f'(2) = 3*4 - 2 = 10, f''(2) = 6*2 = 12
        assert!((deriv1(&expr, &mut env, slot, 2.0, 1e-5) - 10.0).abs() < 1e-7);
        assert!((deriv2(&expr, &mut env, slot, 2.0, 1e-4) - 12.0).abs() < 1e-5);
    }

    #[test]
    fn test_find_critical_points_roots_extrema_and_inflection() {
        // f(x) = x^3 - 3x: roots at -sqrt(3), 0, sqrt(3); max at -1; min at 1; inflection at 0
        let expr = CompiledExpr::compile("x^3 - 3*x").unwrap();
        let mut env = expr.prepare_env(&HashMap::new());
        let slot = expr.slot("x");
        let cps = find_critical_points(&expr, &mut env, slot, -3.0, 3.0, -5.0, 5.0);

        let has = |kind: &str, target: f64| {
            cps.iter().any(|p| p.kind == kind && (p.x - target).abs() < 1e-5)
        };
        assert!(has("root", -3.0_f64.sqrt()), "missing -sqrt(3) root: {:?}", cps);
        assert!(has("root", 0.0), "missing 0 root: {:?}", cps);
        assert!(has("root", 3.0_f64.sqrt()), "missing +sqrt(3) root: {:?}", cps);
        assert!(has("max", -1.0), "missing max at -1: {:?}", cps);
        assert!(has("min", 1.0), "missing min at 1: {:?}", cps);
        assert!(has("inflection", 0.0), "missing inflection at 0: {:?}", cps);
    }

    #[test]
    fn test_find_intersections() {
        let a = CompiledExpr::compile("x^2").unwrap();
        let b = CompiledExpr::compile("x + 2").unwrap();
        let mut env_a = a.prepare_env(&HashMap::new());
        let mut env_b = b.prepare_env(&HashMap::new());
        let slot_a = a.slot("x");
        let slot_b = b.slot("x");

        let ints = find_intersections(
            CurveRef { id: "a", expr: &a, env: &mut env_a, slot: slot_a },
            CurveRef { id: "b", expr: &b, env: &mut env_b, slot: slot_b },
            PlotBounds { x_min: -4.0, x_max: 4.0, y_min: -2.0, y_max: 10.0 },
        );
        assert_eq!(ints.len(), 2, "expected 2 intersections: {:?}", ints);
        assert!(ints.iter().any(|p| (p.x + 1.0).abs() < 1e-7 && (p.y - 1.0).abs() < 1e-7));
        assert!(ints.iter().any(|p| (p.x - 2.0).abs() < 1e-7 && (p.y - 4.0).abs() < 1e-7));
    }

    #[test]
    fn test_snap_to_critical() {
        let pts = vec![
            CriticalPoint { kind: "root".into(), x: 1.0, y: 0.0 },
            CriticalPoint { kind: "min".into(), x: 2.0, y: -1.0 },
        ];
        let snapped = snap_to_critical(1.08, &pts, 0.2).unwrap();
        assert_eq!(snapped.kind, "root");
        assert!(snap_to_critical(1.5, &pts, 0.2).is_none());
        assert!(snap_to_critical(1.0, &pts, 0.0).is_none());
    }
}

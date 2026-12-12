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
    let mut prev_x = x_min;
    let mut prev_y = eval_at(expr, env, x_slot, prev_x);
    for i in 1..=n {
        let cur_x = x_min + (i as f64) * dx;
        let cur_y = eval_at(expr, env, x_slot, cur_x);

        if prev_y.is_finite() && prev_y.abs() < 1e-10 {
            dedup_push(&mut out, "root", prev_x, 0.0, min_sep);
        } else if prev_y.is_finite() && cur_y.is_finite() && prev_y * cur_y <= 0.0 {
            // Guard against asymptotes: check if magnitude is reasonable
            if (cur_y - prev_y).abs() < 10.0 * y_span {
                if let Some(rx) = brent_root(|x| eval_at(expr, env, x_slot, x), prev_x, cur_x, tol, 64) {
                    let ry = eval_at(expr, env, x_slot, rx);
                    if ry.is_finite() && ry.abs() < 1e-4 {
                        dedup_push(&mut out, "root", rx, 0.0, min_sep);
                    }
                }
            }
        }
        prev_x = cur_x;
        prev_y = cur_y;
    }

    // 2. Extrema: f'(x) = 0
    let mut prev_x = x_min + h;
    let mut prev_dy = deriv1(expr, env, x_slot, prev_x, h);
    for i in 1..n {
        let cur_x = x_min + (i as f64) * dx;
        if cur_x <= prev_x {
            continue;
        }
        let cur_dy = deriv1(expr, env, x_slot, cur_x, h);
        if prev_dy.is_finite() && cur_dy.is_finite() && prev_dy * cur_dy <= 0.0 {
            if let Some(ex) = brent_root(|x| deriv1(expr, env, x_slot, x, h), prev_x, cur_x, tol, 64) {
                let d1 = deriv1(expr, env, x_slot, ex, h);
                let ey = eval_at(expr, env, x_slot, ex);
                let d2 = deriv2(expr, env, x_slot, ex, h);
                if d1.is_finite() && d1.abs() < 1e-3 && ey.is_finite() && d2.is_finite() && d2.abs() > 1e-7 {
                    let kind = if d2 > 0.0 { "min" } else { "max" };
                    dedup_push(&mut out, kind, ex, ey, min_sep);
                }
            }
        }
        prev_x = cur_x;
        prev_dy = cur_dy;
    }

    // 3. Inflection points: f''(x) = 0
    let mut prev_x = x_min + 2.0 * h;
    let mut prev_d2 = deriv2(expr, env, x_slot, prev_x, h);
    for i in 1..n {
        let cur_x = x_min + (i as f64) * dx;
        if cur_x <= prev_x {
            continue;
        }
        let cur_d2 = deriv2(expr, env, x_slot, cur_x, h);
        if prev_d2.is_finite() && cur_d2.is_finite() && prev_d2 * cur_d2 <= 0.0 {
            if let Some(ix) = brent_root(|x| deriv2(expr, env, x_slot, x, h), prev_x, cur_x, tol, 64) {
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
        }
        prev_x = cur_x;
        prev_d2 = cur_d2;
    }

    out
}

pub fn find_intersections(
    id_a: &str,
    expr_a: &CompiledExpr,
    env_a: &mut [f64],
    slot_a: Option<usize>,
    id_b: &str,
    expr_b: &CompiledExpr,
    env_b: &mut [f64],
    slot_b: Option<usize>,
    x_min: f64,
    x_max: f64,
    y_min: f64,
    y_max: f64,
) -> Vec<Intersection> {
    let mut out = Vec::new();
    let span = (x_max - x_min).abs();
    if span <= 0.0 || !span.is_finite() {
        return out;
    }
    let y_span = (y_max - y_min).abs().max(1.0);
    let n = 180usize;
    let dx = span / (n as f64);
    let tol = (span * 1e-10).clamp(1e-12, 1e-8);
    let min_sep = span * 1e-4;

    let mut prev_x = x_min;
    let mut prev_d = eval_at(expr_a, env_a, slot_a, prev_x) - eval_at(expr_b, env_b, slot_b, prev_x);
    for i in 1..=n {
        let cur_x = x_min + (i as f64) * dx;
        let cur_d = eval_at(expr_a, env_a, slot_a, cur_x) - eval_at(expr_b, env_b, slot_b, cur_x);
        if prev_d.is_finite() && cur_d.is_finite() && prev_d * cur_d <= 0.0 {
            if (cur_d - prev_d).abs() < 10.0 * y_span {
                let root = brent_root(
                    |x| eval_at(expr_a, env_a, slot_a, x) - eval_at(expr_b, env_b, slot_b, x),
                    prev_x,
                    cur_x,
                    tol,
                    64,
                );
                if let Some(ix) = root {
                    let ya = eval_at(expr_a, env_a, slot_a, ix);
                    let yb = eval_at(expr_b, env_b, slot_b, ix);
                    if ya.is_finite() && yb.is_finite() && (ya - yb).abs() < 1e-4 {
                        if !out.iter().any(|p: &Intersection| (p.x - ix).abs() < min_sep) {
                            out.push(Intersection {
                                x: ix,
                                y: 0.5 * (ya + yb),
                                a: id_a.to_string(),
                                b: id_b.to_string(),
                            });
                        }
                    }
                }
            }
        }
        prev_x = cur_x;
        prev_d = cur_d;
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

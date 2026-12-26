use std::collections::HashMap;
use serde::{Deserialize, Serialize};
use crate::vm::CompiledExpr;

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Eval3dInput {
    pub expr: String,
    #[serde(default)]
    pub params: HashMap<String, f64>,
    pub x_min: f64,
    pub x_max: f64,
    pub y_min: f64,
    pub y_max: f64,
    #[serde(default = "default_grid")]
    pub grid: usize,
}

fn default_grid() -> usize {
    40
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Eval3dOutput {
    pub ok: bool,
    pub nx: usize,
    pub ny: usize,
    pub z_min: f64,
    pub z_max: f64,
    pub points: Vec<Vec<[f64; 3]>>,
}

#[derive(Debug)]
pub struct Eval3dGridOutput {
    pub nx: usize,
    pub ny: usize,
    pub x_min: f64,
    pub x_max: f64,
    pub y_min: f64,
    pub y_max: f64,
    pub z_min: f64,
    pub z_max: f64,
    pub z_values: Vec<f32>,
}

pub fn eval_3d_grid(input: Eval3dInput) -> Result<Eval3dGridOutput, String> {
    let compiled = CompiledExpr::compile_cached(&input.expr)?;
    let mut env = compiled.prepare_env(&input.params);
    let x_slot = compiled.slot("x");
    let y_slot = compiled.slot("y");

    let n = input.grid.clamp(4, 128);
    let nx = n;
    let ny = n;
    let dx = (input.x_max - input.x_min) / ((nx - 1) as f64);
    let dy = (input.y_max - input.y_min) / ((ny - 1) as f64);

    let mut z_min = f64::INFINITY;
    let mut z_max = f64::NEG_INFINITY;
    let mut z_values = Vec::with_capacity(nx * ny);

    for j in 0..ny {
        let y = input.y_min + (j as f64) * dy;
        if let Some(ys) = y_slot {
            env[ys] = y;
        }
        for i in 0..nx {
            let x = input.x_min + (i as f64) * dx;
            if let Some(xs) = x_slot {
                env[xs] = x;
            }
            let z = compiled.eval_f64(&env);
            if z.is_finite() {
                if z < z_min { z_min = z; }
                if z > z_max { z_max = z; }
            }
            z_values.push(z as f32);
        }
    }

    if !z_min.is_finite() { z_min = 0.0; }
    if !z_max.is_finite() { z_max = 0.0; }

    Ok(Eval3dGridOutput {
        nx,
        ny,
        x_min: input.x_min,
        x_max: input.x_max,
        y_min: input.y_min,
        y_max: input.y_max,
        z_min,
        z_max,
        z_values,
    })
}

pub fn eval_3d(input: Eval3dInput) -> Result<Eval3dOutput, String> {
    let compiled = CompiledExpr::compile_cached(&input.expr)?;
    let mut env = compiled.prepare_env(&input.params);
    let x_slot = compiled.slot("x");
    let y_slot = compiled.slot("y");

    let n = input.grid.clamp(4, 128);
    let nx = n;
    let ny = n;
    let dx = (input.x_max - input.x_min) / ((nx - 1) as f64);
    let dy = (input.y_max - input.y_min) / ((ny - 1) as f64);

    let mut z_min = f64::INFINITY;
    let mut z_max = f64::NEG_INFINITY;
    let mut points = Vec::with_capacity(ny);

    for j in 0..ny {
        let y = input.y_min + (j as f64) * dy;
        if let Some(ys) = y_slot {
            env[ys] = y;
        }
        let mut row = Vec::with_capacity(nx);
        for i in 0..nx {
            let x = input.x_min + (i as f64) * dx;
            if let Some(xs) = x_slot {
                env[xs] = x;
            }
            let z = compiled.eval_f64(&env);
            if z.is_finite() {
                if z < z_min { z_min = z; }
                if z > z_max { z_max = z; }
            }
            row.push([x, y, z]);
        }
        points.push(row);
    }

    if !z_min.is_finite() { z_min = 0.0; }
    if !z_max.is_finite() { z_max = 0.0; }

    Ok(Eval3dOutput {
        ok: true,
        nx,
        ny,
        z_min,
        z_max,
        points,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_surface_bounds_and_grid_dimensions() {
        let out = eval_3d(Eval3dInput {
            expr: "x^2 + y^2".to_string(),
            params: HashMap::new(),
            x_min: -2.0,
            x_max: 2.0,
            y_min: -3.0,
            y_max: 3.0,
            grid: 11,
        })
        .unwrap();
        assert!(out.ok);
        assert_eq!(out.nx, 11);
        assert_eq!(out.ny, 11);
        assert_eq!(out.points.len(), 11);
        assert_eq!(out.points[0].len(), 11);
        assert!((out.z_min - 0.0).abs() < 1e-12);
        assert!((out.z_max - 13.0).abs() < 1e-12);
    }

    #[test]
    fn test_grid_clamping_and_all_nan_fallback() {
        let small = eval_3d(Eval3dInput {
            expr: "x + y".to_string(),
            params: HashMap::new(),
            x_min: 0.0,
            x_max: 1.0,
            y_min: 0.0,
            y_max: 1.0,
            grid: 1,
        })
        .unwrap();
        assert_eq!(small.nx, 4);
        assert_eq!(small.ny, 4);

        let all_nan = eval_3d(Eval3dInput {
            expr: "sqrt(-1 - x^2 - y^2)".to_string(),
            params: HashMap::new(),
            x_min: -1.0,
            x_max: 1.0,
            y_min: -1.0,
            y_max: 1.0,
            grid: 5,
        })
        .unwrap();
        assert_eq!(all_nan.z_min, 0.0);
        assert_eq!(all_nan.z_max, 0.0);
        assert!(all_nan.points[0][0][2].is_nan());
    }

    #[test]
    fn test_invalid_expression_returns_err() {
        let err = eval_3d(Eval3dInput {
            expr: "sin(".to_string(),
            params: HashMap::new(),
            x_min: -1.0,
            x_max: 1.0,
            y_min: -1.0,
            y_max: 1.0,
            grid: 8,
        });
        assert!(err.is_err());
    }

    #[test]
    fn test_repeated_cached_expression_with_varying_params() {
        let expr = "a * x^2 + y^2".to_string();
        let mut params_a1 = HashMap::new();
        params_a1.insert("a".to_string(), 1.0);
        let out1 = eval_3d(Eval3dInput {
            expr: expr.clone(),
            params: params_a1,
            x_min: -2.0,
            x_max: 2.0,
            y_min: -2.0,
            y_max: 2.0,
            grid: 9,
        })
        .unwrap();
        assert!((out1.z_min - 0.0).abs() < 1e-12);
        assert!((out1.z_max - 8.0).abs() < 1e-12);

        let mut params_a3 = HashMap::new();
        params_a3.insert("a".to_string(), 3.0);
        let out2 = eval_3d(Eval3dInput {
            expr,
            params: params_a3,
            x_min: -2.0,
            x_max: 2.0,
            y_min: -2.0,
            y_max: 2.0,
            grid: 9,
        })
        .unwrap();
        assert!((out2.z_min - 0.0).abs() < 1e-12);
        assert!((out2.z_max - 16.0).abs() < 1e-12);
    }
}

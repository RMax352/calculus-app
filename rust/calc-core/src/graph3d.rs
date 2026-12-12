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

pub fn eval_3d(input: Eval3dInput) -> Result<Eval3dOutput, String> {
    let compiled = CompiledExpr::compile(&input.expr)?;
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

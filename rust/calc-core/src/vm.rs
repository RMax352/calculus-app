use std::collections::HashMap;
use std::f64::consts::{E, PI, TAU};
use std::sync::{Arc, Mutex, OnceLock};
use num_complex::Complex64;

use crate::parser::{self, BinOp, ConstKind, Expr};

const EXPR_CACHE_CAP: usize = 64;

struct ExprLruCache {
    cap: usize,
    entries: Vec<(String, Arc<CompiledExpr>)>,
}

impl ExprLruCache {
    fn new(cap: usize) -> Self {
        Self {
            cap: cap.max(1),
            entries: Vec::with_capacity(cap.min(64)),
        }
    }

    fn get(&mut self, key: &str) -> Option<Arc<CompiledExpr>> {
        let pos = self.entries.iter().position(|(k, _)| k == key)?;
        if pos + 1 < self.entries.len() {
            let item = self.entries.remove(pos);
            self.entries.push(item);
        }
        Some(Arc::clone(&self.entries.last().unwrap().1))
    }

    fn insert(&mut self, key: &str, value: Arc<CompiledExpr>) -> Arc<CompiledExpr> {
        if let Some(pos) = self.entries.iter().position(|(k, _)| k == key) {
            if pos + 1 < self.entries.len() {
                let item = self.entries.remove(pos);
                self.entries.push(item);
            }
            return Arc::clone(&self.entries.last().unwrap().1);
        }
        if self.entries.len() >= self.cap {
            self.entries.remove(0);
        }
        self.entries.push((key.to_string(), Arc::clone(&value)));
        value
    }
}

fn global_expr_cache() -> &'static Mutex<ExprLruCache> {
    static CACHE: OnceLock<Mutex<ExprLruCache>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(ExprLruCache::new(EXPR_CACHE_CAP)))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AngleMode {
    Rad,
    Deg,
    Grad,
}

const STACK_CAP: usize = 64;

#[derive(Debug, Clone, Copy)]
enum Op {
    PushNum(f64),
    PushImag,
    LoadVar(u16),
    Neg,
    Fact,
    Percent,
    Add,
    Sub,
    Mul,
    Div,
    Mod,
    Pow,
    Sin,
    Cos,
    Tan,
    Csc,
    Sec,
    Cot,
    Asin,
    Acos,
    Atan,
    Atan2,
    Sinh,
    Cosh,
    Tanh,
    Asinh,
    Acosh,
    Atanh,
    Exp,
    Ln,
    Log10,
    Log2,
    LogBase,
    Abs,
    Sqrt,
    Cbrt,
    Floor,
    Ceil,
    Round,
    Sign,
    Min,
    Max,
}

#[derive(Debug, Clone)]
pub struct CompiledExpr {
    ops: Vec<Op>,
    pub symbols: Vec<String>,
}

impl CompiledExpr {
    pub fn compile(input: &str) -> Result<Self, String> {
        let ast = parser::parse(input).map_err(|e| e.to_string())?;
        let mut ops = Vec::with_capacity(32);
        let mut symbols = Vec::new();
        let mut sym_map: HashMap<String, u16> = HashMap::new();
        Self::emit(&ast, &mut ops, &mut symbols, &mut sym_map)?;
        Ok(Self { ops, symbols })
    }

    pub fn compile_cached(input: &str) -> Result<Arc<Self>, String> {
        {
            let mut guard = global_expr_cache()
                .lock()
                .unwrap_or_else(|e| e.into_inner());
            if let Some(hit) = guard.get(input) {
                return Ok(hit);
            }
        }
        let compiled = Arc::new(Self::compile(input)?);
        let mut guard = global_expr_cache()
            .lock()
            .unwrap_or_else(|e| e.into_inner());
        Ok(guard.insert(input, compiled))
    }

    fn intern_var(name: &str, symbols: &mut Vec<String>, sym_map: &mut HashMap<String, u16>) -> u16 {
        if let Some(&idx) = sym_map.get(name) {
            return idx;
        }
        let idx = symbols.len() as u16;
        symbols.push(name.to_string());
        sym_map.insert(name.to_string(), idx);
        idx
    }

    fn emit(
        expr: &Expr,
        ops: &mut Vec<Op>,
        symbols: &mut Vec<String>,
        sym_map: &mut HashMap<String, u16>,
    ) -> Result<(), String> {
        match expr {
            Expr::Num(v) => ops.push(Op::PushNum(*v)),
            Expr::Const(c) => match c {
                ConstKind::Pi => ops.push(Op::PushNum(PI)),
                ConstKind::E => ops.push(Op::PushNum(E)),
                ConstKind::Tau => ops.push(Op::PushNum(TAU)),
                ConstKind::I => ops.push(Op::PushImag),
            },
            Expr::Var(name) => {
                let idx = Self::intern_var(name, symbols, sym_map);
                ops.push(Op::LoadVar(idx));
            }
            Expr::Neg(inner) => {
                Self::emit(inner, ops, symbols, sym_map)?;
                ops.push(Op::Neg);
            }
            Expr::Fact(inner) => {
                Self::emit(inner, ops, symbols, sym_map)?;
                ops.push(Op::Fact);
            }
            Expr::Percent(inner) => {
                Self::emit(inner, ops, symbols, sym_map)?;
                ops.push(Op::Percent);
            }
            Expr::BinOp(op, lhs, rhs) => {
                Self::emit(lhs, ops, symbols, sym_map)?;
                Self::emit(rhs, ops, symbols, sym_map)?;
                ops.push(match op {
                    BinOp::Add => Op::Add,
                    BinOp::Sub => Op::Sub,
                    BinOp::Mul => Op::Mul,
                    BinOp::Div => Op::Div,
                    BinOp::Mod => Op::Mod,
                    BinOp::Pow => Op::Pow,
                });
            }
            Expr::Call(name, args) => {
                for arg in args {
                    Self::emit(arg, ops, symbols, sym_map)?;
                }
                let arity = args.len();
                let op = match (name.as_str(), arity) {
                    ("sin", 1) => Op::Sin,
                    ("cos", 1) => Op::Cos,
                    ("tan", 1) => Op::Tan,
                    ("csc", 1) => Op::Csc,
                    ("sec", 1) => Op::Sec,
                    ("cot", 1) => Op::Cot,
                    ("asin" | "arcsin", 1) => Op::Asin,
                    ("acos" | "arccos", 1) => Op::Acos,
                    ("atan" | "arctan", 1) => Op::Atan,
                    ("atan2", 2) => Op::Atan2,
                    ("sinh", 1) => Op::Sinh,
                    ("cosh", 1) => Op::Cosh,
                    ("tanh", 1) => Op::Tanh,
                    ("asinh" | "arcsinh", 1) => Op::Asinh,
                    ("acosh" | "arccosh", 1) => Op::Acosh,
                    ("atanh" | "arctanh", 1) => Op::Atanh,
                    ("exp", 1) => Op::Exp,
                    ("ln", 1) => Op::Ln,
                    ("log" | "log10", 1) => Op::Log10,
                    ("log", 2) => Op::LogBase,
                    ("log2", 1) => Op::Log2,
                    ("abs", 1) => Op::Abs,
                    ("sqrt", 1) => Op::Sqrt,
                    ("cbrt", 1) => Op::Cbrt,
                    ("floor", 1) => Op::Floor,
                    ("ceil", 1) => Op::Ceil,
                    ("round", 1) => Op::Round,
                    ("sign" | "sgn", 1) => Op::Sign,
                    ("min", 2) => Op::Min,
                    ("max", 2) => Op::Max,
                    ("mod", 2) => Op::Mod,
                    _ => return Err(format!("Unsupported function '{}' with {} args", name, arity)),
                };
                ops.push(op);
            }
        }
        Ok(())
    }

    pub fn slot(&self, name: &str) -> Option<usize> {
        self.symbols.iter().position(|s| s == name)
    }

    pub fn prepare_env(&self, params: &HashMap<String, f64>) -> Vec<f64> {
        self.symbols
            .iter()
            .map(|s| params.get(s).copied().unwrap_or(0.0))
            .collect()
    }

    pub fn prepare_complex_env(&self, params: &HashMap<String, f64>) -> Vec<Complex64> {
        self.symbols
            .iter()
            .map(|s| Complex64::new(params.get(s).copied().unwrap_or(0.0), 0.0))
            .collect()
    }

    #[inline]
    pub fn eval_f64(&self, env: &[f64]) -> f64 {
        self.eval_f64_with_angle(env, AngleMode::Rad)
    }

    pub fn eval_f64_with_angle(&self, env: &[f64], angle_mode: AngleMode) -> f64 {
        let (to_rad, from_rad) = match angle_mode {
            AngleMode::Rad => (1.0, 1.0),
            AngleMode::Deg => (PI / 180.0, 180.0 / PI),
            AngleMode::Grad => (PI / 200.0, 200.0 / PI),
        };

        let mut stack = [0.0f64; STACK_CAP];
        let mut sp: usize = 0;

        for &op in &self.ops {
            match op {
                Op::PushNum(v) => {
                    if sp >= STACK_CAP {
                        return f64::NAN;
                    }
                    stack[sp] = v;
                    sp += 1;
                }
                Op::PushImag => return f64::NAN,
                Op::LoadVar(idx) => {
                    if sp >= STACK_CAP {
                        return f64::NAN;
                    }
                    stack[sp] = *env.get(idx as usize).unwrap_or(&f64::NAN);
                    sp += 1;
                }
                Op::Neg => {
                    stack[sp - 1] = -stack[sp - 1];
                }
                Op::Fact => {
                    stack[sp - 1] = factorial_f64(stack[sp - 1]);
                }
                Op::Percent => {
                    stack[sp - 1] *= 0.01;
                }
                Op::Add => {
                    sp -= 1;
                    stack[sp - 1] += stack[sp];
                }
                Op::Sub => {
                    sp -= 1;
                    stack[sp - 1] -= stack[sp];
                }
                Op::Mul => {
                    sp -= 1;
                    stack[sp - 1] *= stack[sp];
                }
                Op::Div => {
                    sp -= 1;
                    stack[sp - 1] /= stack[sp];
                }
                Op::Mod => {
                    sp -= 1;
                    stack[sp - 1] %= stack[sp];
                }
                Op::Pow => {
                    sp -= 1;
                    let base = stack[sp - 1];
                    let exp = stack[sp];
                    stack[sp - 1] = base.powf(exp);
                }
                Op::Sin => {
                    stack[sp - 1] = clean_sin(stack[sp - 1] * to_rad);
                }
                Op::Cos => {
                    stack[sp - 1] = clean_cos(stack[sp - 1] * to_rad);
                }
                Op::Tan => {
                    let rad = stack[sp - 1] * to_rad;
                    let c = clean_cos(rad);
                    if c == 0.0 || !c.is_finite() {
                        stack[sp - 1] = f64::NAN;
                    } else {
                        let s = clean_sin(rad);
                        stack[sp - 1] = if s == 0.0 { 0.0 } else { s / c };
                    }
                }
                Op::Csc => {
                    let s = clean_sin(stack[sp - 1] * to_rad);
                    stack[sp - 1] = if s == 0.0 || !s.is_finite() {
                        f64::NAN
                    } else {
                        1.0 / s
                    };
                }
                Op::Sec => {
                    let c = clean_cos(stack[sp - 1] * to_rad);
                    stack[sp - 1] = if c == 0.0 || !c.is_finite() {
                        f64::NAN
                    } else {
                        1.0 / c
                    };
                }
                Op::Cot => {
                    let rad = stack[sp - 1] * to_rad;
                    let s = clean_sin(rad);
                    if s == 0.0 || !s.is_finite() {
                        stack[sp - 1] = f64::NAN;
                    } else {
                        let c = clean_cos(rad);
                        stack[sp - 1] = if c == 0.0 { 0.0 } else { c / s };
                    }
                }
                Op::Asin => {
                    let r = stack[sp - 1].asin() * from_rad;
                    stack[sp - 1] = if r.abs() < 1e-14 && stack[sp - 1].abs() > 1e-12 {
                        0.0
                    } else {
                        r
                    };
                }
                Op::Acos => {
                    let r = stack[sp - 1].acos() * from_rad;
                    stack[sp - 1] = if r.abs() < 1e-14 { 0.0 } else { r };
                }
                Op::Atan => {
                    let r = stack[sp - 1].atan() * from_rad;
                    stack[sp - 1] = if r.abs() < 1e-14 && stack[sp - 1].abs() > 1e-12 {
                        0.0
                    } else {
                        r
                    };
                }
                Op::Atan2 => {
                    sp -= 1;
                    let r = stack[sp - 1].atan2(stack[sp]) * from_rad;
                    stack[sp - 1] = if r.abs() < 1e-14 { 0.0 } else { r };
                }
                Op::Sinh => stack[sp - 1] = stack[sp - 1].sinh(),
                Op::Cosh => stack[sp - 1] = stack[sp - 1].cosh(),
                Op::Tanh => stack[sp - 1] = stack[sp - 1].tanh(),
                Op::Asinh => stack[sp - 1] = stack[sp - 1].asinh(),
                Op::Acosh => stack[sp - 1] = stack[sp - 1].acosh(),
                Op::Atanh => stack[sp - 1] = stack[sp - 1].atanh(),
                Op::Exp => stack[sp - 1] = stack[sp - 1].exp(),
                Op::Ln => stack[sp - 1] = stack[sp - 1].ln(),
                Op::Log10 => stack[sp - 1] = stack[sp - 1].log10(),
                Op::Log2 => stack[sp - 1] = stack[sp - 1].log2(),
                Op::LogBase => {
                    sp -= 1;
                    stack[sp - 1] = stack[sp - 1].log(stack[sp]);
                }
                Op::Abs => stack[sp - 1] = stack[sp - 1].abs(),
                Op::Sqrt => stack[sp - 1] = stack[sp - 1].sqrt(),
                Op::Cbrt => stack[sp - 1] = stack[sp - 1].cbrt(),
                Op::Floor => stack[sp - 1] = stack[sp - 1].floor(),
                Op::Ceil => stack[sp - 1] = stack[sp - 1].ceil(),
                Op::Round => stack[sp - 1] = stack[sp - 1].round(),
                Op::Sign => {
                    let v = stack[sp - 1];
                    stack[sp - 1] = if v.is_nan() {
                        f64::NAN
                    } else if v > 0.0 {
                        1.0
                    } else if v < 0.0 {
                        -1.0
                    } else {
                        0.0
                    };
                }
                Op::Min => {
                    sp -= 1;
                    stack[sp - 1] = stack[sp - 1].min(stack[sp]);
                }
                Op::Max => {
                    sp -= 1;
                    stack[sp - 1] = stack[sp - 1].max(stack[sp]);
                }
            }
        }
        if sp == 1 {
            stack[0]
        } else {
            f64::NAN
        }
    }

    #[inline]
    pub fn eval_complex(&self, env: &[Complex64]) -> Complex64 {
        let mut stack = [Complex64::new(0.0, 0.0); STACK_CAP];
        let mut sp: usize = 0;

        for &op in &self.ops {
            match op {
                Op::PushNum(v) => {
                    if sp >= STACK_CAP {
                        return Complex64::new(f64::NAN, f64::NAN);
                    }
                    stack[sp] = Complex64::new(v, 0.0);
                    sp += 1;
                }
                Op::PushImag => {
                    if sp >= STACK_CAP {
                        return Complex64::new(f64::NAN, f64::NAN);
                    }
                    stack[sp] = Complex64::i();
                    sp += 1;
                }
                Op::LoadVar(idx) => {
                    if sp >= STACK_CAP {
                        return Complex64::new(f64::NAN, f64::NAN);
                    }
                    stack[sp] = *env.get(idx as usize).unwrap_or(&Complex64::new(f64::NAN, f64::NAN));
                    sp += 1;
                }
                Op::Neg => stack[sp - 1] = -stack[sp - 1],
                Op::Fact => {
                    let v = stack[sp - 1];
                    stack[sp - 1] = if v.im.abs() < 1e-14 {
                        Complex64::new(factorial_f64(v.re), 0.0)
                    } else {
                        Complex64::new(f64::NAN, f64::NAN)
                    };
                }
                Op::Percent => stack[sp - 1] *= 0.01,
                Op::Add => {
                    sp -= 1;
                    stack[sp - 1] += stack[sp];
                }
                Op::Sub => {
                    sp -= 1;
                    stack[sp - 1] -= stack[sp];
                }
                Op::Mul => {
                    sp -= 1;
                    stack[sp - 1] *= stack[sp];
                }
                Op::Div => {
                    sp -= 1;
                    stack[sp - 1] /= stack[sp];
                }
                Op::Mod => {
                    sp -= 1;
                    stack[sp - 1] = Complex64::new(stack[sp - 1].re % stack[sp].re, 0.0);
                }
                Op::Pow => {
                    sp -= 1;
                    stack[sp - 1] = stack[sp - 1].powc(stack[sp]);
                }
                Op::Sin => stack[sp - 1] = stack[sp - 1].sin(),
                Op::Cos => stack[sp - 1] = stack[sp - 1].cos(),
                Op::Tan => stack[sp - 1] = stack[sp - 1].tan(),
                Op::Csc => stack[sp - 1] = Complex64::new(1.0, 0.0) / stack[sp - 1].sin(),
                Op::Sec => stack[sp - 1] = Complex64::new(1.0, 0.0) / stack[sp - 1].cos(),
                Op::Cot => stack[sp - 1] = Complex64::new(1.0, 0.0) / stack[sp - 1].tan(),
                Op::Asin => stack[sp - 1] = stack[sp - 1].asin(),
                Op::Acos => stack[sp - 1] = stack[sp - 1].acos(),
                Op::Atan => stack[sp - 1] = stack[sp - 1].atan(),
                Op::Atan2 => {
                    sp -= 1;
                    stack[sp - 1] = Complex64::new(stack[sp - 1].re.atan2(stack[sp].re), 0.0);
                }
                Op::Sinh => stack[sp - 1] = stack[sp - 1].sinh(),
                Op::Cosh => stack[sp - 1] = stack[sp - 1].cosh(),
                Op::Tanh => stack[sp - 1] = stack[sp - 1].tanh(),
                Op::Asinh => stack[sp - 1] = stack[sp - 1].asinh(),
                Op::Acosh => stack[sp - 1] = stack[sp - 1].acosh(),
                Op::Atanh => stack[sp - 1] = stack[sp - 1].atanh(),
                Op::Exp => stack[sp - 1] = stack[sp - 1].exp(),
                Op::Ln => stack[sp - 1] = stack[sp - 1].ln(),
                Op::Log10 => stack[sp - 1] = stack[sp - 1].ln() / 10.0_f64.ln(),
                Op::Log2 => stack[sp - 1] = stack[sp - 1].ln() / 2.0_f64.ln(),
                Op::LogBase => {
                    sp -= 1;
                    stack[sp - 1] = stack[sp - 1].ln() / stack[sp].ln();
                }
                Op::Abs => stack[sp - 1] = Complex64::new(stack[sp - 1].norm(), 0.0),
                Op::Sqrt => stack[sp - 1] = stack[sp - 1].sqrt(),
                Op::Cbrt => stack[sp - 1] = stack[sp - 1].powf(1.0 / 3.0),
                Op::Floor => stack[sp - 1] = Complex64::new(stack[sp - 1].re.floor(), stack[sp - 1].im.floor()),
                Op::Ceil => stack[sp - 1] = Complex64::new(stack[sp - 1].re.ceil(), stack[sp - 1].im.ceil()),
                Op::Round => stack[sp - 1] = Complex64::new(stack[sp - 1].re.round(), stack[sp - 1].im.round()),
                Op::Sign => {
                    let v = stack[sp - 1];
                    let n = v.norm();
                    stack[sp - 1] = if n == 0.0 { Complex64::new(0.0, 0.0) } else { v / n };
                }
                Op::Min => {
                    sp -= 1;
                    stack[sp - 1] = Complex64::new(stack[sp - 1].re.min(stack[sp].re), 0.0);
                }
                Op::Max => {
                    sp -= 1;
                    stack[sp - 1] = Complex64::new(stack[sp - 1].re.max(stack[sp].re), 0.0);
                }
            }
        }
        if sp == 1 {
            stack[0]
        } else {
            Complex64::new(f64::NAN, f64::NAN)
        }
    }
}

#[inline]
fn clean_sin(rad: f64) -> f64 {
    let s = rad.sin();
    if rad.abs() > 1e-12 && s.abs() < 1e-14 {
        0.0
    } else {
        s
    }
}

#[inline]
fn clean_cos(rad: f64) -> f64 {
    let c = rad.cos();
    if c.abs() < 1e-14 {
        0.0
    } else {
        c
    }
}

fn gamma_lanczos(z: f64) -> f64 {
    #[allow(clippy::excessive_precision)]
    const P: [f64; 9] = [
        0.999_999_999_999_809_9,
        676.5203681218851,
        -1259.1392167224028,
        771.323_428_777_653_1,
        -176.615_029_162_140_6,
        12.507343278686905,
        -0.13857109526572012,
        9.984_369_578_019_572e-6,
        1.5056327351493116e-7,
    ];
    if z < 0.5 {
        let sin_pz = (PI * z).sin();
        if sin_pz.abs() < 1e-15 {
            return f64::NAN;
        }
        PI / (sin_pz * gamma_lanczos(1.0 - z))
    } else {
        let z = z - 1.0;
        let mut x = P[0];
        for (i, &c) in P.iter().enumerate().skip(1) {
            x += c / (z + i as f64);
        }
        let t = z + 7.5;
        (2.0 * PI).sqrt() * t.powf(z + 0.5) * (-t).exp() * x
    }
}

pub fn factorial_f64(v: f64) -> f64 {
    if !v.is_finite() || v > 170.0 {
        return f64::NAN;
    }
    if v < 0.0 {
        if (v - v.round()).abs() < 1e-12 || v < -170.0 {
            return f64::NAN;
        }
        return gamma_lanczos(v + 1.0);
    }
    if (v - v.round()).abs() < 1e-12 {
        let n = v.round() as u64;
        let mut acc = 1.0_f64;
        for i in 2..=n {
            acc *= i as f64;
        }
        acc
    } else {
        gamma_lanczos(v + 1.0)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_compile_cached_reuses_arc() {
        let expr = "sin(x^2) + cos(2*x) - 0.5";
        let first = CompiledExpr::compile_cached(expr).unwrap();
        let second = CompiledExpr::compile_cached(expr).unwrap();
        assert!(Arc::ptr_eq(&first, &second), "expected cache hit to reuse Arc<CompiledExpr>");
    }

    #[test]
    fn test_lru_cache_eviction_and_promotion() {
        let mut cache = ExprLruCache::new(EXPR_CACHE_CAP);
        let mut arcs = Vec::with_capacity(EXPR_CACHE_CAP);
        for i in 0..EXPR_CACHE_CAP {
            let key = format!("x + {}", i);
            let val = Arc::new(CompiledExpr::compile(&key).unwrap());
            arcs.push((key.clone(), Arc::clone(&val)));
            cache.insert(&key, val);
        }
        assert_eq!(cache.entries.len(), EXPR_CACHE_CAP);

        // Promote entry 0 to MRU so entry 1 becomes LRU
        let hit0 = cache.get("x + 0").expect("entry 0 should be cached");
        assert!(Arc::ptr_eq(&hit0, &arcs[0].1));

        // Insert 65th entry -> should evict entry 1 (not entry 0)
        let extra = Arc::new(CompiledExpr::compile("x + 999").unwrap());
        cache.insert("x + 999", extra);
        assert_eq!(cache.entries.len(), EXPR_CACHE_CAP);
        assert!(cache.get("x + 1").is_none(), "LRU entry 1 should have been evicted");
        assert!(cache.get("x + 0").is_some(), "promoted entry 0 should still be cached");
        assert!(cache.get("x + 999").is_some(), "newly inserted entry should be cached");
    }

    fn eval_real(expr: &str, params: &[(&str, f64)], mode: AngleMode) -> f64 {
        let compiled = CompiledExpr::compile(expr).unwrap();
        let map: HashMap<String, f64> = params.iter().map(|&(k, v)| (k.to_string(), v)).collect();
        let env = compiled.prepare_env(&map);
        compiled.eval_f64_with_angle(&env, mode)
    }

    fn eval_cplx(expr: &str, params: &[(&str, f64)]) -> Complex64 {
        let compiled = CompiledExpr::compile(expr).unwrap();
        let map: HashMap<String, f64> = params.iter().map(|&(k, v)| (k.to_string(), v)).collect();
        let env = compiled.prepare_complex_env(&map);
        compiled.eval_complex(&env)
    }

    #[test]
    fn test_complex_evaluation() {
        let euler = eval_cplx("e^(i*pi) + 1", &[]);
        assert!(euler.norm() < 1e-12, "e^(i*pi)+1 = {:?}", euler);

        let sq = eval_cplx("(1 + i)^2", &[]);
        assert!((sq - Complex64::new(0.0, 2.0)).norm() < 1e-12);

        let sqrt_neg = eval_cplx("sqrt(0 - 1)", &[]);
        assert!((sqrt_neg - Complex64::i()).norm() < 1e-12);
        let sqrt_neg_unary = eval_cplx("sqrt(-1)", &[]);
        assert!((sqrt_neg_unary * sqrt_neg_unary + Complex64::new(1.0, 0.0)).norm() < 1e-12);

        let ln_neg = eval_cplx("ln(0 - 1)", &[]);
        assert!((ln_neg - Complex64::new(0.0, PI)).norm() < 1e-12);

        let mag = eval_cplx("abs(3 + 4i)", &[]);
        assert!((mag.re - 5.0).abs() < 1e-12 && mag.im.abs() < 1e-12);

        // Complex factorial on real value works; non-real returns NaN
        let real_fact = eval_cplx("5!", &[]);
        assert!((real_fact.re - 120.0).abs() < 1e-12 && real_fact.im == 0.0);
        let imag_fact = eval_cplx("i!", &[]);
        assert!(imag_fact.re.is_nan() && imag_fact.im.is_nan());
    }

    #[test]
    fn test_gamma_and_factorial_edge_cases() {
        assert!((factorial_f64(0.0) - 1.0).abs() < 1e-12);
        assert!((factorial_f64(1.0) - 1.0).abs() < 1e-12);
        assert!((factorial_f64(6.0) - 720.0).abs() < 1e-12);

        // Gamma(1.5) = 0.5! = sqrt(pi) / 2
        assert!((factorial_f64(0.5) - 0.5 * PI.sqrt()).abs() < 1e-12);
        // Gamma(0.5) = (-0.5)! = sqrt(pi)
        assert!((factorial_f64(-0.5) - PI.sqrt()).abs() < 1e-12);

        // Overflow / negative integer poles / non-finite
        assert!(factorial_f64(170.0).is_finite());
        assert!(factorial_f64(171.0).is_nan());
        assert!(factorial_f64(-1.0).is_nan());
        assert!(factorial_f64(-5.0).is_nan());
        assert!(factorial_f64(-171.5).is_nan());
        assert!(factorial_f64(f64::NAN).is_nan());
        assert!(factorial_f64(f64::INFINITY).is_nan());
    }

    #[test]
    fn test_angle_modes_and_math_functions() {
        assert!((eval_real("sin(90)", &[], AngleMode::Deg) - 1.0).abs() < 1e-12);
        assert!((eval_real("cos(200)", &[], AngleMode::Grad) + 1.0).abs() < 1e-12);
        assert!(eval_real("tan(90)", &[], AngleMode::Deg).is_nan());
        assert!(eval_real("sec(pi/2)", &[], AngleMode::Rad).is_nan());
        assert!(eval_real("csc(0)", &[], AngleMode::Rad).is_nan());
        assert!(eval_real("cot(0)", &[], AngleMode::Rad).is_nan());

        assert!((eval_real("log(8, 2)", &[], AngleMode::Rad) - 3.0).abs() < 1e-12);
        assert!((eval_real("atan2(1, 1)", &[], AngleMode::Deg) - 45.0).abs() < 1e-12);
        assert!((eval_real("min(x, 2) + max(x, 2)", &[("x", 5.0)], AngleMode::Rad) - 7.0).abs() < 1e-12);
        assert!((eval_real("cbrt(-27)", &[], AngleMode::Rad) + 3.0).abs() < 1e-12);
        assert!((eval_real("sign(-4) + sign(0) + sign(9)", &[], AngleMode::Rad) - 0.0).abs() < 1e-12);
    }

    #[test]
    fn test_compile_rejects_wrong_arity() {
        assert!(CompiledExpr::compile("sin(1, 2)").is_err());
        assert!(CompiledExpr::compile("min(1)").is_err());
        assert!(CompiledExpr::compile("atan2(1)").is_err());
    }
}

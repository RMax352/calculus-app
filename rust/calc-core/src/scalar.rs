use std::collections::HashMap;
use serde::{Deserialize, Serialize};

use crate::vm::{AngleMode, CompiledExpr};

fn default_angle() -> String {
    "rad".to_string()
}

fn default_notation() -> String {
    "normal".to_string()
}

fn default_precision() -> usize {
    10
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Notation {
    Normal,
    Scientific,
    Engineering,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct EvalScalarInput {
    pub expr: String,
    #[serde(default = "default_angle", alias = "angle_mode")]
    pub angle_mode: String,
    #[serde(default = "default_notation")]
    pub notation: String,
    #[serde(default = "default_precision")]
    pub precision: usize,
    #[serde(default)]
    pub params: HashMap<String, f64>,
}

#[derive(Debug, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct EvalScalarOutput {
    pub ok: bool,
    pub value: Option<f64>,
    pub formatted: String,
    pub error: Option<String>,
}

impl EvalScalarOutput {
    fn err(msg: impl Into<String>) -> Self {
        Self {
            ok: false,
            value: None,
            formatted: String::new(),
            error: Some(msg.into()),
        }
    }
}

pub fn parse_angle_mode(s: &str) -> Result<AngleMode, String> {
    let trimmed = s.trim();
    if trimmed.is_empty() {
        return Ok(AngleMode::Rad);
    }
    match trimmed.to_ascii_lowercase().as_str() {
        "rad" | "radian" | "radians" => Ok(AngleMode::Rad),
        "deg" | "degree" | "degrees" => Ok(AngleMode::Deg),
        "grad" | "grads" | "gradian" | "gradians" | "gon" => Ok(AngleMode::Grad),
        _ => Err(format!("Unknown angle mode '{}'", s)),
    }
}

pub fn parse_notation(s: &str) -> Result<Notation, String> {
    let trimmed = s.trim();
    if trimmed.is_empty() {
        return Ok(Notation::Normal);
    }
    match trimmed.to_ascii_lowercase().as_str() {
        "normal" | "norm" | "standard" => Ok(Notation::Normal),
        "scientific" | "sci" => Ok(Notation::Scientific),
        "engineering" | "eng" => Ok(Notation::Engineering),
        _ => Err(format!("Unknown notation '{}'", s)),
    }
}

fn strip_trailing_zeros(s: String) -> String {
    let trimmed = if s.contains('.') {
        s.trim_end_matches('0').trim_end_matches('.')
    } else {
        s.as_str()
    };
    if trimmed == "-0" || trimmed.is_empty() {
        "0".to_string()
    } else {
        trimmed.to_string()
    }
}

fn scale_by_pow10(abs: f64, exp: i32) -> f64 {
    if exp < -300 {
        (abs * 1e300) / 10f64.powi(exp + 300)
    } else {
        abs / 10f64.powi(exp)
    }
}

pub fn format_scientific(v: f64, precision: usize) -> String {
    if !v.is_finite() {
        return String::new();
    }
    if v == 0.0 {
        return "0".to_string();
    }
    let prec = precision.clamp(2, 15).min(14);
    let sign = if v < 0.0 { "-" } else { "" };
    let abs = v.abs();

    let mut exp = abs.log10().floor() as i32;
    let mut mant = scale_by_pow10(abs, exp);
    while mant.is_finite() && mant >= 10.0 {
        mant /= 10.0;
        exp += 1;
    }
    while mant.is_finite() && mant < 1.0 && mant > 0.0 {
        mant *= 10.0;
        exp -= 1;
    }

    let factor = 10f64.powi(prec as i32);
    let mut rounded = (mant * factor).round() / factor;
    if rounded >= 10.0 {
        rounded /= 10.0;
        exp += 1;
    }

    let mant_str = strip_trailing_zeros(format!("{:.*}", prec, rounded));
    format!("{}{}e{}", sign, mant_str, exp)
}

pub fn format_engineering(v: f64, precision: usize) -> String {
    if !v.is_finite() {
        return String::new();
    }
    if v == 0.0 {
        return "0".to_string();
    }
    let prec = precision.clamp(2, 15);
    let sign = if v < 0.0 { "-" } else { "" };
    let abs = v.abs();

    let mut exp = (abs.log10().floor() as i32).div_euclid(3) * 3;
    let mut mant = scale_by_pow10(abs, exp);
    while mant.is_finite() && mant >= 1000.0 {
        mant /= 1000.0;
        exp += 3;
    }
    while mant.is_finite() && mant < 1.0 && mant > 0.0 {
        mant *= 1000.0;
        exp -= 3;
    }

    let int_digits = if mant >= 100.0 {
        3
    } else if mant >= 10.0 {
        2
    } else {
        1
    };
    let dec = prec.min(15usize.saturating_sub(int_digits));
    let factor = 10f64.powi(dec as i32);
    let mut rounded = (mant * factor).round() / factor;
    if rounded >= 1000.0 {
        rounded /= 1000.0;
        exp += 3;
    }

    let mant_str = strip_trailing_zeros(format!("{:.*}", dec, rounded));
    if exp == 0 {
        format!("{}{}", sign, mant_str)
    } else {
        format!("{}{}e{}", sign, mant_str, exp)
    }
}

pub fn format_normal(v: f64, precision: usize) -> String {
    if !v.is_finite() {
        return String::new();
    }
    if v == 0.0 {
        return "0".to_string();
    }
    let prec = precision.clamp(2, 15);
    let abs = v.abs();
    if abs >= 1e12 || abs < 1e-6 {
        return format_scientific(v, prec);
    }

    let int_digits = if abs >= 1.0 {
        (abs.log10().floor() as usize) + 1
    } else {
        0
    };
    let dec = prec.min(15usize.saturating_sub(int_digits));
    let formatted = strip_trailing_zeros(format!("{:.*}", dec, v));
    if formatted == "0" {
        return format_scientific(v, prec);
    }
    formatted
}

pub fn format_scalar(v: f64, notation: Notation, precision: usize) -> String {
    let clean = if v == 0.0 { 0.0 } else { v };
    match notation {
        Notation::Normal => format_normal(clean, precision),
        Notation::Scientific => format_scientific(clean, precision),
        Notation::Engineering => format_engineering(clean, precision),
    }
}

pub fn eval_scalar(input: EvalScalarInput) -> EvalScalarOutput {
    let angle_mode = match parse_angle_mode(&input.angle_mode) {
        Ok(m) => m,
        Err(e) => return EvalScalarOutput::err(e),
    };
    let notation = match parse_notation(&input.notation) {
        Ok(n) => n,
        Err(e) => return EvalScalarOutput::err(e),
    };

    let compiled = match CompiledExpr::compile_cached(&input.expr) {
        Ok(c) => c,
        Err(e) => return EvalScalarOutput::err(e),
    };

    if let Some(missing) = compiled
        .symbols
        .iter()
        .find(|s| !input.params.contains_key(s.as_str()))
    {
        return EvalScalarOutput::err(format!("Undefined symbol '{}'", missing));
    }

    let env = compiled.prepare_env(&input.params);
    let mut val = compiled.eval_f64_with_angle(&env, angle_mode);

    if !val.is_finite() {
        return EvalScalarOutput::err("Undefined (math domain or division by zero)");
    }

    if val == 0.0 {
        val = 0.0; // Normalize -0.0 to +0.0
    }

    let precision = input.precision.clamp(2, 15);
    let formatted = format_scalar(val, notation, precision);

    EvalScalarOutput {
        ok: true,
        value: Some(val),
        formatted,
        error: None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::f64::consts::{E, PI};

    fn eval(expr: &str, angle: &str, notation: &str, precision: usize) -> EvalScalarOutput {
        eval_scalar(EvalScalarInput {
            expr: expr.to_string(),
            angle_mode: angle.to_string(),
            notation: notation.to_string(),
            precision,
            params: HashMap::new(),
        })
    }

    #[test]
    fn test_basic_arithmetic_and_unicode() {
        let r = eval("2 + 3 × 4 − 6 ÷ 2", "rad", "normal", 10);
        assert!(r.ok);
        assert_eq!(r.formatted, "11");
        assert!((r.value.unwrap() - 11.0).abs() < 1e-12);

        let r2 = eval("2×3", "rad", "normal", 10);
        assert_eq!(r2.formatted, "6");

        let r3 = eval("√(16) + √9", "rad", "normal", 10);
        assert!(r3.ok);
        assert_eq!(r3.formatted, "7");
    }

    #[test]
    fn test_constants_pi_e_tau() {
        let r_pi = eval("pi", "rad", "normal", 4);
        assert_eq!(r_pi.formatted, "3.1416");

        let r_pi_uni = eval("π", "rad", "normal", 2);
        assert_eq!(r_pi_uni.formatted, "3.14");

        let r_e = eval("e", "rad", "normal", 5);
        assert_eq!(r_e.formatted, "2.71828");
        assert!((r_e.value.unwrap() - E).abs() < 1e-12);

        let r_tau = eval("τ", "rad", "normal", 4);
        assert!((r_tau.value.unwrap() - 2.0 * PI).abs() < 1e-12);
    }

    #[test]
    fn test_angle_modes_trig_and_inverse() {
        // DEG
        assert_eq!(eval("sin(30)", "DEG", "normal", 10).formatted, "0.5");
        assert_eq!(eval("sin(180)", "deg", "normal", 10).formatted, "0");
        assert_eq!(eval("cos(90)", "deg", "normal", 10).formatted, "0");
        assert_eq!(eval("cos(60)", "deg", "normal", 10).formatted, "0.5");
        assert_eq!(eval("tan(45)", "deg", "normal", 10).formatted, "1");
        assert_eq!(eval("cot(90)", "deg", "normal", 10).formatted, "0");
        assert!(!eval("tan(90)", "deg", "normal", 10).ok);
        assert!(!eval("sec(90)", "deg", "normal", 10).ok);
        assert!(!eval("csc(180)", "deg", "normal", 10).ok);

        assert_eq!(eval("asin(0.5)", "deg", "normal", 10).formatted, "30");
        assert_eq!(eval("acos(0.5)", "deg", "normal", 10).formatted, "60");
        assert_eq!(eval("atan(1)", "deg", "normal", 10).formatted, "45");
        assert_eq!(eval("arcsin(1)", "deg", "normal", 10).formatted, "90");

        // GRAD
        assert_eq!(eval("sin(100)", "GRAD", "normal", 10).formatted, "1");
        assert_eq!(eval("sin(200)", "grad", "normal", 10).formatted, "0");
        assert_eq!(eval("cos(100)", "grad", "normal", 10).formatted, "0");
        assert_eq!(eval("tan(50)", "grad", "normal", 10).formatted, "1");
        assert!(!eval("tan(100)", "grad", "normal", 10).ok);
        assert_eq!(eval("asin(1)", "grad", "normal", 10).formatted, "100");
        assert_eq!(eval("acos(0)", "grad", "normal", 10).formatted, "100");
        assert_eq!(eval("atan(1)", "grad", "normal", 10).formatted, "50");

        // RAD
        assert_eq!(eval("sin(pi)", "rad", "normal", 10).formatted, "0");
        assert_eq!(eval("cos(pi/2)", "rad", "normal", 10).formatted, "0");
        assert!(!eval("tan(pi/2)", "rad", "normal", 10).ok);
        let rad_asin = eval("asin(1)", "rad", "normal", 4);
        assert_eq!(rad_asin.formatted, "1.5708");
    }

    #[test]
    fn test_factorial_precedence_and_gamma() {
        assert_eq!(eval("0!", "rad", "normal", 10).formatted, "1");
        assert_eq!(eval("5!", "rad", "normal", 10).formatted, "120");
        assert_eq!(eval("-5!", "rad", "normal", 10).formatted, "-120");
        assert_eq!(eval("2*3!", "rad", "normal", 10).formatted, "12");
        assert_eq!(eval("(2+3)!", "rad", "normal", 10).formatted, "120");
        assert_eq!(eval("3!^2", "rad", "normal", 10).formatted, "36");
        assert_eq!(eval("2^3!", "rad", "normal", 10).formatted, "64");

        // Non-integer gamma: (0.5)! = sqrt(pi) / 2
        let half_fact = eval("0.5!", "rad", "normal", 10);
        assert!(half_fact.ok);
        assert!((half_fact.value.unwrap() - 0.5 * PI.sqrt()).abs() < 1e-12);

        // Large integer 170! is finite, 171! and (-1)! are undefined/NaN
        assert!(eval("170!", "rad", "scientific", 4).ok);
        assert!(!eval("171!", "rad", "normal", 10).ok);
        assert!(!eval("(-1)!", "rad", "normal", 10).ok);
    }

    #[test]
    fn test_percent_postfix_vs_modulo() {
        assert_eq!(eval("50%", "rad", "normal", 10).formatted, "0.5");
        assert_eq!(eval("50% + 10", "rad", "normal", 10).formatted, "10.5");
        assert_eq!(eval("200 * 15%", "rad", "normal", 10).formatted, "30");
        assert_eq!(eval("50% - 1", "rad", "normal", 10).formatted, "-0.5");
        assert_eq!(eval("sin(50%)", "rad", "normal", 6).formatted, "0.479426");
        assert_eq!(eval("100%%", "rad", "normal", 10).formatted, "0.01");

        // Binary modulo preserved
        assert_eq!(eval("10 % 3", "rad", "normal", 10).formatted, "1");
        assert_eq!(eval("10 % (3)", "rad", "normal", 10).formatted, "1");
        assert_eq!(eval("17%5", "rad", "normal", 10).formatted, "2");
    }

    #[test]
    fn test_notation_and_precision_bounds() {
        // Normal notation strips trailing zeros & snaps -0.0
        assert_eq!(eval("14.00", "rad", "normal", 10).formatted, "14");
        assert_eq!(eval("0.5000", "rad", "normal", 10).formatted, "0.5");
        assert_eq!(eval("-0", "rad", "normal", 10).formatted, "0");
        assert_eq!(eval("0.1 + 0.2", "rad", "normal", 15).formatted, "0.3");

        // Precision clamping 2..=15
        assert_eq!(eval("1/3", "rad", "normal", 0).formatted, "0.33");
        assert_eq!(eval("1/3", "rad", "normal", 2).formatted, "0.33");
        assert_eq!(eval("1/3", "rad", "normal", 15).formatted, "0.333333333333333");
        assert_eq!(eval("1/3", "rad", "normal", 99).formatted, "0.333333333333333");

        // Scientific
        assert_eq!(eval("123400", "rad", "scientific", 10).formatted, "1.234e5");
        assert_eq!(eval("0.00025", "rad", "scientific", 10).formatted, "2.5e-4");
        assert_eq!(eval("-9.999", "rad", "scientific", 2).formatted, "-1e1");

        // Engineering
        assert_eq!(eval("12000", "rad", "engineering", 10).formatted, "12e3");
        assert_eq!(eval("1200", "rad", "engineering", 10).formatted, "1.2e3");
        assert_eq!(eval("0.0005", "rad", "engineering", 10).formatted, "500e-6");
        assert_eq!(eval("42", "rad", "engineering", 10).formatted, "42");

        // Normal auto-switches to scientific for very large / very small numbers
        assert_eq!(eval("1e13", "rad", "normal", 10).formatted, "1e13");
        assert_eq!(eval("1e-7", "rad", "normal", 10).formatted, "1e-7");
    }

    #[test]
    fn test_subnormal_formatting_all_notations() {
        for notation in ["normal", "scientific", "engineering"] {
            let r_min = eval("5e-324", "rad", notation, 4);
            assert!(r_min.ok, "5e-324 failed in {}", notation);
            assert_eq!(r_min.formatted, "4.9407e-324");

            let r_neg = eval("-5e-324", "rad", notation, 4);
            assert!(r_neg.ok, "-5e-324 failed in {}", notation);
            assert_eq!(r_neg.formatted, "-4.9407e-324");

            let r_half = eval("1e-323 / 2", "rad", notation, 4);
            assert!(r_half.ok, "1e-323/2 failed in {}", notation);
            assert_eq!(r_half.formatted, "4.9407e-324");
        }

        // 1e-323 (exp -324) and 1e-322 across all three notations
        assert_eq!(eval("1e-323", "rad", "normal", 4).formatted, "9.8813e-324");
        assert_eq!(eval("1e-323", "rad", "scientific", 4).formatted, "9.8813e-324");
        assert_eq!(eval("1e-323", "rad", "engineering", 4).formatted, "9.8813e-324");
        assert_eq!(eval("1e-322", "rad", "normal", 4).formatted, "9.8813e-323");
        assert_eq!(eval("1e-322", "rad", "scientific", 4).formatted, "9.8813e-323");
        assert_eq!(eval("1e-322", "rad", "engineering", 4).formatted, "98.8131e-324");

        // Rounding carry across 9.999... in the subnormal range
        assert_eq!(eval("9.9999e-321", "rad", "scientific", 2).formatted, "1e-320");
        assert_eq!(eval("9.9999e-321", "rad", "normal", 2).formatted, "1e-320");
        assert_eq!(eval("9.9999999e-319", "rad", "engineering", 2).formatted, "1e-318");
    }

    #[test]
    fn test_eval_scalar_propagates_depth_and_stack_errors() {
        // Deep nesting returns parse error rather than aborting
        let deep_parens = format!("{}1{}", "(".repeat(200), ")".repeat(200));
        let r_deep = eval(&deep_parens, "rad", "normal", 10);
        assert!(!r_deep.ok);
        let deep_err = r_deep.error.unwrap_or_default();
        assert!(
            deep_err.contains("depth"),
            "expected nesting depth error, got: {}",
            deep_err
        );

        // VM stack overflow past STACK_CAP=64 returns explicit compile error, not math domain error
        let mut deep_rhs = "1".to_string();
        for _ in 0..64 {
            deep_rhs = format!("1+({})", deep_rhs);
        }
        let r_stack = eval(&deep_rhs, "rad", "normal", 10);
        assert!(!r_stack.ok);
        let stack_err = r_stack.error.unwrap_or_default();
        assert!(
            stack_err.contains("stack"),
            "expected VM stack capacity error, got: {}",
            stack_err
        );
        assert!(!stack_err.contains("math domain"));
    }

    #[test]
    fn test_params_and_error_cases() {
        let mut params = HashMap::new();
        params.insert("a".to_string(), 3.0);
        let r = eval_scalar(EvalScalarInput {
            expr: "2*a + 1".to_string(),
            angle_mode: "rad".to_string(),
            notation: "normal".to_string(),
            precision: 10,
            params,
        });
        assert!(r.ok);
        assert_eq!(r.formatted, "7");

        // Division by zero, invalid syntax, empty, undefined var
        assert!(!eval("1/0", "rad", "normal", 10).ok);
        assert!(!eval("", "rad", "normal", 10).ok);
        assert!(!eval("2+*3", "rad", "normal", 10).ok);
        assert!(!eval("x + 1", "rad", "normal", 10).ok);
        assert!(!eval("sqrt(-1)", "rad", "normal", 10).ok);
        assert!(!eval("1", "bogus", "normal", 10).ok);
        assert!(!eval("1", "rad", "bogus", 10).ok);
    }

    #[test]
    fn test_dispatch_camel_and_snake_case() {
        let p1 = r#"{"expr":"2+3*4","angleMode":"DEG","notation":"normal","precision":10}"#;
        let out1: serde_json::Value = serde_json::from_str(&crate::dispatch("evalScalar", p1)).unwrap();
        assert_eq!(out1["ok"], true);
        assert_eq!(out1["formatted"], "14");

        let p2 = r#"{"expr":"sin(30)","angle_mode":"deg","notation":"normal","precision":4}"#;
        let out2: serde_json::Value = serde_json::from_str(&crate::dispatch("eval_scalar", p2)).unwrap();
        assert_eq!(out2["ok"], true);
        assert_eq!(out2["formatted"], "0.5");
    }
}

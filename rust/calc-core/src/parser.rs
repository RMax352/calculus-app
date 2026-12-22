use std::fmt;

#[derive(Debug, Clone, PartialEq)]
pub enum Expr {
    Num(f64),
    Const(ConstKind),
    Var(String),
    Neg(Box<Expr>),
    Fact(Box<Expr>),
    Percent(Box<Expr>),
    BinOp(BinOp, Box<Expr>, Box<Expr>),
    Call(String, Vec<Expr>),
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ConstKind {
    Pi,
    E,
    Tau,
    I,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BinOp {
    Add,
    Sub,
    Mul,
    Div,
    Mod,
    Pow,
}

#[derive(Debug, Clone, PartialEq)]
enum Token {
    Num(f64),
    Ident(String),
    Plus,
    Minus,
    Star,
    Slash,
    Percent,
    Bang,
    Caret,
    LParen,
    RParen,
    Comma,
    Bar, // '|' for |x|
    Sqrt,
    Eof,
}

#[derive(Debug, Clone)]
pub struct ParseError {
    pub message: String,
    pub pos: usize,
}

impl fmt::Display for ParseError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "Parse error at {}: {}", self.pos, self.message)
    }
}

impl std::error::Error for ParseError {}

struct Lexer<'a> {
    src: &'a [u8],
    pos: usize,
}

impl<'a> Lexer<'a> {
    fn new(input: &'a str) -> Self {
        Self {
            src: input.as_bytes(),
            pos: 0,
        }
    }

    fn skip_ws(&mut self) {
        while self.pos < self.src.len() && self.src[self.pos].is_ascii_whitespace() {
            self.pos += 1;
        }
    }

    fn tokenize(&mut self) -> Result<Vec<(Token, usize)>, ParseError> {
        let mut tokens = Vec::new();
        loop {
            self.skip_ws();
            let start = self.pos;
            if self.pos >= self.src.len() {
                tokens.push((Token::Eof, start));
                break;
            }
            let b = self.src[self.pos];
            if b.is_ascii_digit() || (b == b'.' && self.pos + 1 < self.src.len() && self.src[self.pos + 1].is_ascii_digit()) {
                let mut end = self.pos;
                let mut seen_dot = false;
                while end < self.src.len() {
                    let c = self.src[end];
                    if c.is_ascii_digit() {
                        end += 1;
                    } else if c == b'.' && !seen_dot {
                        seen_dot = true;
                        end += 1;
                    } else {
                        break;
                    }
                }
                // Scientific notation e.g. 1e-5, 2.5E+3 (only if followed by digit or +/- digit)
                if end < self.src.len() && (self.src[end] == b'e' || self.src[end] == b'E') {
                    let next = end + 1;
                    let has_exp = if next < self.src.len() && (self.src[next] == b'+' || self.src[next] == b'-') {
                        next + 1 < self.src.len() && self.src[next + 1].is_ascii_digit()
                    } else {
                        next < self.src.len() && self.src[next].is_ascii_digit()
                    };
                    if has_exp {
                        end += 1;
                        if self.src[end] == b'+' || self.src[end] == b'-' {
                            end += 1;
                        }
                        while end < self.src.len() && self.src[end].is_ascii_digit() {
                            end += 1;
                        }
                    }
                }
                let s = std::str::from_utf8(&self.src[start..end]).unwrap();
                let val: f64 = s.parse().map_err(|_| ParseError {
                    message: format!("Invalid number '{}'", s),
                    pos: start,
                })?;
                self.pos = end;
                tokens.push((Token::Num(val), start));
            } else if b.is_ascii_alphabetic() || b == b'_' {
                let mut end = self.pos + 1;
                while end < self.src.len() && (self.src[end].is_ascii_alphanumeric() || self.src[end] == b'_') {
                    end += 1;
                }
                let ident = std::str::from_utf8(&self.src[start..end]).unwrap().to_string();
                self.pos = end;
                tokens.push((Token::Ident(ident), start));
            } else {
                // Handle Unicode math symbols if passed directly (π, θ, ·, ×, −, ÷)
                if !b.is_ascii() {
                    let rest = std::str::from_utf8(&self.src[self.pos..]).map_err(|_| ParseError {
                        message: "Invalid UTF-8".to_string(),
                        pos: start,
                    })?;
                    if let Some(ch) = rest.chars().next() {
                        self.pos += ch.len_utf8();
                        match ch {
                            'π' => tokens.push((Token::Ident("pi".to_string()), start)),
                            'τ' => tokens.push((Token::Ident("tau".to_string()), start)),
                            'θ' => tokens.push((Token::Ident("theta".to_string()), start)),
                            '·' | '×' => tokens.push((Token::Star, start)),
                            '−' => tokens.push((Token::Minus, start)),
                            '÷' => tokens.push((Token::Slash, start)),
                            '√' => tokens.push((Token::Sqrt, start)),
                            _ => {
                                return Err(ParseError {
                                    message: format!("Unexpected character '{}'", ch),
                                    pos: start,
                                });
                            }
                        }
                        continue;
                    }
                }
                self.pos += 1;
                let tok = match b {
                    b'+' => Token::Plus,
                    b'-' => Token::Minus,
                    b'*' => Token::Star,
                    b'/' => Token::Slash,
                    b'%' => Token::Percent,
                    b'!' => Token::Bang,
                    b'^' => Token::Caret,
                    b'(' => Token::LParen,
                    b')' => Token::RParen,
                    b',' => Token::Comma,
                    b'|' => Token::Bar,
                    _ => {
                        return Err(ParseError {
                            message: format!("Unexpected character '{}'", b as char),
                            pos: start,
                        });
                    }
                };
                tokens.push((tok, start));
            }
        }
        Ok(tokens)
    }
}

fn is_known_func(name: &str) -> bool {
    matches!(
        name.to_ascii_lowercase().as_str(),
        "sin" | "cos" | "tan" | "csc" | "sec" | "cot"
            | "asin" | "arcsin" | "acos" | "arccos" | "atan" | "arctan" | "atan2"
            | "sinh" | "cosh" | "tanh" | "asinh" | "arcsinh" | "acosh" | "arccosh" | "atanh" | "arctanh"
            | "exp" | "ln" | "log" | "log10" | "log2"
            | "abs" | "sqrt" | "cbrt" | "floor" | "ceil" | "round" | "sign" | "sgn"
            | "min" | "max" | "mod"
    )
}

fn parse_const(name: &str) -> Option<ConstKind> {
    match name {
        "pi" | "PI" | "Pi" => Some(ConstKind::Pi),
        "e" => Some(ConstKind::E),
        "tau" | "TAU" => Some(ConstKind::Tau),
        "i" => Some(ConstKind::I),
        _ => None,
    }
}

const MAX_PARSE_DEPTH: usize = 128;

struct Parser {
    tokens: Vec<(Token, usize)>,
    idx: usize,
    depth: usize,
}

impl Parser {
    fn new(tokens: Vec<(Token, usize)>) -> Self {
        Self {
            tokens,
            idx: 0,
            depth: 0,
        }
    }

    fn with_depth<T>(
        &mut self,
        f: impl FnOnce(&mut Self) -> Result<T, ParseError>,
    ) -> Result<T, ParseError> {
        if self.depth >= MAX_PARSE_DEPTH {
            return Err(ParseError {
                message: format!(
                    "Expression nesting exceeds maximum depth of {}",
                    MAX_PARSE_DEPTH
                ),
                pos: self.peek_pos(),
            });
        }
        self.depth += 1;
        let res = f(self);
        self.depth -= 1;
        res
    }

    fn peek(&self) -> &Token {
        &self.tokens[self.idx].0
    }

    fn peek_pos(&self) -> usize {
        self.tokens[self.idx].1
    }

    fn next(&mut self) -> Token {
        let tok = self.tokens[self.idx].0.clone();
        if self.idx + 1 < self.tokens.len() {
            self.idx += 1;
        }
        tok
    }

    /// Returns true if the next token can start an implicit multiplication factor
    /// after an atom (Num, RParen, Var/Const, Call).
    fn can_start_implicit_mul(&self) -> bool {
        matches!(
            self.peek(),
            Token::Num(_) | Token::Ident(_) | Token::LParen | Token::Sqrt
        )
    }

    fn parse_expr(&mut self) -> Result<Expr, ParseError> {
        self.with_depth(|p| p.parse_add_sub())
    }

    fn parse_add_sub(&mut self) -> Result<Expr, ParseError> {
        let mut lhs = self.parse_mul_div()?;
        loop {
            match self.peek() {
                Token::Plus => {
                    self.next();
                    let rhs = self.parse_mul_div()?;
                    lhs = Expr::BinOp(BinOp::Add, Box::new(lhs), Box::new(rhs));
                }
                Token::Minus => {
                    self.next();
                    let rhs = self.parse_mul_div()?;
                    lhs = Expr::BinOp(BinOp::Sub, Box::new(lhs), Box::new(rhs));
                }
                _ => break,
            }
        }
        Ok(lhs)
    }

    fn parse_mul_div(&mut self) -> Result<Expr, ParseError> {
        let mut lhs = self.parse_unary()?;
        loop {
            match self.peek() {
                Token::Star => {
                    self.next();
                    let rhs = self.parse_unary()?;
                    lhs = Expr::BinOp(BinOp::Mul, Box::new(lhs), Box::new(rhs));
                }
                Token::Slash => {
                    self.next();
                    let rhs = self.parse_unary()?;
                    lhs = Expr::BinOp(BinOp::Div, Box::new(lhs), Box::new(rhs));
                }
                Token::Percent => {
                    self.next();
                    let rhs = self.parse_unary()?;
                    lhs = Expr::BinOp(BinOp::Mod, Box::new(lhs), Box::new(rhs));
                }
                _ if self.can_start_implicit_mul() => {
                    let rhs = self.parse_unary()?;
                    lhs = Expr::BinOp(BinOp::Mul, Box::new(lhs), Box::new(rhs));
                }
                _ => break,
            }
        }
        Ok(lhs)
    }

    fn parse_unary(&mut self) -> Result<Expr, ParseError> {
        match self.peek() {
            Token::Plus => {
                self.next();
                self.with_depth(|p| p.parse_unary())
            }
            Token::Minus => {
                self.next();
                let inner = self.with_depth(|p| p.parse_unary())?;
                Ok(Expr::Neg(Box::new(inner)))
            }
            _ => self.parse_power(),
        }
    }

    fn parse_power(&mut self) -> Result<Expr, ParseError> {
        let base = self.parse_postfix()?;
        if matches!(self.peek(), Token::Caret) {
            self.next();
            let exp = self.with_depth(|p| p.parse_unary())?;
            Ok(Expr::BinOp(BinOp::Pow, Box::new(base), Box::new(exp)))
        } else {
            Ok(base)
        }
    }

    fn parse_postfix(&mut self) -> Result<Expr, ParseError> {
        let mut expr = self.parse_primary()?;
        loop {
            match self.peek() {
                Token::Bang => {
                    self.next();
                    expr = Expr::Fact(Box::new(expr));
                }
                Token::Percent => {
                    let next_after = self
                        .tokens
                        .get(self.idx + 1)
                        .map(|(t, _)| t)
                        .unwrap_or(&Token::Eof);
                    if matches!(
                        next_after,
                        Token::Eof
                            | Token::Plus
                            | Token::Minus
                            | Token::Star
                            | Token::Slash
                            | Token::Caret
                            | Token::RParen
                            | Token::Comma
                            | Token::Bang
                            | Token::Percent
                    ) {
                        self.next();
                        expr = Expr::Percent(Box::new(expr));
                    } else {
                        break;
                    }
                }
                _ => break,
            }
        }
        Ok(expr)
    }

    fn parse_primary(&mut self) -> Result<Expr, ParseError> {
        let pos = self.peek_pos();
        match self.next() {
            Token::Num(v) => Ok(Expr::Num(v)),
            Token::LParen => {
                let inner = self.parse_expr()?;
                match self.next() {
                    Token::RParen => Ok(inner),
                    _ => Err(ParseError {
                        message: "Expected ')'".to_string(),
                        pos: self.peek_pos(),
                    }),
                }
            }
            Token::Bar => {
                let inner = self.parse_expr()?;
                match self.next() {
                    Token::Bar => Ok(Expr::Call("abs".to_string(), vec![inner])),
                    _ => Err(ParseError {
                        message: "Expected closing '|'".to_string(),
                        pos: self.peek_pos(),
                    }),
                }
            }
            Token::Sqrt => {
                if matches!(self.peek(), Token::LParen) {
                    self.next();
                    let inner = self.parse_expr()?;
                    match self.next() {
                        Token::RParen => Ok(Expr::Call("sqrt".to_string(), vec![inner])),
                        _ => Err(ParseError {
                            message: "Expected ')' after '√('".to_string(),
                            pos: self.peek_pos(),
                        }),
                    }
                } else {
                    let inner = self.with_depth(|p| p.parse_primary())?;
                    Ok(Expr::Call("sqrt".to_string(), vec![inner]))
                }
            }
            Token::Ident(name) => {
                if matches!(self.peek(), Token::LParen) && is_known_func(&name) {
                    self.next(); // consume '('
                    let mut args = Vec::new();
                    if !matches!(self.peek(), Token::RParen) {
                        args.push(self.parse_expr()?);
                        while matches!(self.peek(), Token::Comma) {
                            self.next();
                            args.push(self.parse_expr()?);
                        }
                    }
                    if !matches!(self.next(), Token::RParen) {
                        return Err(ParseError {
                            message: format!("Expected ')' after arguments to '{}'", name),
                            pos: self.peek_pos(),
                        });
                    }
                    Ok(Expr::Call(name.to_ascii_lowercase(), args))
                } else if matches!(self.peek(), Token::Caret) && is_known_func(&name) {
                    // Support sin^2(x)
                    self.next(); // consume '^'
                    let exp = self.with_depth(|p| p.parse_unary())?;
                    if !matches!(self.peek(), Token::LParen) {
                        return Err(ParseError {
                            message: format!("Expected '(' after '{name}^...'"),
                            pos: self.peek_pos(),
                        });
                    }
                    self.next();
                    let mut args = Vec::new();
                    args.push(self.parse_expr()?);
                    while matches!(self.peek(), Token::Comma) {
                        self.next();
                        args.push(self.parse_expr()?);
                    }
                    if !matches!(self.next(), Token::RParen) {
                        return Err(ParseError {
                            message: format!("Expected ')' after '{}'", name),
                            pos: self.peek_pos(),
                        });
                    }
                    let call = Expr::Call(name.to_ascii_lowercase(), args);
                    Ok(Expr::BinOp(BinOp::Pow, Box::new(call), Box::new(exp)))
                } else if let Some(c) = parse_const(&name) {
                    Ok(Expr::Const(c))
                } else {
                    Ok(Expr::Var(name))
                }
            }
            tok => Err(ParseError {
                message: format!("Unexpected token {:?}", tok),
                pos,
            }),
        }
    }
}

pub fn parse(input: &str) -> Result<Expr, ParseError> {
    let trimmed = input.trim();
    if trimmed.is_empty() {
        return Err(ParseError {
            message: "Empty expression".to_string(),
            pos: 0,
        });
    }
    let mut lexer = Lexer::new(trimmed);
    let tokens = lexer.tokenize()?;
    let mut parser = Parser::new(tokens);
    let expr = parser.parse_expr()?;
    if !matches!(parser.peek(), Token::Eof) {
        return Err(ParseError {
            message: format!("Unexpected trailing token {:?}", parser.peek()),
            pos: parser.peek_pos(),
        });
    }
    Ok(expr)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_implicit_multiplication_and_unicode() {
        let ast = parse("2x").unwrap();
        assert_eq!(
            ast,
            Expr::BinOp(
                BinOp::Mul,
                Box::new(Expr::Num(2.0)),
                Box::new(Expr::Var("x".into()))
            )
        );

        let ast2 = parse("3sin(x)").unwrap();
        assert_eq!(
            ast2,
            Expr::BinOp(
                BinOp::Mul,
                Box::new(Expr::Num(3.0)),
                Box::new(Expr::Call("sin".into(), vec![Expr::Var("x".into())]))
            )
        );

        let ast3 = parse("(x+1)(x-1)").unwrap();
        assert!(matches!(ast3, Expr::BinOp(BinOp::Mul, _, _)));

        let ast4 = parse("2π·θ").unwrap();
        assert!(matches!(ast4, Expr::BinOp(BinOp::Mul, _, _)));

        let ast5 = parse("√(x+1)").unwrap();
        assert!(matches!(ast5, Expr::Call(ref name, _) if name == "sqrt"));
    }

    #[test]
    fn test_precedence_power_postfix_and_abs() {
        // Power is right-associative: 2^3^2 == 2^(3^2)
        let pow = parse("2^3^2").unwrap();
        assert_eq!(
            pow,
            Expr::BinOp(
                BinOp::Pow,
                Box::new(Expr::Num(2.0)),
                Box::new(Expr::BinOp(
                    BinOp::Pow,
                    Box::new(Expr::Num(3.0)),
                    Box::new(Expr::Num(2.0)),
                ))
            )
        );

        // sin^2(x) parses as (sin(x))^2
        let sin2 = parse("sin^2(x)").unwrap();
        assert_eq!(
            sin2,
            Expr::BinOp(
                BinOp::Pow,
                Box::new(Expr::Call("sin".into(), vec![Expr::Var("x".into())])),
                Box::new(Expr::Num(2.0)),
            )
        );

        // |x| parses as abs(x)
        let abs_ast = parse("|x - 1|").unwrap();
        assert!(matches!(abs_ast, Expr::Call(ref name, ref args) if name == "abs" && args.len() == 1));

        // Postfix % vs binary modulo %
        assert!(matches!(parse("50%").unwrap(), Expr::Percent(_)));
        assert!(matches!(parse("10 % 3").unwrap(), Expr::BinOp(BinOp::Mod, _, _)));

        // Scientific notation
        assert_eq!(parse("2.5e-3").unwrap(), Expr::Num(2.5e-3));
    }

    #[test]
    fn test_syntax_errors() {
        assert!(parse("").is_err());
        assert!(parse("   ").is_err());
        assert!(parse("(1 + 2").is_err());
        assert!(parse("|x + 1").is_err());
        assert!(parse("2 + * 3").is_err());
        assert!(parse("1 @ 2").is_err());
        assert!(parse("sin^2 x").is_err());
        assert!(parse("1 + 2)").is_err());
    }

    #[test]
    fn test_recursion_depth_limits() {
        // Moderate nesting still parses cleanly
        let ok_parens = format!("{}1{}", "(".repeat(32), ")".repeat(32));
        assert!(parse(&ok_parens).is_ok());

        // Deep parentheses
        let deep_parens = format!("{}1{}", "(".repeat(500), ")".repeat(500));
        let err = parse(&deep_parens).unwrap_err();
        assert!(err.message.contains("depth"), "unexpected error: {}", err);

        // Right-associative chains without parentheses
        let deep_neg = format!("{}1", "-".repeat(500));
        assert!(parse(&deep_neg).unwrap_err().message.contains("depth"));

        let deep_plus = format!("{}1", "+".repeat(500));
        assert!(parse(&deep_plus).unwrap_err().message.contains("depth"));

        let deep_pow = format!("{}2", "2^".repeat(500));
        assert!(parse(&deep_pow).unwrap_err().message.contains("depth"));

        let deep_sqrt = format!("{}1", "√".repeat(500));
        assert!(parse(&deep_sqrt).unwrap_err().message.contains("depth"));

        // Nested function calls and abs bars
        let deep_sin = format!("{}1{}", "sin(".repeat(500), ")".repeat(500));
        assert!(parse(&deep_sin).unwrap_err().message.contains("depth"));

        let deep_abs = format!("{}1{}", "|".repeat(500), "|".repeat(500));
        assert!(parse(&deep_abs).unwrap_err().message.contains("depth"));
    }
}

package com.ahmed.calculus.core.expr

/**
 * Shared registry of recognized mathematical function names used by both
 * [ExprBuffer] and Graph expression helpers so function calls parse consistently
 * as [MathNode.Func] nodes across Calculator, History, Library, and Graph.
 */
object MathFunctionRegistry {
    val KNOWN_FUNCS: Set<String> = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "asin", "arcsin", "acos", "arccos", "atan", "arctan", "atan2",
        "sinh", "cosh", "tanh", "asinh", "arcsinh", "acosh", "arccosh", "atanh", "arctanh",
        "exp", "ln", "log", "log10", "log2",
        "abs", "sqrt", "cbrt", "floor", "ceil", "round", "sign", "sgn",
        "min", "max", "mod"
    )
}

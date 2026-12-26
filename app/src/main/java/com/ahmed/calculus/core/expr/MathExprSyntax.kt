package com.ahmed.calculus.core.expr

/**
 * Shared lexical and syntax helpers used across [ExprBuffer],
 * `HandoffSanitizer`, and `GraphExprHelper` so Unicode math normalization
 * and top-level calculus command parsing stay strictly consistent.
 */
object MathExprSyntax {

    /**
     * Normalizes common Unicode math operators, dashes (including en-dash U+2013
     * and em-dash U+2014), and Greek constants into canonical ASCII tokens.
     */
    fun normalizeUnicodeMath(raw: String): String = raw.trim()
        .replace('×', '*')
        .replace('·', '*')
        .replace('−', '-')
        .replace('–', '-')
        .replace('—', '-')
        .replace('÷', '/')
        .replace("π", "pi")
        .replace("τ", "tau")
        .replace("θ", "theta")

    /**
     * Matches top-level derivative phrases: `d/dx (body)` or `d/dx body`.
     * Groups: 1 = variable, 2 = parenthesized body, 3 = unparenthesized body.
     */
    val DERIVATIVE_CMD_REGEX: Regex = Regex(
        """^\s*d\s*/\s*d([a-zA-Z])\s*(?:\((.+)\)|(.+))\s*$""",
        RegexOption.DOT_MATCHES_ALL
    )

    /**
     * Matches top-level definite integral phrases: `integral from a to b [of] body dx`.
     * Groups: 1 = lower bound, 2 = upper bound, 3 = integrand, 4 = variable.
     */
    val DEFINITE_INTEGRAL_CMD_REGEX: Regex = Regex(
        """^\s*integral\s+from\s+(.+?)\s+to\s+(.+?)\s+(?:of\s+)?(.+?)\s*d([a-zA-Z])\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /**
     * Matches top-level indefinite integral phrases: `integral body dx`.
     * Groups: 1 = integrand, 2 = variable.
     */
    val INDEFINITE_INTEGRAL_CMD_REGEX: Regex = Regex(
        """^\s*integral\s+(.+?)\s*d([a-zA-Z])\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /**
     * Matches top-level limit phrases: `lim x -> a body` or `lim x → a body`.
     * Groups: 1 = variable, 2 = target, 3 = body.
     */
    val LIMIT_CMD_REGEX: Regex = Regex(
        """^\s*lim\s+([a-zA-Z])\s*(?:->|→)\s*(\S+)\s+(.+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /**
     * Matches top-level summation phrases: `sum n from a to b of body`.
     * Groups: 1 = variable, 2 = lower bound, 3 = upper bound, 4 = body.
     */
    val SUM_CMD_REGEX: Regex = Regex(
        """^\s*sum\s+([a-zA-Z])\s+from\s+(.+?)\s+to\s+(.+?)\s+of\s+(.+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    /**
     * Matches top-level symbolic command phrases: `factor|expand|ilaplace|laplace|det|inv|simplify|solve body`.
     * Groups: 1 = command name, 2 = body.
     */
    val SYMBOLIC_CMD_REGEX: Regex = Regex(
        """^\s*(factor|expand|ilaplace|laplace|det|inv|simplify|solve)\s+(.+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
}

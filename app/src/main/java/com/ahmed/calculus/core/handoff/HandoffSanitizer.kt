package com.ahmed.calculus.core.handoff

import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.ui.screens.graph.GraphExprHelper

/**
 * Centralized expression sanitization and validation for cross-screen handoffs
 * (Calculator, Tools, Library -> Graph and Calculator).
 */
object HandoffSanitizer {

    private const val MAX_EXPR_LENGTH = 160

    private val GRAPH_KNOWN_WORDS = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "asin", "arcsin", "acos", "arccos", "atan", "arctan", "atan2",
        "sinh", "cosh", "tanh", "asinh", "arcsinh", "acosh", "arccosh", "atanh", "arctanh",
        "exp", "ln", "log", "log10", "log2",
        "abs", "sqrt", "cbrt", "floor", "ceil", "round", "sign", "sgn",
        "min", "max", "mod",
        "pi", "tau", "theta", "e"
    )

    private val EXPR_BUFFER_FUNCS = setOf(
        "sin", "cos", "tan", "csc", "sec", "cot",
        "asin", "arcsin", "acos", "arccos", "atan", "arctan",
        "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
        "ln", "log", "sqrt", "abs", "exp", "cbrt"
    )

    private val EXPR_BUFFER_CONSTS = setOf("pi", "e", "oo", "inf", "ans")

    private val EXPR_BUFFER_GREEK = setOf(
        "theta", "phi", "rho", "alpha", "beta", "gamma", "omega", "lambda", "mu", "sigma", "tau"
    )

    private val IDENT_REGEX = Regex("""[A-Za-z][A-Za-z0-9_]*""")
    private val VAR_X_REGEX = Regex("""(?<![A-Za-z0-9_])x(?![A-Za-z0-9_])""")
    private val VAR_Y_REGEX = Regex("""(?<![A-Za-z0-9_])y(?![A-Za-z0-9_])""")
    private val VAR_Z_REGEX = Regex("""(?<![A-Za-z0-9_])z(?![A-Za-z0-9_])""")
    private val VAR_S_REGEX = Regex("""(?<![A-Za-z0-9_])s(?![A-Za-z0-9_])""")
    private val VAR_IMAG_REGEX = Regex("""(?<![A-Za-z0-9_])[iI](?![A-Za-z0-9_])""")
    private val ODE_CONST_REGEX = Regex("""(?<![A-Za-z0-9_])[Cc](?:_?\d+)?(?![A-Za-z0-9_])""")
    private val UPPERCASE_C_REGEX = Regex("""(?<![A-Za-z0-9_])C(?:\d+)?(?![A-Za-z0-9_])""")

    // Symbolic command prefixes that wrap a plottable expression
    private val STRIPPABLE_CMD_PREFIX_REGEX = Regex(
        """^\s*(?:factor|expand|simplify|solve)\s+(.+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val NON_GRAPHABLE_CMD_PREFIX_REGEX = Regex(
        """^\s*(?:lim|sum|laplace|ilaplace|det|inv)\b.*""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val DERIVATIVE_EXPR_REGEX = Regex(
        """^\s*d\s*/\s*d[a-zA-Z]\s*(?:\((.+)\)|(.+))\s*$""",
        RegexOption.DOT_MATCHES_ALL
    )
    private val DEFINITE_INTEGRAL_REGEX = Regex(
        """^\s*integral\s+from\s+(.+?)\s+to\s+(.+?)\s+(?:of\s+)?(.+?)\s*d([a-zA-Z])\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val INDEFINITE_INTEGRAL_REGEX = Regex(
        """^\s*integral\s+(.+?)\s*d([a-zA-Z])\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    // Leading function / output wrappers: "f(x) = ...", "f(x) ≈ ...", "y(x) = ...", "y = ...", "z = ..."
    private val FUNC_LABEL_PREFIX_REGEX = Regex(
        """^\s*[a-zA-Z]\s*\(\s*x\s*\)\s*[=≈]\s*"""
    )
    private val Y_EQ_PREFIX_REGEX = Regex(
        """^\s*y\s*[=≈]\s*""",
        RegexOption.IGNORE_CASE
    )
    private val Z_EQ_PREFIX_REGEX = Regex(
        """^\s*z\s*[=≈]\s*""",
        RegexOption.IGNORE_CASE
    )

    // ExprBuffer top-level command patterns (mirrors ExprBuffer.setExpression)
    private val CALC_DERIV_REGEX = Regex(
        """^\s*d\s*/\s*d([a-zA-Z])\s*(?:\((.+)\)|(.+))\s*$""",
        RegexOption.DOT_MATCHES_ALL
    )
    private val CALC_DEF_INT_REGEX = Regex(
        """^\s*integral\s+from\s+(.+?)\s+to\s+(.+?)\s+(?:of\s+)?(.+?)\s*d([a-zA-Z])\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val CALC_INDEF_INT_REGEX = Regex(
        """^\s*integral\s+(.+?)\s*d([a-zA-Z])\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val CALC_LIM_REGEX = Regex(
        """^\s*lim\s+([a-zA-Z])\s*(?:->|→)\s*(\S+)\s+(.+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val CALC_SUM_REGEX = Regex(
        """^\s*sum\s+([a-zA-Z])\s+from\s+(.+?)\s+to\s+(.+?)\s+of\s+(.+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val CALC_CMD_REGEX = Regex(
        """^\s*(factor|expand|ilaplace|laplace|det|inv|simplify|solve)\s+(.+)\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    // Disallowed characters in any math expression destined for Graph
    private val GRAPH_DISALLOWED_CHARS_REGEX = Regex(
        """[⚠?؟،؛:;|\n\r\[\]{}_°✓∅∪∞∄±∇∂∫Σ≈→⇒←]"""
    )

    // Disallowed characters in any math expression destined for ExprBuffer
    private val CALC_DISALLOWED_CHARS_REGEX = Regex(
        """[⚠?؟،؛:;|\n\r{}_°✓∅∪∄±∇∂∫Σ≈⇒←]"""
    )

    // Space-separated unit suffix after a number (e.g. "100 C", "10 MPa", "9.81 m/s")
    private val NUMBER_SPACE_LETTER_REGEX = Regex("""\d\s+[A-Za-z]""")

    // Two adjacent space-separated words without an operator between them (e.g. "at angle", "no transform")
    private val WORD_SPACE_WORD_REGEX = Regex("""[A-Za-z0-9_]\s+[A-Za-z]""")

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

    fun containsVarX(expr: String): Boolean = VAR_X_REGEX.containsMatchIn(normalizeUnicodeMath(expr))

    fun containsVarY(expr: String): Boolean = VAR_Y_REGEX.containsMatchIn(normalizeUnicodeMath(expr))

    fun containsVarZ(expr: String): Boolean = VAR_Z_REGEX.containsMatchIn(normalizeUnicodeMath(expr))

    fun containsVarS(expr: String): Boolean = VAR_S_REGEX.containsMatchIn(normalizeUnicodeMath(expr))

    /**
     * Infers a typed [GraphHandoffPayload] for Calculator commands and results.
     * Strips symbolic prefixes (`factor`, `expand`, `simplify`, `solve`, `d/dx`, `integral`)
     * and converts 1D `x`-only equations (`x^2-5*x+6=0`) into plottable 2D expressions.
     */
    fun inferCalculatorGraphPayload(cmd: String, res: SympyResult?): GraphHandoffPayload? {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty()) return null

        // Derivative wrapper: d/dx (body)
        DERIVATIVE_EXPR_REGEX.matchEntire(trimmed)?.let { m ->
            val body = (m.groupValues[1].ifEmpty { m.groupValues[2] }).trim()
            return sanitizeGraphPayload(body, allowConstant = false)
        }

        // Definite integral wrapper: integral from a to b [of] body dx
        DEFINITE_INTEGRAL_REGEX.matchEntire(trimmed)?.let { m ->
            val lo = normalizeUnicodeMath(m.groupValues[1])
            val hi = normalizeUnicodeMath(m.groupValues[2])
            val body = m.groupValues[3].trim()
            val bounds = if (GraphExprHelper.resolveDomainBounds(lo, hi) != null) {
                GraphIntegralBounds(lo, hi)
            } else {
                null
            }
            return sanitizeGraphPayload(body, allowConstant = false, integralBounds = bounds)
        }

        // Indefinite integral wrapper: integral body dx
        INDEFINITE_INTEGRAL_REGEX.matchEntire(trimmed)?.let { m ->
            val body = m.groupValues[1].trim()
            return sanitizeGraphPayload(body, allowConstant = false)
        }

        // Reject lim / sum / laplace / ilaplace / det / inv direct command plotting
        if (NON_GRAPHABLE_CMD_PREFIX_REGEX.matches(trimmed)) {
            return null
        }

        // Strip symbolic command prefixes such as factor / expand / simplify / solve
        val candidateFromCmd = STRIPPABLE_CMD_PREFIX_REGEX.matchEntire(trimmed)
            ?.groupValues?.get(1)?.trim()
            ?: trimmed

        sanitizeGraphPayload(candidateFromCmd, allowConstant = false)?.let { return it }

        // Fallback to symbolic result when command itself was scalar/non-x (e.g., result is "2*x")
        val resultText = res?.takeIf { it.ok && !it.error }?.result?.trim().orEmpty()
        if (resultText.isNotEmpty() && resultText.length < 80 && !resultText.contains('=')) {
            return sanitizeGraphPayload(resultText, allowConstant = false)
        }
        return null
    }

    /**
     * Convenience wrapper returning the primary plottable expression string for Calculator state & history.
     */
    fun inferGraphableExpr(cmd: String, res: SympyResult?): String? =
        inferCalculatorGraphPayload(cmd, res)?.primaryExpression

    /**
     * Sanitizes a single raw expression into a typed [GraphHandoffPayload], automatically
     * selecting [GraphHandoffMode.TWO_D], [GraphHandoffMode.IMPLICIT], or [GraphHandoffMode.THREE_D].
     */
    fun sanitizeGraphPayload(
        raw: String,
        allowConstant: Boolean = false,
        preferredMode: GraphHandoffMode? = null,
        integralBounds: GraphIntegralBounds? = null,
        rejectOdeConstants: Boolean = true
    ): GraphHandoffPayload? {
        var s = normalizeUnicodeMath(raw)
        if (s.isEmpty() || s.length > MAX_EXPR_LENGTH) return null

        // Strip command prefixes if someone passes a raw stored command (e.g., legacy history item)
        if (NON_GRAPHABLE_CMD_PREFIX_REGEX.matches(s)) return null
        DERIVATIVE_EXPR_REGEX.matchEntire(s)?.let { m ->
            s = (m.groupValues[1].ifEmpty { m.groupValues[2] }).trim()
        }
        DEFINITE_INTEGRAL_REGEX.matchEntire(s)?.let { m ->
            s = m.groupValues[3].trim()
        }
        INDEFINITE_INTEGRAL_REGEX.matchEntire(s)?.let { m ->
            s = m.groupValues[1].trim()
        }
        STRIPPABLE_CMD_PREFIX_REGEX.matchEntire(s)?.let { m ->
            s = m.groupValues[1].trim()
        }

        // Strip leading "f(x) =", "f(x) ≈", "y =", "y ≈", or "z ="
        var hadZPrefix = false
        when {
            FUNC_LABEL_PREFIX_REGEX.containsMatchIn(s) -> {
                s = s.replaceFirst(FUNC_LABEL_PREFIX_REGEX, "").trim()
            }
            Y_EQ_PREFIX_REGEX.containsMatchIn(s) -> {
                val rhs = s.replaceFirst(Y_EQ_PREFIX_REGEX, "").trim()
                if (!containsVarY(rhs)) {
                    s = rhs
                }
            }
            Z_EQ_PREFIX_REGEX.containsMatchIn(s) -> {
                val rhs = s.replaceFirst(Z_EQ_PREFIX_REGEX, "").trim()
                if (!containsVarZ(rhs)) {
                    s = rhs
                    hadZPrefix = true
                }
            }
        }

        if (s.isEmpty() || s.length > MAX_EXPR_LENGTH) return null
        if (!passesGraphLexicalRules(s, rejectOdeConstants)) return null

        val eqCount = s.count { it == '=' }
        if (eqCount > 1) return null

        val hasX = containsVarX(s)
        val hasY = containsVarY(s)
        val hasZ = containsVarZ(s)
        if (hasZ) return null

        // Determine mode and final expression
        if (eqCount == 1) {
            val eqIdx = s.indexOf('=')
            val lhs = s.substring(0, eqIdx).trim()
            val rhs = s.substring(eqIdx + 1).trim()
            if (lhs.isEmpty() || rhs.isEmpty()) return null
            if (!hasBalancedDelimiters(lhs) || !hasBalancedDelimiters(rhs)) return null

            return if (hasY) {
                // True 2-variable implicit equation (e.g. x^2 + y^2 = 9)
                if (preferredMode == GraphHandoffMode.TWO_D || preferredMode == GraphHandoffMode.THREE_D) {
                    return null
                }
                GraphHandoffPayload(
                    mode = GraphHandoffMode.IMPLICIT,
                    curves = listOf(GraphCurvePayload(expression = "$lhs = $rhs"))
                )
            } else if (hasX) {
                // 1D x-only equation (e.g. x^2-5*x+6=0) -> convert to plottable 2D curve
                val converted = convert1dEquationToExpr(lhs, rhs)
                GraphHandoffPayload(
                    mode = GraphHandoffMode.TWO_D,
                    curves = listOf(GraphCurvePayload(expression = converted, integralBounds = integralBounds))
                )
            } else {
                null
            }
        }

        // No '=' present
        if (hasX && hasY) {
            if (preferredMode == GraphHandoffMode.TWO_D) return null
            val mode = preferredMode ?: GraphHandoffMode.THREE_D
            return GraphHandoffPayload(
                mode = mode,
                curves = listOf(GraphCurvePayload(expression = s))
            )
        }

        if (hadZPrefix && (hasX || hasY)) {
            return GraphHandoffPayload(
                mode = GraphHandoffMode.THREE_D,
                curves = listOf(GraphCurvePayload(expression = s))
            )
        }

        if (hasY && !hasX) {
            // Single y expression without '=' is ambiguous for 2D y=f(x)
            return if (preferredMode == GraphHandoffMode.THREE_D) {
                GraphHandoffPayload(
                    mode = GraphHandoffMode.THREE_D,
                    curves = listOf(GraphCurvePayload(expression = s))
                )
            } else {
                null
            }
        }

        if (!hasX && !allowConstant) {
            return null
        }

        val targetMode = preferredMode ?: GraphHandoffMode.TWO_D
        val bounds = if (targetMode == GraphHandoffMode.TWO_D) integralBounds else null
        return GraphHandoffPayload(
            mode = targetMode,
            curves = listOf(GraphCurvePayload(expression = s, integralBounds = bounds))
        )
    }

    /**
     * Sanitizes a single 2D curve expression (for composing multi-curve 2D handoffs
     * such as Taylor/Fourier or Tangent/Area).
     */
    fun sanitize2dCurve(
        raw: String,
        allowConstant: Boolean = false,
        integralBounds: GraphIntegralBounds? = null
    ): GraphCurvePayload? {
        val payload = sanitizeGraphPayload(
            raw = raw,
            allowConstant = allowConstant,
            preferredMode = GraphHandoffMode.TWO_D,
            integralBounds = integralBounds
        ) ?: return null
        if (payload.mode != GraphHandoffMode.TWO_D) return null
        return payload.curves.firstOrNull()
    }

    /**
     * Builds a multi-curve 2D [GraphHandoffPayload], deduplicating identical curve expressions
     * while preserving order.
     */
    fun buildMultiCurve2dPayload(curves: List<GraphCurvePayload?>): GraphHandoffPayload? {
        val cleaned = curves.filterNotNull().distinctBy { it.expression.replace(" ", "") }
        if (cleaned.isEmpty()) return null
        return GraphHandoffPayload(mode = GraphHandoffMode.TWO_D, curves = cleaned)
    }

    /**
     * Validates a candidate expression against `ExprBuffer` lexical rules before sending
     * it to Calculator via [CalculatorHandoffPayload].
     *
     * Rejects prose, unit-annotated numbers (`100 C`, `1450 psi`), multi-value assignments
     * (`R_A = 5, R_B = 5`), subscripts (`M_max`), and any unknown multi-letter word that
     * `ExprBuffer.parseIntoSlot` would shred into single-letter variable chains.
     */
    fun sanitizeCalcPayload(raw: String): CalculatorHandoffPayload? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_EXPR_LENGTH) return null
        if (CALC_DISALLOWED_CHARS_REGEX.containsMatchIn(trimmed)) return null
        if (hasNonMathUnicodeLetters(trimmed)) return null

        // Check top-level ExprBuffer command phrases first
        CALC_DERIV_REGEX.matchEntire(trimmed)?.let { m ->
            val body = (m.groupValues[2].ifEmpty { m.groupValues[3] }).trim()
            return if (isValidExprBufferSlot(body)) CalculatorHandoffPayload(trimmed) else null
        }
        CALC_DEF_INT_REGEX.matchEntire(trimmed)?.let { m ->
            val lo = m.groupValues[1].trim()
            val hi = m.groupValues[2].trim()
            val body = m.groupValues[3].trim()
            return if (isValidExprBufferSlot(lo) && isValidExprBufferSlot(hi) && isValidExprBufferSlot(body)) {
                CalculatorHandoffPayload(trimmed)
            } else {
                null
            }
        }
        CALC_INDEF_INT_REGEX.matchEntire(trimmed)?.let { m ->
            val body = m.groupValues[1].trim()
            return if (isValidExprBufferSlot(body)) CalculatorHandoffPayload(trimmed) else null
        }
        CALC_LIM_REGEX.matchEntire(trimmed)?.let { m ->
            val target = m.groupValues[2].trim()
            val body = m.groupValues[3].trim()
            return if (isValidExprBufferSlot(target) && isValidExprBufferSlot(body)) {
                CalculatorHandoffPayload(trimmed)
            } else {
                null
            }
        }
        CALC_SUM_REGEX.matchEntire(trimmed)?.let { m ->
            val lo = m.groupValues[2].trim()
            val hi = m.groupValues[3].trim()
            val body = m.groupValues[4].trim()
            return if (isValidExprBufferSlot(lo) && isValidExprBufferSlot(hi) && isValidExprBufferSlot(body)) {
                CalculatorHandoffPayload(trimmed)
            } else {
                null
            }
        }
        CALC_CMD_REGEX.matchEntire(trimmed)?.let { m ->
            val body = m.groupValues[2].trim()
            return if (isValidExprBufferSlot(body)) CalculatorHandoffPayload(trimmed) else null
        }

        return if (isValidExprBufferSlot(trimmed)) {
            CalculatorHandoffPayload(trimmed)
        } else {
            null
        }
    }

    private fun convert1dEquationToExpr(lhs: String, rhs: String): String {
        val normRhs = rhs.replace(" ", "")
        val normLhs = lhs.replace(" ", "")
        return when {
            normRhs == "0" || normRhs == "0.0" -> lhs
            normLhs == "0" || normLhs == "0.0" -> rhs
            else -> "($lhs)-($rhs)"
        }
    }

    private fun passesGraphLexicalRules(s: String, rejectOdeConstants: Boolean): Boolean {
        if (GRAPH_DISALLOWED_CHARS_REGEX.containsMatchIn(s)) return false
        if (hasNonMathUnicodeLetters(s)) return false
        if (!hasBalancedDelimiters(s)) return false
        if (hasTopLevelComma(s)) return false
        if (NUMBER_SPACE_LETTER_REGEX.containsMatchIn(s)) return false
        if (WORD_SPACE_WORD_REGEX.containsMatchIn(s)) return false

        // Reject s-domain (Laplace) and complex imaginary unit i/I
        if (VAR_S_REGEX.containsMatchIn(s)) return false
        if (VAR_IMAG_REGEX.containsMatchIn(s)) return false

        // Reject ODE integration constants (C1, C2, C_1, uppercase C)
        if (rejectOdeConstants && (UPPERCASE_C_REGEX.containsMatchIn(s) || ODE_CONST_REGEX.containsMatchIn(s) && s.contains(Regex("""(?<![A-Za-z0-9_])[Cc]\d+(?![A-Za-z0-9_])""")))) {
            return false
        }

        // Check every character is a valid Graph math character
        for (ch in s) {
            val valid = ch.isLetterOrDigit() || ch.isWhitespace() ||
                ch in "+-*/^().,="
            if (!valid) return false
        }

        // Validate every identifier token
        var hasMathAtom = s.any { it.isDigit() }
        for (m in IDENT_REGEX.findAll(s)) {
            val word = m.value
            val lower = word.lowercase()
            if (word.length > 1) {
                if (lower !in GRAPH_KNOWN_WORDS) return false
                // Functions (other than constants pi/tau/theta/e) must be followed by '('
                if (lower !in setOf("pi", "tau", "theta", "e")) {
                    val nextIdx = m.range.last + 1
                    val nextNonSpace = s.indexOfFirstFrom(nextIdx) { !it.isWhitespace() }
                    if (nextNonSpace == -1 || s[nextNonSpace] != '(') return false
                }
                hasMathAtom = true
            } else {
                // Reject identifiers with digits or underscores, standalone s, i, I, O (big-O), and uppercase C
                if (word.any { it.isDigit() || it == '_' }) return false
                if (lower == "s" || lower == "i" || word == "O") return false
                if (rejectOdeConstants && word == "C") return false
                hasMathAtom = true
            }
        }
        return hasMathAtom
    }

    private fun isValidExprBufferSlot(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty() || s.length > MAX_EXPR_LENGTH) return false
        if (CALC_DISALLOWED_CHARS_REGEX.containsMatchIn(s)) return false
        if (hasNonMathUnicodeLetters(s)) return false
        if (!hasBalancedDelimiters(s)) return false

        // Reject multiple '=' assignments (e.g. "R_A = 5, R_B = 5", "s = 10, v = 20")
        if (s.count { it == '=' } > 1) return false

        // Reject top-level comma with '=' (multi-value prose/assignments)
        if (hasTopLevelComma(s) && s.contains('=')) return false

        // Reject unit-annotated numbers ("100 C", "10 MPa") and prose phrases ("at angle")
        if (NUMBER_SPACE_LETTER_REGEX.containsMatchIn(s)) return false
        if (WORD_SPACE_WORD_REGEX.containsMatchIn(s)) return false

        // Ensure every character is accepted by ExprBuffer.parseIntoSlot
        for (ch in s) {
            val allowed = ch.isLetterOrDigit() || ch.isWhitespace() ||
                ch in "+-−*×·/÷^=,!%'′()[]π∞θ√."
            if (!allowed) return false
        }

        var hasAtom = s.any { it.isDigit() || it == 'π' || it == '∞' || it == 'θ' }
        val normalized = normalizeUnicodeMath(s)
        for (m in IDENT_REGEX.findAll(normalized)) {
            val word = m.value
            val lower = word.lowercase()
            // ExprBuffer shreds any identifier with digits or underscores (e.g. R_A, M_max, C1)
            if (word.any { it.isDigit() || it == '_' }) return false
            if (word.length > 1) {
                val nextIdx = m.range.last + 1
                val isFuncCall = nextIdx < normalized.length && normalized[nextIdx] == '('
                val validMulti = when {
                    isFuncCall && lower in EXPR_BUFFER_FUNCS -> true
                    !isFuncCall && (lower in EXPR_BUFFER_CONSTS || lower in EXPR_BUFFER_GREEK) -> true
                    else -> false
                }
                if (!validMulti) return false
            }
            hasAtom = true
        }
        return hasAtom
    }

    private fun hasNonMathUnicodeLetters(s: String): Boolean {
        for (ch in s) {
            if (ch.isLetter() && ch !in 'a'..'z' && ch !in 'A'..'Z' && ch != 'π' && ch != 'τ' && ch != 'θ') {
                return true
            }
        }
        return false
    }

    private fun hasBalancedDelimiters(s: String): Boolean {
        val stack = ArrayDeque<Char>()
        for (ch in s) {
            when (ch) {
                '(', '[' -> stack.addLast(ch)
                ')' -> if (stack.isEmpty() || stack.removeLast() != '(') return false
                ']' -> if (stack.isEmpty() || stack.removeLast() != '[') return false
            }
        }
        return stack.isEmpty()
    }

    private fun hasTopLevelComma(s: String): Boolean {
        var depth = 0
        for (ch in s) {
            when (ch) {
                '(', '[' -> depth++
                ')', ']' -> if (depth > 0) depth--
                ',' -> if (depth == 0) return true
            }
        }
        return false
    }

    private inline fun String.indexOfFirstFrom(startIndex: Int, predicate: (Char) -> Boolean): Int {
        for (idx in startIndex until length) {
            if (predicate(this[idx])) return idx
        }
        return -1
    }
}

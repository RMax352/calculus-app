package com.ahmed.calculus.core.i18n

import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.MathNode
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.expr.Slot

/**
 * Pure-Kotlin deterministic mathematical speech formatter for TalkBack accessibility
 * in Brazilian Portuguese (pt-BR) and English (en).
 *
 * Translates both [ExprBuffer] AST nodes and rendered LaTeX strings into natural spoken math,
 * stripping cursor markup (`\fgcolor{...}{\vert}`) and converting `\square` placeholders
 * into localized empty-field text.
 */
object MathSpeechFormatter {

    private val CURSOR_MARKUP_REGEX = Regex("""\\(?:fgcolor|color)\{[^}]*\}\{\\vert\}""")
    private val FGCOLOR_WRAPPER_REGEX = Regex("""\\(?:fgcolor|color)\{[^}]*\}\{([^{}]*)\}""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun fromSlot(slot: Slot, isPortuguese: Boolean, isRoot: Boolean = true): String {
        if (slot.nodes.isEmpty()) {
            return if (isRoot) emptyExpression(isPortuguese) else emptyField(isPortuguese)
        }
        val parts = mutableListOf<String>()
        var i = 0
        while (i < slot.nodes.size) {
            val node = slot.nodes[i]
            if (node is MathNode.Digit) {
                val numBuf = StringBuilder()
                while (i < slot.nodes.size && slot.nodes[i] is MathNode.Digit) {
                    val ch = (slot.nodes[i] as MathNode.Digit).ch
                    numBuf.append(if (ch == '.' && isPortuguese) ',' else ch)
                    i++
                }
                parts.add(numBuf.toString())
                continue
            }
            val spoken = nodeToSpeech(node, isPortuguese)
            if (spoken.isNotBlank()) {
                parts.add(spoken)
            }
            i++
        }
        return normalizeSpacing(parts.joinToString(" "))
    }

    fun fromLatex(tex: String, isPortuguese: Boolean): String {
        if (tex.isBlank()) return ""
        val hadCursor = CURSOR_MARKUP_REGEX.containsMatchIn(tex)
        var cleaned = CURSOR_MARKUP_REGEX.replace(tex, "")
        // Unwrap any remaining \fgcolor{hex}{content} wrappers
        var prev: String
        do {
            prev = cleaned
            cleaned = FGCOLOR_WRAPPER_REGEX.replace(cleaned, "$1")
        } while (cleaned != prev)

        cleaned = cleaned
            .replace("\\displaystyle", "")
            .replace("\\textstyle", "")
            .trim()

        if (cleaned.isEmpty()) {
            return if (hadCursor) emptyExpression(isPortuguese) else ""
        }

        val parser = LatexSpeechParser(cleaned, isPortuguese)
        val rawSpoken = parser.parseAll()
        return normalizeSpacing(rawSpoken)
    }

    private fun nodeToSpeech(node: MathNode, isPt: Boolean): String = when (node) {
        is MathNode.Digit -> if (node.ch == '.' && isPt) "," else node.ch.toString()
        is MathNode.Var -> speakVar(node.name, isPt)
        is MathNode.Const -> when (node.symbol) {
            ConstKind.PI -> "pi"
            ConstKind.E -> "e"
            ConstKind.INF -> if (isPt) "infinito" else "infinity"
            ConstKind.ANS -> if (isPt) "resposta anterior" else "previous answer"
        }
        is MathNode.Op -> when (node.kind) {
            OpKind.ADD -> if (isPt) "mais" else "plus"
            OpKind.SUB -> if (isPt) "menos" else "minus"
            OpKind.MUL -> if (isPt) "vezes" else "times"
            OpKind.DIV -> if (isPt) "dividido por" else "divided by"
            OpKind.POW -> if (isPt) "elevado a" else "to the power of"
            OpKind.EQ -> if (isPt) "igual a" else "equals"
            OpKind.COMMA -> ","
            OpKind.FACT -> if (isPt) "fatorial" else "factorial"
            OpKind.PERCENT -> if (isPt) "por cento" else "percent"
            OpKind.PRIME -> if (isPt) "linha" else "prime"
        }
        is MathNode.Paren -> if (node.open) {
            if (isPt) "abre parênteses" else "open parenthesis"
        } else {
            if (isPt) "fecha parênteses" else "close parenthesis"
        }
        is MathNode.Bracket -> if (node.open) {
            if (isPt) "abre colchetes" else "open bracket"
        } else {
            if (isPt) "fecha colchetes" else "close bracket"
        }
        is MathNode.Command -> {
            val body = fromSlot(node.body, isPt, isRoot = false)
            val cmd = speakCommandName(node.name, isPt)
            if (body.isBlank()) cmd else "$cmd $body"
        }
        is MathNode.Func -> {
            val arg = fromSlot(node.arg, isPt, isRoot = false)
            speakFunc(node.name, arg, isPt)
        }
        is MathNode.Frac -> {
            val n = fromSlot(node.num, isPt, isRoot = false)
            val d = fromSlot(node.den, isPt, isRoot = false)
            if (isPt) "$n sobre $d" else "$n over $d"
        }
        is MathNode.Pow -> {
            val base = fromSlot(node.base, isPt, isRoot = false)
            val exp = fromSlot(node.exp, isPt, isRoot = false)
            speakPower(base, exp, isPt)
        }
        is MathNode.Sqrt -> {
            val rad = fromSlot(node.radicand, isPt, isRoot = false)
            val idx = node.index?.let { fromSlot(it, isPt, isRoot = false) }
            speakRoot(idx, rad, isPt)
        }
        is MathNode.LogBase -> {
            val base = fromSlot(node.base, isPt, isRoot = false)
            val arg = fromSlot(node.arg, isPt, isRoot = false)
            if (isPt) "logaritmo na base $base de $arg" else "log base $base of $arg"
        }
        is MathNode.Deriv -> {
            val body = fromSlot(node.body, isPt, isRoot = false)
            val v = speakVar(node.variable, isPt)
            if (isPt) "derivada em relação a $v de $body" else "derivative with respect to $v of $body"
        }
        is MathNode.Integral -> {
            val body = fromSlot(node.body, isPt, isRoot = false)
            val v = speakVar(node.variable, isPt)
            if (node.lower != null && node.upper != null) {
                val lo = fromSlot(node.lower, isPt, isRoot = false)
                val hi = fromSlot(node.upper, isPt, isRoot = false)
                if (isPt) "integral de $lo até $hi de $body em d $v"
                else "integral from $lo to $hi of $body d $v"
            } else {
                if (isPt) "integral de $body em d $v"
                else "integral of $body d $v"
            }
        }
        is MathNode.Limit -> {
            val target = fromSlot(node.target, isPt, isRoot = false)
            val body = fromSlot(node.body, isPt, isRoot = false)
            val v = speakVar(node.variable, isPt)
            if (isPt) "limite quando $v tende a $target de $body"
            else "limit as $v approaches $target of $body"
        }
        is MathNode.Sum -> {
            val lo = fromSlot(node.lower, isPt, isRoot = false)
            val hi = fromSlot(node.upper, isPt, isRoot = false)
            val body = fromSlot(node.body, isPt, isRoot = false)
            val v = speakVar(node.variable, isPt)
            if (isPt) "somatório de $v igual a $lo até $hi de $body"
            else "sum from $v equals $lo to $hi of $body"
        }
    }

    private fun emptyField(isPt: Boolean): String = if (isPt) "campo vazio" else "empty field"

    private fun emptyExpression(isPt: Boolean): String =
        if (isPt) "expressão vazia" else "empty expression"

    private fun speakVar(name: String, isPt: Boolean): String = when (name.lowercase()) {
        "theta" -> if (isPt) "teta" else "theta"
        "phi" -> if (isPt) "fi" else "phi"
        "alpha" -> if (isPt) "alfa" else "alpha"
        "beta" -> "beta"
        "gamma" -> if (isPt) "gama" else "gamma"
        "omega" -> if (isPt) "ômega" else "omega"
        "lambda" -> "lambda"
        "mu" -> if (isPt) "mi" else "mu"
        "sigma" -> "sigma"
        "tau" -> "tau"
        "delta" -> "delta"
        "epsilon" -> if (isPt) "épsilon" else "epsilon"
        else -> name
    }

    private fun speakCommandName(name: String, isPt: Boolean): String = when (name.lowercase()) {
        "solve" -> if (isPt) "resolver" else "solve"
        "factor" -> if (isPt) "fatorar" else "factor"
        "expand" -> if (isPt) "expandir" else "expand"
        "simplify" -> if (isPt) "simplificar" else "simplify"
        "diff" -> if (isPt) "derivar" else "differentiate"
        "integrate" -> if (isPt) "integrar" else "integrate"
        "limit" -> if (isPt) "limite" else "limit"
        "series" -> if (isPt) "série" else "series"
        "ode" -> if (isPt) "equação diferencial" else "differential equation"
        "laplace" -> if (isPt) "transformada de Laplace" else "Laplace transform"
        "ilaplace" -> if (isPt) "transformada inversa de Laplace" else "inverse Laplace transform"
        "det" -> if (isPt) "determinante" else "determinant"
        "inv" -> if (isPt) "inversa" else "inverse"
        else -> name
    }

    private fun speakFunc(name: String, arg: String, isPt: Boolean): String {
        val fnName = speakFuncName(name, isPt)
        return if (arg.isBlank()) {
            fnName
        } else {
            if (isPt) "$fnName de $arg" else "$fnName of $arg"
        }
    }

    private fun speakFuncName(name: String, isPt: Boolean): String = when (name.lowercase()) {
        "sin" -> if (isPt) "seno" else "sine"
        "cos" -> if (isPt) "cosseno" else "cosine"
        "tan" -> if (isPt) "tangente" else "tangent"
        "asin", "arcsin" -> if (isPt) "arco seno" else "arcsine"
        "acos", "arccos" -> if (isPt) "arco cosseno" else "arccosine"
        "atan", "arctan" -> if (isPt) "arco tangente" else "arctangent"
        "sinh" -> if (isPt) "seno hiperbólico" else "hyperbolic sine"
        "cosh" -> if (isPt) "cosseno hiperbólico" else "hyperbolic cosine"
        "tanh" -> if (isPt) "tangente hiperbólica" else "hyperbolic tangent"
        "asinh", "arcsinh" -> if (isPt) "arco seno hiperbólico" else "inverse hyperbolic sine"
        "acosh", "arccosh" -> if (isPt) "arco cosseno hiperbólico" else "inverse hyperbolic cosine"
        "atanh", "arctanh" -> if (isPt) "arco tangente hiperbólica" else "inverse hyperbolic tangent"
        "ln" -> if (isPt) "logaritmo natural" else "natural log"
        "log" -> if (isPt) "logaritmo" else "log"
        "log2" -> if (isPt) "logaritmo na base 2" else "log base 2"
        "log10" -> if (isPt) "logaritmo na base 10" else "log base 10"
        "abs" -> if (isPt) "valor absoluto" else "absolute value"
        "exp" -> if (isPt) "exponencial" else "exponential"
        "sqrt" -> if (isPt) "raiz quadrada" else "square root"
        "cbrt" -> if (isPt) "raiz cúbica" else "cube root"
        "sec" -> if (isPt) "secante" else "secant"
        "csc" -> if (isPt) "cossecante" else "cosecant"
        "cot" -> if (isPt) "cotangente" else "cotangent"
        else -> name
    }

    private fun speakPower(base: String, exp: String, isPt: Boolean): String {
        val cleanExp = exp.trim()
        return when (cleanExp) {
            "2" -> if (isPt) "$base ao quadrado" else "$base squared"
            "3" -> if (isPt) "$base ao cubo" else "$base cubed"
            else -> if (isPt) "$base elevado a $cleanExp" else "$base to the power of $cleanExp"
        }
    }

    private fun speakRoot(index: String?, radicand: String, isPt: Boolean): String {
        val cleanIdx = index?.trim()
        return when {
            cleanIdx.isNullOrEmpty() -> if (isPt) "raiz quadrada de $radicand" else "square root of $radicand"
            cleanIdx == "3" -> if (isPt) "raiz cúbica de $radicand" else "cube root of $radicand"
            else -> if (isPt) "raiz de índice $cleanIdx de $radicand" else "root of index $cleanIdx of $radicand"
        }
    }

    private fun normalizeSpacing(text: String): String =
        text
            .replace(MULTI_SPACE_REGEX, " ")
            .replace(" ,", ",")
            .trim()

    /**
     * Lightweight recursive-descent LaTeX-to-speech translator.
     */
    private class LatexSpeechParser(
        private val input: String,
        private val isPt: Boolean
    ) {
        private var pos = 0

        fun parseAll(): String {
            val tokens = mutableListOf<String>()
            while (pos < input.length) {
                skipWhitespace()
                if (pos >= input.length) break
                val part = parseNext()
                if (part.isNotBlank()) {
                    tokens.add(part)
                }
            }
            return tokens.joinToString(" ")
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }

        private fun parseNext(): String {
            skipWhitespace()
            if (pos >= input.length) return ""
            val ch = input[pos]
            return when (ch) {
                '\\' -> parseCommand()
                '{' -> {
                    val inner = readBraceGroup()
                    val spoken = LatexSpeechParser(inner, isPt).parseAll()
                    attachScriptsIfPresent(spoken)
                }
                '}' -> {
                    pos++
                    ""
                }
                '^' -> {
                    pos++
                    val exp = readScriptArg()
                    val expSpoken = LatexSpeechParser(exp, isPt).parseAll()
                    when (expSpoken.trim()) {
                        "2" -> if (isPt) "ao quadrado" else "squared"
                        "3" -> if (isPt) "ao cubo" else "cubed"
                        else -> if (isPt) "elevado a $expSpoken" else "to the power of $expSpoken"
                    }
                }
                '_' -> {
                    pos++
                    val sub = readScriptArg()
                    val subSpoken = LatexSpeechParser(sub, isPt).parseAll()
                    if (isPt) "subscrito $subSpoken" else "subscript $subSpoken"
                }
                '+' -> {
                    pos++
                    if (isPt) "mais" else "plus"
                }
                '-', '−' -> {
                    pos++
                    if (isPt) "menos" else "minus"
                }
                '*', '×', '·' -> {
                    pos++
                    if (isPt) "vezes" else "times"
                }
                '/', '÷' -> {
                    pos++
                    if (isPt) "dividido por" else "divided by"
                }
                '=' -> {
                    pos++
                    if (isPt) "igual a" else "equals"
                }
                '!' -> {
                    pos++
                    if (isPt) "fatorial" else "factorial"
                }
                '%' -> {
                    pos++
                    if (isPt) "por cento" else "percent"
                }
                '\'', '′' -> {
                    pos++
                    if (isPt) "linha" else "prime"
                }
                ',' -> {
                    pos++
                    ","
                }
                '(' -> {
                    pos++
                    if (isPt) "abre parênteses" else "open parenthesis"
                }
                ')' -> {
                    pos++
                    if (isPt) "fecha parênteses" else "close parenthesis"
                }
                '|' -> {
                    pos++
                    if (isPt) "barra" else "bar"
                }
                'π' -> {
                    pos++
                    attachScriptsIfPresent("pi")
                }
                '∞' -> {
                    pos++
                    if (isPt) "infinito" else "infinity"
                }
                'θ' -> {
                    pos++
                    attachScriptsIfPresent(speakVar("theta", isPt))
                }
                '□' -> {
                    pos++
                    emptyField(isPt)
                }
                else -> {
                    if (ch in '0'..'9' || ch == '.') {
                        val start = pos
                        while (pos < input.length && (input[pos] in '0'..'9' || input[pos] == '.')) {
                            pos++
                        }
                        val num = input.substring(start, pos).let {
                            if (isPt) it.replace('.', ',') else it
                        }
                        attachScriptsIfPresent(num)
                    } else if (ch.isLetter()) {
                        val atom = ch.toString()
                        pos++
                        attachScriptsIfPresent(atom)
                    } else {
                        pos++
                        ch.toString()
                    }
                }
            }
        }

        private fun attachScriptsIfPresent(base: String): String {
            var result = base
            skipWhitespace()
            while (pos < input.length && (input[pos] == '^' || input[pos] == '_')) {
                val marker = input[pos]
                pos++
                val arg = readScriptArg()
                val argSpoken = LatexSpeechParser(arg, isPt).parseAll()
                result = if (marker == '^') {
                    speakPower(result, argSpoken, isPt)
                } else {
                    if (isPt) "$result subscrito $argSpoken" else "$result subscript $argSpoken"
                }
                skipWhitespace()
            }
            return result
        }

        private fun parseCommand(): String {
            pos++ // skip '\'
            if (pos >= input.length) return ""
            val first = input[pos]
            // Single-character spacing/escaped commands: \, \; \! \% \{ \}
            if (!first.isLetter()) {
                pos++
                return when (first) {
                    '%' -> if (isPt) "por cento" else "percent"
                    '{', '}' -> ""
                    ',', ';', '!', ':', ' ' -> ""
                    else -> ""
                }
            }

            val start = pos
            while (pos < input.length && input[pos].isLetter()) {
                pos++
            }
            val cmd = input.substring(start, pos)

            return when (cmd) {
                "frac", "dfrac", "tfrac" -> {
                    val numRaw = readBraceGroup()
                    val denRaw = readBraceGroup()
                    // Detect derivative \frac{d}{dx}
                    val numTrim = numRaw.trim()
                    val denTrim = denRaw.trim()
                    if (numTrim == "d" && denTrim.startsWith("d") && denTrim.length >= 2) {
                        val variable = denTrim.substring(1).trim()
                        val vSpoken = speakVar(variable, isPt)
                        val bodyArg = readOptionalParenGroup()
                        if (bodyArg != null) {
                            val bodySpoken = LatexSpeechParser(bodyArg, isPt).parseAll()
                            if (isPt) "derivada em relação a $vSpoken de $bodySpoken"
                            else "derivative with respect to $vSpoken of $bodySpoken"
                        } else {
                            if (isPt) "derivada em relação a $vSpoken"
                            else "derivative with respect to $vSpoken"
                        }
                    } else {
                        val n = LatexSpeechParser(numRaw, isPt).parseAll()
                        val d = LatexSpeechParser(denRaw, isPt).parseAll()
                        val fracSpoken = if (isPt) "$n sobre $d" else "$n over $d"
                        attachScriptsIfPresent(fracSpoken)
                    }
                }
                "sqrt" -> {
                    skipWhitespace()
                    val idxRaw = if (pos < input.length && input[pos] == '[') readBracketGroup() else null
                    val radRaw = readBraceGroup()
                    val idxSpoken = idxRaw?.let { LatexSpeechParser(it, isPt).parseAll() }
                    val radSpoken = LatexSpeechParser(radRaw, isPt).parseAll()
                    attachScriptsIfPresent(speakRoot(idxSpoken, radSpoken, isPt))
                }
                "int" -> {
                    val (loRaw, hiRaw) = readOptionalBounds()
                    if (loRaw != null && hiRaw != null) {
                        val lo = LatexSpeechParser(loRaw, isPt).parseAll()
                        val hi = LatexSpeechParser(hiRaw, isPt).parseAll()
                        if (isPt) "integral de $lo até $hi de" else "integral from $lo to $hi of"
                    } else {
                        if (isPt) "integral de" else "integral of"
                    }
                }
                "sum" -> {
                    val (loRaw, hiRaw) = readOptionalBounds()
                    if (loRaw != null && hiRaw != null) {
                        val lo = LatexSpeechParser(loRaw, isPt).parseAll()
                        val hi = LatexSpeechParser(hiRaw, isPt).parseAll()
                        if (isPt) "somatório de $lo até $hi de" else "sum from $lo to $hi of"
                    } else {
                        if (isPt) "somatório de" else "sum of"
                    }
                }
                "lim" -> {
                    skipWhitespace()
                    val subRaw = if (pos < input.length && input[pos] == '_') {
                        pos++
                        readScriptArg()
                    } else null
                    val bodyArg = readOptionalParenGroup()
                    val subSpoken = subRaw?.let { LatexSpeechParser(it, isPt).parseAll() }
                    val bodySpoken = bodyArg?.let { LatexSpeechParser(it, isPt).parseAll() }
                    buildString {
                        append(if (isPt) "limite" else "limit")
                        if (!subSpoken.isNullOrBlank()) {
                            append(if (isPt) " quando $subSpoken" else " as $subSpoken")
                        }
                        if (!bodySpoken.isNullOrBlank()) {
                            append(if (isPt) " de $bodySpoken" else " of $bodySpoken")
                        }
                    }
                }
                "left" -> {
                    skipWhitespace()
                    if (pos < input.length && input[pos] == '|') {
                        pos++
                        val absContent = readUntilRightBar()
                        val innerSpoken = LatexSpeechParser(absContent, isPt).parseAll()
                        if (isPt) "valor absoluto de $innerSpoken" else "absolute value of $innerSpoken"
                    } else if (pos < input.length && input[pos] == '(') {
                        pos++
                        if (isPt) "abre parênteses" else "open parenthesis"
                    } else {
                        ""
                    }
                }
                "right" -> {
                    skipWhitespace()
                    if (pos < input.length && input[pos] == ')') {
                        pos++
                        if (isPt) "fecha parênteses" else "close parenthesis"
                    } else if (pos < input.length && input[pos] == '|') {
                        pos++
                        ""
                    } else {
                        ""
                    }
                }
                "square" -> emptyField(isPt)
                "vert" -> ""
                "times", "cdot" -> if (isPt) "vezes" else "times"
                "div" -> if (isPt) "dividido por" else "divided by"
                "pm" -> if (isPt) "mais ou menos" else "plus or minus"
                "mp" -> if (isPt) "menos ou mais" else "minus or plus"
                "to", "rightarrow" -> if (isPt) "tende a" else "approaches"
                "le", "leq" -> if (isPt) "menor ou igual a" else "less than or equal to"
                "ge", "geq" -> if (isPt) "maior ou igual a" else "greater than or equal to"
                "ne", "neq" -> if (isPt) "diferente de" else "not equal to"
                "approx" -> if (isPt) "aproximadamente igual a" else "approximately equal to"
                "infty" -> if (isPt) "infinito" else "infinity"
                "pi" -> attachScriptsIfPresent("pi")
                "theta", "phi", "alpha", "beta", "gamma", "omega", "lambda", "mu", "sigma", "tau", "delta", "Delta", "epsilon" ->
                    attachScriptsIfPresent(speakVar(cmd, isPt))
                "log" -> {
                    skipWhitespace()
                    val base = if (pos < input.length && input[pos] == '_') {
                        pos++
                        LatexSpeechParser(readScriptArg(), isPt).parseAll()
                    } else {
                        null
                    }
                    val arg = readOptionalParenGroup()
                    val argSpoken = arg?.let { LatexSpeechParser(it, isPt).parseAll() }
                    when {
                        base != null && argSpoken != null ->
                            if (isPt) "logaritmo na base $base de $argSpoken" else "log base $base of $argSpoken"
                        base != null ->
                            if (isPt) "logaritmo na base $base" else "log base $base"
                        argSpoken != null -> speakFunc("log", argSpoken, isPt)
                        else -> speakFuncName("log", isPt)
                    }
                }
                "sin", "cos", "tan", "arcsin", "arccos", "arctan",
                "sinh", "cosh", "tanh", "ln", "exp", "sec", "csc", "cot" -> {
                    val arg = readOptionalParenGroup()
                    if (arg != null) {
                        val argSpoken = LatexSpeechParser(arg, isPt).parseAll()
                        speakFunc(cmd, argSpoken, isPt)
                    } else {
                        speakFuncName(cmd, isPt)
                    }
                }
                "operatorname" -> {
                    val fnName = readBraceGroup().trim()
                    val arg = readOptionalParenGroup()
                    if (arg != null) {
                        val argSpoken = LatexSpeechParser(arg, isPt).parseAll()
                        speakFunc(fnName, argSpoken, isPt)
                    } else {
                        speakFuncName(fnName, isPt)
                    }
                }
                "mathrm", "text", "textbf", "mathbf", "mathit" -> {
                    val content = readBraceGroup().trim()
                    when (content) {
                        "Ans" -> if (isPt) "resposta anterior" else "previous answer"
                        else -> content
                    }
                }
                "quad", "qquad", "enspace", "thinspace" -> ""
                else -> cmd
            }
        }

        private fun readBraceGroup(): String {
            skipWhitespace()
            if (pos >= input.length) return ""
            if (input[pos] != '{') {
                val ch = input[pos++]
                return ch.toString()
            }
            pos++ // skip '{'
            val start = pos
            var depth = 1
            while (pos < input.length && depth > 0) {
                when (input[pos]) {
                    '{' -> depth++
                    '}' -> depth--
                }
                if (depth > 0) pos++
            }
            val content = input.substring(start, pos)
            if (pos < input.length && input[pos] == '}') pos++
            return content
        }

        private fun readBracketGroup(): String {
            skipWhitespace()
            if (pos >= input.length || input[pos] != '[') return ""
            pos++ // skip '['
            val start = pos
            var depth = 1
            while (pos < input.length && depth > 0) {
                when (input[pos]) {
                    '[' -> depth++
                    ']' -> depth--
                }
                if (depth > 0) pos++
            }
            val content = input.substring(start, pos)
            if (pos < input.length && input[pos] == ']') pos++
            return content
        }

        private fun readScriptArg(): String {
            skipWhitespace()
            if (pos >= input.length) return ""
            return if (input[pos] == '{') {
                readBraceGroup()
            } else if (input[pos] == '\\') {
                val start = pos
                pos++
                while (pos < input.length && input[pos].isLetter()) pos++
                input.substring(start, pos)
            } else {
                input[pos++].toString()
            }
        }

        private fun readOptionalBounds(): Pair<String?, String?> {
            var lo: String? = null
            var hi: String? = null
            repeat(2) {
                skipWhitespace()
                if (pos < input.length) {
                    when (input[pos]) {
                        '_' -> {
                            pos++
                            lo = readScriptArg()
                        }
                        '^' -> {
                            pos++
                            hi = readScriptArg()
                        }
                    }
                }
            }
            return lo to hi
        }

        private fun readOptionalParenGroup(): String? {
            skipWhitespace()
            if (pos >= input.length) return null
            // Handle \left( ... \right)
            if (input.startsWith("\\left(", pos)) {
                pos += "\\left(".length
                val start = pos
                var depth = 1
                while (pos < input.length && depth > 0) {
                    when {
                        input.startsWith("\\left(", pos) -> {
                            depth++
                            pos += "\\left(".length
                        }
                        input.startsWith("\\right)", pos) -> {
                            depth--
                            if (depth == 0) {
                                val content = input.substring(start, pos)
                                pos += "\\right)".length
                                return content
                            }
                            pos += "\\right)".length
                        }
                        else -> pos++
                    }
                }
                return input.substring(start, pos)
            }
            // Handle plain ( ... )
            if (input[pos] == '(') {
                pos++
                val start = pos
                var depth = 1
                while (pos < input.length && depth > 0) {
                    when (input[pos]) {
                        '(' -> depth++
                        ')' -> depth--
                    }
                    if (depth > 0) pos++
                }
                val content = input.substring(start, pos)
                if (pos < input.length && input[pos] == ')') pos++
                return content
            }
            return null
        }

        private fun readUntilRightBar(): String {
            val start = pos
            var depth = 1
            while (pos < input.length && depth > 0) {
                when {
                    input.startsWith("\\left|", pos) -> {
                        depth++
                        pos += "\\left|".length
                    }
                    input.startsWith("\\right|", pos) -> {
                        depth--
                        if (depth == 0) {
                            val content = input.substring(start, pos)
                            pos += "\\right|".length
                            return content
                        }
                        pos += "\\right|".length
                    }
                    else -> pos++
                }
            }
            return input.substring(start, pos)
        }
    }
}

package com.ahmed.calculus.core.latex

object JLatexMathSanitizer {
    private val CURSOR_MARKUP_REGEX = Regex("""\\(?:fgcolor|color)\{[^}]*\}\{\\vert\}""")
    private val ENV_TAG_REGEX = Regex("""\\(?:begin|end)\{[^}]*\}""")

    /**
     * Rewrites active editor cursor markup (`\fgcolor{...}{\vert}` or `\color{...}{\vert}`)
     * to use the theme-resolved [cursorColorHex] at the rendering boundary while keeping
     * `ExprBuffer` deterministic and ViewModels theme-agnostic.
     */
    fun applyCursorColor(raw: String, cursorColorHex: String?): String {
        if (cursorColorHex.isNullOrBlank()) return raw
        if (!raw.contains("\\vert")) return raw
        return raw.replace(CURSOR_MARKUP_REGEX) { "\\fgcolor{$cursorColorHex}{\\vert}" }
    }

    fun sanitizeForJLatexMath(
        raw: String,
        displayMode: Boolean = true,
        cursorColorHex: String? = null
    ): String {
        var s = applyCursorColor(raw, cursorColorHex)
            .replace("\\color{", "\\fgcolor{")
            .replace("\\displaystyle", "")
            .trim()
        if (displayMode) {
            s = "\\displaystyle $s"
        }
        return s
    }

    fun fallbackPlainText(raw: String): String {
        val translated = translateStructuredLatex(raw)
        return translated
            .replace(ENV_TAG_REGEX, "")
            .replace(Regex("""\s*\\\\\s*"""), "; ")
            .replace(Regex("""\s*&\s*"""), ", ")
            .replace("\\displaystyle", "")
            .replace("\\left", "")
            .replace("\\right", "")
            .replace("\\times", "×")
            .replace("\\div", "÷")
            .replace("\\pi", "π")
            .replace("\\infty", "∞")
            .replace("\\cdot", "·")
            .replace("\\pm", "±")
            .replace("\\mp", "∓")
            .replace("\\to", "→")
            .replace("\\rightarrow", "→")
            .replace("\\leq", "≤")
            .replace("\\le", "≤")
            .replace("\\geq", "≥")
            .replace("\\ge", "≥")
            .replace("\\neq", "≠")
            .replace("\\ne", "≠")
            .replace("\\approx", "≈")
            .replace("\\theta", "θ")
            .replace("\\alpha", "α")
            .replace("\\beta", "β")
            .replace("\\gamma", "γ")
            .replace("\\lambda", "λ")
            .replace("\\phi", "φ")
            .replace("\\Delta", "Δ")
            .replace("\\int", "∫")
            .replace("\\sum", "∑")
            .replace("\\partial", "∂")
            .replace("\\vert", "|")
            .replace("\\square", "□")
            .replace("\\,", " ")
            .replace("\\;", " ")
            .replace("\\quad", " ")
            .replace("{", "")
            .replace("}", "")
            .replace("\\", "")
            .trim()
    }

    private fun translateStructuredLatex(input: String): String {
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            if (input[i] != '\\') {
                out.append(input[i])
                i++
                continue
            }
            val cmdStart = i + 1
            var cmdEnd = cmdStart
            while (cmdEnd < input.length && input[cmdEnd].isLetter()) {
                cmdEnd++
            }
            val cmd = input.substring(cmdStart, cmdEnd)
            when (cmd) {
                "fgcolor", "color" -> {
                    val afterColor = skipBraceGroup(input, cmdEnd)
                    val bodyGroup = readBraceGroup(input, afterColor)
                    if (bodyGroup != null) {
                        out.append(translateStructuredLatex(bodyGroup.first))
                        i = bodyGroup.second
                        continue
                    }
                }
                "frac", "dfrac", "tfrac" -> {
                    val numGroup = readBraceGroup(input, cmdEnd)
                    val denGroup = if (numGroup != null) readBraceGroup(input, numGroup.second) else null
                    if (numGroup != null && denGroup != null) {
                        val num = translateStructuredLatex(numGroup.first).trim()
                        val den = translateStructuredLatex(denGroup.first).trim()
                        out.append(formatFractionArg(num))
                        out.append('/')
                        out.append(formatFractionArg(den))
                        i = denGroup.second
                        continue
                    }
                }
                "sqrt" -> {
                    var pos = skipSpaces(input, cmdEnd)
                    var indexArg: String? = null
                    if (pos < input.length && input[pos] == '[') {
                        val bracketEnd = input.indexOf(']', pos + 1)
                        if (bracketEnd > pos) {
                            indexArg = translateStructuredLatex(input.substring(pos + 1, bracketEnd)).trim()
                            pos = bracketEnd + 1
                        }
                    }
                    val radicandGroup = readBraceGroup(input, pos)
                    if (radicandGroup != null) {
                        val radicand = translateStructuredLatex(radicandGroup.first).trim()
                        if (!indexArg.isNullOrEmpty()) {
                            out.append("√[").append(indexArg).append("](").append(radicand).append(')')
                        } else {
                            out.append("√(").append(radicand).append(')')
                        }
                        i = radicandGroup.second
                        continue
                    }
                }
                "text", "mathrm", "mathbf", "operatorname", "mathbb" -> {
                    val group = readBraceGroup(input, cmdEnd)
                    if (group != null) {
                        out.append(translateStructuredLatex(group.first))
                        i = group.second
                        continue
                    }
                }
            }
            out.append(input[i])
            i++
        }
        return out.toString()
    }

    private fun skipSpaces(s: String, start: Int): Int {
        var i = start
        while (i < s.length && s[i] == ' ') i++
        return i
    }

    private fun skipBraceGroup(s: String, start: Int): Int {
        val group = readBraceGroup(s, start) ?: return start
        return group.second
    }

    private fun readBraceGroup(s: String, start: Int): Pair<String, Int>? {
        val openIdx = skipSpaces(s, start)
        if (openIdx >= s.length || s[openIdx] != '{') return null
        var depth = 0
        var i = openIdx
        while (i < s.length) {
            when (s[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return s.substring(openIdx + 1, i) to (i + 1)
                    }
                }
            }
            i++
        }
        return null
    }

    private fun formatFractionArg(arg: String): String {
        if (arg.isEmpty()) return ""
        val isSimple = arg.all { it.isLetterOrDigit() || it == '.' || it == '_' }
        return if (isSimple) arg else "($arg)"
    }
}

package com.ahmed.calculus.core.latex

object JLatexMathSanitizer {
    private val FGCOLOR_REGEX = Regex("\\\\fgcolor\\{[^}]*\\}\\{([^}]*)\\}")

    fun sanitizeForJLatexMath(raw: String, displayMode: Boolean = true): String {
        var s = raw
            .replace("\\color{", "\\fgcolor{")
            .replace("\\displaystyle", "")
            .trim()
        if (displayMode) {
            s = "\\displaystyle $s"
        }
        return s
    }

    fun fallbackPlainText(raw: String): String {
        return raw
            .replace(FGCOLOR_REGEX, "|")
            .replace("\\displaystyle", "")
            .replace("\\left", "")
            .replace("\\right", "")
            .replace("\\times", "×")
            .replace("\\div", "÷")
            .replace("\\pi", "π")
            .replace("\\infty", "∞")
            .replace("\\cdot", "·")
            .replace("\\to", "→")
            .replace("\\vert", "|")
            .replace("\\square", "□")
            .replace("{", "")
            .replace("}", "")
            .replace("\\", "")
            .trim()
    }
}

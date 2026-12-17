package com.ahmed.calculus.core.export

/**
 * Splits prose containing inline `$...$` LaTeX spans into `(content, isMath)` segments.
 * Unmatched `$` delimiters are preserved as plain text (`isMath = false`), and empty `$ $`
 * spans are omitted.
 */
fun splitInlineLatex(input: String): List<Pair<String, Boolean>> {
    val result = mutableListOf<Pair<String, Boolean>>()
    var idx = 0
    while (idx < input.length) {
        val start = input.indexOf('$', idx)
        if (start < 0) {
            val tail = input.substring(idx)
            if (tail.isNotEmpty()) result.add(tail to false)
            break
        }
        if (start > idx) {
            result.add(input.substring(idx, start) to false)
        }
        val end = input.indexOf('$', start + 1)
        if (end < 0) {
            result.add(input.substring(start) to false)
            break
        }
        val math = input.substring(start + 1, end).trim()
        if (math.isNotEmpty()) {
            result.add(math to true)
        }
        idx = end + 1
    }
    return result
}

/**
 * Strips LaTeX commands, braces, and `$` delimiters into readable plain text for fallback
 * rendering when JLaTeXMath cannot parse a malformed expression.
 */
fun stripInlineLatexFallback(raw: String): String {
    return raw
        .replace(Regex("\\\\(?:fg)?color\\{[^}]*\\}\\{([^}]*)\\}"), "$1")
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
        .replace("\\,", " ")
        .replace("$", "")
        .replace("{", "")
        .replace("}", "")
        .replace("\\", "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

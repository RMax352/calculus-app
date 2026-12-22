package com.ahmed.calculus.core.export

import com.ahmed.calculus.core.latex.JLatexMathSanitizer

/**
 * Typed segment produced by [splitInlineLatex].
 */
sealed interface InlineLatexSegment {
    val content: String

    data class Text(override val content: String) : InlineLatexSegment
    data class InlineMath(override val content: String) : InlineLatexSegment
    data class DisplayMath(override val content: String) : InlineLatexSegment
}

/**
 * Splits prose containing inline `$...$` and display `$$...$$` LaTeX spans into typed
 * [InlineLatexSegment] entries. Unmatched `$` or `$$` delimiters are preserved as plain
 * [InlineLatexSegment.Text], adjacent text segments are merged, and empty math spans are omitted.
 */
fun splitInlineLatex(input: String): List<InlineLatexSegment> {
    if (input.isEmpty()) return emptyList()
    val result = mutableListOf<InlineLatexSegment>()

    fun appendText(text: String) {
        if (text.isEmpty()) return
        val last = result.lastOrNull()
        if (last is InlineLatexSegment.Text) {
            result[result.lastIndex] = InlineLatexSegment.Text(last.content + text)
        } else {
            result.add(InlineLatexSegment.Text(text))
        }
    }

    var idx = 0
    while (idx < input.length) {
        val start = input.indexOf('$', idx)
        if (start < 0) {
            appendText(input.substring(idx))
            break
        }
        if (start > idx) {
            appendText(input.substring(idx, start))
        }
        val isDisplay = start + 1 < input.length && input[start + 1] == '$'
        if (isDisplay) {
            val end = input.indexOf("$$", start + 2)
            if (end < 0) {
                appendText("$$")
                idx = start + 2
                continue
            }
            val math = input.substring(start + 2, end).trim()
            if (math.isNotEmpty()) {
                result.add(InlineLatexSegment.DisplayMath(math))
            }
            idx = end + 2
        } else {
            val end = input.indexOf('$', start + 1)
            if (end < 0) {
                appendText(input.substring(start))
                break
            }
            val math = input.substring(start + 1, end).trim()
            if (math.isNotEmpty()) {
                result.add(InlineLatexSegment.InlineMath(math))
            }
            idx = end + 1
        }
    }
    return result
}

/**
 * Strips LaTeX commands, braces, and `$` delimiters into readable plain text for fallback
 * rendering when JLaTeXMath cannot parse a malformed expression.
 */
fun stripInlineLatexFallback(raw: String): String {
    return JLatexMathSanitizer.fallbackPlainText(raw)
        .replace("$", "")
        .replace(Regex("\\s+"), " ")
        .trim()
}

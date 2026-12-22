package com.ahmed.calculus.core.latex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class JLatexMathSanitizerTest {

    @Test
    fun sanitizeForJLatexMath_stripsDuplicateDisplaystyleAndReplacesColor() {
        val raw = "\\displaystyle \\color{#005C3D}{\\frac{1}{2}} + \\displaystyle x"
        val display = JLatexMathSanitizer.sanitizeForJLatexMath(raw, displayMode = true)
        assertEquals("\\displaystyle \\fgcolor{#005C3D}{\\frac{1}{2}} +  x", display)
        assertFalse(display.contains("\\color{"))
        assertEquals(1, Regex("\\\\displaystyle").findAll(display).count())

        val inline = JLatexMathSanitizer.sanitizeForJLatexMath(raw, displayMode = false)
        assertFalse(inline.contains("\\displaystyle"))
        assertEquals("\\fgcolor{#005C3D}{\\frac{1}{2}} +  x", inline)
    }

    @Test
    fun fallbackPlainText_stripsCommandsAndFormatsMathSymbols() {
        val raw = "\\displaystyle \\left(2 \\times \\pi \\div \\infty\\right) \\to \\fgcolor{#FFA451}{\\vert}"
        val fallback = JLatexMathSanitizer.fallbackPlainText(raw)
        assertEquals("(2 × π ÷ ∞) → |", fallback)
        assertFalse(fallback.contains("\\"))
        assertFalse(fallback.contains("displaystyle"))
    }

    @Test
    fun fallbackPlainText_translatesFractionsSquareRootsColorsAndMatrices() {
        assertEquals("a/b", JLatexMathSanitizer.fallbackPlainText("\\frac{a}{b}"))
        assertEquals(
            "(x + 1)/(x - 1)",
            JLatexMathSanitizer.fallbackPlainText("\\frac{x + 1}{x - 1}")
        )
        assertEquals("√(x)", JLatexMathSanitizer.fallbackPlainText("\\sqrt{x}"))
        assertEquals("√[3](x + 1)", JLatexMathSanitizer.fallbackPlainText("\\sqrt[3]{x + 1}"))
        assertEquals(
            "(√(x + 1))/2",
            JLatexMathSanitizer.fallbackPlainText("\\frac{\\sqrt{x + 1}}{2}")
        )
        assertEquals(
            "1/2",
            JLatexMathSanitizer.fallbackPlainText("\\color{#003320}{\\frac{1}{2}}")
        )
        assertEquals(
            "2 · π",
            JLatexMathSanitizer.fallbackPlainText("\\fgcolor{#003320}{2 \\cdot \\pi}")
        )
        assertEquals(
            "1, 2; 3, 4",
            JLatexMathSanitizer.fallbackPlainText("\\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}")
        )
    }

    @Test
    fun applyCursorColor_rewritesCursorMarkupForLightAndDarkThemes() {
        val editorLatex = "x^2 + \\fgcolor{#FFA451}{\\vert}"
        assertEquals(
            "x^2 + \\fgcolor{#B45309}{\\vert}",
            JLatexMathSanitizer.applyCursorColor(editorLatex, "#B45309")
        )
        assertEquals(
            "x^2 + \\fgcolor{#FFA451}{\\vert}",
            JLatexMathSanitizer.applyCursorColor(editorLatex, "#FFA451")
        )
        val nonCursorColor = "\\fgcolor{#003320}{\\frac{1}{2}} + x"
        assertEquals(
            nonCursorColor,
            JLatexMathSanitizer.applyCursorColor(nonCursorColor, "#B45309")
        )
        assertEquals(
            "\\displaystyle x + \\fgcolor{#B45309}{\\vert}",
            JLatexMathSanitizer.sanitizeForJLatexMath(
                raw = "x + \\fgcolor{#FFA451}{\\vert}",
                displayMode = true,
                cursorColorHex = "#B45309"
            )
        )
    }
}

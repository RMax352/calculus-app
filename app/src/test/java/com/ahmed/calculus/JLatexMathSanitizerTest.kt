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
}

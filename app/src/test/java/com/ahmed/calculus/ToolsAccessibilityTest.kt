package com.ahmed.calculus.ui.screens.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsAccessibilityTest {

    @Test
    fun matrixCellAccessibilityDescription_announcesRowColumnAndEmptyErrorState() {
        val ptBlankError = matrixCellAccessibilityDescription(
            row = 0,
            col = 1,
            value = "",
            isError = true,
            isPt = true
        )
        assertTrue(ptBlankError.contains("linha 1"))
        assertTrue(ptBlankError.contains("coluna 2"))
        assertTrue(ptBlankError.contains("vazia"))

        val enBlankError = matrixCellAccessibilityDescription(
            row = 1,
            col = 0,
            value = "   ",
            isError = true,
            isPt = false
        )
        assertTrue(enBlankError.contains("row 2"))
        assertTrue(enBlankError.contains("column 1"))
        assertTrue(enBlankError.contains("empty"))
        assertTrue(enBlankError.contains("required"))

        val ptRhsBlank = matrixCellAccessibilityDescription(
            row = 2,
            col = null,
            value = "",
            isError = false,
            isPt = true
        )
        assertTrue(ptRhsBlank.contains("Vetor b"))
        assertTrue(ptRhsBlank.contains("linha 3"))
        assertTrue(ptRhsBlank.contains("vazia"))

        val enFilled = matrixCellAccessibilityDescription(
            row = 0,
            col = 0,
            value = "42",
            isError = false,
            isPt = false
        )
        assertEquals("Cell row 1, column 1: 42", enFilled)
    }

    @Test
    fun unitFormattingHelper_rendersDegreeSymbolsAndTorqueConsistentlyWithSpokenText() {
        val celsius = formatUnitDisplay("C")
        assertEquals("{}^{\\circ}\\mathrm{C}", celsius.tex)
        assertEquals("°C", celsius.fallbackText)
        assertEquals("graus Celsius", celsius.spoken(isPt = true))
        assertEquals("degrees Celsius", celsius.spoken(isPt = false))
        assertTrue(celsius.usesLatexChip)

        val fahrenheit = formatUnitDisplay("F")
        assertEquals("{}^{\\circ}\\mathrm{F}", fahrenheit.tex)
        assertEquals("°F", fahrenheit.fallbackText)
        assertEquals("graus Fahrenheit", fahrenheit.spoken(isPt = true))
        assertEquals("degrees Fahrenheit", fahrenheit.spoken(isPt = false))
        assertTrue(fahrenheit.usesLatexChip)

        val torque = formatUnitDisplay("N*m")
        assertEquals("\\mathrm{N\\cdot m}", torque.tex)
        assertEquals("N·m", torque.fallbackText)
        assertEquals("newton-metro", torque.spoken(isPt = true))
        assertEquals("newton-meter", torque.spoken(isPt = false))
        assertTrue(torque.usesLatexChip)

        assertEquals(
            "{}^{\\circ}\\mathrm{C} \\to {}^{\\circ}\\mathrm{F}",
            formatUnitConversionPreviewTex("C", "F")
        )
        assertEquals(
            "graus Celsius para graus Fahrenheit",
            formatUnitConversionPreviewSpoken("C", "F", isPt = true)
        )
        assertEquals(
            "degrees Celsius to degrees Fahrenheit",
            formatUnitConversionPreviewSpoken("C", "F", isPt = false)
        )
    }

    @Test
    fun odeTransformSpokenLabels_areLocalizedPlainTextWithoutRawLatexOrArabic() {
        val rawLatexTokens = listOf("\\", "$", "{", "}", "^", "\\mathcal")
        val ops = listOf("ode", "laplace", "ilaplace", "ftrans", "iftrans", "ztrans", "iztrans")

        for (op in ops) {
            val pt = odeTransformSpokenLabel(op, isPt = true)
            val en = odeTransformSpokenLabel(op, isPt = false)
            assertTrue("PT spoken label must not be blank for $op", pt.isNotBlank())
            assertTrue("EN spoken label must not be blank for $op", en.isNotBlank())
            for (token in rawLatexTokens) {
                assertFalse("PT spoken label for $op leaked raw LaTeX '$token': $pt", pt.contains(token))
                assertFalse("EN spoken label for $op leaked raw LaTeX '$token': $en", en.contains(token))
            }
            assertFalse("Zero Arabic leakage in PT label: $pt", pt.any { it in '\u0600'..'\u06FF' })
            assertFalse("Zero Arabic leakage in EN label: $en", en.any { it in '\u0600'..'\u06FF' })
        }

        assertEquals("Transformada inversa de Laplace", odeTransformSpokenLabel("ilaplace", isPt = true))
        assertEquals("Inverse Laplace transform", odeTransformSpokenLabel("ilaplace", isPt = false))
        assertEquals("Transformada inversa de Fourier", odeTransformSpokenLabel("iftrans", isPt = true))
        assertEquals("Inverse Fourier transform", odeTransformSpokenLabel("iftrans", isPt = false))
        assertEquals("Transformada Z inversa", odeTransformSpokenLabel("iztrans", isPt = true))
        assertEquals("Inverse Z transform", odeTransformSpokenLabel("iztrans", isPt = false))
    }
}

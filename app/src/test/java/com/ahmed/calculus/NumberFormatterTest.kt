package com.ahmed.calculus.core.format

import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import org.junit.Assert.assertEquals
import org.junit.Test

class NumberFormatterTest {

    @Test
    fun normalNotation_matchesRustScalarFormattingAndPrecisionBounds() {
        assertEquals("14", NumberFormatter.formatDouble(14.0, OutputNotation.NORMAL, 10, DecimalSeparator.DOT))
        assertEquals("0.5", NumberFormatter.formatDouble(0.5, OutputNotation.NORMAL, 10, DecimalSeparator.DOT))
        assertEquals("0", NumberFormatter.formatDouble(-0.0, OutputNotation.NORMAL, 10, DecimalSeparator.DOT))
        assertEquals("0.3", NumberFormatter.formatDouble(0.1 + 0.2, OutputNotation.NORMAL, 15, DecimalSeparator.DOT))

        // Precision clamping 2..15
        assertEquals("0.33", NumberFormatter.formatDouble(1.0 / 3.0, OutputNotation.NORMAL, 0, DecimalSeparator.DOT))
        assertEquals("0.33", NumberFormatter.formatDouble(1.0 / 3.0, OutputNotation.NORMAL, 2, DecimalSeparator.DOT))
        assertEquals("0.333333333333333", NumberFormatter.formatDouble(1.0 / 3.0, OutputNotation.NORMAL, 15, DecimalSeparator.DOT))
        assertEquals("0.333333333333333", NumberFormatter.formatDouble(1.0 / 3.0, OutputNotation.NORMAL, 99, DecimalSeparator.DOT))

        // Auto-switches to scientific for >= 1e12 or < 1e-6
        assertEquals("1e13", NumberFormatter.formatDouble(1e13, OutputNotation.NORMAL, 10, DecimalSeparator.DOT))
        assertEquals("1e-7", NumberFormatter.formatDouble(1e-7, OutputNotation.NORMAL, 10, DecimalSeparator.DOT))
    }

    @Test
    fun scientificNotation_matchesRustScalarFormatting() {
        assertEquals("1.234e5", NumberFormatter.formatDouble(123400.0, OutputNotation.SCIENTIFIC, 10, DecimalSeparator.DOT))
        assertEquals("2.5e-4", NumberFormatter.formatDouble(0.00025, OutputNotation.SCIENTIFIC, 10, DecimalSeparator.DOT))
        assertEquals("-1e1", NumberFormatter.formatDouble(-9.999, OutputNotation.SCIENTIFIC, 2, DecimalSeparator.DOT))
        assertEquals("0", NumberFormatter.formatDouble(0.0, OutputNotation.SCIENTIFIC, 6, DecimalSeparator.DOT))
    }

    @Test
    fun engineeringNotation_matchesRustScalarFormatting() {
        assertEquals("12e3", NumberFormatter.formatDouble(12000.0, OutputNotation.ENGINEERING, 10, DecimalSeparator.DOT))
        assertEquals("1.2e3", NumberFormatter.formatDouble(1200.0, OutputNotation.ENGINEERING, 10, DecimalSeparator.DOT))
        assertEquals("500e-6", NumberFormatter.formatDouble(0.0005, OutputNotation.ENGINEERING, 10, DecimalSeparator.DOT))
        assertEquals("42", NumberFormatter.formatDouble(42.0, OutputNotation.ENGINEERING, 10, DecimalSeparator.DOT))
        assertEquals("1e3", NumberFormatter.formatDouble(999.999, OutputNotation.ENGINEERING, 2, DecimalSeparator.DOT))
    }

    @Test
    fun decimalSeparatorComma_appliesAcrossNotationsAndDecimalStrings() {
        val commaNormal = AppSettings(
            outputNotation = OutputNotation.NORMAL,
            precision = 4,
            decimalSeparator = DecimalSeparator.COMMA
        )
        assertEquals("3,1416", NumberFormatter.formatDecimalString("3.14159265359", commaNormal))
        assertEquals("0,5", NumberFormatter.formatDecimalString("0.5000", commaNormal))

        val commaSci = commaNormal.copy(outputNotation = OutputNotation.SCIENTIFIC, precision = 3)
        assertEquals("1,234e5", NumberFormatter.formatDecimalString("123400", commaSci))

        val commaEng = commaNormal.copy(outputNotation = OutputNotation.ENGINEERING, precision = 4)
        assertEquals("1,2e3", NumberFormatter.formatDecimalString("1200", commaEng))

        // Complex / non-Double fallback preserves expression while localizing inline decimals
        assertEquals("1,5 + 2,3*I", NumberFormatter.formatDecimalString("1.5 + 2.3*I", commaNormal))
        assertEquals("", NumberFormatter.formatDecimalString("   ", commaNormal))
    }
}

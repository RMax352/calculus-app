package com.ahmed.calculus.core.format

import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun shouldShowApproximation_suppressesExactDecimalsAcrossDotAndComma() {
        val dotNormal = AppSettings(
            outputNotation = OutputNotation.NORMAL,
            precision = 10,
            decimalSeparator = DecimalSeparator.DOT
        )
        val commaNormal = dotNormal.copy(decimalSeparator = DecimalSeparator.COMMA)

        // Exact decimal outputs suppress the redundant approximation line in both DOT and COMMA modes
        assertFalse(NumberFormatter.shouldShowApproximation("3.5", "3.5", dotNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("3,5", "3.5", commaNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("3.5", "3.5", commaNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("0,5", "0.5000", commaNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("-0,25", "-0.25", commaNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("42", "42", dotNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("42", "42", commaNormal))

        // Complex exact decimal outputs suppress redundant approximation line in COMMA mode
        assertFalse(NumberFormatter.shouldShowApproximation("1,5 + 2,3*I", "1.5 + 2.3*I", commaNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("1.5 + 2.3*I", "1.5 + 2.3*I", dotNormal))

        // Blank approximation never shows
        assertFalse(NumberFormatter.shouldShowApproximation("", "1/3", commaNormal))
        assertFalse(NumberFormatter.shouldShowApproximation("   ", "sqrt(2)", dotNormal))
    }

    @Test
    fun shouldShowApproximation_displaysForSymbolicOutputsAcrossSeparatorsAndNotations() {
        for (separator in listOf(DecimalSeparator.DOT, DecimalSeparator.COMMA)) {
            for (notation in listOf(OutputNotation.NORMAL, OutputNotation.SCIENTIFIC, OutputNotation.ENGINEERING)) {
                val settings = AppSettings(
                    outputNotation = notation,
                    precision = 6,
                    decimalSeparator = separator
                )
                val thirdApprox = NumberFormatter.formatDecimalString("0.3333333333", settings)
                val sqrt2Approx = NumberFormatter.formatDecimalString("1.4142135624", settings)
                val exactFractionApprox = NumberFormatter.formatDecimalString("3.5", settings)

                assertTrue(
                    "Expected approx for 1/3 with $separator / $notation",
                    NumberFormatter.shouldShowApproximation(thirdApprox, "1/3", settings)
                )
                assertTrue(
                    "Expected approx for sqrt(2) with $separator / $notation",
                    NumberFormatter.shouldShowApproximation(sqrt2Approx, "sqrt(2)", settings)
                )
                assertTrue(
                    "Expected approx for exact fraction 7/2 with $separator / $notation",
                    NumberFormatter.shouldShowApproximation(exactFractionApprox, "7/2", settings)
                )
                assertTrue(
                    "Expected approx when exactResult is empty with $separator / $notation",
                    NumberFormatter.shouldShowApproximation(sqrt2Approx, "", settings)
                )
            }
        }
    }

    @Test
    fun shouldShowApproximation_suppressesExactNumbersAcrossScientificAndEngineering() {
        for (separator in listOf(DecimalSeparator.DOT, DecimalSeparator.COMMA)) {
            val sciSettings = AppSettings(
                outputNotation = OutputNotation.SCIENTIFIC,
                precision = 4,
                decimalSeparator = separator
            )
            val sciApprox = NumberFormatter.formatDecimalString("3.5", sciSettings)
            assertFalse(
                "Expected exact decimal 3.5 to suppress approx in SCIENTIFIC / $separator",
                NumberFormatter.shouldShowApproximation(sciApprox, "3.5", sciSettings)
            )
            val sciLargeApprox = NumberFormatter.formatDecimalString("123400", sciSettings)
            assertFalse(
                "Expected exact 123400 to suppress approx in SCIENTIFIC / $separator",
                NumberFormatter.shouldShowApproximation(sciLargeApprox, "123400", sciSettings)
            )

            val engSettings = AppSettings(
                outputNotation = OutputNotation.ENGINEERING,
                precision = 4,
                decimalSeparator = separator
            )
            val engApprox = NumberFormatter.formatDecimalString("1200", engSettings)
            assertFalse(
                "Expected exact 1200 to suppress approx in ENGINEERING / $separator",
                NumberFormatter.shouldShowApproximation(engApprox, "1200", engSettings)
            )
            val engSmallApprox = NumberFormatter.formatDecimalString("0.0005", engSettings)
            assertFalse(
                "Expected exact 0.0005 to suppress approx in ENGINEERING / $separator",
                NumberFormatter.shouldShowApproximation(engSmallApprox, "0.0005", engSettings)
            )
        }
    }
}

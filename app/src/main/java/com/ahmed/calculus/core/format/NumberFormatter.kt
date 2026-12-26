package com.ahmed.calculus.core.format

import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Shared Kotlin decimal formatter mirroring `rust/calc-core/src/scalar.rs` so Rust live
 * scalar previews and SymPy decimal approximations render identically across `NORMAL`,
 * `SCIENTIFIC`, and `ENGINEERING` notations, `precision` (2..15), and `DecimalSeparator`.
 */
object NumberFormatter {

    private val INLINE_DECIMAL_REGEX = Regex("""(\d)\.(\d)""")

    fun formatDouble(
        value: Double,
        settings: AppSettings
    ): String = formatDouble(
        value = value,
        notation = settings.outputNotation,
        precision = settings.precision,
        decimalSeparator = settings.decimalSeparator
    )

    fun formatDouble(
        value: Double,
        notation: OutputNotation = OutputNotation.NORMAL,
        precision: Int = 10,
        decimalSeparator: DecimalSeparator = DecimalSeparator.DOT
    ): String {
        if (!value.isFinite()) return ""
        val clean = if (value == 0.0) 0.0 else value
        val raw = when (notation) {
            OutputNotation.NORMAL -> formatNormal(clean, precision)
            OutputNotation.SCIENTIFIC -> formatScientific(clean, precision)
            OutputNotation.ENGINEERING -> formatEngineering(clean, precision)
        }
        return applyDecimalSeparator(raw, decimalSeparator)
    }

    fun formatDecimalString(
        raw: String,
        settings: AppSettings
    ): String = formatDecimalString(
        raw = raw,
        notation = settings.outputNotation,
        precision = settings.precision,
        decimalSeparator = settings.decimalSeparator
    )

    fun formatDecimalString(
        raw: String,
        notation: OutputNotation = OutputNotation.NORMAL,
        precision: Int = 10,
        decimalSeparator: DecimalSeparator = DecimalSeparator.DOT
    ): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val parsed = trimmed.replace(',', '.').toDoubleOrNull()
        if (parsed != null && parsed.isFinite()) {
            return formatDouble(parsed, notation, precision, decimalSeparator)
        }
        return if (decimalSeparator == DecimalSeparator.COMMA) {
            INLINE_DECIMAL_REGEX.replace(trimmed, "$1,$2")
        } else {
            trimmed
        }
    }

    fun applyDecimalSeparator(formatted: String, separator: DecimalSeparator): String {
        if (separator == DecimalSeparator.DOT || formatted.isEmpty()) return formatted
        return formatted.replace('.', ',')
    }

    /**
     * Returns true when [approximation] should be displayed below [exactResult] under the active
     * [settings]. Normalizes both values with [formatDecimalString] so exact decimals do not
     * trigger a redundant approximation line when [DecimalSeparator.COMMA] or alternate notations
     * are active.
     */
    fun shouldShowApproximation(
        approximation: String,
        exactResult: String,
        settings: AppSettings
    ): Boolean = shouldShowApproximation(
        approximation = approximation,
        exactResult = exactResult,
        notation = settings.outputNotation,
        precision = settings.precision,
        decimalSeparator = settings.decimalSeparator
    )

    fun shouldShowApproximation(
        approximation: String,
        exactResult: String,
        notation: OutputNotation = OutputNotation.NORMAL,
        precision: Int = 10,
        decimalSeparator: DecimalSeparator = DecimalSeparator.DOT
    ): Boolean {
        val normalizedApprox = formatDecimalString(approximation, notation, precision, decimalSeparator)
        if (normalizedApprox.isEmpty()) return false
        val normalizedExact = formatDecimalString(exactResult, notation, precision, decimalSeparator)
        return normalizedApprox != normalizedExact
    }

    private fun stripTrailingZeros(s: String): String {
        val trimmed = if (s.contains('.')) {
            s.trimEnd('0').trimEnd('.')
        } else {
            s
        }
        return if (trimmed == "-0" || trimmed.isEmpty()) "0" else trimmed
    }

    private fun scaleByPow10(absValue: Double, exp: Int): Double {
        return if (exp < -300) {
            (absValue * 1e300) / 10.0.pow(exp + 300)
        } else {
            absValue / 10.0.pow(exp)
        }
    }

    private fun formatScientific(v: Double, precision: Int): String {
        if (!v.isFinite()) return ""
        if (v == 0.0) return "0"
        val prec = precision.coerceIn(AppSettings.MIN_PRECISION, AppSettings.MAX_PRECISION).coerceAtMost(14)
        val sign = if (v < 0.0) "-" else ""
        val absVal = abs(v)

        var exp = floor(log10(absVal)).toInt()
        var mant = scaleByPow10(absVal, exp)
        while (mant >= 10.0) {
            mant /= 10.0
            exp += 1
        }
        while (mant < 1.0 && mant > 0.0) {
            mant *= 10.0
            exp -= 1
        }

        val factor = 10.0.pow(prec)
        var rounded = floor(mant * factor + 0.5) / factor
        if (rounded >= 10.0) {
            rounded /= 10.0
            exp += 1
        }

        val mantStr = stripTrailingZeros(String.format(Locale.US, "%.${prec}f", rounded))
        return "${sign}${mantStr}e${exp}"
    }

    private fun formatEngineering(v: Double, precision: Int): String {
        if (!v.isFinite()) return ""
        if (v == 0.0) return "0"
        val prec = precision.coerceIn(AppSettings.MIN_PRECISION, AppSettings.MAX_PRECISION)
        val sign = if (v < 0.0) "-" else ""
        val absVal = abs(v)

        var exp = Math.floorDiv(floor(log10(absVal)).toInt(), 3) * 3
        var mant = scaleByPow10(absVal, exp)
        while (mant >= 1000.0) {
            mant /= 1000.0
            exp += 3
        }
        while (mant < 1.0 && mant > 0.0) {
            mant *= 1000.0
            exp -= 3
        }

        val intDigits = when {
            mant >= 100.0 -> 3
            mant >= 10.0 -> 2
            else -> 1
        }
        val dec = prec.coerceAtMost((15 - intDigits).coerceAtLeast(0))
        val factor = 10.0.pow(dec)
        var rounded = floor(mant * factor + 0.5) / factor
        if (rounded >= 1000.0) {
            rounded /= 1000.0
            exp += 3
        }

        val mantStr = stripTrailingZeros(String.format(Locale.US, "%.${dec}f", rounded))
        return if (exp == 0) {
            "${sign}${mantStr}"
        } else {
            "${sign}${mantStr}e${exp}"
        }
    }

    private fun formatNormal(v: Double, precision: Int): String {
        if (!v.isFinite()) return ""
        if (v == 0.0) return "0"
        val prec = precision.coerceIn(AppSettings.MIN_PRECISION, AppSettings.MAX_PRECISION)
        val absVal = abs(v)
        if (absVal >= 1e12 || absVal < 1e-6) {
            return formatScientific(v, prec)
        }

        val intDigits = if (absVal >= 1.0) {
            floor(log10(absVal)).toInt() + 1
        } else {
            0
        }
        val dec = prec.coerceAtMost((15 - intDigits).coerceAtLeast(0))
        val formatted = stripTrailingZeros(String.format(Locale.US, "%.${dec}f", v))
        if (formatted == "0") {
            return formatScientific(v, prec)
        }
        return formatted
    }
}

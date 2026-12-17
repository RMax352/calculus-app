package com.ahmed.calculus.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Canonical semantic design tokens for d/dx M3E, aligned with DESIGN.md.
 *
 * Centralizes surface container roles, component geometry, verification/action
 * accents, theme-derived graphing stops, theme-aware LaTeX cursor hex, and
 * tabular-numeral (`tnum`) typography styles so UI screens never hardcode hex
 * colors or drift from DESIGN.md.
 */
@Immutable
data class CalculusDesignTokens(
    // Surface & container roles
    val displayWellContainer: Color,
    val graphBackdropContainer: Color,
    val sheetContainer: Color,
    val didacticCardContainer: Color,
    val toolCardContainer: Color,
    val subtleBorder: Color,

    // Component geometry
    val didacticCardCornerRadius: Dp = 20.dp,
    val didacticCardPadding: Dp = 16.dp,
    val toolCardCornerRadius: Dp = 16.dp,
    val toolCardPadding: Dp = 14.dp,
    val minKeyHeight: Dp = 48.dp,

    // Functional status & evaluate accents
    val verificationAccent: Color,
    val evaluateActionContainer: Color,
    val onEvaluateActionContainer: Color,
    val evaluateActionActiveContainer: Color,

    // Graphing tokens (theme-derived for 2D/3D/trace)
    val graph3dLow: Color,
    val graph3dMid: Color,
    val graph3dHigh: Color,
    val graphCurveFallback: Color,
    val graphTraceDot: Color,

    // Theme-aware LaTeX editor cursor
    val latexCursorHex: String,

    // Tabular-numeral (`tnum`) text styles
    val liveScalarReadoutStyle: TextStyle,
    val approxScalarReadoutStyle: TextStyle,
    val graphAxisLabelStyle: TextStyle,
    val graph3dAxisLabelStyle: TextStyle
) {
    val latexCursorTex: String
        get() = "\\fgcolor{$latexCursorHex}{\\vert}"
}

fun Color.toHexRgb(): String {
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
}

fun buildCalculusDesignTokens(
    colorScheme: ColorScheme,
    calculusColors: CalculusColors,
    typography: Typography,
    useDark: Boolean
): CalculusDesignTokens {
    val graph3dLow = if (useDark) colorScheme.primaryContainer else colorScheme.primary
    val graph3dMid = if (useDark) colorScheme.primary else calculusColors.sympyReady
    val graph3dHigh = calculusColors.equalContainer

    return CalculusDesignTokens(
        displayWellContainer = colorScheme.surfaceContainerLowest,
        graphBackdropContainer = colorScheme.surfaceContainerLowest,
        sheetContainer = colorScheme.surface,
        didacticCardContainer = colorScheme.surfaceContainerLow,
        toolCardContainer = colorScheme.surfaceContainerLow,
        subtleBorder = calculusColors.subtleBorder,
        didacticCardCornerRadius = 20.dp,
        didacticCardPadding = 16.dp,
        toolCardCornerRadius = 16.dp,
        toolCardPadding = 14.dp,
        minKeyHeight = 48.dp,
        verificationAccent = calculusColors.sympyReady,
        evaluateActionContainer = calculusColors.equalContainer,
        onEvaluateActionContainer = calculusColors.onEqualContainer,
        evaluateActionActiveContainer = calculusColors.equalActiveContainer,
        graph3dLow = graph3dLow,
        graph3dMid = graph3dMid,
        graph3dHigh = graph3dHigh,
        graphCurveFallback = colorScheme.primary,
        graphTraceDot = calculusColors.equalContainer,
        latexCursorHex = calculusColors.equalContainer.toHexRgb(),
        liveScalarReadoutStyle = typography.headlineMedium.withTabularNumerals(),
        approxScalarReadoutStyle = typography.titleMedium.withTabularNumerals(),
        graphAxisLabelStyle = buildGraphAxisLabelStyle(10f),
        graph3dAxisLabelStyle = buildGraphAxisLabelStyle(11f)
    )
}

val LocalCalculusDesignTokens = staticCompositionLocalOf {
    buildCalculusDesignTokens(
        colorScheme = EmeraldLightScheme,
        calculusColors = buildCalculusColors(useDark = false, isTrueOled = false),
        typography = buildCalculusTypography(),
        useDark = false
    )
}

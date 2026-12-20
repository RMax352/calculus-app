package com.ahmed.calculus.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.UiStrings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.ThemeMode

val LocalMathFontScale = compositionLocalOf { 1.0f }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CalculusTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK_EMERALD, ThemeMode.TRUE_OLED -> true
    }

    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme: ColorScheme = remember(
        settings.themeMode,
        settings.seedPalette,
        settings.useDynamicColor,
        systemDark
    ) {
        val useDynamic = settings.useDynamicColor &&
            dynamicSupported &&
            settings.themeMode.supportsDynamicColor
        when (settings.themeMode) {
            ThemeMode.TRUE_OLED -> {
                val base = if (useDynamic) {
                    dynamicDarkColorScheme(context)
                } else {
                    seedDarkScheme(settings.seedPalette)
                }
                applyTrueOledSurfaces(base)
            }
            ThemeMode.DARK_EMERALD -> {
                DarkEmeraldThemeScheme
            }
            ThemeMode.LIGHT -> {
                if (useDynamic) {
                    dynamicLightColorScheme(context)
                } else {
                    seedLightScheme(settings.seedPalette)
                }
            }
            ThemeMode.SYSTEM -> {
                if (useDynamic) {
                    if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else {
                    if (systemDark) seedDarkScheme(settings.seedPalette) else seedLightScheme(settings.seedPalette)
                }
            }
        }
    }

    val calculusColors = remember(settings.themeMode, useDark) {
        buildCalculusColors(
            useDark = useDark,
            isTrueOled = settings.themeMode == ThemeMode.TRUE_OLED
        )
    }

    val typography = remember(settings.fontScale) {
        buildCalculusTypography(settings.fontScale)
    }

    val designTokens = remember(colorScheme, calculusColors, typography, useDark) {
        buildCalculusDesignTokens(
            colorScheme = colorScheme,
            calculusColors = calculusColors,
            typography = typography,
            useDark = useDark
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    val mathFontScale = settings.fontScale.coerceIn(
        AppSettings.MIN_FONT_SCALE,
        AppSettings.MAX_FONT_SCALE
    )
    val isPortuguese = remember(settings.language) {
        settings.language.code.trim().lowercase().startsWith("pt")
    }
    val uiStrings = remember(settings.language) {
        AppStrings.forLanguage(settings.language.code)
    }

    CompositionLocalProvider(
        LocalCalculusColors provides calculusColors,
        LocalCalculusDesignTokens provides designTokens,
        LocalMathFontScale provides mathFontScale,
        LocalUiStrings provides uiStrings,
        LocalIsPortuguese provides isPortuguese
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            content = content
        )
    }
}

val LocalUiStrings = staticCompositionLocalOf<UiStrings> { AppStrings.PtBr }
val LocalIsPortuguese = staticCompositionLocalOf { true }

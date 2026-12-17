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
        if (useDark) {
            CalculusColors(
                equalContainer = Color(0xFFFFA451),
                onEqualContainer = Color(0xFF2B1300),
                equalActiveContainer = Color(0xFFFFB974),
                sympyReady = Color(0xFF4ADE80),
                sympyLoading = Color(0xFFFBBF24),
                subtleBorder = if (settings.themeMode == ThemeMode.TRUE_OLED) {
                    Color(0xFF222228)
                } else {
                    Color(0x26FFFFFF)
                },
                isTrueOled = settings.themeMode == ThemeMode.TRUE_OLED
            )
        } else {
            CalculusColors(
                equalContainer = Color(0xFFB45309),
                onEqualContainer = Color(0xFFFFFFFF),
                equalActiveContainer = Color(0xFFD97706),
                sympyReady = Color(0xFF16A34A),
                sympyLoading = Color(0xFFD97706),
                subtleBorder = Color(0x1F000000),
                isTrueOled = false
            )
        }
    }

    val typography = remember(settings.fontScale) {
        buildCalculusTypography(settings.fontScale)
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

    CompositionLocalProvider(
        LocalCalculusColors provides calculusColors,
        LocalMathFontScale provides mathFontScale
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
            content = content
        )
    }
}

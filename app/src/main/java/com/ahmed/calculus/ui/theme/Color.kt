package com.ahmed.calculus.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.ahmed.calculus.core.settings.SeedPalette

@Immutable
data class CalculusColors(
    val equalContainer: Color,
    val onEqualContainer: Color,
    val equalActiveContainer: Color,
    val sympyReady: Color,
    val sympyLoading: Color,
    val subtleBorder: Color,
    val isTrueOled: Boolean
)

fun buildCalculusColors(useDark: Boolean, isTrueOled: Boolean): CalculusColors = if (useDark) {
    CalculusColors(
        equalContainer = Color(0xFFFFA451),
        onEqualContainer = Color(0xFF2B1300),
        equalActiveContainer = Color(0xFFFFB974),
        sympyReady = Color(0xFF4ADE80),
        sympyLoading = Color(0xFFFBBF24),
        subtleBorder = if (isTrueOled) {
            Color(0xFF222228)
        } else {
            Color(0x26FFFFFF)
        },
        isTrueOled = isTrueOled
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

val LocalCalculusColors = staticCompositionLocalOf {
    buildCalculusColors(useDark = false, isTrueOled = false)
}

// -----------------------------------------------------------------------------
// 1. Emerald (#003320) HCT-inspired Light & Dark Schemes
// -----------------------------------------------------------------------------

val EmeraldLightScheme = lightColorScheme(
    primary = Color(0xFF005C3D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9DF5CA),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF4B6357),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCEE9D9),
    onSecondaryContainer = Color(0xFF082016),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF341400),
    background = Color(0xFFF6FBF7),
    onBackground = Color(0xFF171D19),
    surface = Color(0xFFF6FBF7),
    onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDCE5DD),
    onSurfaceVariant = Color(0xFF404943),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5F1),
    surfaceContainer = Color(0xFFEAF0EB),
    surfaceContainerHigh = Color(0xFFE4EAE5),
    surfaceContainerHighest = Color(0xFFDFE5E0),
    outline = Color(0xFF707973),
    outlineVariant = Color(0xFFC0C9C1),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

val EmeraldDarkScheme = darkColorScheme(
    primary = Color(0xFF7ED9AF),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF005236),
    onPrimaryContainer = Color(0xFF9DF5CA),
    secondary = Color(0xFFB2CCBD),
    onSecondary = Color(0xFF1E352A),
    secondaryContainer = Color(0xFF344B40),
    onSecondaryContainer = Color(0xFFCEE9D9),
    tertiary = Color(0xFFFFA451),
    onTertiary = Color(0xFF4B2100),
    tertiaryContainer = Color(0xFF6B3200),
    onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF0F1512),
    onBackground = Color(0xFFDFE4DF),
    surface = Color(0xFF0F1512),
    onSurface = Color(0xFFDFE4DF),
    surfaceVariant = Color(0xFF404943),
    onSurfaceVariant = Color(0xFFC0C9C1),
    surfaceContainerLowest = Color(0xFF0A0F0D),
    surfaceContainerLow = Color(0xFF171D19),
    surfaceContainer = Color(0xFF1B211D),
    surfaceContainerHigh = Color(0xFF252B27),
    surfaceContainerHighest = Color(0xFF303632),
    outline = Color(0xFF8A938C),
    outlineVariant = Color(0xFF404943),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

/**
 * Signature Deep Forest Emerald theme (#003320 surface palette).
 */
val DarkEmeraldThemeScheme = darkColorScheme(
    primary = Color(0xFF82E6BA),
    onPrimary = Color(0xFF003823),
    primaryContainer = Color(0xFF065639),
    onPrimaryContainer = Color(0xFFA7FAD4),
    secondary = Color(0xFFAED0BE),
    onSecondary = Color(0xFF193729),
    secondaryContainer = Color(0xFF0D442E),
    onSecondaryContainer = Color(0xFFCDEEE0),
    tertiary = Color(0xFFFFA451),
    onTertiary = Color(0xFF401B00),
    tertiaryContainer = Color(0xFF6D3300),
    onTertiaryContainer = Color(0xFFFFDFC4),
    background = Color(0xFF01140D),
    onBackground = Color(0xFFE3F2EA),
    surface = Color(0xFF011A11),
    onSurface = Color(0xFFE3F2EA),
    surfaceVariant = Color(0xFF113F2B),
    onSurfaceVariant = Color(0xFFB5CFC1),
    surfaceContainerLowest = Color(0xFF00100A),
    surfaceContainerLow = Color(0xFF002416),
    surfaceContainer = Color(0xFF003320),
    surfaceContainerHigh = Color(0xFF09422C),
    surfaceContainerHighest = Color(0xFF135038),
    outline = Color(0xFF8A938C),
    outlineVariant = Color(0xFF1C573E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

// -----------------------------------------------------------------------------
// 2. Cobalt (#2563EB) HCT-inspired Light & Dark Schemes
// -----------------------------------------------------------------------------

val CobaltLightScheme = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBE4FF),
    onPrimaryContainer = Color(0xFF001849),
    secondary = Color(0xFF565E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131B2C),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF341400),
    background = Color(0xFFF9F9FF),
    onBackground = Color(0xFF191B23),
    surface = Color(0xFFF9F9FF),
    onSurface = Color(0xFF191B23),
    surfaceVariant = Color(0xFFE1E2EC),
    onSurfaceVariant = Color(0xFF44464F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F3FA),
    surfaceContainer = Color(0xFFECEDF4),
    surfaceContainerHigh = Color(0xFFE6E8EF),
    surfaceContainerHighest = Color(0xFFE0E2E9),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

val CobaltDarkScheme = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF002A78),
    primaryContainer = Color(0xFF003EA8),
    onPrimaryContainer = Color(0xFFDBE4FF),
    secondary = Color(0xFFBEC6DC),
    onSecondary = Color(0xFF283041),
    secondaryContainer = Color(0xFF3F4759),
    onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFFFA451),
    onTertiary = Color(0xFF4B2100),
    tertiaryContainer = Color(0xFF6B3200),
    onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF11131A),
    onBackground = Color(0xFFE2E2EB),
    surface = Color(0xFF11131A),
    onSurface = Color(0xFFE2E2EB),
    surfaceVariant = Color(0xFF44464F),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFF0C0E14),
    surfaceContainerLow = Color(0xFF191B23),
    surfaceContainer = Color(0xFF1D2027),
    surfaceContainerHigh = Color(0xFF282A32),
    surfaceContainerHighest = Color(0xFF33353D),
    outline = Color(0xFF8E909A),
    outlineVariant = Color(0xFF44464F),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

// -----------------------------------------------------------------------------
// 3. Violet (#7C3AED) HCT-inspired Light & Dark Schemes
// -----------------------------------------------------------------------------

val VioletLightScheme = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DDFF),
    onPrimaryContainer = Color(0xFF22005D),
    secondary = Color(0xFF625B71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8DEF8),
    onSecondaryContainer = Color(0xFF1E192B),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF341400),
    background = Color(0xFFFCF8FF),
    onBackground = Color(0xFF1C1B20),
    surface = Color(0xFFFCF8FF),
    onSurface = Color(0xFF1C1B20),
    surfaceVariant = Color(0xFFE7E0EC),
    onSurfaceVariant = Color(0xFF49454E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F2FA),
    surfaceContainer = Color(0xFFF0ECF4),
    surfaceContainerHigh = Color(0xFFEAE6EF),
    surfaceContainerHighest = Color(0xFFE5E1E9),
    outline = Color(0xFF7A757F),
    outlineVariant = Color(0xFFCAC4CF),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

val VioletDarkScheme = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF3A0092),
    primaryContainer = Color(0xFF5316C3),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFCBC2DB),
    onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF4A4458),
    onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFFFA451),
    onTertiary = Color(0xFF4B2100),
    tertiaryContainer = Color(0xFF6B3200),
    onTertiaryContainer = Color(0xFFFFDCC2),
    background = Color(0xFF141218),
    onBackground = Color(0xFFE6E1E9),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E1E9),
    surfaceVariant = Color(0xFF49454E),
    onSurfaceVariant = Color(0xFFCAC4CF),
    surfaceContainerLowest = Color(0xFF0F0D13),
    surfaceContainerLow = Color(0xFF1C1B20),
    surfaceContainer = Color(0xFF211F26),
    surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF36343B),
    outline = Color(0xFF948F99),
    outlineVariant = Color(0xFF49454E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

// -----------------------------------------------------------------------------
// 4. Amber (#B45309) HCT-inspired Light & Dark Schemes
// -----------------------------------------------------------------------------

val AmberLightScheme = lightColorScheme(
    primary = Color(0xFFA04804),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC4),
    onPrimaryContainer = Color(0xFF341200),
    secondary = Color(0xFF745946),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDCC4),
    onSecondaryContainer = Color(0xFF2A1709),
    tertiary = Color(0xFF006B47),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF9CF4C9),
    onTertiaryContainer = Color(0xFF002114),
    background = Color(0xFFFFF8F5),
    onBackground = Color(0xFF221A14),
    surface = Color(0xFFFFF8F5),
    onSurface = Color(0xFF221A14),
    surfaceVariant = Color(0xFFF3DFD2),
    onSurfaceVariant = Color(0xFF51443B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFEF1EA),
    surfaceContainer = Color(0xFFF8EBE3),
    surfaceContainerHigh = Color(0xFFF2E6DE),
    surfaceContainerHighest = Color(0xFFECE0D8),
    outline = Color(0xFF83746A),
    outlineVariant = Color(0xFFD6C3B7),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

val AmberDarkScheme = darkColorScheme(
    primary = Color(0xFFFFB784),
    onPrimary = Color(0xFF542200),
    primaryContainer = Color(0xFF783400),
    onPrimaryContainer = Color(0xFFFFDCC4),
    secondary = Color(0xFFE3C0A8),
    onSecondary = Color(0xFF412B1B),
    secondaryContainer = Color(0xFF5A4130),
    onSecondaryContainer = Color(0xFFFFDCC4),
    tertiary = Color(0xFF80D8AE),
    onTertiary = Color(0xFF003824),
    tertiaryContainer = Color(0xFF005236),
    onTertiaryContainer = Color(0xFF9CF4C9),
    background = Color(0xFF19120D),
    onBackground = Color(0xFFEEE0D7),
    surface = Color(0xFF19120D),
    onSurface = Color(0xFFEEE0D7),
    surfaceVariant = Color(0xFF51443B),
    onSurfaceVariant = Color(0xFFD6C3B7),
    surfaceContainerLowest = Color(0xFF130D08),
    surfaceContainerLow = Color(0xFF221A14),
    surfaceContainer = Color(0xFF261E18),
    surfaceContainerHigh = Color(0xFF312822),
    surfaceContainerHighest = Color(0xFF3C332C),
    outline = Color(0xFF9E8E82),
    outlineVariant = Color(0xFF51443B),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

fun seedLightScheme(palette: SeedPalette): ColorScheme = when (palette) {
    SeedPalette.EMERALD -> EmeraldLightScheme
    SeedPalette.COBALT -> CobaltLightScheme
    SeedPalette.VIOLET -> VioletLightScheme
    SeedPalette.AMBER -> AmberLightScheme
}

fun seedDarkScheme(palette: SeedPalette): ColorScheme = when (palette) {
    SeedPalette.EMERALD -> DarkEmeraldThemeScheme
    SeedPalette.COBALT -> CobaltDarkScheme
    SeedPalette.VIOLET -> VioletDarkScheme
    SeedPalette.AMBER -> AmberDarkScheme
}

fun applyTrueOledSurfaces(base: ColorScheme): ColorScheme = base.copy(
    background = Color(0xFF000000),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF3F4F6),
    surfaceDim = Color(0xFF000000),
    surfaceBright = Color(0xFF1C1C22),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF08080A),
    surfaceContainer = Color(0xFF0D0D10),
    surfaceContainerHigh = Color(0xFF141418),
    surfaceContainerHighest = Color(0xFF1C1C22),
    surfaceVariant = Color(0xFF1C1C22),
    onSurfaceVariant = Color(0xFFB5B8C4),
    outline = Color(0xFF52525E),
    outlineVariant = Color(0xFF222228)
)

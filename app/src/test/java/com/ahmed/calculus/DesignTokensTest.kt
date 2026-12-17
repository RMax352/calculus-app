package com.ahmed.calculus

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.SeedPalette
import com.ahmed.calculus.core.settings.ThemeMode
import com.ahmed.calculus.ui.theme.AmberDarkScheme
import com.ahmed.calculus.ui.theme.AmberLightScheme
import com.ahmed.calculus.ui.theme.CobaltDarkScheme
import com.ahmed.calculus.ui.theme.CobaltLightScheme
import com.ahmed.calculus.ui.theme.DarkEmeraldThemeScheme
import com.ahmed.calculus.ui.theme.EmeraldLightScheme
import com.ahmed.calculus.ui.theme.VioletDarkScheme
import com.ahmed.calculus.ui.theme.VioletLightScheme
import com.ahmed.calculus.ui.theme.applyTrueOledSurfaces
import com.ahmed.calculus.ui.theme.buildCalculusColors
import com.ahmed.calculus.ui.theme.buildCalculusDesignTokens
import com.ahmed.calculus.ui.theme.buildCalculusTypography
import com.ahmed.calculus.ui.theme.seedDarkScheme
import com.ahmed.calculus.ui.theme.seedLightScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesignTokensTest {

    @Test
    fun defaultDarkEmeraldSchemeMatchesDesignMdCanonicalPalette() {
        val defaultSettings = AppSettings()
        assertEquals(ThemeMode.SYSTEM, defaultSettings.themeMode)
        assertEquals(SeedPalette.EMERALD, defaultSettings.seedPalette)

        val resolved = seedDarkScheme(defaultSettings.seedPalette)
        assertEquals(DarkEmeraldThemeScheme, resolved)

        // Foundation surfaces (DESIGN.md §2)
        assertEquals(Color(0xFF01140D), resolved.background)
        assertEquals(Color(0xFF011A11), resolved.surface)
        assertEquals(Color(0xFF00100A), resolved.surfaceContainerLowest)
        assertEquals(Color(0xFF113F2B), resolved.surfaceVariant)

        // Accents & interactive roles
        assertEquals(Color(0xFF82E6BA), resolved.primary)
        assertEquals(Color(0xFF003823), resolved.onPrimary)
        assertEquals(Color(0xFF065639), resolved.primaryContainer)
        assertEquals(Color(0xFFA7FAD4), resolved.onPrimaryContainer)
        assertEquals(Color(0xFFAED0BE), resolved.secondary)
        assertEquals(Color(0xFF0D442E), resolved.secondaryContainer)
        assertEquals(Color(0xFFCDEEE0), resolved.onSecondaryContainer)
        assertEquals(Color(0xFFFFA451), resolved.tertiary)

        // Typography & outline hierarchy
        assertEquals(Color(0xFFE3F2EA), resolved.onBackground)
        assertEquals(Color(0xFFE3F2EA), resolved.onSurface)
        assertEquals(Color(0xFFB5CFC1), resolved.onSurfaceVariant)
        assertEquals(Color(0xFF8A938C), resolved.outline)

        // Functional error role
        assertEquals(Color(0xFFFFB4AB), resolved.error)
        assertEquals(Color(0xFF690005), resolved.onError)
    }

    @Test
    fun trueOledAndOtherSeedPalettesPreserveContracts() {
        val oledScheme = applyTrueOledSurfaces(seedDarkScheme(SeedPalette.EMERALD))
        assertEquals(Color(0xFF000000), oledScheme.background)
        assertEquals(Color(0xFF000000), oledScheme.surface)
        assertEquals(Color(0xFF000000), oledScheme.surfaceContainerLowest)
        assertEquals(Color(0xFF222228), oledScheme.outlineVariant)
        assertEquals(Color(0xFF82E6BA), oledScheme.primary)

        assertEquals(EmeraldLightScheme, seedLightScheme(SeedPalette.EMERALD))
        assertEquals(CobaltLightScheme, seedLightScheme(SeedPalette.COBALT))
        assertEquals(VioletLightScheme, seedLightScheme(SeedPalette.VIOLET))
        assertEquals(AmberLightScheme, seedLightScheme(SeedPalette.AMBER))

        assertEquals(CobaltDarkScheme, seedDarkScheme(SeedPalette.COBALT))
        assertEquals(VioletDarkScheme, seedDarkScheme(SeedPalette.VIOLET))
        assertEquals(AmberDarkScheme, seedDarkScheme(SeedPalette.AMBER))
    }

    @Test
    fun designTokensMatchDarkLightAndTrueOledSpecs() {
        val typography = buildCalculusTypography(1.0f)

        val darkColors = buildCalculusColors(useDark = true, isTrueOled = false)
        val darkTokens = buildCalculusDesignTokens(
            colorScheme = seedDarkScheme(SeedPalette.EMERALD),
            calculusColors = darkColors,
            typography = typography,
            useDark = true
        )
        assertEquals(Color(0xFF00100A), darkTokens.displayWellContainer)
        assertEquals(Color(0xFF00100A), darkTokens.graphBackdropContainer)
        assertEquals(Color(0xFF011A11), darkTokens.sheetContainer)
        assertEquals(DarkEmeraldThemeScheme.surfaceContainerLow, darkTokens.didacticCardContainer)
        assertEquals(DarkEmeraldThemeScheme.surfaceContainerLow, darkTokens.toolCardContainer)
        assertEquals(20.dp, darkTokens.didacticCardCornerRadius)
        assertEquals(16.dp, darkTokens.didacticCardPadding)
        assertEquals(16.dp, darkTokens.toolCardCornerRadius)
        assertEquals(14.dp, darkTokens.toolCardPadding)
        assertEquals(48.dp, darkTokens.minKeyHeight)
        assertEquals(Color(0xFF4ADE80), darkTokens.verificationAccent)
        assertEquals(Color(0xFFFFA451), darkTokens.evaluateActionContainer)
        assertEquals(Color(0xFF2B1300), darkTokens.onEvaluateActionContainer)
        assertEquals("#FFA451", darkTokens.latexCursorHex)
        assertEquals("\\fgcolor{#FFA451}{\\vert}", darkTokens.latexCursorTex)
        assertEquals("tnum", darkTokens.liveScalarReadoutStyle.fontFeatureSettings)
        assertEquals("tnum", darkTokens.approxScalarReadoutStyle.fontFeatureSettings)
        assertEquals("tnum", darkTokens.graphAxisLabelStyle.fontFeatureSettings)
        assertEquals("tnum", darkTokens.graph3dAxisLabelStyle.fontFeatureSettings)

        val lightColors = buildCalculusColors(useDark = false, isTrueOled = false)
        val lightTokens = buildCalculusDesignTokens(
            colorScheme = seedLightScheme(SeedPalette.EMERALD),
            calculusColors = lightColors,
            typography = typography,
            useDark = false
        )
        assertEquals(EmeraldLightScheme.surfaceContainerLowest, lightTokens.displayWellContainer)
        assertEquals(EmeraldLightScheme.surfaceContainerLowest, lightTokens.graphBackdropContainer)
        assertEquals(EmeraldLightScheme.surface, lightTokens.sheetContainer)
        assertEquals(Color(0xFF16A34A), lightTokens.verificationAccent)
        assertEquals(Color(0xFFB45309), lightTokens.evaluateActionContainer)
        assertEquals(Color(0xFFFFFFFF), lightTokens.onEvaluateActionContainer)
        assertEquals("#B45309", lightTokens.latexCursorHex)
        assertEquals("\\fgcolor{#B45309}{\\vert}", lightTokens.latexCursorTex)

        val oledColors = buildCalculusColors(useDark = true, isTrueOled = true)
        val oledTokens = buildCalculusDesignTokens(
            colorScheme = applyTrueOledSurfaces(seedDarkScheme(SeedPalette.EMERALD)),
            calculusColors = oledColors,
            typography = typography,
            useDark = true
        )
        assertEquals(Color(0xFF000000), oledTokens.displayWellContainer)
        assertEquals(Color(0xFF222228), oledTokens.subtleBorder)
        assertEquals(Color(0xFF4ADE80), oledTokens.verificationAccent)
    }

    @Test
    fun noHardcodedHexColorLiteralsOutsideUiTheme() {
        val uiRoot = resolveUiSourceRoot()
        assertTrue("Expected UI source directory at ${uiRoot.absolutePath}", uiRoot.isDirectory)

        val themeDir = File(uiRoot, "theme").canonicalFile
        val rawColorLiteralRegex = Regex("""Color\(\s*0x[0-9A-Fa-f]{6,8}L?\s*\)""")
        val rawLatexHexRegex = Regex("""\\fgcolor\{#[0-9A-Fa-f]{3,8}\}""")

        var scannedFiles = 0
        val violations = mutableListOf<String>()

        uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { !it.canonicalFile.path.startsWith(themeDir.path + File.separator) }
            .sortedBy { it.path }
            .forEach { file ->
                scannedFiles++
                val relPath = file.relativeTo(uiRoot).path
                file.readLines().forEachIndexed { idx, line ->
                    if (rawColorLiteralRegex.containsMatchIn(line) || rawLatexHexRegex.containsMatchIn(line)) {
                        violations.add("$relPath:${idx + 1}: ${line.trim()}")
                    }
                }
            }

        assertTrue("Expected to scan Kotlin UI source files outside ui/theme/", scannedFiles > 0)
        assertTrue(
            "Found disallowed raw hex color literals outside ui/theme/:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    private fun resolveUiSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/ahmed/calculus/ui"),
            File("app/src/main/java/com/ahmed/calculus/ui")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: candidates.first()
    }
}

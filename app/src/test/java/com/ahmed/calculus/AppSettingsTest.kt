package com.ahmed.calculus.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun angleMode_nextCyclesThroughDegRadGrad() {
        assertEquals(AngleMode.RAD, AngleMode.DEG.next())
        assertEquals(AngleMode.GRAD, AngleMode.RAD.next())
        assertEquals(AngleMode.DEG, AngleMode.GRAD.next())
    }

    @Test
    fun defaultsAndBounds_matchExpectedOfflineM3eSpec() {
        val defaults = AppSettings()
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
        assertEquals(SeedPalette.EMERALD, defaults.seedPalette)
        assertEquals(0xFF003320L, SeedPalette.EMERALD.seedHex)
        assertEquals(KeyShapeStyle.GEOMETRIC, defaults.keyShapeStyle)
        assertEquals(AngleMode.RAD, defaults.angleMode)
        assertEquals(OutputNotation.NORMAL, defaults.outputNotation)
        assertEquals(DecimalSeparator.DOT, defaults.decimalSeparator)
        assertEquals(AppLanguage.PT_BR, defaults.language)
        assertEquals(1.0f, defaults.fontScale, 1e-6f)
        assertEquals(10, defaults.precision)
        assertFalse(defaults.useDynamicColor)
        assertTrue(defaults.hapticsEnabled)
        assertFalse(defaults.keepScreenOn)

        assertTrue(AppSettings.MIN_FONT_SCALE < AppSettings.MAX_FONT_SCALE)
        assertTrue(AppSettings.MIN_PRECISION < AppSettings.MAX_PRECISION)
        assertEquals("deg", AngleMode.DEG.wireValue)
        assertEquals("scientific", OutputNotation.SCIENTIFIC.wireValue)
        assertEquals(',', DecimalSeparator.COMMA.char)
        assertEquals("en", AppLanguage.EN.code)
    }

    @Test
    fun derivedPaletteState_matchesDynamicColorOverrideAcrossAllThemeModes() {
        for (mode in ThemeMode.entries) {
            val dynamicOff = AppSettings(themeMode = mode, useDynamicColor = false)
            val dynamicOn = AppSettings(themeMode = mode, useDynamicColor = true)

            if (mode == ThemeMode.DARK_EMERALD) {
                assertFalse(dynamicOff.isDynamicColorActive(dynamicColorSupported = true))
                assertFalse(dynamicOff.isSeedPaletteActive(dynamicColorSupported = true))
                assertFalse(dynamicOn.isDynamicColorActive(dynamicColorSupported = true))
                assertFalse(dynamicOn.isSeedPaletteActive(dynamicColorSupported = true))
                assertFalse(dynamicOn.isDynamicColorActive(dynamicColorSupported = false))
                assertFalse(dynamicOn.isSeedPaletteActive(dynamicColorSupported = false))
            } else {
                // Dynamic color disabled -> seed palette is active
                assertFalse(dynamicOff.isDynamicColorActive(dynamicColorSupported = true))
                assertTrue(dynamicOff.isSeedPaletteActive(dynamicColorSupported = true))
                assertFalse(dynamicOff.isDynamicColorActive(dynamicColorSupported = false))
                assertTrue(dynamicOff.isSeedPaletteActive(dynamicColorSupported = false))

                // Dynamic color enabled on Android 12+ -> dynamic color overrides seed palette
                assertTrue(dynamicOn.isDynamicColorActive(dynamicColorSupported = true))
                assertFalse(dynamicOn.isSeedPaletteActive(dynamicColorSupported = true))

                // Dynamic color enabled on Android < 12 -> falls back to seed palette
                assertFalse(dynamicOn.isDynamicColorActive(dynamicColorSupported = false))
                assertTrue(dynamicOn.isSeedPaletteActive(dynamicColorSupported = false))
            }
        }
    }
}

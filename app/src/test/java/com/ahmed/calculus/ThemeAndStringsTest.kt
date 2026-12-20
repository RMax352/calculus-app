package com.ahmed.calculus

import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.settings.ThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeAndStringsTest {

    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    @Test
    fun themeModeCapabilitiesDisableDynamicAndSeedOnlyForDarkEmerald() {
        assertTrue(ThemeMode.SYSTEM.supportsDynamicColor)
        assertTrue(ThemeMode.SYSTEM.supportsSeedPalette)

        assertTrue(ThemeMode.LIGHT.supportsDynamicColor)
        assertTrue(ThemeMode.LIGHT.supportsSeedPalette)

        assertFalse(ThemeMode.DARK_EMERALD.supportsDynamicColor)
        assertFalse(ThemeMode.DARK_EMERALD.supportsSeedPalette)

        assertTrue(ThemeMode.TRUE_OLED.supportsDynamicColor)
        assertTrue(ThemeMode.TRUE_OLED.supportsSeedPalette)
    }

    @Test
    fun newLocalizedStringsAreNonBlankAndFreeOfArabicLeakage() {
        val all = listOf(
            AppStrings.PtBr.pdfExportError,
            AppStrings.PtBr.settingsDarkEmeraldPaletteNote,
            AppStrings.En.pdfExportError,
            AppStrings.En.settingsDarkEmeraldPaletteNote
        )
        all.forEach { value ->
            assertTrue("Expected non-blank localized string", value.isNotBlank())
            assertFalse("Arabic leaked in string: $value", arabicRegex.containsMatchIn(value))
        }
    }
}

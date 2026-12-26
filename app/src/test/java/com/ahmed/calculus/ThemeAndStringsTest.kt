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
            AppStrings.PtBr.settingsDynamicColorPaletteNote,
            AppStrings.PtBr.undo,
            AppStrings.PtBr.clearHistoryConfirmTitle,
            AppStrings.PtBr.clearHistoryConfirmBody(1),
            AppStrings.PtBr.clearHistoryConfirmBody(5),
            AppStrings.PtBr.historyCleared(1),
            AppStrings.PtBr.historyCleared(5),
            AppStrings.PtBr.entryDeleted,
            AppStrings.PtBr.noSearchResults,
            AppStrings.PtBr.clearSearchFilters,
            AppStrings.PtBr.addToFavorites,
            AppStrings.PtBr.removeFromFavorites,
            AppStrings.PtBr.deleteHistoryEntry,
            AppStrings.PtBr.useResult,
            AppStrings.En.pdfExportError,
            AppStrings.En.settingsDarkEmeraldPaletteNote,
            AppStrings.En.settingsDynamicColorPaletteNote,
            AppStrings.En.undo,
            AppStrings.En.clearHistoryConfirmTitle,
            AppStrings.En.clearHistoryConfirmBody(1),
            AppStrings.En.clearHistoryConfirmBody(5),
            AppStrings.En.historyCleared(1),
            AppStrings.En.historyCleared(5),
            AppStrings.En.entryDeleted,
            AppStrings.En.noSearchResults,
            AppStrings.En.clearSearchFilters,
            AppStrings.En.addToFavorites,
            AppStrings.En.removeFromFavorites,
            AppStrings.En.deleteHistoryEntry,
            AppStrings.En.useResult
        )
        all.forEach { value ->
            assertTrue("Expected non-blank localized string", value.isNotBlank())
            assertFalse("Arabic leaked in string: $value", arabicRegex.containsMatchIn(value))
        }
    }
}

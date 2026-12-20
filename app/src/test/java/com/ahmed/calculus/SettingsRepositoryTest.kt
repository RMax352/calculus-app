package com.ahmed.calculus.core.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createDataStore(scope: TestScope, name: String) =
        PreferenceDataStoreFactory.create(
            scope = scope.backgroundScope,
            produceFile = { File(tempFolder.root, "$name.preferences_pb") }
        )

    @Test
    fun settings_defaultsUpdateClampingAndReset() = runTest {
        val ds = createDataStore(this, "settings_full")
        val repo = SettingsRepository(ds)

        assertEquals(AppSettings(), repo.settings.first())

        repo.setThemeMode(ThemeMode.TRUE_OLED)
        repo.setSeedPalette(SeedPalette.COBALT)
        repo.setKeyShapeStyle(KeyShapeStyle.ROUNDED)
        repo.setAngleMode(AngleMode.DEG)
        repo.setOutputNotation(OutputNotation.ENGINEERING)
        repo.setDecimalSeparator(DecimalSeparator.COMMA)
        repo.setLanguage(AppLanguage.EN)
        repo.setFontScale(9.9f) // should clamp to MAX_FONT_SCALE
        repo.setPrecision(1) // should clamp to MIN_PRECISION
        repo.setUseDynamicColor(true)
        repo.setHapticsEnabled(false)
        repo.setKeepScreenOn(true)

        val updated = repo.settings.first()
        assertEquals(ThemeMode.TRUE_OLED, updated.themeMode)
        assertEquals(SeedPalette.COBALT, updated.seedPalette)
        assertEquals(KeyShapeStyle.ROUNDED, updated.keyShapeStyle)
        assertEquals(AngleMode.DEG, updated.angleMode)
        assertEquals(OutputNotation.ENGINEERING, updated.outputNotation)
        assertEquals(DecimalSeparator.COMMA, updated.decimalSeparator)
        assertEquals(AppLanguage.EN, updated.language)
        assertEquals(AppSettings.MAX_FONT_SCALE, updated.fontScale, 1e-6f)
        assertEquals(AppSettings.MIN_PRECISION, updated.precision)
        assertTrue(updated.useDynamicColor)
        assertFalse(updated.hapticsEnabled)
        assertTrue(updated.keepScreenOn)

        repo.resetToDefaults()
        assertEquals(AppSettings(), repo.settings.first())
    }

    @Test
    fun settings_fallsBackToDefaultsOnCorruptEnumValues() = runTest {
        val ds = createDataStore(this, "settings_corrupt")
        ds.edit { prefs ->
            prefs[stringPreferencesKey("theme_mode")] = "NON_EXISTENT_THEME"
            prefs[stringPreferencesKey("angle_mode")] = "INVALID_ANGLE"
        }
        val repo = SettingsRepository(ds)
        val loaded = repo.settings.first()
        assertEquals(ThemeMode.SYSTEM, loaded.themeMode)
        assertEquals(AngleMode.RAD, loaded.angleMode)
    }
}

package com.ahmed.calculus.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings_prefs")

class SettingsRepository(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SEED_PALETTE = stringPreferencesKey("seed_palette")
        val KEY_SHAPE = stringPreferencesKey("key_shape")
        val ANGLE_MODE = stringPreferencesKey("angle_mode")
        val OUTPUT_NOTATION = stringPreferencesKey("output_notation")
        val DECIMAL_SEPARATOR = stringPreferencesKey("decimal_separator")
        val LANGUAGE = stringPreferencesKey("language")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val PRECISION = intPreferencesKey("precision")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }

    val settings: Flow<AppSettings> = dataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            AppSettings(
                themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.SYSTEM),
                seedPalette = enumOrDefault(prefs[Keys.SEED_PALETTE], SeedPalette.EMERALD),
                keyShapeStyle = enumOrDefault(prefs[Keys.KEY_SHAPE], KeyShapeStyle.GEOMETRIC),
                angleMode = enumOrDefault(prefs[Keys.ANGLE_MODE], AngleMode.RAD),
                outputNotation = enumOrDefault(prefs[Keys.OUTPUT_NOTATION], OutputNotation.NORMAL),
                decimalSeparator = enumOrDefault(prefs[Keys.DECIMAL_SEPARATOR], DecimalSeparator.DOT),
                language = enumOrDefault(prefs[Keys.LANGUAGE], AppLanguage.PT_BR),
                fontScale = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(
                    AppSettings.MIN_FONT_SCALE,
                    AppSettings.MAX_FONT_SCALE
                ),
                precision = (prefs[Keys.PRECISION] ?: 10).coerceIn(
                    AppSettings.MIN_PRECISION,
                    AppSettings.MAX_PRECISION
                ),
                useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSeedPalette(palette: SeedPalette) {
        dataStore.edit { it[Keys.SEED_PALETTE] = palette.name }
    }

    suspend fun setKeyShapeStyle(style: KeyShapeStyle) {
        dataStore.edit { it[Keys.KEY_SHAPE] = style.name }
    }

    suspend fun setAngleMode(mode: AngleMode) {
        dataStore.edit { it[Keys.ANGLE_MODE] = mode.name }
    }

    suspend fun setOutputNotation(notation: OutputNotation) {
        dataStore.edit { it[Keys.OUTPUT_NOTATION] = notation.name }
    }

    suspend fun setDecimalSeparator(separator: DecimalSeparator) {
        dataStore.edit { it[Keys.DECIMAL_SEPARATOR] = separator.name }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setFontScale(scale: Float) {
        val clamped = scale.coerceIn(AppSettings.MIN_FONT_SCALE, AppSettings.MAX_FONT_SCALE)
        dataStore.edit { it[Keys.FONT_SCALE] = clamped }
    }

    suspend fun setPrecision(precision: Int) {
        val clamped = precision.coerceIn(AppSettings.MIN_PRECISION, AppSettings.MAX_PRECISION)
        dataStore.edit { it[Keys.PRECISION] = clamped }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun resetToDefaults() {
        dataStore.edit { it.clear() }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}

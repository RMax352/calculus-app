package com.ahmed.calculus.core.settings

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK_EMERALD,
    TRUE_OLED;

    val supportsDynamicColor: Boolean
        get() = this != DARK_EMERALD

    val supportsSeedPalette: Boolean
        get() = this != DARK_EMERALD
}

enum class SeedPalette(val seedHex: Long) {
    EMERALD(0xFF003320L),
    COBALT(0xFF2563EBL),
    VIOLET(0xFF7C3AEDL),
    AMBER(0xFFB45309L)
}

enum class KeyShapeStyle {
    GEOMETRIC,
    ROUNDED,
    COMPACT
}

enum class AngleMode(val wireValue: String, val label: String) {
    DEG("deg", "DEG"),
    RAD("rad", "RAD"),
    GRAD("grad", "GRAD");

    fun next(): AngleMode = when (this) {
        DEG -> RAD
        RAD -> GRAD
        GRAD -> DEG
    }
}

enum class OutputNotation(val wireValue: String) {
    NORMAL("normal"),
    SCIENTIFIC("scientific"),
    ENGINEERING("engineering")
}

enum class DecimalSeparator(val char: Char) {
    DOT('.'),
    COMMA(',')
}

enum class AppLanguage(val code: String) {
    PT_BR("pt-BR"),
    EN("en")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val seedPalette: SeedPalette = SeedPalette.EMERALD,
    val keyShapeStyle: KeyShapeStyle = KeyShapeStyle.GEOMETRIC,
    val angleMode: AngleMode = AngleMode.RAD,
    val outputNotation: OutputNotation = OutputNotation.NORMAL,
    val decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    val language: AppLanguage = AppLanguage.PT_BR,
    val fontScale: Float = 1.0f,
    val precision: Int = 10,
    val useDynamicColor: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val keepScreenOn: Boolean = false
) {
    fun isDynamicColorActive(dynamicColorSupported: Boolean): Boolean =
        useDynamicColor && dynamicColorSupported && themeMode.supportsDynamicColor

    fun isSeedPaletteActive(dynamicColorSupported: Boolean): Boolean =
        themeMode.supportsSeedPalette && !isDynamicColorActive(dynamicColorSupported)

    companion object {
        const val MIN_FONT_SCALE = 0.85f
        const val MAX_FONT_SCALE = 1.30f
        const val MIN_PRECISION = 2
        const val MAX_PRECISION = 15
    }
}

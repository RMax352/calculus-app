package com.ahmed.calculus.ui

/**
 * Stable, locale-independent Compose test tags exposed as Android `resource-id` values
 * via `semantics { testTagsAsResourceId = true }` in [com.ahmed.calculus.CalculusApp].
 *
 * Keep these identifiers in sync with `BaselineProfileGenerator.kt` in `:baselineprofile`.
 */
object UiTestTags {
    const val NAV_DRAWER_BUTTON = "nav_drawer_button"

    const val SCREEN_CALCULATOR = "screen_calculator"
    const val SCREEN_GRAPH = "screen_graph"
    const val SCREEN_TOOLS = "screen_tools"
    const val SCREEN_LIBRARY = "screen_library"
    const val SCREEN_GUIDE = "screen_guide"
    const val SCREEN_SETTINGS = "screen_settings"

    const val CALC_STEPS_BUTTON = "calc_steps_button"

    const val KEYPAD_TAB_ALGEBRA = "keypad_tab_algebra"
    const val KEYPAD_TAB_TRIG = "keypad_tab_trig"
    const val KEYPAD_TAB_CALCULUS = "keypad_tab_calculus"
    const val KEYPAD_TAB_FUNCTIONS = "keypad_tab_functions"
    const val KEYPAD_TAB_TRIG_CONST = "keypad_tab_trig_const"

    const val KEYPAD_KEY_AC = "keypad_key_ac"
    const val KEYPAD_KEY_PARENS = "keypad_key_parens"
    const val KEYPAD_KEY_PERCENT = "keypad_key_percent"
    const val KEYPAD_KEY_DIV = "keypad_key_div"
    const val KEYPAD_KEY_7 = "keypad_key_7"
    const val KEYPAD_KEY_8 = "keypad_key_8"
    const val KEYPAD_KEY_9 = "keypad_key_9"
    const val KEYPAD_KEY_MUL = "keypad_key_mul"
    const val KEYPAD_KEY_4 = "keypad_key_4"
    const val KEYPAD_KEY_5 = "keypad_key_5"
    const val KEYPAD_KEY_6 = "keypad_key_6"
    const val KEYPAD_KEY_SUB = "keypad_key_sub"
    const val KEYPAD_KEY_1 = "keypad_key_1"
    const val KEYPAD_KEY_2 = "keypad_key_2"
    const val KEYPAD_KEY_3 = "keypad_key_3"
    const val KEYPAD_KEY_ADD = "keypad_key_add"
    const val KEYPAD_KEY_0 = "keypad_key_0"
    const val KEYPAD_KEY_DECIMAL = "keypad_key_decimal"
    const val KEYPAD_KEY_BACKSPACE = "keypad_key_backspace"
    const val KEYPAD_KEY_EQUALS = "keypad_key_equals"

    fun drawerItem(route: String): String = "drawer_item_$route"

    fun drawerKey(label: String): String {
        val slug = when (label) {
            "x" -> "x"
            "y" -> "y"
            "t" -> "t"
            "θ" -> "theta"
            "a/b" -> "frac"
            "x²" -> "x2"
            "xʸ" -> "xy"
            "√" -> "sqrt"
            "ⁿ√" -> "nroot"
            "(" -> "lparen"
            ")" -> "rparen"
            "π" -> "pi"
            "e" -> "e"
            "Ans" -> "ans"
            "INV" -> "inv"
            "HYP" -> "hyp"
            "ln" -> "ln"
            "log" -> "log"
            "|x|" -> "abs"
            "!" -> "fact"
            "," -> "comma"
            "d/dx" -> "ddx"
            "∫" -> "int"
            "lim" -> "lim"
            "∑" -> "sum"
            "'" -> "prime"
            "∞" -> "inf"
            "=" -> "eq"
            else -> label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        }
        return "keypad_drawer_$slug"
    }
}

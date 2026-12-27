package com.ahmed.calculus.core.expr

enum class ConstKind(val latex: String, val rustText: String, val sympyText: String, val label: String) {
    PI("\\pi ", "pi", "pi", "π"),
    E("e", "e", "e", "e"),
    INF("\\infty ", "oo", "oo", "∞"),
    ANS("\\mathrm{Ans}", "Ans", "Ans", "Ans")
}

enum class OpKind(val latex: String, val rustText: String, val sympyText: String, val display: String) {
    ADD("+", "+", "+", "+"),
    SUB("-", "-", "-", "−"),
    MUL("\\times ", "*", "*", "×"),
    DIV("\\div ", "/", "/", "÷"),
    POW("^", "^", "^", "^"),
    EQ("=", "=", "=", "="),
    COMMA(", ", ",", ",", ","),
    FACT("!", "!", "!", "!"),
    PERCENT("\\%", "%", "%", "%"),
    PRIME("'", "'", "'", "'")
}

data class Slot(
    val id: String,
    val nodes: MutableList<MathNode> = mutableListOf()
) {
    fun isEmpty(): Boolean = nodes.isEmpty()
    fun isNotEmpty(): Boolean = nodes.isNotEmpty()
}

sealed class MathNode {
    data class Digit(val ch: Char) : MathNode()
    data class Var(val name: String) : MathNode()
    data class Const(val symbol: ConstKind) : MathNode()
    data class Op(val kind: OpKind) : MathNode()
    data class Paren(val open: Boolean) : MathNode()
    data class Bracket(val open: Boolean) : MathNode()
    data class Command(val name: String, val body: Slot) : MathNode()
    data class Func(val name: String, val arg: Slot) : MathNode()
    data class Frac(val num: Slot, val den: Slot) : MathNode()
    data class Pow(val base: Slot, val exp: Slot) : MathNode()
    data class Sqrt(val index: Slot? = null, val radicand: Slot) : MathNode()
    data class LogBase(val base: Slot, val arg: Slot) : MathNode()
    data class Deriv(val variable: String = "x", val body: Slot) : MathNode()
    data class Integral(
        val body: Slot,
        val variable: String = "x",
        val lower: Slot? = null,
        val upper: Slot? = null
    ) : MathNode()

    data class Limit(
        val variable: String = "x",
        val target: Slot,
        val body: Slot
    ) : MathNode()

    data class Sum(
        val variable: String = "n",
        val lower: Slot,
        val upper: Slot,
        val body: Slot
    ) : MathNode()

    fun childSlots(): List<Slot> = when (this) {
        is Digit, is Var, is Const, is Op, is Paren, is Bracket -> emptyList()
        is Command -> listOf(body)
        is Func -> listOf(arg)
        is Frac -> listOf(num, den)
        is Pow -> listOf(base, exp)
        is Sqrt -> listOfNotNull(index, radicand)
        is LogBase -> listOf(base, arg)
        is Deriv -> listOf(body)
        is Integral -> if (lower != null && upper != null) listOf(lower, upper, body) else listOf(body)
        is Limit -> listOf(target, body)
        is Sum -> listOf(lower, upper, body)
    }
}

data class Cursor(
    val slotId: String,
    val index: Int
)

/**
 * Shared input tokens for both Home MathKeypad and GraphScreen/ToolsScreen keypads.
 */
sealed interface MathKeyToken {
    data class Digit(val ch: Char) : MathKeyToken
    data class Variable(val name: String) : MathKeyToken
    data class Constant(val kind: ConstKind) : MathKeyToken
    data class Operator(val kind: OpKind) : MathKeyToken
    data class Paren(val open: Boolean) : MathKeyToken
    data class Function(val name: String) : MathKeyToken
    data object Fraction : MathKeyToken
    data object Power : MathKeyToken
    data class PowerWithExponent(val exponent: String) : MathKeyToken
    data class Sqrt(val withIndex: Boolean = false) : MathKeyToken
    data object LogBase : MathKeyToken
    data class Derivative(val variable: String = "x") : MathKeyToken
    data class Integral(val definite: Boolean = false, val variable: String = "x") : MathKeyToken
    data class Limit(val variable: String = "x") : MathKeyToken
    data class Sum(val variable: String = "n") : MathKeyToken
    data object ParensPair : MathKeyToken
    data object MoveLeft : MathKeyToken
    data object MoveRight : MathKeyToken
    data object MoveUp : MathKeyToken
    data object MoveDown : MathKeyToken
    data object Backspace : MathKeyToken
    data object Clear : MathKeyToken
}

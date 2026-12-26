package com.ahmed.calculus.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.KeyShapeStyle
import com.ahmed.calculus.ui.theme.LocalCalculusColors
import com.ahmed.calculus.ui.theme.LocalUiStrings

internal const val MICRO_LABEL_ALPHA = 0.65f
internal const val CURSOR_UP_MICRO_HINT = "▲"
internal const val CURSOR_DOWN_MICRO_HINT = "▼"

internal enum class KeyRole {
    DIGIT,
    OPERATOR,
    CLEAR,
    EQUAL
}

internal enum class CalcDrawerTab {
    ALGEBRA,
    TRIG,
    CALCULUS;

    fun label(strings: UiStrings): String = when (this) {
        ALGEBRA -> strings.keypadTabAlgebra
        TRIG -> strings.keypadTabTrig
        CALCULUS -> strings.keypadTabCalculus
    }
}

internal enum class GraphDrawerTab {
    FUNCTIONS,
    TRIG_CONST;

    fun label(strings: UiStrings): String = when (this) {
        FUNCTIONS -> strings.keypadTabFunctions
        TRIG_CONST -> strings.keypadTabTrigConst
    }
}

internal data class KeyVariant(
    val label: String,
    val tokens: List<MathKeyToken>,
    val latex: String? = null
)

internal sealed interface DrawerKeySpec {
    data class Action(
        val label: String,
        val tokens: List<MathKeyToken>,
        val variants: List<KeyVariant> = emptyList(),
        val accent: Boolean = false,
        val latex: String? = null
    ) : DrawerKeySpec

    data class Toggle(
        val label: String,
        val active: Boolean,
        val onToggle: () -> Unit
    ) : DrawerKeySpec
}

internal data class KeypadLayoutMetrics(
    val rowSpacing: Dp,
    val colSpacing: Dp,
    val drawerGap: Dp,
    val primaryKeyHeight: Dp,
    val drawerKeyHeight: Dp = 48.dp,
    val layerControlBarHeight: Dp = 48.dp,
    val tabButtonHeight: Dp = 48.dp,
    val controlIconPillWidth: Dp = 48.dp,
    val controlIconPillHeight: Dp = 48.dp,
    val variantChipMinWidth: Dp = 48.dp,
    val variantChipHeight: Dp = 48.dp
)

internal fun keypadLayoutMetricsFor(
    style: KeyShapeStyle,
    isDrawerOpen: Boolean
): KeypadLayoutMetrics = when (style) {
    KeyShapeStyle.COMPACT -> KeypadLayoutMetrics(
        rowSpacing = 4.dp,
        colSpacing = 4.dp,
        drawerGap = 4.dp,
        primaryKeyHeight = 48.dp
    )
    KeyShapeStyle.GEOMETRIC, KeyShapeStyle.ROUNDED -> KeypadLayoutMetrics(
        rowSpacing = 6.dp,
        colSpacing = 8.dp,
        drawerGap = 6.dp,
        primaryKeyHeight = if (isDrawerOpen) 48.dp else 54.dp
    )
}

internal fun keypadButtonTextStyle(role: KeyRole, typography: Typography): TextStyle = when (role) {
    KeyRole.DIGIT -> typography.headlineMedium.copy(
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )
    KeyRole.EQUAL -> typography.displaySmall.copy(
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    )
    KeyRole.CLEAR -> typography.titleMedium.copy(
        fontWeight = FontWeight.Bold
    )
    KeyRole.OPERATOR -> typography.headlineSmall.copy(
        fontWeight = FontWeight.Medium
    )
}

internal fun drawerKeyTextStyle(
    label: String,
    isEmphasized: Boolean,
    typography: Typography
): TextStyle {
    val base = if (label.length >= 4) typography.labelMedium else typography.labelLarge
    return base.copy(fontWeight = if (isEmphasized) FontWeight.Bold else FontWeight.SemiBold)
}

internal fun layerTabTextStyle(selected: Boolean, typography: Typography): TextStyle =
    typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)

internal fun variantChipTextStyle(typography: Typography): TextStyle =
    typography.labelLarge.copy(fontWeight = FontWeight.Bold)

private fun trigFuncName(base: String, inv: Boolean, hyp: Boolean): String = when {
    inv && hyp -> "a${base}h"    // asinh, acosh, atanh
    inv -> "a$base"              // asin, acos, atan
    hyp -> "${base}h"            // sinh, cosh, tanh
    else -> base                 // sin, cos, tan
}

internal fun trigFuncLatex(base: String, inv: Boolean, hyp: Boolean): String = when {
    inv && hyp -> "\\${base}h^{-1}"
    inv -> "\\${base}^{-1}"
    hyp -> "\\${base}h"
    else -> "\\$base"
}

internal fun drawerKeyLatexTextSizeSp(latex: String): Float = when {
    latex.contains("\\frac") || latex.contains("\\int") || latex.contains("\\sum") -> 12.5f
    latex.contains("\\sqrt") -> 13.5f
    latex.contains("^{-1}") -> 12.5f
    latex.length <= 2 -> 16f
    else -> 14.5f
}

internal fun microHintLatexTextSizeSp(latex: String): Float = when {
    latex.contains("\\frac") || latex.contains("\\int") -> 8.5f
    latex.contains("\\sqrt") -> 9.5f
    else -> 10f
}

@Composable
fun MathKeypad(
    modifier: Modifier = Modifier,
    strings: UiStrings = AppStrings.PtBr,
    keyShapeStyle: KeyShapeStyle = KeyShapeStyle.GEOMETRIC,
    hapticsEnabled: Boolean = true,
    showGraphKeys: Boolean = false,
    showCalculusStrip: Boolean = true,
    decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    isSolving: Boolean = false,
    onInsertToken: (MathKeyToken) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val strings = LocalUiStrings.current
    var activeCalcTab by rememberSaveable { mutableStateOf(CalcDrawerTab.ALGEBRA) }
    var activeGraphTab by rememberSaveable { mutableStateOf(GraphDrawerTab.FUNCTIONS) }
    var drawerExpanded by rememberSaveable { mutableStateOf(true) }
    var invActive by rememberSaveable { mutableStateOf(false) }
    var hypActive by rememberSaveable { mutableStateOf(false) }

    val hasDrawerMode = showCalculusStrip || showGraphKeys
    val isDrawerOpen = hasDrawerMode && drawerExpanded

    val metrics = keypadLayoutMetricsFor(keyShapeStyle, isDrawerOpen)
    val rowSpacing = metrics.rowSpacing
    val colSpacing = metrics.colSpacing
    val keyHeight = metrics.primaryKeyHeight

    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val currentOnInsertToken by rememberUpdatedState(onInsertToken)

    val emitHaptic: (Boolean) -> Unit = remember(haptic) {
        { strong ->
            if (currentHapticsEnabled) {
                haptic.performHapticFeedback(
                    if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
                )
            }
        }
    }

    val sendToken: (MathKeyToken) -> Unit = remember(emitHaptic) {
        { token ->
            emitHaptic(false)
            currentOnInsertToken(token)
        }
    }

    val sendTokens: (List<MathKeyToken>, Boolean) -> Unit = remember(emitHaptic) {
        { tokens, strong ->
            emitHaptic(strong)
            tokens.forEach(currentOnInsertToken)
        }
    }

    val onToggleInv: () -> Unit = remember(emitHaptic) {
        {
            emitHaptic(false)
            invActive = !invActive
        }
    }

    val onToggleHyp: () -> Unit = remember(emitHaptic) {
        {
            emitHaptic(false)
            hypActive = !hypActive
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(rowSpacing)
    ) {
        if (showCalculusStrip) {
            val tabLabels = remember(strings) { CalcDrawerTab.entries.map { it.label(strings) } }
            LayerControlBar(
                tabs = tabLabels,
                selectedIndex = activeCalcTab.ordinal,
                drawerExpanded = drawerExpanded,
                strings = strings,
                metrics = metrics,
                onSelectTab = { idx ->
                    emitHaptic(false)
                    activeCalcTab = CalcDrawerTab.entries[idx]
                    if (!drawerExpanded) drawerExpanded = true
                },
                onMoveLeft = { sendToken(MathKeyToken.MoveLeft) },
                onMoveUp = {
                    emitHaptic(true)
                    onInsertToken(MathKeyToken.MoveUp)
                },
                onMoveRight = { sendToken(MathKeyToken.MoveRight) },
                onMoveDown = {
                    emitHaptic(true)
                    onInsertToken(MathKeyToken.MoveDown)
                },
                onToggleDrawer = {
                    emitHaptic(false)
                    drawerExpanded = !drawerExpanded
                }
            )

            AnimatedVisibility(
                visible = drawerExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val rows = remember(activeCalcTab, invActive, hypActive) {
                    buildCalculusDrawerRows(
                        tab = activeCalcTab,
                        invActive = invActive,
                        hypActive = hypActive,
                        onToggleInv = onToggleInv,
                        onToggleHyp = onToggleHyp
                    )
                }
                ScientificDrawerGrid(
                    rows = rows,
                    style = keyShapeStyle,
                    metrics = metrics,
                    hapticsEnabled = hapticsEnabled,
                    onExecuteTokens = sendTokens
                )
            }
        } else if (showGraphKeys) {
            val tabLabels = remember(strings) { GraphDrawerTab.entries.map { it.label(strings) } }
            LayerControlBar(
                tabs = tabLabels,
                selectedIndex = activeGraphTab.ordinal,
                drawerExpanded = drawerExpanded,
                strings = strings,
                metrics = metrics,
                onSelectTab = { idx ->
                    emitHaptic(false)
                    activeGraphTab = GraphDrawerTab.entries[idx]
                    if (!drawerExpanded) drawerExpanded = true
                },
                onMoveLeft = { sendToken(MathKeyToken.MoveLeft) },
                onMoveUp = {
                    emitHaptic(true)
                    onInsertToken(MathKeyToken.MoveUp)
                },
                onMoveRight = { sendToken(MathKeyToken.MoveRight) },
                onMoveDown = {
                    emitHaptic(true)
                    onInsertToken(MathKeyToken.MoveDown)
                },
                onToggleDrawer = {
                    emitHaptic(false)
                    drawerExpanded = !drawerExpanded
                }
            )

            AnimatedVisibility(
                visible = drawerExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val rows = remember(activeGraphTab) { buildGraphDrawerRows(activeGraphTab) }
                ScientificDrawerGrid(
                    rows = rows,
                    style = keyShapeStyle,
                    metrics = metrics,
                    hapticsEnabled = hapticsEnabled,
                    onExecuteTokens = sendTokens
                )
            }
        }

        // Row 1: AC, ( ), %, ÷
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(colSpacing)
        ) {
            KeypadButton(
                label = "AC",
                role = KeyRole.CLEAR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = {
                    emitHaptic(true)
                    onClear()
                }
            )
            KeypadButton(
                label = "( )",
                role = KeyRole.OPERATOR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.ParensPair) }
            )
            KeypadButton(
                label = "%",
                role = KeyRole.OPERATOR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Operator(OpKind.PERCENT)) }
            )
            KeypadButton(
                label = "÷",
                role = KeyRole.OPERATOR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Operator(OpKind.DIV)) }
            )
        }

        // Row 2: 7, 8, 9, ×
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(colSpacing)
        ) {
            KeypadButton(
                label = "7",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('7')) }
            )
            KeypadButton(
                label = "8",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('8')) }
            )
            KeypadButton(
                label = "9",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('9')) }
            )
            KeypadButton(
                label = "×",
                role = KeyRole.OPERATOR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Operator(OpKind.MUL)) }
            )
        }

        // Row 3: 4, 5, 6, −
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(colSpacing)
        ) {
            KeypadButton(
                label = "4",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('4')) }
            )
            KeypadButton(
                label = "5",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('5')) }
            )
            KeypadButton(
                label = "6",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('6')) }
            )
            KeypadButton(
                label = "−",
                role = KeyRole.OPERATOR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Operator(OpKind.SUB)) }
            )
        }

        // Row 4: 1, 2, 3, +
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(colSpacing)
        ) {
            KeypadButton(
                label = "1",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('1')) }
            )
            KeypadButton(
                label = "2",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('2')) }
            )
            KeypadButton(
                label = "3",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('3')) }
            )
            KeypadButton(
                label = "+",
                role = KeyRole.OPERATOR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Operator(OpKind.ADD)) }
            )
        }

        // Row 5: 0, ./,, ⌫, =
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(colSpacing)
        ) {
            KeypadButton(
                label = "0",
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('0')) }
            )
            KeypadButton(
                label = decimalSeparator.char.toString(),
                role = KeyRole.DIGIT,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = { sendToken(MathKeyToken.Digit('.')) }
            )
            KeypadIconButton(
                icon = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = strings.keypadBackspaceDesc,
                role = KeyRole.OPERATOR,
                style = keyShapeStyle,
                height = keyHeight,
                modifier = Modifier.weight(1f),
                onClick = {
                    emitHaptic(false)
                    onBackspace()
                },
                onLongClick = {
                    emitHaptic(true)
                    onClear()
                }
            )
            KeypadButton(
                label = "=",
                role = KeyRole.EQUAL,
                style = keyShapeStyle,
                height = keyHeight,
                isSolving = isSolving,
                modifier = Modifier.weight(1f),
                onClick = {
                    emitHaptic(true)
                    onSubmit()
                }
            )
        }
    }
}

internal fun buildCalculusDrawerRows(
    tab: CalcDrawerTab,
    invActive: Boolean,
    hypActive: Boolean,
    onToggleInv: () -> Unit,
    onToggleHyp: () -> Unit
): List<List<DrawerKeySpec>> = when (tab) {
    CalcDrawerTab.ALGEBRA -> listOf(
        listOf(
            DrawerKeySpec.Action(
                label = "x",
                latex = "x",
                tokens = listOf(MathKeyToken.Variable("x")),
                variants = listOf(
                    KeyVariant("y", listOf(MathKeyToken.Variable("y")), latex = "y"),
                    KeyVariant("z", listOf(MathKeyToken.Variable("z")), latex = "z"),
                    KeyVariant("t", listOf(MathKeyToken.Variable("t")), latex = "t"),
                    KeyVariant("θ", listOf(MathKeyToken.Variable("theta")), latex = "\\theta")
                )
            ),
            DrawerKeySpec.Action(
                label = "a/b",
                latex = "\\frac{a}{b}",
                tokens = listOf(MathKeyToken.Fraction)
            ),
            DrawerKeySpec.Action(
                label = "x²",
                latex = "x^{2}",
                tokens = listOf(
                    MathKeyToken.Power,
                    MathKeyToken.Digit('2'),
                    MathKeyToken.MoveRight
                )
            ),
            DrawerKeySpec.Action(
                label = "xʸ",
                latex = "x^{y}",
                tokens = listOf(MathKeyToken.Power),
                variants = listOf(
                    KeyVariant(
                        label = "x³",
                        latex = "x^{3}",
                        tokens = listOf(
                            MathKeyToken.Power,
                            MathKeyToken.Digit('3'),
                            MathKeyToken.MoveRight
                        )
                    ),
                    KeyVariant(
                        label = "eˣ",
                        latex = "e^{x}",
                        tokens = listOf(
                            MathKeyToken.Constant(ConstKind.E),
                            MathKeyToken.Power
                        )
                    ),
                    KeyVariant(
                        label = "10ˣ",
                        latex = "10^{x}",
                        tokens = listOf(
                            MathKeyToken.Digit('1'),
                            MathKeyToken.Digit('0'),
                            MathKeyToken.Power
                        )
                    )
                )
            ),
            DrawerKeySpec.Action(
                label = "√",
                latex = "\\sqrt{\\square}",
                tokens = listOf(MathKeyToken.Sqrt(withIndex = false)),
                variants = listOf(
                    KeyVariant(
                        label = "∛",
                        latex = "\\sqrt[3]{\\square}",
                        tokens = listOf(
                            MathKeyToken.Sqrt(withIndex = true),
                            MathKeyToken.Digit('3'),
                            MathKeyToken.MoveRight
                        )
                    )
                )
            )
        ),
        listOf(
            DrawerKeySpec.Action(
                label = "(",
                tokens = listOf(MathKeyToken.Paren(open = true))
            ),
            DrawerKeySpec.Action(
                label = ")",
                tokens = listOf(MathKeyToken.Paren(open = false))
            ),
            DrawerKeySpec.Action(
                label = "π",
                latex = "\\pi",
                tokens = listOf(MathKeyToken.Constant(ConstKind.PI))
            ),
            DrawerKeySpec.Action(
                label = "e",
                latex = "e",
                tokens = listOf(MathKeyToken.Constant(ConstKind.E))
            ),
            DrawerKeySpec.Action(
                label = "Ans",
                tokens = listOf(MathKeyToken.Constant(ConstKind.ANS))
            )
        )
    )

    CalcDrawerTab.TRIG -> {
        val sinFn = trigFuncName("sin", invActive, hypActive)
        val cosFn = trigFuncName("cos", invActive, hypActive)
        val tanFn = trigFuncName("tan", invActive, hypActive)
        listOf(
            listOf(
                DrawerKeySpec.Toggle(
                    label = "INV",
                    active = invActive,
                    onToggle = onToggleInv
                ),
                DrawerKeySpec.Toggle(
                    label = "HYP",
                    active = hypActive,
                    onToggle = onToggleHyp
                ),
                DrawerKeySpec.Action(
                    label = sinFn,
                    latex = trigFuncLatex("sin", invActive, hypActive),
                    tokens = listOf(MathKeyToken.Function(sinFn))
                ),
                DrawerKeySpec.Action(
                    label = cosFn,
                    latex = trigFuncLatex("cos", invActive, hypActive),
                    tokens = listOf(MathKeyToken.Function(cosFn))
                ),
                DrawerKeySpec.Action(
                    label = tanFn,
                    latex = trigFuncLatex("tan", invActive, hypActive),
                    tokens = listOf(MathKeyToken.Function(tanFn))
                )
            ),
            listOf(
                DrawerKeySpec.Action(
                    label = "ln",
                    latex = "\\ln",
                    tokens = listOf(MathKeyToken.Function("ln"))
                ),
                DrawerKeySpec.Action(
                    label = "log",
                    latex = "\\log",
                    tokens = listOf(MathKeyToken.Function("log"))
                ),
                DrawerKeySpec.Action(
                    label = "|x|",
                    latex = "\\left|x\\right|",
                    tokens = listOf(MathKeyToken.Function("abs"))
                ),
                DrawerKeySpec.Action(
                    label = "!",
                    latex = "n!",
                    tokens = listOf(MathKeyToken.Operator(OpKind.FACT))
                ),
                DrawerKeySpec.Action(
                    label = ",",
                    tokens = listOf(MathKeyToken.Operator(OpKind.COMMA))
                )
            )
        )
    }

    CalcDrawerTab.CALCULUS -> listOf(
        listOf(
            DrawerKeySpec.Action(
                label = "d/dx",
                latex = "\\frac{d}{dx}",
                tokens = listOf(MathKeyToken.Derivative("x")),
                accent = true,
                variants = listOf(
                    KeyVariant("d/dt", listOf(MathKeyToken.Derivative("t")), latex = "\\frac{d}{dt}"),
                    KeyVariant("d/dy", listOf(MathKeyToken.Derivative("y")), latex = "\\frac{d}{dy}")
                )
            ),
            DrawerKeySpec.Action(
                label = "∫",
                latex = "\\int",
                tokens = listOf(MathKeyToken.Integral(definite = false, variable = "x")),
                accent = true,
                variants = listOf(
                    KeyVariant(
                        "∫ₐᵇ",
                        listOf(MathKeyToken.Integral(definite = true, variable = "x")),
                        latex = "\\int_{a}^{b}"
                    )
                )
            ),
            DrawerKeySpec.Action(
                label = "lim",
                latex = "\\lim",
                tokens = listOf(MathKeyToken.Limit("x")),
                accent = true
            ),
            DrawerKeySpec.Action(
                label = "∑",
                latex = "\\sum",
                tokens = listOf(MathKeyToken.Sum("n")),
                accent = true
            ),
            DrawerKeySpec.Action(
                label = "ⁿ√",
                latex = "\\sqrt[n]{\\square}",
                tokens = listOf(MathKeyToken.Sqrt(withIndex = true)),
                accent = true
            )
        ),
        listOf(
            DrawerKeySpec.Action(
                label = "y",
                latex = "y",
                tokens = listOf(MathKeyToken.Variable("y"))
            ),
            DrawerKeySpec.Action(
                label = "t",
                latex = "t",
                tokens = listOf(MathKeyToken.Variable("t"))
            ),
            DrawerKeySpec.Action(
                label = "'",
                latex = "f'",
                tokens = listOf(MathKeyToken.Operator(OpKind.PRIME))
            ),
            DrawerKeySpec.Action(
                label = "∞",
                latex = "\\infty",
                tokens = listOf(MathKeyToken.Constant(ConstKind.INF))
            ),
            DrawerKeySpec.Action(
                label = "=",
                tokens = listOf(MathKeyToken.Operator(OpKind.EQ))
            )
        )
    )
}

internal fun buildGraphDrawerRows(tab: GraphDrawerTab): List<List<DrawerKeySpec>> = when (tab) {
    GraphDrawerTab.FUNCTIONS -> listOf(
        listOf(
            DrawerKeySpec.Action(
                label = "x",
                latex = "x",
                tokens = listOf(MathKeyToken.Variable("x")),
                variants = listOf(
                    KeyVariant("z", listOf(MathKeyToken.Variable("z")), latex = "z"),
                    KeyVariant("a", listOf(MathKeyToken.Variable("a")), latex = "a"),
                    KeyVariant("b", listOf(MathKeyToken.Variable("b")), latex = "b")
                )
            ),
            DrawerKeySpec.Action(
                label = "y",
                latex = "y",
                tokens = listOf(MathKeyToken.Variable("y"))
            ),
            DrawerKeySpec.Action(
                label = "t",
                latex = "t",
                tokens = listOf(MathKeyToken.Variable("t"))
            ),
            DrawerKeySpec.Action(
                label = "θ",
                latex = "\\theta",
                tokens = listOf(MathKeyToken.Variable("theta"))
            ),
            DrawerKeySpec.Action(
                label = "=",
                tokens = listOf(MathKeyToken.Operator(OpKind.EQ))
            )
        ),
        listOf(
            DrawerKeySpec.Action(
                label = "(",
                tokens = listOf(MathKeyToken.Paren(open = true))
            ),
            DrawerKeySpec.Action(
                label = ")",
                tokens = listOf(MathKeyToken.Paren(open = false))
            ),
            DrawerKeySpec.Action(
                label = "xʸ",
                latex = "x^{y}",
                tokens = listOf(MathKeyToken.Power),
                variants = listOf(
                    KeyVariant(
                        label = "x²",
                        latex = "x^{2}",
                        tokens = listOf(
                            MathKeyToken.Power,
                            MathKeyToken.Digit('2'),
                            MathKeyToken.MoveRight
                        )
                    ),
                    KeyVariant(
                        label = "x³",
                        latex = "x^{3}",
                        tokens = listOf(
                            MathKeyToken.Power,
                            MathKeyToken.Digit('3'),
                            MathKeyToken.MoveRight
                        )
                    ),
                    KeyVariant(
                        label = "eˣ",
                        latex = "e^{x}",
                        tokens = listOf(
                            MathKeyToken.Constant(ConstKind.E),
                            MathKeyToken.Power
                        )
                    )
                )
            ),
            DrawerKeySpec.Action(
                label = "√",
                latex = "\\sqrt{\\square}",
                tokens = listOf(MathKeyToken.Sqrt(withIndex = false)),
                variants = listOf(
                    KeyVariant(
                        label = "∛",
                        latex = "\\sqrt[3]{\\square}",
                        tokens = listOf(
                            MathKeyToken.Sqrt(withIndex = true),
                            MathKeyToken.Digit('3'),
                            MathKeyToken.MoveRight
                        )
                    )
                )
            ),
            DrawerKeySpec.Action(
                label = "π",
                latex = "\\pi",
                tokens = listOf(MathKeyToken.Constant(ConstKind.PI))
            )
        )
    )

    GraphDrawerTab.TRIG_CONST -> listOf(
        listOf(
            DrawerKeySpec.Action(
                label = "sin",
                latex = "\\sin",
                tokens = listOf(MathKeyToken.Function("sin")),
                variants = listOf(
                    KeyVariant("asin", listOf(MathKeyToken.Function("asin")), latex = "\\sin^{-1}"),
                    KeyVariant("sinh", listOf(MathKeyToken.Function("sinh")), latex = "\\sinh")
                )
            ),
            DrawerKeySpec.Action(
                label = "cos",
                latex = "\\cos",
                tokens = listOf(MathKeyToken.Function("cos")),
                variants = listOf(
                    KeyVariant("acos", listOf(MathKeyToken.Function("acos")), latex = "\\cos^{-1}"),
                    KeyVariant("cosh", listOf(MathKeyToken.Function("cosh")), latex = "\\cosh")
                )
            ),
            DrawerKeySpec.Action(
                label = "tan",
                latex = "\\tan",
                tokens = listOf(MathKeyToken.Function("tan")),
                variants = listOf(
                    KeyVariant("atan", listOf(MathKeyToken.Function("atan")), latex = "\\tan^{-1}"),
                    KeyVariant("tanh", listOf(MathKeyToken.Function("tanh")), latex = "\\tanh")
                )
            ),
            DrawerKeySpec.Action(
                label = "ln",
                latex = "\\ln",
                tokens = listOf(MathKeyToken.Function("ln"))
            ),
            DrawerKeySpec.Action(
                label = "log",
                latex = "\\log",
                tokens = listOf(MathKeyToken.Function("log"))
            )
        ),
        listOf(
            DrawerKeySpec.Action(
                label = "|x|",
                latex = "\\left|x\\right|",
                tokens = listOf(MathKeyToken.Function("abs"))
            ),
            DrawerKeySpec.Action(
                label = "!",
                latex = "n!",
                tokens = listOf(MathKeyToken.Operator(OpKind.FACT))
            ),
            DrawerKeySpec.Action(
                label = "e",
                latex = "e",
                tokens = listOf(MathKeyToken.Constant(ConstKind.E))
            ),
            DrawerKeySpec.Action(
                label = ",",
                tokens = listOf(MathKeyToken.Operator(OpKind.COMMA))
            ),
            DrawerKeySpec.Action(
                label = "Ans",
                tokens = listOf(MathKeyToken.Constant(ConstKind.ANS))
            )
        )
    )
}

internal fun shouldUseStackedLayerControlBar(
    maxWidth: Dp,
    fontScale: Float
): Boolean = maxWidth <= 380.dp || fontScale > 1.15f

@Composable
private fun LayerControlBar(
    tabs: List<String>,
    selectedIndex: Int,
    drawerExpanded: Boolean,
    strings: UiStrings,
    metrics: KeypadLayoutMetrics,
    onSelectTab: (Int) -> Unit,
    onMoveLeft: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveRight: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleDrawer: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stacked = shouldUseStackedLayerControlBar(maxWidth = maxWidth, fontScale = fontScale)
        if (stacked) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SegmentedLayerTabs(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    drawerExpanded = drawerExpanded,
                    metrics = metrics,
                    onSelectTab = onSelectTab,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(metrics.layerControlBarHeight)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LayerControlIconPills(
                        drawerExpanded = drawerExpanded,
                        strings = strings,
                        metrics = metrics,
                        onMoveLeft = onMoveLeft,
                        onMoveUp = onMoveUp,
                        onMoveRight = onMoveRight,
                        onMoveDown = onMoveDown,
                        onToggleDrawer = onToggleDrawer
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(metrics.layerControlBarHeight),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SegmentedLayerTabs(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    drawerExpanded = drawerExpanded,
                    metrics = metrics,
                    onSelectTab = onSelectTab,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                LayerControlIconPills(
                    drawerExpanded = drawerExpanded,
                    strings = strings,
                    metrics = metrics,
                    onMoveLeft = onMoveLeft,
                    onMoveUp = onMoveUp,
                    onMoveRight = onMoveRight,
                    onMoveDown = onMoveDown,
                    onToggleDrawer = onToggleDrawer
                )
            }
        }
    }
}

@Composable
private fun SegmentedLayerTabs(
    tabs: List<String>,
    selectedIndex: Int,
    drawerExpanded: Boolean,
    metrics: KeypadLayoutMetrics,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val border = LocalCalculusColors.current.subtleBorder

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainer,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, label ->
                val selected = index == selectedIndex && drawerExpanded
                val bg = if (selected) colors.primaryContainer else Color.Transparent
                val fg = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                Surface(
                    onClick = { onSelectTab(index) },
                    modifier = Modifier
                        .weight(1f)
                        .height(metrics.tabButtonHeight),
                    shape = RoundedCornerShape(16.dp),
                    color = bg,
                    contentColor = fg
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = label,
                            style = layerTabTextStyle(selected, MaterialTheme.typography),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerControlIconPills(
    drawerExpanded: Boolean,
    strings: UiStrings,
    metrics: KeypadLayoutMetrics,
    onMoveLeft: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveRight: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleDrawer: () -> Unit
) {
    ControlIconPill(
        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
        contentDescription = strings.keypadCursorLeftDesc,
        onLongClickLabel = strings.keypadCursorUpDesc,
        microHint = CURSOR_UP_MICRO_HINT,
        width = metrics.controlIconPillWidth,
        height = metrics.controlIconPillHeight,
        onClick = onMoveLeft,
        onLongClick = onMoveUp
    )
    ControlIconPill(
        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = strings.keypadCursorRightDesc,
        onLongClickLabel = strings.keypadCursorDownDesc,
        microHint = CURSOR_DOWN_MICRO_HINT,
        width = metrics.controlIconPillWidth,
        height = metrics.controlIconPillHeight,
        onClick = onMoveRight,
        onLongClick = onMoveDown
    )
    ControlIconPill(
        icon = if (drawerExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
        contentDescription = if (drawerExpanded) strings.keypadCollapseDrawerDesc else strings.keypadExpandDrawerDesc,
        width = metrics.controlIconPillWidth,
        height = metrics.controlIconPillHeight,
        selected = !drawerExpanded,
        onClick = onToggleDrawer
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlIconPill(
    icon: ImageVector,
    contentDescription: String,
    width: Dp,
    height: Dp,
    selected: Boolean = false,
    microHint: String? = null,
    onLongClickLabel: String? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (selected) colors.primaryContainer else colors.surfaceContainerHigh
    val fg = if (selected) colors.onPrimaryContainer else colors.onSurface
    val shape = RoundedCornerShape(14.dp)

    Surface(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel
            ),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (microHint != null) {
                Text(
                    text = microHint,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = MICRO_LABEL_ALPHA),
                    maxLines = 1,
                    softWrap = false
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(20.dp)
            )
        }
    }
}

@Composable
private fun ScientificDrawerGrid(
    rows: List<List<DrawerKeySpec>>,
    style: KeyShapeStyle,
    metrics: KeypadLayoutMetrics,
    hapticsEnabled: Boolean,
    onExecuteTokens: (tokens: List<MathKeyToken>, fromVariant: Boolean) -> Unit
) {
    val gap = metrics.drawerGap

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                for (spec in row) {
                    DrawerKeyButton(
                        spec = spec,
                        style = style,
                        metrics = metrics,
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        onExecuteTokens = onExecuteTokens
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerKeyButton(
    spec: DrawerKeySpec,
    style: KeyShapeStyle,
    metrics: KeypadLayoutMetrics,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier,
    onExecuteTokens: (tokens: List<MathKeyToken>, fromVariant: Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme
    val border = LocalCalculusColors.current.subtleBorder

    var showVariantsPopup by remember { mutableStateOf(false) }

    val shape = drawerKeyShapeFor(style)

    val label: String
    val latex: String?
    val isActiveToggle: Boolean
    val isAccent: Boolean
    val variants: List<KeyVariant>

    when (spec) {
        is DrawerKeySpec.Action -> {
            label = spec.label
            latex = spec.latex
            isActiveToggle = false
            isAccent = spec.accent
            variants = spec.variants
        }
        is DrawerKeySpec.Toggle -> {
            label = spec.label
            latex = null
            isActiveToggle = spec.active
            isAccent = false
            variants = emptyList()
        }
    }

    val (bg, fg) = when {
        isActiveToggle -> scheme.primaryContainer to scheme.onPrimaryContainer
        isAccent -> scheme.secondaryContainer.copy(alpha = 0.72f) to scheme.onSecondaryContainer
        else -> scheme.surfaceContainerHigh to scheme.onSurface
    }
    val borderColor = if (isActiveToggle) {
        scheme.primary.copy(alpha = 0.5f)
    } else {
        border
    }

    val strings = LocalUiStrings.current
    val spokenLabel = strings.keyLabelSpoken(label)

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(metrics.drawerKeyHeight)
                .clip(shape)
                .semantics { contentDescription = spokenLabel }
                .combinedClickable(
                    onClick = {
                        when (spec) {
                            is DrawerKeySpec.Action -> onExecuteTokens(spec.tokens, false)
                            is DrawerKeySpec.Toggle -> spec.onToggle()
                        }
                    },
                    onLongClick = if (variants.isNotEmpty()) {
                        {
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            showVariantsPopup = true
                        }
                    } else {
                        null
                    }
                ),
            shape = shape,
            color = bg,
            contentColor = fg,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (variants.isNotEmpty()) {
                    val hintVariant = variants.first()
                    val hintTex = hintVariant.latex
                    if (hintTex != null) {
                        LatexView(
                            tex = hintTex,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 4.dp),
                            textSizeSp = microHintLatexTextSizeSp(hintTex),
                            color = fg.copy(alpha = MICRO_LABEL_ALPHA),
                            displayMode = false,
                            spokenDescription = "",
                            paddingPx = 0,
                            fallbackText = hintVariant.label,
                            scaleWithMathFont = false
                        )
                    } else {
                        Text(
                            text = hintVariant.label,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = fg.copy(alpha = MICRO_LABEL_ALPHA),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
                if (latex != null) {
                    LatexView(
                        tex = latex,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(
                                top = if (variants.isNotEmpty()) 8.dp else 0.dp,
                                start = 3.dp,
                                end = 3.dp
                            ),
                        textSizeSp = drawerKeyLatexTextSizeSp(latex),
                        color = fg,
                        displayMode = false,
                        spokenDescription = spokenLabel,
                        paddingPx = 1,
                        fallbackText = label,
                        scaleWithMathFont = false
                    )
                } else {
                    Text(
                        text = label,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(top = if (variants.isNotEmpty()) 6.dp else 0.dp),
                        style = drawerKeyTextStyle(
                            label = label,
                            isEmphasized = isActiveToggle || isAccent,
                            typography = MaterialTheme.typography
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }

        if (showVariantsPopup && variants.isNotEmpty()) {
            val popupOffsetY = with(density) { (-62).dp.roundToPx() }
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, popupOffsetY),
                onDismissRequest = { showVariantsPopup = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = scheme.surfaceContainerHighest,
                    contentColor = scheme.onSurface,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, scheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (variant in variants) {
                            val variantSpoken = strings.keyLabelSpoken(variant.label)
                            Surface(
                                onClick = {
                                    showVariantsPopup = false
                                    onExecuteTokens(variant.tokens, true)
                                },
                                modifier = Modifier.semantics { contentDescription = variantSpoken },
                                shape = RoundedCornerShape(14.dp),
                                color = scheme.secondaryContainer,
                                contentColor = scheme.onSecondaryContainer
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(min = metrics.variantChipMinWidth)
                                        .height(metrics.variantChipHeight)
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (variant.latex != null) {
                                        LatexView(
                                            tex = variant.latex,
                                            textSizeSp = drawerKeyLatexTextSizeSp(variant.latex),
                                            color = scheme.onSecondaryContainer,
                                            displayMode = false,
                                            spokenDescription = variantSpoken,
                                            paddingPx = 1,
                                            fallbackText = variant.label,
                                            scaleWithMathFont = false
                                        )
                                    } else {
                                        Text(
                                            text = variant.label,
                                            style = variantChipTextStyle(MaterialTheme.typography),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadButton(
    label: String,
    role: KeyRole,
    style: KeyShapeStyle,
    height: Dp,
    modifier: Modifier = Modifier,
    isSolving: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val shape = keyShapeFor(role, style)
    val (bg, fg) = colorsForRole(role, isSolving)
    val strings = LocalUiStrings.current
    val spokenLabel = strings.keyLabelSpoken(label)

    Surface(
        modifier = modifier
            .height(height)
            .clip(shape)
            .semantics { contentDescription = spokenLabel }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = if (LocalCalculusColors.current.isTrueOled && role == KeyRole.DIGIT) {
            BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
        } else {
            null
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isSolving && role == KeyRole.EQUAL) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = fg,
                    strokeWidth = 2.5.dp
                )
            } else {
                Text(
                    text = label,
                    style = keypadButtonTextStyle(role, MaterialTheme.typography),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadIconButton(
    icon: ImageVector,
    contentDescription: String,
    role: KeyRole,
    style: KeyShapeStyle,
    height: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val shape = keyShapeFor(role, style)
    val (bg, fg) = colorsForRole(role, isSolving = false)

    Surface(
        modifier = modifier
            .height(height)
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = shape,
        color = bg,
        contentColor = fg
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

private val DrawerShapeCompact = RoundedCornerShape(10.dp)
private val DrawerShapeGeometric = RoundedCornerShape(13.dp)
private val DrawerShapeRounded = RoundedCornerShape(20.dp)

private val KeyShapeCompact = RoundedCornerShape(10.dp)
private val KeyShapeGeometricDigit = RoundedCornerShape(16.dp)
private val KeyShapePill = RoundedCornerShape(28.dp)

internal fun drawerKeyShapeFor(style: KeyShapeStyle): RoundedCornerShape = when (style) {
    KeyShapeStyle.COMPACT -> DrawerShapeCompact
    KeyShapeStyle.GEOMETRIC -> DrawerShapeGeometric
    KeyShapeStyle.ROUNDED -> DrawerShapeRounded
}

internal fun keyShapeFor(
    role: KeyRole,
    style: KeyShapeStyle
): RoundedCornerShape = when (style) {
    KeyShapeStyle.GEOMETRIC -> when (role) {
        KeyRole.DIGIT -> KeyShapeGeometricDigit
        KeyRole.OPERATOR, KeyRole.CLEAR, KeyRole.EQUAL -> KeyShapePill
    }
    KeyShapeStyle.ROUNDED -> KeyShapePill
    KeyShapeStyle.COMPACT -> KeyShapeCompact
}

@Composable
private fun colorsForRole(role: KeyRole, isSolving: Boolean): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    val calc = LocalCalculusColors.current
    return when (role) {
        KeyRole.DIGIT -> scheme.surfaceContainerHigh to scheme.onSurface
        KeyRole.OPERATOR -> scheme.secondaryContainer to scheme.onSecondaryContainer
        KeyRole.CLEAR -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        KeyRole.EQUAL -> (if (isSolving) calc.equalActiveContainer else calc.equalContainer) to calc.onEqualContainer
    }
}

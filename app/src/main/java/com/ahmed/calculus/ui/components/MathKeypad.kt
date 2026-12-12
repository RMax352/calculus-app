package com.ahmed.calculus.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.KeyShapeStyle
import com.ahmed.calculus.ui.theme.LocalCalculusColors

private enum class KeyRole {
    DIGIT,
    OPERATOR,
    CLEAR,
    EQUAL
}

@Composable
fun MathKeypad(
    modifier: Modifier = Modifier,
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
    var invActive by rememberSaveable { mutableStateOf(false) }
    var stripExpanded by rememberSaveable { mutableStateOf(false) }

    val rowSpacing = if (keyShapeStyle == KeyShapeStyle.COMPACT) 6.dp else 8.dp
    val colSpacing = if (keyShapeStyle == KeyShapeStyle.COMPACT) 6.dp else 8.dp
    val keyHeight = when (keyShapeStyle) {
        KeyShapeStyle.COMPACT -> 46.dp
        KeyShapeStyle.GEOMETRIC, KeyShapeStyle.ROUNDED -> 54.dp
    }

    fun emitHaptic(strong: Boolean = false) {
        if (!hapticsEnabled) return
        haptic.performHapticFeedback(
            if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove
        )
    }

    fun sendToken(token: MathKeyToken) {
        emitHaptic(false)
        onInsertToken(token)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(rowSpacing)
    ) {
        if (showCalculusStrip) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StripChip(
                        label = "INV",
                        selected = invActive,
                        onClick = {
                            emitHaptic(false)
                            invActive = !invActive
                        }
                    )
                    StripChip(
                        label = if (invActive) "asin" else "sin",
                        onClick = { sendToken(MathKeyToken.Function(if (invActive) "asin" else "sin")) }
                    )
                    StripChip(
                        label = if (invActive) "acos" else "cos",
                        onClick = { sendToken(MathKeyToken.Function(if (invActive) "acos" else "cos")) }
                    )
                    StripChip(
                        label = if (invActive) "atan" else "tan",
                        onClick = { sendToken(MathKeyToken.Function(if (invActive) "atan" else "tan")) }
                    )
                    StripChip(
                        label = "ln",
                        onClick = { sendToken(MathKeyToken.Function("ln")) }
                    )
                    StripChip(
                        label = "√",
                        onClick = { sendToken(MathKeyToken.Sqrt(false)) }
                    )
                    StripChip(
                        label = "xʸ",
                        onClick = { sendToken(MathKeyToken.Power) }
                    )
                    StripChip(
                        label = "π",
                        onClick = { sendToken(MathKeyToken.Constant(ConstKind.PI)) }
                    )
                    StripChip(
                        label = "x",
                        onClick = { sendToken(MathKeyToken.Variable("x")) }
                    )
                    StripChip(
                        label = "d/dx",
                        onClick = { sendToken(MathKeyToken.Derivative("x")) }
                    )
                    StripChip(
                        label = "∫",
                        onClick = { sendToken(MathKeyToken.Integral(definite = false, variable = "x")) }
                    )
                    StripIconChip(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Left",
                        onClick = { sendToken(MathKeyToken.MoveLeft) }
                    )
                    StripIconChip(
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Right",
                        onClick = { sendToken(MathKeyToken.MoveRight) }
                    )
                    StripIconChip(
                        icon = if (stripExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (stripExpanded) "Collapse" else "Expand",
                        selected = stripExpanded,
                        onClick = {
                            emitHaptic(false)
                            stripExpanded = !stripExpanded
                        }
                    )
                }

                AnimatedVisibility(
                    visible = stripExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StripChip(
                            label = "a/b",
                            onClick = { sendToken(MathKeyToken.Fraction) }
                        )
                        StripChip(
                            label = "log",
                            onClick = { sendToken(MathKeyToken.Function("log")) }
                        )
                        StripChip(
                            label = "e",
                            onClick = { sendToken(MathKeyToken.Constant(ConstKind.E)) }
                        )
                        StripChip(
                            label = "!",
                            onClick = { sendToken(MathKeyToken.Operator(OpKind.FACT)) }
                        )
                        StripChip(
                            label = "sinh",
                            onClick = { sendToken(MathKeyToken.Function("sinh")) }
                        )
                        StripChip(
                            label = "cosh",
                            onClick = { sendToken(MathKeyToken.Function("cosh")) }
                        )
                        StripChip(
                            label = "tanh",
                            onClick = { sendToken(MathKeyToken.Function("tanh")) }
                        )
                        StripChip(
                            label = "∫ₐᵇ",
                            onClick = { sendToken(MathKeyToken.Integral(definite = true, variable = "x")) }
                        )
                        StripChip(
                            label = "lim",
                            onClick = { sendToken(MathKeyToken.Limit("x")) }
                        )
                        StripChip(
                            label = "∑",
                            onClick = { sendToken(MathKeyToken.Sum("n")) }
                        )
                        StripChip(
                            label = "∞",
                            onClick = { sendToken(MathKeyToken.Constant(ConstKind.INF)) }
                        )
                        StripChip(
                            label = "Ans",
                            onClick = { sendToken(MathKeyToken.Constant(ConstKind.ANS)) }
                        )
                        StripIconChip(
                            icon = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Up",
                            onClick = { sendToken(MathKeyToken.MoveUp) }
                        )
                        StripIconChip(
                            icon = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Down",
                            onClick = { sendToken(MathKeyToken.MoveDown) }
                        )
                    }
                }
            }
        }

        if (showGraphKeys) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StripChip(label = "x", onClick = { sendToken(MathKeyToken.Variable("x")) })
                StripChip(label = "y", onClick = { sendToken(MathKeyToken.Variable("y")) })
                StripChip(label = "t", onClick = { sendToken(MathKeyToken.Variable("t")) })
                StripChip(label = "θ", onClick = { sendToken(MathKeyToken.Variable("theta")) })
                StripChip(label = ",", onClick = { sendToken(MathKeyToken.Operator(OpKind.COMMA)) })
                StripChip(label = "=", onClick = { sendToken(MathKeyToken.Operator(OpKind.EQ)) })
                StripChip(label = "(", onClick = { sendToken(MathKeyToken.Paren(true)) })
                StripChip(label = ")", onClick = { sendToken(MathKeyToken.Paren(false)) })
                StripChip(label = "xʸ", onClick = { sendToken(MathKeyToken.Power) })
                StripChip(label = "√", onClick = { sendToken(MathKeyToken.Sqrt(false)) })
                StripChip(label = "sin", onClick = { sendToken(MathKeyToken.Function("sin")) })
                StripChip(label = "cos", onClick = { sendToken(MathKeyToken.Function("cos")) })
                StripChip(label = "ln", onClick = { sendToken(MathKeyToken.Function("ln")) })
            }
        }

        // Row 1: AC, (), %, ÷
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
                contentDescription = "Backspace",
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

@Composable
private fun StripChip(
    label: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (selected) colors.primaryContainer else colors.surfaceContainerHigh
    val fg = if (selected) colors.onPrimaryContainer else colors.onSurface
    val border = if (selected) colors.primary.copy(alpha = 0.45f) else LocalCalculusColors.current.subtleBorder
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, border)
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 42.dp)
                .height(36.dp)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun StripIconChip(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (selected) colors.primaryContainer else colors.surfaceContainerHigh
    val fg = if (selected) colors.onPrimaryContainer else colors.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 36.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val (restRadius, pressedRadius) = shapeRadiiFor(role, style, isSolving)
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed || isSolving) pressedRadius else restRadius,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "key_morph_$label"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val (bg, fg) = colorsForRole(role, isSolving)

    Surface(
        modifier = modifier
            .height(height)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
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
                    fontSize = when (role) {
                        KeyRole.DIGIT -> 22.sp
                        KeyRole.EQUAL -> 26.sp
                        KeyRole.CLEAR -> 17.sp
                        KeyRole.OPERATOR -> 21.sp
                    },
                    fontWeight = if (role == KeyRole.EQUAL || role == KeyRole.CLEAR) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Medium
                    },
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val (restRadius, pressedRadius) = shapeRadiiFor(role, style, isSolving = false)
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed) pressedRadius else restRadius,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "key_icon_morph"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val (bg, fg) = colorsForRole(role, isSolving = false)

    Surface(
        modifier = modifier
            .height(height)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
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
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun shapeRadiiFor(
    role: KeyRole,
    style: KeyShapeStyle,
    isSolving: Boolean
): Pair<Dp, Dp> = when (style) {
    KeyShapeStyle.GEOMETRIC -> when (role) {
        KeyRole.DIGIT -> 16.dp to 28.dp
        KeyRole.OPERATOR, KeyRole.CLEAR -> 28.dp to 14.dp
        KeyRole.EQUAL -> if (isSolving) 14.dp to 28.dp else 28.dp to 14.dp
    }
    KeyShapeStyle.ROUNDED -> 28.dp to 14.dp
    KeyShapeStyle.COMPACT -> 12.dp to 20.dp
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

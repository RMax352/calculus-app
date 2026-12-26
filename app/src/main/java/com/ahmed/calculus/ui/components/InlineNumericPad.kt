package com.ahmed.calculus.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.ui.theme.LocalCalculusDesignTokens
import com.ahmed.calculus.ui.theme.LocalUiStrings

enum class InlineNumericPadLayout {
    TOOLS,
    GRAPH
}

private const val ACTION_KEY = "="

@Composable
fun InlineNumericPad(
    actionLabel: String,
    decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    layout: InlineNumericPadLayout = InlineNumericPadLayout.TOOLS,
    onKey: (String) -> Unit,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCalculusDesignTokens.current
    val strings = LocalUiStrings.current
    val decKey = decimalSeparator.char.toString()

    val rows = when (layout) {
        InlineNumericPadLayout.TOOLS -> listOf(
            listOf("7", "8", "9", "DEL"),
            listOf("4", "5", "6", "AC"),
            listOf("1", "2", "3", "-"),
            listOf("0", decKey, ACTION_KEY)
        )
        InlineNumericPadLayout.GRAPH -> listOf(
            listOf("7", "8", "9", "DEL"),
            listOf("4", "5", "6", "π"),
            listOf("1", "2", "3", "/"),
            listOf("-", "0", decKey, ACTION_KEY)
        )
    }

    val content: @Composable () -> Unit = {
        Column(
            modifier = if (layout == InlineNumericPadLayout.GRAPH) {
                Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            } else {
                modifier.fillMaxWidth()
            },
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row.forEach { key ->
                        val isAction = key == ACTION_KEY
                        val weight = if (isAction && layout == InlineNumericPadLayout.TOOLS) 2f else 1f
                        val isGraphAccent = layout == InlineNumericPadLayout.GRAPH && (key == "π" || key == "/")
                        val keySpoken = when {
                            isAction -> actionLabel
                            key == "DEL" -> strings.backspace
                            else -> strings.keyLabelSpoken(key)
                        }
                        val containerColor = when {
                            isAction && layout == InlineNumericPadLayout.GRAPH ->
                                MaterialTheme.colorScheme.tertiary
                            isAction ->
                                tokens.evaluateActionContainer
                            layout == InlineNumericPadLayout.GRAPH && (key == "DEL" || isGraphAccent) ->
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            layout == InlineNumericPadLayout.GRAPH ->
                                MaterialTheme.colorScheme.surfaceContainerLow
                            else ->
                                MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val contentColor = when {
                            isAction && layout == InlineNumericPadLayout.GRAPH ->
                                MaterialTheme.colorScheme.onTertiary
                            isAction ->
                                tokens.onEvaluateActionContainer
                            isGraphAccent ->
                                MaterialTheme.colorScheme.primary
                            key == "DEL" && layout == InlineNumericPadLayout.GRAPH ->
                                MaterialTheme.colorScheme.onSurfaceVariant
                            else ->
                                MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            onClick = { if (isAction) onAction() else onKey(key) },
                            modifier = Modifier
                                .weight(weight)
                                .height(tokens.minKeyHeight)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .semantics { contentDescription = keySpoken },
                            shape = RoundedCornerShape(12.dp),
                            color = containerColor
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (key == "DEL") {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(if (layout == InlineNumericPadLayout.GRAPH) 20.dp else 18.dp)
                                    )
                                } else if (key == "π") {
                                    LatexView(
                                        tex = "\\pi",
                                        textSizeSp = 17f,
                                        color = contentColor,
                                        displayMode = false,
                                        spokenDescription = keySpoken,
                                        paddingPx = 1,
                                        fallbackText = key,
                                        scaleWithMathFont = false
                                    )
                                } else {
                                    Text(
                                        text = if (isAction) actionLabel else key,
                                        style = if (isAction && layout == InlineNumericPadLayout.GRAPH) {
                                            MaterialTheme.typography.labelLarge
                                        } else {
                                            MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
                                        },
                                        fontWeight = if (isAction && layout == InlineNumericPadLayout.GRAPH) {
                                            FontWeight.SemiBold
                                        } else {
                                            FontWeight.Medium
                                        },
                                        color = contentColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (layout == InlineNumericPadLayout.GRAPH) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = modifier.fillMaxWidth()
        ) {
            content()
        }
    } else {
        content()
    }
}

package com.ahmed.calculus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings

data class QuickKeypadToken(
    val label: String,
    val token: MathKeyToken,
    val latex: String? = null
)

@Composable
fun MathKeypadDock(
    editorLatex: String,
    settings: AppSettings,
    strings: UiStrings,
    quickTokens: List<QuickKeypadToken>,
    onHide: () -> Unit,
    onInsertToken: (MathKeyToken) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    isSolving: Boolean = false,
    showGraphKeys: Boolean = true,
    showCalculusStrip: Boolean = false,
    showMoveButtons: Boolean = true,
    cursorProgress: Float = 1f
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(top = 6.dp, bottom = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveLatexEditorViewport(
                tex = editorLatex,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                textSizeSp = 18f,
                color = MaterialTheme.colorScheme.onSurface,
                cursorProgress = cursorProgress
            )
            Spacer(Modifier.width(6.dp))
            FilledTonalIconButton(onClick = onHide) {
                Icon(Icons.Rounded.Check, contentDescription = strings.close)
            }
        }

        val showDockMoveChips = showMoveButtons && !showGraphKeys && !showCalculusStrip
        if (quickTokens.isNotEmpty() || showDockMoveChips) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickTokens.forEach { quick ->
                    FilterChip(
                        selected = false,
                        onClick = { onInsertToken(quick.token) },
                        label = {
                            if (quick.latex != null) {
                                LatexView(
                                    tex = quick.latex,
                                    textSizeSp = 15f,
                                    displayMode = false,
                                    spokenDescription = strings.keyLabelSpoken(quick.label),
                                    paddingPx = 1,
                                    fallbackText = quick.label,
                                    scaleWithMathFont = false
                                )
                            } else {
                                Text(quick.label)
                            }
                        }
                    )
                }
                if (showDockMoveChips) {
                    FilterChip(
                        selected = false,
                        onClick = { onInsertToken(MathKeyToken.MoveLeft) },
                        modifier = Modifier.semantics {
                            contentDescription = strings.keypadCursorLeftDesc
                        },
                        label = {
                            Text(
                                text = "◀",
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { onInsertToken(MathKeyToken.MoveRight) },
                        modifier = Modifier.semantics {
                            contentDescription = strings.keypadCursorRightDesc
                        },
                        label = {
                            Text(
                                text = "▶",
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    )
                }
            }
        }

        MathKeypad(
            strings = strings,
            keyShapeStyle = settings.keyShapeStyle,
            hapticsEnabled = settings.hapticsEnabled,
            showGraphKeys = showGraphKeys,
            showCalculusStrip = showCalculusStrip,
            decimalSeparator = settings.decimalSeparator,
            isSolving = isSolving,
            onInsertToken = onInsertToken,
            onBackspace = onBackspace,
            onClear = onClear,
            onSubmit = onSubmit
        )
    }
}

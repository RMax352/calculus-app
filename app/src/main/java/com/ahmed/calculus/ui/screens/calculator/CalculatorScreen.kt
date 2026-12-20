package com.ahmed.calculus.ui.screens.calculator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.format.NumberFormatter
import com.ahmed.calculus.core.history.HistoryItem
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.components.MathKeypad
import com.ahmed.calculus.ui.components.StepsBottomSheet
import com.ahmed.calculus.ui.theme.LocalAdaptiveLayout
import com.ahmed.calculus.ui.theme.LocalCalculusColors
import kotlinx.coroutines.flow.StateFlow

@Composable
fun CalculatorScreen(
    viewModel: CalculatorViewModel,
    settings: AppSettings,
    pendingExpression: String?,
    onConsumePendingExpression: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlotInGraph: (String) -> Unit,
    onOpenGraph: () -> Unit = {},
    onOpenTools: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val strings = AppStrings.forLanguage(settings.language.code)
    val calcColors = LocalCalculusColors.current
    val layout = LocalAdaptiveLayout.current

    LaunchedEffect(settings) {
        viewModel.onSettingsUpdated(settings)
    }

    LaunchedEffect(pendingExpression) {
        if (!pendingExpression.isNullOrBlank()) {
            viewModel.setExpression(pendingExpression, autoSubmit = false)
            onConsumePendingExpression()
        }
    }

    val exprScrollState = rememberScrollState()
    LaunchedEffect(uiState.exprLatex) {
        exprScrollState.animateScrollTo(exprScrollState.maxValue)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    horizontal = 12.dp,
                    vertical = if (layout.isCompactHeight) 2.dp else 6.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (layout.isCompactHeight) 4.dp else 8.dp)
        ) {
        // Top Bar: Drawer, Angle Mode Chip, SymPy Readiness Dot, Settings
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = strings.navCalculator
                    )
                }

                Surface(
                    onClick = { viewModel.cycleAngleMode() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text(
                        text = settings.angleMode.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                // Subtle SymPy readiness indicator dot (never blocks input)
                SympyReadinessBadge(
                    isSympyReadyFlow = viewModel.isSympyReady,
                    readyContentDescription = strings.sympyReady,
                    loadingContentDescription = strings.sympyLoading
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenGraph,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                        contentDescription = strings.navGraph,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenTools,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Build,
                        contentDescription = strings.navTools,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { viewModel.toggleInlineHistory() },
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = strings.pullForHistory,
                        tint = if (uiState.showInlineHistory) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.navSettings
                    )
                }
            }
        }

        val displayCardContent: @Composable (Modifier) -> Unit = { cardModifier ->
            Surface(
                modifier = cardModifier
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                totalDrag += dragAmount
                                if (totalDrag > 48f && !uiState.showInlineHistory) {
                                    viewModel.toggleInlineHistory(true)
                                } else if (totalDrag < -48f && uiState.showInlineHistory) {
                                    viewModel.toggleInlineHistory(false)
                                }
                            }
                        )
                    },
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, calcColors.subtleBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Pull-down handle / inline history toggle pill
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.toggleInlineHistory() }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (uiState.showInlineHistory) {
                                    Icons.Rounded.KeyboardArrowUp
                                } else {
                                    Icons.Rounded.KeyboardArrowDown
                                },
                                contentDescription = strings.pullForHistory,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.pullForHistory,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState.showInlineHistory,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            val history by viewModel.history.collectAsState(initial = emptyList())
                            InlineHistoryPanel(
                                items = history.take(12),
                                emptyText = strings.historyEmpty,
                                maxHeight = if (layout.isCompactHeight) 110.dp else 165.dp,
                                onSelect = { viewModel.insertHistoryItem(it) }
                            )
                        }
                    }

                    // Main Expression + Result readout
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(exprScrollState),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            LatexView(
                                tex = uiState.exprLatex,
                                textSizeSp = 28f * settings.fontScale,
                                color = MaterialTheme.colorScheme.onSurface,
                                displayMode = true,
                                keepPreviousWhileLoading = true,
                                cacheable = false
                            )
                        }

                        // Live Rust scalar OR SymPy symbolic output
                        val sympyRes = uiState.sympyResult
                        if (sympyRes != null && sympyRes.ok && !sympyRes.error) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (sympyRes.rootsTex.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        LatexView(
                                            tex = sympyRes.rootsTex,
                                            textSizeSp = 20f * settings.fontScale,
                                            color = MaterialTheme.colorScheme.primary,
                                            displayMode = true
                                        )
                                    }
                                } else if (sympyRes.latex.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        LatexView(
                                            tex = sympyRes.latex,
                                            textSizeSp = 22f * settings.fontScale,
                                            color = MaterialTheme.colorScheme.primary,
                                            displayMode = false
                                        )
                                    }
                                } else if (sympyRes.result.isNotBlank()) {
                                    Text(
                                        text = "= ${sympyRes.result}",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.End,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                val formattedDecimal = NumberFormatter.formatDecimalString(sympyRes.decimal, settings)
                                val approx = formattedDecimal.ifBlank { uiState.liveScalar }
                                if (approx.isNotBlank() && approx != sympyRes.result) {
                                    Text(
                                        text = "≈ $approx",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                        } else if (uiState.liveScalar.isNotBlank()) {
                            Text(
                                text = "= ${uiState.liveScalar}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else if (sympyRes != null && sympyRes.error) {
                            val errText = sympyRes.errorMessage.ifBlank { sympyRes.result }
                            if (errText.isNotBlank()) {
                                Text(
                                    text = errText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.End,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Action pills: Ver passos (N), Plotar no gráfico, and SymPy suggestions
                        val hasSteps = sympyRes?.steps?.isNotEmpty() == true
                        val hasSections = sympyRes?.sections?.isNotEmpty() == true
                        val hasDetails = hasSteps || hasSections
                        val hasSuggest = sympyRes?.suggest?.isNotEmpty() == true
                        val canPlot = !uiState.graphableExpr.isNullOrBlank() && (sympyRes != null || !uiState.isEmpty)

                        if (hasDetails || hasSuggest || canPlot) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasDetails && sympyRes != null) {
                                    val detailCount = if (hasSteps) sympyRes.steps.size else sympyRes.sections.size
                                    FilledTonalButton(
                                        onClick = { viewModel.setShowStepsSheet(true) },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.showStepsCount(detailCount),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }

                                if (!uiState.graphableExpr.isNullOrBlank() && sympyRes != null) {
                                    AssistChip(
                                        onClick = { uiState.graphableExpr?.let(onPlotInGraph) },
                                        label = { Text(strings.plotInGraph) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    )
                                }

                                if (sympyRes != null) {
                                    for (sug in sympyRes.suggest.take(4)) {
                                        if (sug.l.isNotBlank()) {
                                            AssistChip(
                                                onClick = { viewModel.runSuggestion(sug) },
                                                label = { Text(sug.l) }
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

        if (layout.isTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                displayCardContent(
                    Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                )
                Box(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    MathKeypad(
                        keyShapeStyle = settings.keyShapeStyle,
                        hapticsEnabled = settings.hapticsEnabled,
                        showGraphKeys = false,
                        showCalculusStrip = true,
                        decimalSeparator = settings.decimalSeparator,
                        isSolving = uiState.isSolving,
                        isCompactHeight = layout.isCompactHeight,
                        initialDrawerExpanded = !layout.isCompactHeight,
                        onInsertToken = viewModel::onInsertToken,
                        onBackspace = viewModel::onBackspace,
                        onClear = viewModel::onClear,
                        onSubmit = viewModel::onSubmit
                    )
                }
            }
        } else {
            // Display Card with Pull-Down History + LaTeX Expression + Live Scalar / SymPy Result
            displayCardContent(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            // Geometric M3E Keypad
            MathKeypad(
                keyShapeStyle = settings.keyShapeStyle,
                hapticsEnabled = settings.hapticsEnabled,
                showGraphKeys = false,
                showCalculusStrip = true,
                decimalSeparator = settings.decimalSeparator,
                isSolving = uiState.isSolving,
                isCompactHeight = layout.isCompactHeight,
                initialDrawerExpanded = !layout.isCompactHeight,
                onInsertToken = viewModel::onInsertToken,
                onBackspace = viewModel::onBackspace,
                onClear = viewModel::onClear,
                onSubmit = viewModel::onSubmit
            )
        }
        }
    }

    val activeResult = uiState.sympyResult
    if (uiState.showStepsSheet && activeResult != null) {
        StepsBottomSheet(
            result = activeResult,
            strings = strings,
            settings = settings,
            graphableExpr = uiState.graphableExpr,
            onDismiss = { viewModel.setShowStepsSheet(false) },
            onPlotInGraph = onPlotInGraph
        )
    }
}

@Composable
private fun SympyReadinessBadge(
    isSympyReadyFlow: StateFlow<Boolean>,
    readyContentDescription: String,
    loadingContentDescription: String
) {
    val sympyReady by isSympyReadyFlow.collectAsState()
    val calcColors = LocalCalculusColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .padding(start = 4.dp)
            .semantics {
                contentDescription = if (sympyReady) readyContentDescription else loadingContentDescription
            }
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (sympyReady) calcColors.sympyReady else calcColors.sympyLoading)
        )
        if (!sympyReady) {
            Text(
                text = "SymPy",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InlineHistoryPanel(
    items: List<HistoryItem>,
    emptyText: String,
    maxHeight: androidx.compose.ui.unit.Dp = 165.dp,
    onSelect: (HistoryItem) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .heightIn(max = maxHeight),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.expression,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "= ${item.result}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(color = LocalCalculusColors.current.subtleBorder)
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.calculus.core.format.NumberFormatter
import com.ahmed.calculus.core.handoff.CalculatorHandoffPayload
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.history.HistoryItem
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.ui.UiTestTags
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.components.LiveLatexEditorViewport
import com.ahmed.calculus.ui.components.MathKeypad
import com.ahmed.calculus.ui.components.MixedLatexText
import com.ahmed.calculus.ui.components.StepsBottomSheet
import com.ahmed.calculus.ui.theme.AdaptiveLayoutState
import com.ahmed.calculus.ui.theme.LocalAdaptiveLayout
import com.ahmed.calculus.ui.theme.LocalCalculusColors
import com.ahmed.calculus.ui.theme.LocalCalculusDesignTokens
import com.ahmed.calculus.ui.theme.shouldUseCompactTopBar
import kotlinx.coroutines.flow.StateFlow

internal enum class CalculatorLayoutMode {
    TWO_PANE,
    SINGLE_COLUMN_NORMAL,
    SINGLE_COLUMN_COMPACT_HEIGHT
}

internal val MIN_COMPACT_DISPLAY_CARD_HEIGHT: Dp = 96.dp
internal val INLINE_HISTORY_MIN_HEIGHT: Dp = 72.dp
internal val INLINE_HISTORY_MAX_HEIGHT: Dp = 165.dp
private val INLINE_HISTORY_UNBOUNDED_HEIGHT: Dp = 120.dp
private val DISPLAY_EXPRESSION_RESERVED_HEIGHT: Dp = 108.dp

internal fun calculatorLayoutModeFor(layout: AdaptiveLayoutState): CalculatorLayoutMode = when {
    layout.isTwoPane -> CalculatorLayoutMode.TWO_PANE
    layout.isCompactHeight -> CalculatorLayoutMode.SINGLE_COLUMN_COMPACT_HEIGHT
    else -> CalculatorLayoutMode.SINGLE_COLUMN_NORMAL
}

internal fun computeInlineHistoryMaxHeight(availableCardHeight: Dp): Dp {
    if (availableCardHeight == Dp.Infinity) {
        return INLINE_HISTORY_UNBOUNDED_HEIGHT
    }
    val remainingForHistory = availableCardHeight - DISPLAY_EXPRESSION_RESERVED_HEIGHT
    val proportionalCap = availableCardHeight * 0.45f
    val bounded = minOf(remainingForHistory, proportionalCap, INLINE_HISTORY_MAX_HEIGHT)
    return bounded.coerceAtLeast(INLINE_HISTORY_MIN_HEIGHT)
}

@Composable
fun CalculatorScreen(
    viewModel: CalculatorViewModel,
    settings: AppSettings,
    pendingHandoff: CalculatorHandoffPayload?,
    onConsumePendingHandoff: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlotInGraph: (GraphHandoffPayload) -> Unit,
    onOpenGraph: () -> Unit = {},
    onOpenTools: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val strings = AppStrings.forLanguage(settings.language.code)
    val layout = LocalAdaptiveLayout.current
    val layoutMode = calculatorLayoutModeFor(layout)

    LaunchedEffect(settings) {
        viewModel.onSettingsUpdated(settings)
    }

    LaunchedEffect(pendingHandoff) {
        if (pendingHandoff != null) {
            viewModel.setExpression(pendingHandoff.expression, autoSubmit = false)
            onConsumePendingHandoff()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag(UiTestTags.SCREEN_CALCULATOR),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        when (layoutMode) {
            CalculatorLayoutMode.TWO_PANE -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalculatorTopBar(
                            strings = strings,
                            settings = settings,
                            isSympyReadyFlow = viewModel.isSympyReady,
                            showInlineHistory = uiState.showInlineHistory,
                            onOpenDrawer = onOpenDrawer,
                            onCycleAngleMode = viewModel::cycleAngleMode,
                            onOpenGraph = onOpenGraph,
                            onOpenTools = onOpenTools,
                            onToggleInlineHistory = { viewModel.toggleInlineHistory() },
                            onOpenSettings = onOpenSettings
                        )

                        CalculatorDisplayCard(
                            viewModel = viewModel,
                            uiState = uiState,
                            strings = strings,
                            settings = settings,
                            onPlotInGraph = onPlotInGraph,
                            isOuterScrollable = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        MathKeypad(
                            strings = strings,
                            keyShapeStyle = settings.keyShapeStyle,
                            hapticsEnabled = settings.hapticsEnabled,
                            showGraphKeys = false,
                            showCalculusStrip = true,
                            decimalSeparator = settings.decimalSeparator,
                            isSolving = uiState.isSolving,
                            allowInternalVerticalScroll = true,
                            onInsertToken = viewModel::onInsertToken,
                            onBackspace = viewModel::onBackspace,
                            onClear = viewModel::onClear,
                            onSubmit = viewModel::onSubmit
                        )
                    }
                }
            }

            CalculatorLayoutMode.SINGLE_COLUMN_COMPACT_HEIGHT -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalculatorTopBar(
                        strings = strings,
                        settings = settings,
                        isSympyReadyFlow = viewModel.isSympyReady,
                        showInlineHistory = uiState.showInlineHistory,
                        onOpenDrawer = onOpenDrawer,
                        onCycleAngleMode = viewModel::cycleAngleMode,
                        onOpenGraph = onOpenGraph,
                        onOpenTools = onOpenTools,
                        onToggleInlineHistory = { viewModel.toggleInlineHistory() },
                        onOpenSettings = onOpenSettings
                    )

                    CalculatorDisplayCard(
                        viewModel = viewModel,
                        uiState = uiState,
                        strings = strings,
                        settings = settings,
                        onPlotInGraph = onPlotInGraph,
                        isOuterScrollable = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_COMPACT_DISPLAY_CARD_HEIGHT)
                    )

                    MathKeypad(
                        strings = strings,
                        keyShapeStyle = settings.keyShapeStyle,
                        hapticsEnabled = settings.hapticsEnabled,
                        showGraphKeys = false,
                        showCalculusStrip = true,
                        decimalSeparator = settings.decimalSeparator,
                        isSolving = uiState.isSolving,
                        allowInternalVerticalScroll = false,
                        onInsertToken = viewModel::onInsertToken,
                        onBackspace = viewModel::onBackspace,
                        onClear = viewModel::onClear,
                        onSubmit = viewModel::onSubmit
                    )
                }
            }

            CalculatorLayoutMode.SINGLE_COLUMN_NORMAL -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalculatorTopBar(
                        strings = strings,
                        settings = settings,
                        isSympyReadyFlow = viewModel.isSympyReady,
                        showInlineHistory = uiState.showInlineHistory,
                        onOpenDrawer = onOpenDrawer,
                        onCycleAngleMode = viewModel::cycleAngleMode,
                        onOpenGraph = onOpenGraph,
                        onOpenTools = onOpenTools,
                        onToggleInlineHistory = { viewModel.toggleInlineHistory() },
                        onOpenSettings = onOpenSettings
                    )

                    CalculatorDisplayCard(
                        viewModel = viewModel,
                        uiState = uiState,
                        strings = strings,
                        settings = settings,
                        onPlotInGraph = onPlotInGraph,
                        isOuterScrollable = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    // Geometric M3E Keypad
                    MathKeypad(
                        strings = strings,
                        keyShapeStyle = settings.keyShapeStyle,
                        hapticsEnabled = settings.hapticsEnabled,
                        showGraphKeys = false,
                        showCalculusStrip = true,
                        decimalSeparator = settings.decimalSeparator,
                        isSolving = uiState.isSolving,
                        allowInternalVerticalScroll = false,
                        onInsertToken = viewModel::onInsertToken,
                        onBackspace = viewModel::onBackspace,
                        onClear = viewModel::onClear,
                        onSubmit = viewModel::onSubmit
                    )
                }
            }
        }
    }

    val activeResult = uiState.sympyResult
    if (uiState.showStepsSheet && activeResult != null) {
        StepsBottomSheet(
            result = activeResult,
            strings = strings,
            settings = settings,
            graphHandoff = uiState.graphHandoff,
            onDismiss = { viewModel.setShowStepsSheet(false) },
            onPlotInGraph = onPlotInGraph
        )
    }
}

@Composable
private fun CalculatorTopBar(
    strings: UiStrings,
    settings: AppSettings,
    isSympyReadyFlow: StateFlow<Boolean>,
    showInlineHistory: Boolean,
    onOpenDrawer: () -> Unit,
    onCycleAngleMode: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenTools: () -> Unit,
    onToggleInlineHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    // Top Bar: Drawer, Angle Mode Chip, SymPy Readiness Dot, Graph, Tools, History, Settings
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compactMode = shouldUseCompactTopBar(maxWidth)
        val leftSpacing = if (compactMode) 2.dp else 6.dp
        val angleChipHorizontalPadding = if (compactMode) 8.dp else 12.dp

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(leftSpacing)
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(UiTestTags.NAV_DRAWER_BUTTON)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = strings.openNavigationDrawer
                    )
                }

                Surface(
                    onClick = onCycleAngleMode,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(
                            horizontal = angleChipHorizontalPadding,
                            vertical = 6.dp
                        )
                    ) {
                        Text(
                            text = settings.angleMode.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Subtle SymPy readiness indicator dot (never blocks input)
                SympyReadinessBadge(
                    isSympyReadyFlow = isSympyReadyFlow,
                    readyContentDescription = strings.sympyReady,
                    loadingContentDescription = strings.sympyLoading,
                    compact = compactMode
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenGraph,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                        contentDescription = strings.navGraph,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenTools,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Build,
                        contentDescription = strings.navTools,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onToggleInlineHistory,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = strings.pullForHistory,
                        tint = if (showInlineHistory) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.navSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun CalculatorDisplayCard(
    viewModel: CalculatorViewModel,
    uiState: CalculatorUiState,
    strings: UiStrings,
    settings: AppSettings,
    onPlotInGraph: (GraphHandoffPayload) -> Unit,
    isOuterScrollable: Boolean,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCalculusDesignTokens.current

    // Display Card with Pull-Down History + LaTeX Expression + Live Scalar / SymPy Result
    Surface(
        modifier = modifier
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
        color = tokens.displayWellContainer,
        border = BorderStroke(1.dp, tokens.subtleBorder)
    ) {
        BoxWithConstraints(
            modifier = if (isOuterScrollable) {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            } else {
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            }
        ) {
            val availableHeight = if (constraints.hasBoundedHeight) maxHeight else Dp.Infinity
            val historyMaxHeight = computeInlineHistoryMaxHeight(availableHeight)
            val bodyModifier = if (isOuterScrollable || !constraints.hasBoundedHeight) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = MIN_COMPACT_DISPLAY_CARD_HEIGHT)
            } else {
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
            }

            Column(
                modifier = bodyModifier,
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
                            maxHeight = historyMaxHeight,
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
                    if (uiState.isEmpty) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    if (uiState.exprSpoken.isNotBlank()) {
                                        contentDescription = uiState.exprSpoken
                                    }
                                },
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            val cursorHeight = with(LocalDensity.current) {
                                (28f * settings.fontScale).sp.toDp()
                            }
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .height(cursorHeight)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(tokens.evaluateActionContainer)
                            )
                        }
                    } else {
                        LiveLatexEditorViewport(
                            tex = uiState.exprLatex,
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd,
                            textSizeSp = 28f,
                            color = MaterialTheme.colorScheme.onSurface,
                            displayMode = true,
                            spokenDescription = uiState.exprSpoken.ifBlank { null },
                            cursorProgress = uiState.cursorProgress
                        )
                    }

                    // Live Rust scalar OR SymPy symbolic output
                    val sympyRes = uiState.sympyResult
                    val sympyErrText = if (sympyRes != null && sympyRes.error) {
                        sympyRes.errorMessage.ifBlank { sympyRes.result }
                    } else {
                        ""
                    }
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
                                        textSizeSp = 20f,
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
                                        textSizeSp = 22f,
                                        color = MaterialTheme.colorScheme.primary,
                                        displayMode = false
                                    )
                                }
                            } else if (sympyRes.result.isNotBlank()) {
                                Text(
                                    text = "= ${sympyRes.result}",
                                    style = tokens.liveScalarReadoutStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.End,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val formattedDecimal = NumberFormatter.formatDecimalString(sympyRes.decimal, settings)
                            val approx = formattedDecimal.ifBlank { uiState.liveScalar }
                            if (NumberFormatter.shouldShowApproximation(approx, sympyRes.result, settings)) {
                                Text(
                                    text = "≈ $approx",
                                    style = tokens.approxScalarReadoutStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    } else if (sympyErrText.isNotBlank()) {
                        Text(
                            text = sympyErrText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.End,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (uiState.liveScalar.isNotBlank()) {
                        Text(
                            text = "= ${uiState.liveScalar}",
                            style = tokens.liveScalarReadoutStyle,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Action pills: Ver passos (N), Plotar no gráfico, and SymPy suggestions
                    if (sympyRes != null) {
                        val hasSteps = sympyRes.steps.isNotEmpty()
                        val hasSections = sympyRes.sections.isNotEmpty()
                        val hasDetails = hasSteps || hasSections
                        val hasSuggest = sympyRes.suggest.isNotEmpty()
                        val canPlot = uiState.graphHandoff != null

                        if (hasDetails || hasSuggest || canPlot) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasDetails) {
                                    val detailCount = if (hasSteps) sympyRes.steps.size else sympyRes.sections.size
                                    FilledTonalButton(
                                        onClick = { viewModel.setShowStepsSheet(true) },
                                        modifier = Modifier.testTag(UiTestTags.CALC_STEPS_BUTTON),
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

                                if (canPlot) {
                                    AssistChip(
                                        onClick = { uiState.graphHandoff?.let(onPlotInGraph) },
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

                                for (sug in sympyRes.suggest.take(4)) {
                                    if (sug.l.isNotBlank()) {
                                        AssistChip(
                                            onClick = { viewModel.runSuggestion(sug) },
                                            label = {
                                                MixedLatexText(
                                                    text = sug.l,
                                                    textStyle = MaterialTheme.typography.labelLarge,
                                                    textSizeSp = 13f,
                                                    mathSizeSp = 13.5f,
                                                    singleLine = true,
                                                    paddingPx = 1,
                                                    scaleWithMathFont = false
                                                )
                                            }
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

@Composable
private fun SympyReadinessBadge(
    isSympyReadyFlow: StateFlow<Boolean>,
    readyContentDescription: String,
    loadingContentDescription: String,
    compact: Boolean = false
) {
    val sympyReady by isSympyReadyFlow.collectAsState()
    val calcColors = LocalCalculusColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 6.dp),
        modifier = Modifier
            .padding(start = if (compact) 2.dp else 4.dp)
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
        if (!sympyReady && !compact) {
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
    maxHeight: Dp = INLINE_HISTORY_MAX_HEIGHT,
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
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val maxResultWidth = ((maxWidth - 32.dp).coerceAtLeast(0.dp)) * 0.45f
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
                            if (item.latex.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    LatexView(
                                        tex = item.latex,
                                        textSizeSp = 15f,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        displayMode = false,
                                        paddingPx = 1,
                                        fallbackText = item.expression,
                                        scaleWithMathFont = false
                                    )
                                }
                            } else {
                                Text(
                                    text = item.expression,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (item.resultLatex.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = maxResultWidth)
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    LatexView(
                                        tex = "= ${item.resultLatex}",
                                        textSizeSp = 15f,
                                        color = MaterialTheme.colorScheme.primary,
                                        displayMode = false,
                                        paddingPx = 1,
                                        fallbackText = "= ${item.result}",
                                        scaleWithMathFont = false
                                    )
                                }
                            } else {
                                Text(
                                    text = "= ${item.result}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = maxResultWidth)
                                )
                            }
                        }
                        HorizontalDivider(color = LocalCalculusColors.current.subtleBorder)
                    }
                }
            }
        }
    }
}

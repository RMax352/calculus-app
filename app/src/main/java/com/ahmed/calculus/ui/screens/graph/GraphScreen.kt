package com.ahmed.calculus.ui.screens.graph

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.platform.testTag
import com.ahmed.calculus.ui.UiTestTags
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ahmed.calculus.core.export.SolutionExporter
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.ui.components.InlineNumericPad
import com.ahmed.calculus.ui.components.InlineNumericPadLayout
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.components.MathKeypadDock
import com.ahmed.calculus.ui.components.MixedLatexText
import com.ahmed.calculus.ui.components.QuickKeypadToken
import com.ahmed.calculus.ui.theme.LocalAdaptiveLayout
import com.ahmed.calculus.ui.theme.withTabularNumerals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val GRAPH_MODES = listOf(
    GraphMode.TWO_D,
    GraphMode.IMPLICIT,
    GraphMode.POLAR,
    GraphMode.PARAM,
    GraphMode.THREE_D,
    GraphMode.BODE
)

private val CONTROL_SUB_MODES = listOf(
    ControlSubMode.BODE,
    ControlSubMode.NYQUIST,
    ControlSubMode.PHASE
)

private val TABLE_SUPPORTED_MODES = setOf(
    GraphMode.TWO_D,
    GraphMode.POLAR,
    GraphMode.PARAM
)

private val TWO_D_GRAPH_MODES = setOf(
    GraphMode.TWO_D,
    GraphMode.IMPLICIT,
    GraphMode.POLAR,
    GraphMode.PARAM
)

private val GRAPH_QUICK_TOKENS = listOf(
    QuickKeypadToken("a", MathKeyToken.Variable("a"), latex = "a"),
    QuickKeypadToken("b", MathKeyToken.Variable("b"), latex = "b"),
    QuickKeypadToken("k", MathKeyToken.Variable("k"), latex = "k"),
    QuickKeypadToken("c", MathKeyToken.Variable("c"), latex = "c"),
    QuickKeypadToken("z", MathKeyToken.Variable("z"), latex = "z"),
    QuickKeypadToken("=", MathKeyToken.Operator(OpKind.EQ))
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GraphScreen(
    initialHandoff: GraphHandoffPayload? = null,
    onConsumeInitialHandoff: () -> Unit = {},
    settings: AppSettings,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: GraphViewModel = viewModel(),
) {
    val vm = viewModel
    val state by vm.uiState.collectAsStateWithLifecycle()
    val renderState = vm.renderState.collectAsStateWithLifecycle()
    val paramState = vm.paramState.collectAsStateWithLifecycle()
    val settledViewport = vm.settledViewport.collectAsStateWithLifecycle()
    val strings = AppStrings.forLanguage(settings.language.code)
    val isPt = settings.language.code.startsWith("pt")
    val keyboardController = LocalSoftwareKeyboardController.current
    val layout = LocalAdaptiveLayout.current
    val useTwoPane = layout.isTwoPane || layout.isCompactHeight
    val context = LocalContext.current
    val exportScope = rememberCoroutineScope()
    val graphicsLayer = rememberGraphicsLayer()
    var editingBoundsParam by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingPngCapture by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }

    LaunchedEffect(Unit) {
        keyboardController?.hide()
    }

    LaunchedEffect(settings.language.code) {
        vm.setLanguage(settings.language.code)
    }

    LaunchedEffect(state.keypadVisible) {
        if (state.keypadVisible) {
            keyboardController?.hide()
        }
    }

    LaunchedEffect(editingBoundsParam) {
        if (editingBoundsParam != null) {
            vm.pauseParamAnimation()
            keyboardController?.hide()
        }
    }

    LaunchedEffect(initialHandoff) {
        if (initialHandoff != null) {
            vm.consumeInitialExpression(initialHandoff)
            onConsumeInitialHandoff()
        }
    }

    LaunchedEffect(state.showTableSheet, state.curves) {
        if (state.showTableSheet) {
            vm.paramState
                .map { it.params }
                .distinctUntilChanged()
                .collect {
                    vm.evaluateTable()
                }
        }
    }

    // 60fps parameter animation loop
    LaunchedEffect(state.playingParam) {
        if (state.playingParam != null) {
            while (isActive) {
                withFrameNanos { frameNanos ->
                    vm.stepParamAnimation(frameNanos)
                }
            }
        }
    }

    BackHandler(enabled = state.keypadVisible) {
        vm.closeKeypad()
    }

    Scaffold(
        modifier = Modifier.testTag(UiTestTags.SCREEN_GRAPH),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(UiTestTags.NAV_DRAWER_BUTTON)
                    ) {
                        Icon(Icons.Rounded.Menu, contentDescription = strings.openNavigationDrawer)
                    }
                },
                title = {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GRAPH_MODES.forEach { mode ->
                            val label = when (mode) {
                                GraphMode.TWO_D -> strings.graphMode2d
                                GraphMode.IMPLICIT -> strings.graphModeImplicit
                                GraphMode.POLAR -> strings.graphModePolar
                                GraphMode.PARAM -> strings.graphModeParam
                                GraphMode.THREE_D -> strings.graphMode3d
                                GraphMode.BODE -> strings.graphModeBode
                            }
                            FilterChip(
                                selected = state.mode == mode,
                                onClick = { vm.setMode(mode) },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }
                },
                actions = {
                    if (state.mode in TABLE_SUPPORTED_MODES) {
                        IconButton(
                            onClick = vm::openTableSheet,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.TableChart,
                                contentDescription = strings.tableOfValues
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (pendingPngCapture != null) return@IconButton
                            val capture = CompletableDeferred<Unit>()
                            pendingPngCapture = capture
                            exportScope.launch {
                                val exported = try {
                                    val captured = withTimeoutOrNull(1_500L) {
                                        capture.await()
                                        true
                                    } ?: false
                                    if (captured) {
                                        runCatching {
                                            val rawBitmap = graphicsLayer.toImageBitmap().asAndroidBitmap()
                                            val safeBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                                rawBitmap.config == Bitmap.Config.HARDWARE
                                            ) {
                                                rawBitmap.copy(Bitmap.Config.ARGB_8888, false) ?: rawBitmap
                                            } else {
                                                rawBitmap
                                            }
                                            if (safeBitmap.width > 0 && safeBitmap.height > 0) {
                                                SolutionExporter.shareBitmapPng(
                                                    context = context,
                                                    bitmap = safeBitmap,
                                                    isPt = isPt
                                                )
                                            } else {
                                                false
                                            }
                                        }.getOrElse { false }
                                    } else {
                                        false
                                    }
                                } finally {
                                    if (pendingPngCapture === capture) {
                                        pendingPngCapture = null
                                    }
                                }
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    message = if (exported) strings.graphExportSuccess else strings.graphExportError,
                                    actionLabel = strings.dismiss,
                                    duration = SnackbarDuration.Short
                                )
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = strings.exportGraphPng
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = strings.navSettings)
                    }
                }
            )
        }
    ) { innerPadding ->
        val openBoundsForParam: (String) -> Unit = { name ->
            vm.pauseParamAnimation()
            editingBoundsParam = name
        }

        if (useTwoPane) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                GraphCanvasPane(
                    state = state,
                    renderState = renderState,
                    settledViewport = settledViewport,
                    isPt = isPt,
                    isCompactHeight = layout.isCompactHeight,
                    strings = strings,
                    graphicsLayer = graphicsLayer,
                    pendingPngCapture = pendingPngCapture,
                    vm = vm,
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                )
                GraphControlsPanel(
                    state = state,
                    paramState = paramState,
                    settings = settings,
                    strings = strings,
                    isPt = isPt,
                    isTwoPane = true,
                    vm = vm,
                    onOpenBounds = openBoundsForParam,
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight()
                )
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                val panelMaxHeight = computePortraitPanelMaxHeight(
                    availableHeight = maxHeight,
                    keypadVisible = state.keypadVisible
                )
                Column(modifier = Modifier.fillMaxSize()) {
                    GraphCanvasPane(
                        state = state,
                        renderState = renderState,
                        settledViewport = settledViewport,
                        isPt = isPt,
                        isCompactHeight = layout.isCompactHeight,
                        strings = strings,
                        graphicsLayer = graphicsLayer,
                        pendingPngCapture = pendingPngCapture,
                        vm = vm,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                    GraphControlsPanel(
                        state = state,
                        paramState = paramState,
                        settings = settings,
                        strings = strings,
                        isPt = isPt,
                        isTwoPane = false,
                        vm = vm,
                        onOpenBounds = openBoundsForParam,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = panelMaxHeight)
                    )
                }
            }
        }
    }

    if (state.showTableSheet) {
        TableOfValuesSheet(
            state = state,
            isPt = isPt,
            decimalSeparator = settings.decimalSeparator,
            onDismiss = vm::closeTableSheet,
            onRangeChange = vm::updateTableRange,
            onSelectRow = vm::jumpTraceToParam
        )
    }

    editingBoundsParam?.let { paramName ->
        ParamBoundsDialogHost(
            paramName = paramName,
            paramState = paramState,
            decimalSeparator = settings.decimalSeparator,
            strings = strings,
            onDismiss = { editingBoundsParam = null },
            onApply = { validated ->
                if (vm.updateParamConfig(
                        name = paramName,
                        min = validated.min,
                        max = validated.max,
                        step = validated.step,
                        value = validated.value
                    )
                ) {
                    editingBoundsParam = null
                }
            }
        )
    }
}

internal fun computePortraitPanelMaxHeight(
    availableHeight: Dp,
    keypadVisible: Boolean
): Dp {
    val minCanvasHeight = (availableHeight * 0.32f).coerceIn(140.dp, 240.dp)
    val maxPanelFraction = if (keypadVisible) 0.68f else 0.55f
    return minOf(
        availableHeight - minCanvasHeight,
        availableHeight * maxPanelFraction
    ).coerceAtLeast(180.dp)
}

internal fun resolveGraph3dError(
    error: String?,
    strings: com.ahmed.calculus.core.i18n.UiStrings
): String? = when (error) {
    null -> null
    GraphViewModel.ERROR_INVALID_3D_DOMAIN -> strings.graph3dInvalidDomainError
    else -> error
}

@Composable
private fun GraphCanvasPane(
    state: GraphUiState,
    renderState: State<GraphRenderState>,
    settledViewport: State<GraphViewport>,
    isPt: Boolean,
    isCompactHeight: Boolean,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    graphicsLayer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    pendingPngCapture: CompletableDeferred<Unit>?,
    vm: GraphViewModel,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        GraphCanvas(
            state = state,
            renderState = renderState,
            settledViewport = settledViewport,
            isPortuguese = isPt,
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val capture = pendingPngCapture
                    if (capture != null && !capture.isCompleted && size.width > 0f && size.height > 0f) {
                        graphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(graphicsLayer)
                        capture.complete(Unit)
                    } else {
                        drawContent()
                    }
                },
            onCanvasSizeChanged = vm::onCanvasSizeChanged,
            onZoomAtWorld = vm::zoomAtWorld,
            onPanWorld = vm::panWorld,
            onOrbit3d = vm::orbit3d,
            onTraceWorldX = vm::traceAtWorldX,
            onTraceScreen = vm::traceAtScreen,
            onTap2d = vm::inspectPointAtScreen
        )

        GraphFloatingControls(
            state = state,
            isCompactHeight = isCompactHeight,
            strings = strings,
            vm = vm,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(if (isCompactHeight) 8.dp else 12.dp)
        )
    }
}

private data class GraphFabAction(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val contentDescription: String,
    val isActive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
private fun GraphFloatingControls(
    state: GraphUiState,
    isCompactHeight: Boolean,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    vm: GraphViewModel,
    modifier: Modifier = Modifier
) {
    val actions = buildList {
        if (state.mode in setOf(GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM)) {
            add(
                GraphFabAction(
                    icon = Icons.Rounded.TrackChanges,
                    contentDescription = strings.traceReadout,
                    isActive = state.traceMode,
                    onClick = vm::toggleTraceMode
                )
            )
        }
        if (state.mode != GraphMode.BODE || state.controlSubMode == ControlSubMode.PHASE) {
            add(
                GraphFabAction(
                    icon = Icons.Rounded.ZoomIn,
                    contentDescription = strings.zoomIn,
                    onClick = { vm.zoomCenter(1.35) }
                )
            )
            add(
                GraphFabAction(
                    icon = Icons.Rounded.ZoomOut,
                    contentDescription = strings.zoomOut,
                    onClick = { vm.zoomCenter(1.0 / 1.35) }
                )
            )
            add(
                GraphFabAction(
                    icon = Icons.Rounded.CenterFocusStrong,
                    contentDescription = strings.resetViewport,
                    onClick = vm::resetViewport
                )
            )
        }
    }
    if (actions.isEmpty()) return

    if (isCompactHeight) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            actions.chunked(2).forEach { rowActions ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowActions.forEach { action ->
                        GraphSmallFab(action)
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            actions.forEach { action ->
                GraphSmallFab(action)
            }
        }
    }
}

@Composable
private fun GraphSmallFab(action: GraphFabAction) {
    SmallFloatingActionButton(
        onClick = action.onClick,
        modifier = Modifier.size(48.dp),
        containerColor = if (action.isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = action.contentDescription
        )
    }
}

@Composable
private fun GraphControlsPanel(
    state: GraphUiState,
    paramState: State<GraphParamState>,
    settings: AppSettings,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    isPt: Boolean,
    isTwoPane: Boolean,
    vm: GraphViewModel,
    onOpenBounds: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val panelScrollState = rememberScrollState()
    val useOuterPanelScroll = isTwoPane || state.keypadVisible

    LaunchedEffect(state.keypadVisible) {
        if (state.keypadVisible) {
            panelScrollState.animateScrollTo(panelScrollState.maxValue)
        }
    }

    Surface(
        modifier = modifier.animateContentSize(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp,
        shape = if (isTwoPane) {
            RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
        } else {
            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (useOuterPanelScroll) {
                        Modifier.verticalScroll(panelScrollState)
                    } else {
                        Modifier
                    }
                )
        ) {
            // Panel Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp)
                    .semantics {
                        stateDescription = if (state.panelExpanded) {
                            strings.expandedState
                        } else {
                            strings.collapsedState
                        }
                    }
                    .clickable(role = Role.Button) { vm.togglePanelExpanded() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (state.panelExpanded) {
                            Icons.Rounded.KeyboardArrowDown
                        } else {
                            Icons.Rounded.KeyboardArrowUp
                        },
                        contentDescription = null
                    )
                    val headerLatex = when (state.mode) {
                        GraphMode.POLAR -> "r(\\theta)"
                        GraphMode.PARAM -> "(x(t),\\, y(t))"
                        GraphMode.THREE_D -> "z = f(x, y)"
                        else -> null
                    }
                    if (headerLatex != null) {
                        LatexView(
                            tex = headerLatex,
                            textSizeSp = 15f,
                            color = MaterialTheme.colorScheme.onSurface,
                            displayMode = false,
                            paddingPx = 1,
                            scaleWithMathFont = false
                        )
                    } else {
                        Text(
                            text = when (state.mode) {
                                GraphMode.TWO_D -> if (isPt) "Funções (${state.curves.size})" else "Functions (${state.curves.size})"
                                GraphMode.IMPLICIT -> if (isPt) "Implícita (${state.curves.size})" else "Implicit (${state.curves.size})"
                                GraphMode.BODE -> strings.graphModeBode
                                else -> ""
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (state.mode in setOf(GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM)) {
                    TextButton(onClick = vm::addNewCurve) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addFunction, maxLines = 1)
                    }
                }
            }

            // Pinned compact parameter slider bar (isolated child composable on paramState)
            PinnedParamSliderBar(
                paramState = paramState,
                playingParam = state.playingParam,
                strings = strings,
                showBottomDivider = state.panelExpanded,
                scrollable = !useOuterPanelScroll,
                onTogglePlay = vm::togglePlayParam,
                onUpdateParam = { name, value -> vm.updateParam(name, value) },
                onOpenBounds = onOpenBounds
            )

            AnimatedVisibility(visible = state.panelExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    // Mode-specific expression list
                    if (state.mode == GraphMode.IMPLICIT) {
                        ImplicitPresetsStrip(
                            isPt = isPt,
                            activeExprRaw = state.curves
                                .firstOrNull { it.id == state.selectedCurveId }
                                ?.exprRaw
                                ?: state.curves.firstOrNull()?.exprRaw.orEmpty(),
                            onSelectPreset = vm::applyImplicitPreset
                        )
                    }

                    if (state.mode == GraphMode.BODE) {
                        BodeExpressionSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectSubMode = vm::setControlSubMode,
                            onEditField = { field -> vm.startEditing(null, field) }
                        )
                    } else {
                        if (useOuterPanelScroll) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.curves.forEachIndexed { index, curve ->
                                    val curveError = if (state.mode == GraphMode.THREE_D) {
                                        resolveGraph3dError(state.eval3dError?.takeIf { it.isNotBlank() }, strings)
                                    } else {
                                        state.curveErrors[curve.id]
                                    }
                                    CurveCard(
                                        index = index,
                                        curve = curve,
                                        mode = state.mode,
                                        isSelected = state.selectedCurveId == curve.id,
                                        keypadVisible = state.keypadVisible,
                                        editingField = state.editingField,
                                        errorText = curveError,
                                        strings = strings,
                                        onEditExprX = { vm.startEditing(curve.id, GraphEditField.EXPR_X) },
                                        onEditExprY = { vm.startEditing(curve.id, GraphEditField.EXPR_Y) },
                                        onEditIntA = { vm.startEditing(curve.id, GraphEditField.INTEGRAL_A) },
                                        onEditIntB = { vm.startEditing(curve.id, GraphEditField.INTEGRAL_B) },
                                        onEditTMin = { vm.startEditing(curve.id, GraphEditField.DOMAIN_T_MIN) },
                                        onEditTMax = { vm.startEditing(curve.id, GraphEditField.DOMAIN_T_MAX) },
                                        onToggleVisible = { vm.toggleCurveVisible(curve.id) },
                                        onToggleDeriv = { vm.toggleDerivative(curve.id) },
                                        onToggleIntegral = { vm.toggleIntegral(curve.id) },
                                        onDelete = { vm.deleteCurve(curve.id) },
                                        canDelete = state.curves.size > 1
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 210.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(state.curves, key = { _, c -> c.id }) { index, curve ->
                                    val curveError = if (state.mode == GraphMode.THREE_D) {
                                        resolveGraph3dError(state.eval3dError?.takeIf { it.isNotBlank() }, strings)
                                    } else {
                                        state.curveErrors[curve.id]
                                    }
                                    CurveCard(
                                        index = index,
                                        curve = curve,
                                        mode = state.mode,
                                        isSelected = state.selectedCurveId == curve.id,
                                        keypadVisible = state.keypadVisible,
                                        editingField = state.editingField,
                                        errorText = curveError,
                                        strings = strings,
                                        onEditExprX = { vm.startEditing(curve.id, GraphEditField.EXPR_X) },
                                        onEditExprY = { vm.startEditing(curve.id, GraphEditField.EXPR_Y) },
                                        onEditIntA = { vm.startEditing(curve.id, GraphEditField.INTEGRAL_A) },
                                        onEditIntB = { vm.startEditing(curve.id, GraphEditField.INTEGRAL_B) },
                                        onEditTMin = { vm.startEditing(curve.id, GraphEditField.DOMAIN_T_MIN) },
                                        onEditTMax = { vm.startEditing(curve.id, GraphEditField.DOMAIN_T_MAX) },
                                        onToggleVisible = { vm.toggleCurveVisible(curve.id) },
                                        onToggleDeriv = { vm.toggleDerivative(curve.id) },
                                        onToggleIntegral = { vm.toggleIntegral(curve.id) },
                                        onDelete = { vm.deleteCurve(curve.id) },
                                        canDelete = state.curves.size > 1
                                    )
                                }
                            }
                        }
                        if (state.mode == GraphMode.THREE_D) {
                            Spacer(Modifier.height(6.dp))
                            Domain3dRow(
                                xMinRaw = state.domain3dXMin,
                                xMaxRaw = state.domain3dXMax,
                                yMinRaw = state.domain3dYMin,
                                yMaxRaw = state.domain3dYMax,
                                activeField = if (state.keypadVisible) state.editingField else null,
                                onEditField = { field -> vm.startEditing(null, field) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            // Dedicated Compose MathKeypad (NEVER opens system QWERTY keyboard)
            AnimatedVisibility(visible = state.keypadVisible) {
                MathKeypadDock(
                    editorLatex = state.editorLatex,
                    settings = settings,
                    strings = strings,
                    quickTokens = GRAPH_QUICK_TOKENS,
                    onHide = vm::closeKeypad,
                    onInsertToken = vm::onInsertToken,
                    onBackspace = vm::onBackspace,
                    onClear = vm::onClearEditor,
                    onSubmit = vm::onSubmitEditor,
                    cursorProgress = state.editorCursorProgress
                )
            }
        }
    }
}

@Composable
private fun ParamBoundsDialogHost(
    paramName: String,
    paramState: State<GraphParamState>,
    decimalSeparator: com.ahmed.calculus.core.settings.DecimalSeparator,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    onDismiss: () -> Unit,
    onApply: (ParamConfig) -> Unit
) {
    val config = paramState.value.paramConfigs[paramName]
    if (config == null) {
        LaunchedEffect(paramName) { onDismiss() }
        return
    }
    ParamBoundsDialog(
        paramName = paramName,
        config = config,
        decimalSeparator = decimalSeparator,
        strings = strings,
        onDismiss = onDismiss,
        onApply = onApply
    )
}

@Composable
private fun PinnedParamSliderBar(
    paramState: State<GraphParamState>,
    playingParam: String?,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    showBottomDivider: Boolean,
    scrollable: Boolean = true,
    onTogglePlay: (String) -> Unit,
    onUpdateParam: (String, Double) -> Unit,
    onOpenBounds: (String) -> Unit
) {
    val currentParamState = paramState.value
    val params = currentParamState.params
    if (params.isEmpty()) return
    val paramConfigs = currentParamState.paramConfigs
    val tabularLabelStyle = MaterialTheme.typography.labelMedium.withTabularNumerals()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        Text(
            text = strings.parametersTitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (scrollable) {
                        Modifier
                            .heightIn(max = 104.dp)
                            .verticalScroll(rememberScrollState())
                    } else {
                        Modifier
                    }
                )
                .padding(bottom = if (showBottomDivider) 6.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            params.forEach { (name, rawValue) ->
                val cfg = paramConfigs[name] ?: ParamConfig(value = rawValue)
                val isPlaying = playingParam == name
                val minF = cfg.min.toFloat()
                val maxF = cfg.max.toFloat()
                val safeRange = if (minF.isFinite() && maxF.isFinite() && maxF > minF) {
                    minF..maxF
                } else {
                    ParamConfig.DEFAULT_MIN.toFloat()..ParamConfig.DEFAULT_MAX.toFloat()
                }
                val safeSliderValue = cfg.value.toFloat().coerceIn(safeRange.start, safeRange.endInclusive)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onTogglePlay(name) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = if (isPlaying) {
                                strings.pauseParameter(name)
                            } else {
                                strings.playParameter(name)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Surface(
                        onClick = { onOpenBounds(name) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "$name = ${GraphExprHelper.formatParamValue(cfg.value)}",
                            style = tabularLabelStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(min = 68.dp, max = 112.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Slider(
                        value = safeSliderValue,
                        onValueChange = { onUpdateParam(name, it.toDouble()) },
                        valueRange = safeRange,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    )
                    IconButton(
                        onClick = { onOpenBounds(name) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = strings.paramBounds,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        if (showBottomDivider) {
            HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

private enum class ParamBoundsField {
    MIN,
    MAX,
    STEP,
    VALUE
}

@Composable
private fun ParamBoundsDialog(
    paramName: String,
    config: ParamConfig,
    decimalSeparator: DecimalSeparator,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    onDismiss: () -> Unit,
    onApply: (ParamConfig) -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    var minText by remember(paramName) { mutableStateOf(GraphExprHelper.formatParamInput(config.min)) }
    var maxText by remember(paramName) { mutableStateOf(GraphExprHelper.formatParamInput(config.max)) }
    var stepText by remember(paramName) { mutableStateOf(GraphExprHelper.formatParamInput(config.step)) }
    var valueText by remember(paramName) { mutableStateOf(GraphExprHelper.formatParamInput(config.value)) }
    var activeField by remember(paramName) { mutableStateOf(ParamBoundsField.MIN) }

    LaunchedEffect(Unit) {
        keyboardController?.hide()
    }

    val validation = ParamConfig.parseAndValidate(
        minText = minText,
        maxText = maxText,
        stepText = stepText,
        valueText = valueText
    )
    val errorText = when (validation) {
        is ParamBoundsValidation.Valid -> null
        is ParamBoundsValidation.Invalid -> when (validation.error) {
            ParamBoundsError.MIN_GE_MAX -> strings.paramBoundsErrorRange
            ParamBoundsError.NEGATIVE_STEP -> strings.paramBoundsErrorStep
            ParamBoundsError.INVALID_NUMBER -> strings.paramBoundsErrorNumber
        }
    }
    val minError = validation is ParamBoundsValidation.Invalid &&
        (validation.error == ParamBoundsError.MIN_GE_MAX ||
            GraphExprHelper.parseBoundScalar(minText.replace(',', '.')) == null)
    val maxError = validation is ParamBoundsValidation.Invalid &&
        (validation.error == ParamBoundsError.MIN_GE_MAX ||
            GraphExprHelper.parseBoundScalar(maxText.replace(',', '.')) == null)
    val stepError = validation is ParamBoundsValidation.Invalid &&
        (validation.error == ParamBoundsError.NEGATIVE_STEP ||
            (stepText.isNotBlank() &&
                GraphExprHelper.parseBoundScalar(stepText.replace(',', '.')) == null))
    val valueError = validation is ParamBoundsValidation.Invalid &&
        GraphExprHelper.parseBoundScalar(valueText.replace(',', '.')) == null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "${strings.paramBounds}: $paramName",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParamBoundPill(
                        label = strings.paramMin,
                        value = GraphExprHelper.formatBoundDisplay(minText, "—"),
                        selected = activeField == ParamBoundsField.MIN,
                        isError = minError,
                        onClick = {
                            keyboardController?.hide()
                            activeField = ParamBoundsField.MIN
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ParamBoundPill(
                        label = strings.paramMax,
                        value = GraphExprHelper.formatBoundDisplay(maxText, "—"),
                        selected = activeField == ParamBoundsField.MAX,
                        isError = maxError,
                        onClick = {
                            keyboardController?.hide()
                            activeField = ParamBoundsField.MAX
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParamBoundPill(
                        label = strings.paramStep,
                        value = GraphExprHelper.formatBoundDisplay(stepText, "—"),
                        selected = activeField == ParamBoundsField.STEP,
                        isError = stepError,
                        onClick = {
                            keyboardController?.hide()
                            activeField = ParamBoundsField.STEP
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ParamBoundPill(
                        label = strings.paramValue,
                        value = GraphExprHelper.formatBoundDisplay(valueText, "—"),
                        selected = activeField == ParamBoundsField.VALUE,
                        isError = valueError,
                        onClick = {
                            keyboardController?.hide()
                            activeField = ParamBoundsField.VALUE
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                InlineNumericPad(
                    actionLabel = strings.apply,
                    decimalSeparator = decimalSeparator,
                    layout = InlineNumericPadLayout.GRAPH,
                    onKey = { rawKey ->
                        val key = mapRawInlineNumericKey(rawKey) ?: return@InlineNumericPad
                        when (activeField) {
                            ParamBoundsField.MIN -> minText = applyInlineNumericKey(minText, key)
                            ParamBoundsField.MAX -> maxText = applyInlineNumericKey(maxText, key)
                            ParamBoundsField.STEP -> stepText = applyInlineNumericKey(stepText, key)
                            ParamBoundsField.VALUE -> valueText = applyInlineNumericKey(valueText, key)
                        }
                    },
                    onAction = {
                        if (validation is ParamBoundsValidation.Valid) {
                            onApply(validation.config)
                        }
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
        confirmButton = {
            Button(
                enabled = validation is ParamBoundsValidation.Valid,
                onClick = {
                    if (validation is ParamBoundsValidation.Valid) {
                        onApply(validation.config)
                    }
                }
            ) {
                Text(strings.apply)
            }
        }
    )
}

@Composable
private fun ParamBoundPill(
    label: String,
    value: String,
    selected: Boolean,
    isError: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val labelColor = when {
        isError -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surface
        },
        modifier = modifier
            .sizeIn(minHeight = 48.dp)
            .border(
                width = if (selected || isError) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.withTabularNumerals(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ImplicitPresetsStrip(
    isPt: Boolean,
    activeExprRaw: String,
    onSelectPreset: (String) -> Unit
) {
    val presets = listOf(
        (if (isPt) "Círculo" else "Circle") to "x^2 + y^2 = 9",
        (if (isPt) "Hipérbole \$x^{2}-y^{2}=1\$" else "Hyperbola \$x^{2}-y^{2}=1\$") to "x^2 - y^2 = 1",
        (if (isPt) "Lemniscata \$(x^{2}+y^{2})^{2}=8(x^{2}-y^{2})\$" else "Lemniscate \$(x^{2}+y^{2})^{2}=8(x^{2}-y^{2})\$") to
            "(x^2+y^2)^2 = 8*(x^2-y^2)"
    )
    val activeCompact = activeExprRaw.filterNot { it.isWhitespace() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { (label, expr) ->
            val isSelected = activeCompact.equals(expr.filterNot { it.isWhitespace() }, ignoreCase = true)
            FilterChip(
                selected = isSelected,
                onClick = { onSelectPreset(expr) },
                label = {
                    MixedLatexText(
                        text = label,
                        textStyle = MaterialTheme.typography.labelMedium,
                        textSizeSp = 12f,
                        mathSizeSp = 12.5f,
                        singleLine = true,
                        paddingPx = 1,
                        scaleWithMathFont = false
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TableOfValuesSheet(
    state: GraphUiState,
    isPt: Boolean,
    decimalSeparator: DecimalSeparator,
    onDismiss: () -> Unit,
    onRangeChange: (start: String, end: String, step: String) -> Unit,
    onSelectRow: (Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val keyboardController = LocalSoftwareKeyboardController.current
    val tabularHeaderStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
    val tabularCellStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    val data = state.tableData
    var activeField by remember { mutableStateOf<TableRangeField?>(null) }

    LaunchedEffect(Unit) {
        keyboardController?.hide()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isPt) "Tabela de Valores" else "Table of Values",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isPt) {
                            "Toque em uma linha para posicionar o traço no gráfico"
                        } else {
                            "Tap a row to jump graph trace to that point"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (data?.cappedAt200 == true) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = if (isPt) "Máx. 200 linhas" else "Max 200 rows",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableRangePill(
                    label = if (isPt) "Início" else "Start",
                    value = GraphExprHelper.formatBoundDisplay(state.tableStart, "—"),
                    selected = activeField == TableRangeField.START,
                    onClick = {
                        keyboardController?.hide()
                        activeField = if (activeField == TableRangeField.START) null else TableRangeField.START
                    },
                    modifier = Modifier.weight(1f)
                )
                TableRangePill(
                    label = if (isPt) "Fim" else "End",
                    value = GraphExprHelper.formatBoundDisplay(state.tableEnd, "—"),
                    selected = activeField == TableRangeField.END,
                    onClick = {
                        keyboardController?.hide()
                        activeField = if (activeField == TableRangeField.END) null else TableRangeField.END
                    },
                    modifier = Modifier.weight(1f)
                )
                TableRangePill(
                    label = if (isPt) "Passo" else "Step",
                    value = GraphExprHelper.formatBoundDisplay(state.tableStep, "—"),
                    selected = activeField == TableRangeField.STEP,
                    onClick = {
                        keyboardController?.hide()
                        activeField = if (activeField == TableRangeField.STEP) null else TableRangeField.STEP
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(visible = activeField != null) {
                InlineNumericPad(
                    actionLabel = if (isPt) "Pronto" else "Done",
                    decimalSeparator = decimalSeparator,
                    layout = InlineNumericPadLayout.GRAPH,
                    onKey = { rawKey ->
                        val field = activeField ?: return@InlineNumericPad
                        val key = mapRawInlineNumericKey(rawKey) ?: return@InlineNumericPad
                        when (field) {
                            TableRangeField.START -> onRangeChange(
                                applyInlineNumericKey(state.tableStart, key),
                                state.tableEnd,
                                state.tableStep
                            )
                            TableRangeField.END -> onRangeChange(
                                state.tableStart,
                                applyInlineNumericKey(state.tableEnd, key),
                                state.tableStep
                            )
                            TableRangeField.STEP -> onRangeChange(
                                state.tableStart,
                                state.tableEnd,
                                applyInlineNumericKey(state.tableStep, key)
                            )
                        }
                    },
                    onAction = { activeField = null }
                )
            }

            if (state.isTableEvaluating) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 380.dp)
            ) {
                if (data == null || data.columns.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isPt) {
                                "Nenhuma função explícita visível para tabular."
                            } else {
                                "No visible explicit function to tabulate."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = data.paramHeader,
                                style = tabularHeaderStyle,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.85f)
                            )
                            data.columns.forEach { col ->
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(col.colorArgb))
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = col.header,
                                        style = tabularHeaderStyle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.End
                                    )
                                }
                            }
                        }
                        HorizontalDivider()

                        if (data.rows.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isPt) {
                                        "Verifique Início ≤ Fim e Passo > 0."
                                    } else {
                                        "Check Start ≤ End and Step > 0."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                itemsIndexed(
                                    items = data.rows,
                                    key = { idx, row -> "${idx}_${row.paramFormatted}" }
                                ) { idx, row ->
                                    val rowBg = if (idx % 2 == 1) {
                                        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                                    } else {
                                        Color.Transparent
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(rowBg)
                                            .clickable { onSelectRow(row.paramValue) }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = row.paramFormatted,
                                            style = tabularCellStyle,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            modifier = Modifier.weight(0.85f)
                                        )
                                        row.cells.forEach { cellText ->
                                            Text(
                                                text = cellText,
                                                style = tabularCellStyle,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.End,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun CurveCard(
    index: Int,
    curve: GraphCurveEntry,
    mode: GraphMode,
    isSelected: Boolean,
    keypadVisible: Boolean,
    editingField: GraphEditField,
    errorText: String?,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    onEditExprX: () -> Unit,
    onEditExprY: () -> Unit,
    onEditIntA: () -> Unit,
    onEditIntB: () -> Unit,
    onEditTMin: () -> Unit,
    onEditTMax: () -> Unit,
    onToggleVisible: () -> Unit,
    onToggleDeriv: () -> Unit,
    onToggleIntegral: () -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean
) {
    val curveColor = Color(curve.colorArgb)
    val hasError = !errorText.isNullOrBlank()
    val borderColor = when {
        hasError -> MaterialTheme.colorScheme.error
        isSelected -> curveColor
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected || hasError) 1.5.dp else 1.dp,
                color = borderColor.copy(alpha = if (isSelected || hasError) 0.9f else 0.45f),
                shape = RoundedCornerShape(14.dp)
            ),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (hasError) MaterialTheme.colorScheme.error else curveColor)
                )
                Spacer(Modifier.width(8.dp))

                val prefixLatex = when (mode) {
                    GraphMode.TWO_D -> GraphExprHelper.twoDCurvePrefixLatex(curve.exprRaw, index)
                    GraphMode.IMPLICIT -> if (curve.exprRaw.contains('=')) "" else "F(x,y) ="
                    GraphMode.POLAR -> "r(\\theta) ="
                    GraphMode.PARAM -> "x(t) ="
                    GraphMode.THREE_D -> "z ="
                    GraphMode.BODE -> ""
                }
                if (prefixLatex.isNotEmpty()) {
                    LatexView(
                        tex = prefixLatex,
                        textSizeSp = 14f,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        displayMode = false,
                        paddingPx = 1,
                        scaleWithMathFont = false
                    )
                    Spacer(Modifier.width(6.dp))
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected && editingField == GraphEditField.EXPR_X) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable(onClick = onEditExprX)
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    contentAlignment = Alignment.CenterStart
                ) {
                    LatexView(
                        tex = curve.latex.ifBlank { "\\square" },
                        textSizeSp = 17f,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            val isExplicitTwoD = mode == GraphMode.TWO_D && GraphExprHelper.isExplicitTwoDCurve(curve.exprRaw)

            // Second row: derivative/integral chips on left, dedicated 48dp visibility & delete buttons on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isExplicitTwoD) {
                        FilterChip(
                            selected = curve.showDeriv,
                            onClick = onToggleDeriv,
                            label = { Text(strings.derivativeToggle) }
                        )
                        FilterChip(
                            selected = curve.integralEnabled,
                            onClick = onToggleIntegral,
                            label = { Text(strings.integralToggle) }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleVisible, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (curve.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = if (curve.visible) strings.hideCurve else strings.showCurve,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = strings.deleteCurve,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            if (mode == GraphMode.PARAM) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = 4.dp)
                ) {
                    LatexView(
                        tex = "y(t) =",
                        textSizeSp = 14f,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        displayMode = false,
                        paddingPx = 1,
                        scaleWithMathFont = false
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isSelected && editingField == GraphEditField.EXPR_Y) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    Color.Transparent
                                }
                            )
                            .clickable(onClick = onEditExprY)
                            .padding(vertical = 4.dp, horizontal = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        LatexView(
                            tex = GraphExprHelper.toLatexDisplay(curve.exprYRaw),
                            textSizeSp = 17f,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (isExplicitTwoD && curve.integralEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LatexView(
                        tex = "\\int",
                        textSizeSp = 14f,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        displayMode = false,
                        paddingPx = 1,
                        fallbackText = "∫",
                        scaleWithMathFont = false
                    )
                    Text(
                        text = "[",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DomainPill(
                        text = GraphExprHelper.formatBoundDisplay(curve.integralA, "a"),
                        isActive = isSelected && keypadVisible && editingField == GraphEditField.INTEGRAL_A,
                        onClick = onEditIntA
                    )
                    Text(",", style = MaterialTheme.typography.labelMedium)
                    DomainPill(
                        text = GraphExprHelper.formatBoundDisplay(curve.integralB, "b"),
                        isActive = isSelected && keypadVisible && editingField == GraphEditField.INTEGRAL_B,
                        onClick = onEditIntB
                    )
                    Text("]", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (mode == GraphMode.POLAR || mode == GraphMode.PARAM) {
                val paramTex = if (mode == GraphMode.POLAR) "\\theta \\in" else "t \\in"
                val paramFallback = if (mode == GraphMode.POLAR) "θ ∈" else "t ∈"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LatexView(
                        tex = paramTex,
                        textSizeSp = 13.5f,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        displayMode = false,
                        paddingPx = 1,
                        fallbackText = paramFallback,
                        scaleWithMathFont = false
                    )
                    Text(
                        text = "[",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DomainPill(
                        text = GraphExprHelper.formatBoundDisplay(curve.tMinRaw, "0"),
                        isActive = isSelected && keypadVisible && editingField == GraphEditField.DOMAIN_T_MIN,
                        onClick = onEditTMin
                    )
                    Text(
                        text = ",",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DomainPill(
                        text = GraphExprHelper.formatBoundDisplay(curve.tMaxRaw, "2π"),
                        isActive = isSelected && keypadVisible && editingField == GraphEditField.DOMAIN_T_MAX,
                        onClick = onEditTMax
                    )
                    Text(
                        text = "]",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!errorText.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun BodeExpressionSection(
    state: GraphUiState,
    strings: com.ahmed.calculus.core.i18n.UiStrings,
    isPt: Boolean,
    onSelectSubMode: (ControlSubMode) -> Unit,
    onEditField: (GraphEditField) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CONTROL_SUB_MODES.forEach { sub ->
                val label = when (sub) {
                    ControlSubMode.BODE -> strings.controlBode
                    ControlSubMode.NYQUIST -> strings.controlNyquist
                    ControlSubMode.PHASE -> strings.controlPhase
                }
                FilterChip(
                    selected = state.controlSubMode == sub,
                    onClick = { onSelectSubMode(sub) },
                    label = { Text(label) }
                )
            }
        }

        if (state.controlSubMode == ControlSubMode.PHASE) {
            ControlInputRow(
                label = "dx/dt =",
                labelLatex = "\\frac{dx}{dt} =",
                value = state.phaseDx,
                isActive = state.keypadVisible && state.editingField == GraphEditField.PHASE_DX,
                onClick = { onEditField(GraphEditField.PHASE_DX) }
            )
            ControlInputRow(
                label = "dy/dt =",
                labelLatex = "\\frac{dy}{dt} =",
                value = state.phaseDy,
                isActive = state.keypadVisible && state.editingField == GraphEditField.PHASE_DY,
                onClick = { onEditField(GraphEditField.PHASE_DY) }
            )
        } else {
            Text(
                text = strings.bodeCoeffFormatHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            ControlInputRow(
                label = if (isPt) "Num(s) [coefs]:" else "Num(s) [coeffs]:",
                labelLatex = "\\mathrm{Num}(s) =",
                hint = strings.bodeNumHint,
                value = state.bodeNum,
                isActive = state.keypadVisible && state.editingField == GraphEditField.BODE_NUM,
                onClick = { onEditField(GraphEditField.BODE_NUM) }
            )
            ControlInputRow(
                label = if (isPt) "Den(s) [coefs]:" else "Den(s) [coeffs]:",
                labelLatex = "\\mathrm{Den}(s) =",
                hint = strings.bodeDenHint,
                value = state.bodeDen,
                isActive = state.keypadVisible && state.editingField == GraphEditField.BODE_DEN,
                onClick = { onEditField(GraphEditField.BODE_DEN) }
            )
            val transferLatex = remember(state.bodeNum, state.bodeDen) {
                GraphExprHelper.formatTransferFunctionLatex(state.bodeNum, state.bodeDen)
            }
            if (transferLatex != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        LatexView(
                            tex = transferLatex,
                            textSizeSp = 15f,
                            color = MaterialTheme.colorScheme.onSurface,
                            displayMode = false,
                            paddingPx = 1,
                            scaleWithMathFont = false
                        )
                    }
                }
            }
        }

        state.controlError?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun ControlInputRow(
    label: String,
    value: String,
    isActive: Boolean,
    onClick: () -> Unit,
    labelLatex: String? = null,
    hint: String? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (labelLatex != null) {
                LatexView(
                    tex = labelLatex,
                    textSizeSp = 13.5f,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    displayMode = false,
                    spokenDescription = label,
                    paddingPx = 1,
                    fallbackText = label,
                    scaleWithMathFont = false
                )
            } else {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value.ifBlank { "—" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!hint.isNullOrBlank()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DomainPill(
    text: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val containsSymbol = remember(text) {
        text.any { it == 'π' || it == 'θ' || it == 'τ' || it == '/' || it == '^' }
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .let { base ->
                if (isActive) {
                    base.border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(50)
                    )
                } else {
                    base
                }
            }
    ) {
        val contentColor = if (isActive) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (containsSymbol) {
                val tex = remember(text) {
                    GraphExprHelper.boundDisplayToLatex(text)
                }
                LatexView(
                    tex = tex,
                    textSizeSp = 13f,
                    color = contentColor,
                    displayMode = false,
                    paddingPx = 1,
                    fallbackText = text,
                    scaleWithMathFont = false
                )
            } else {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun Domain3dRow(
    xMinRaw: String,
    xMaxRaw: String,
    yMinRaw: String,
    yMaxRaw: String,
    activeField: GraphEditField?,
    onEditField: (GraphEditField) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            LatexView(
                tex = "x \\in",
                textSizeSp = 13.5f,
                color = MaterialTheme.colorScheme.primary,
                displayMode = false,
                paddingPx = 1,
                fallbackText = "x ∈",
                scaleWithMathFont = false
            )
            DomainPill(
                text = GraphExprHelper.formatBoundDisplay(xMinRaw, "-3"),
                isActive = activeField == GraphEditField.DOMAIN_3D_X_MIN,
                onClick = { onEditField(GraphEditField.DOMAIN_3D_X_MIN) }
            )
            Text(
                text = ",",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            DomainPill(
                text = GraphExprHelper.formatBoundDisplay(xMaxRaw, "3"),
                isActive = activeField == GraphEditField.DOMAIN_3D_X_MAX,
                onClick = { onEditField(GraphEditField.DOMAIN_3D_X_MAX) }
            )
        }

        Spacer(Modifier.width(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            LatexView(
                tex = "y \\in",
                textSizeSp = 13.5f,
                color = MaterialTheme.colorScheme.primary,
                displayMode = false,
                paddingPx = 1,
                fallbackText = "y ∈",
                scaleWithMathFont = false
            )
            DomainPill(
                text = GraphExprHelper.formatBoundDisplay(yMinRaw, "-3"),
                isActive = activeField == GraphEditField.DOMAIN_3D_Y_MIN,
                onClick = { onEditField(GraphEditField.DOMAIN_3D_Y_MIN) }
            )
            Text(
                text = ",",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            DomainPill(
                text = GraphExprHelper.formatBoundDisplay(yMaxRaw, "3"),
                isActive = activeField == GraphEditField.DOMAIN_3D_Y_MAX,
                onClick = { onEditField(GraphEditField.DOMAIN_3D_Y_MAX) }
            )
        }
    }
}

private enum class TableRangeField {
    START,
    END,
    STEP
}

internal sealed interface InlineNumericKey {
    data class Digit(val ch: Char) : InlineNumericKey
    data object Dot : InlineNumericKey
    data object Minus : InlineNumericKey
    data object Pi : InlineNumericKey
    data object Slash : InlineNumericKey
    data object Backspace : InlineNumericKey
}

internal fun mapRawInlineNumericKey(rawKey: String): InlineNumericKey? = when {
    rawKey == "DEL" -> InlineNumericKey.Backspace
    rawKey == "π" -> InlineNumericKey.Pi
    rawKey == "/" -> InlineNumericKey.Slash
    rawKey == "-" -> InlineNumericKey.Minus
    rawKey == "." || rawKey == "," -> InlineNumericKey.Dot
    rawKey.length == 1 && rawKey[0].isDigit() -> InlineNumericKey.Digit(rawKey[0])
    else -> null
}

internal fun applyInlineNumericKey(current: String, key: InlineNumericKey): String = when (key) {
    is InlineNumericKey.Digit -> {
        if (current == "0") key.ch.toString() else current + key.ch
    }
    InlineNumericKey.Dot -> {
        val tail = current.takeLastWhile { it.isDigit() || it == '.' }
        if (tail.contains('.')) {
            current
        } else if (tail.isEmpty()) {
            "${current}0."
        } else {
            "$current."
        }
    }
    InlineNumericKey.Minus -> {
        when {
            current.isEmpty() || current.endsWith("/") -> "$current-"
            current == "-" -> ""
            current.startsWith("-") && !current.contains('/') -> current.removePrefix("-")
            !current.contains('/') -> "-$current"
            else -> current
        }
    }
    InlineNumericKey.Pi -> {
        if (current == "0") "π" else "${current}π"
    }
    InlineNumericKey.Slash -> {
        if (current.isNotEmpty() && !current.endsWith("/") && !current.endsWith("-") && !current.contains('/')) {
            "$current/"
        } else {
            current
        }
    }
    InlineNumericKey.Backspace -> {
        if (current.endsWith("pi", ignoreCase = true)) {
            current.dropLast(2)
        } else {
            current.dropLast(1)
        }
    }
}

@Composable
private fun TableRangePill(
    label: String,
    value: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        modifier = modifier.border(
            width = if (selected) 1.5.dp else 1.dp,
            color = borderColor,
            shape = RoundedCornerShape(10.dp)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

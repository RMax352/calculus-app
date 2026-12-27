package com.ahmed.calculus.ui.screens.tools

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.ahmed.calculus.ui.UiTestTags
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ahmed.calculus.core.export.SolutionExporter
import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.handoff.CalculatorHandoffPayload
import com.ahmed.calculus.core.handoff.GraphHandoffMode
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.handoff.GraphIntegralBounds
import com.ahmed.calculus.core.handoff.HandoffSanitizer
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.MathSpeechFormatter
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.ui.components.InlineNumericPad
import com.ahmed.calculus.ui.components.InlineNumericPadLayout
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.components.LiveLatexEditorViewport
import com.ahmed.calculus.ui.components.MathKeypadDock
import com.ahmed.calculus.ui.components.MixedLatexText
import com.ahmed.calculus.ui.components.QuickKeypadToken
import com.ahmed.calculus.ui.components.StepsBottomSheet
import com.ahmed.calculus.ui.components.SymbolicResultCard
import com.ahmed.calculus.ui.screens.graph.GraphExprHelper
import com.ahmed.calculus.ui.theme.LocalAdaptiveLayout
import com.ahmed.calculus.ui.theme.LocalCalculusDesignTokens
import com.ahmed.calculus.ui.theme.LocalIsPortuguese
import com.ahmed.calculus.ui.theme.LocalMathFontScale
import com.ahmed.calculus.ui.theme.LocalUiStrings
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch

private val LocalActiveEditorCursorProgress = compositionLocalOf { 1f }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun ToolsScreen(
    settings: AppSettings,
    sympyBridge: SympyBridge,
    translatorDeferred: Deferred<Translator>,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlotInGraph: (GraphHandoffPayload) -> Unit,
    onOpenInCalculator: (CalculatorHandoffPayload) -> Unit,
    viewModel: ToolsViewModel = viewModel(),
) {
    val vm = viewModel
    val state by vm.uiState.collectAsStateWithLifecycle()
    val sympyReady by sympyBridge.isReady.collectAsStateWithLifecycle()
    val strings = AppStrings.forLanguage(settings.language.code)
    val lang = settings.language.code
    val isPt = lang.startsWith("pt")
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var translator by remember(translatorDeferred) {
        mutableStateOf(
            if (translatorDeferred.isCompleted && !translatorDeferred.isCancelled) {
                runCatching { translatorDeferred.getCompleted() }.getOrNull()
            } else {
                null
            }
        )
    }

    LaunchedEffect(sympyBridge, translatorDeferred) {
        sympyBridge.ensureStarted()
        translatorDeferred.start()
        if (translator == null) {
            translator = runCatching { translatorDeferred.await() }.getOrNull()
        }
    }

    var stepsSheetResult by remember { mutableStateOf<SympyResult?>(null) }
    var stepsSheetResultLang by remember { mutableStateOf<String?>(null) }
    var stepsSheetPlotHandoff by remember { mutableStateOf<GraphHandoffPayload?>(null) }
    var exportingPdf by remember { mutableStateOf(false) }
    var pdfExportError by remember(state.selectedTool, state.result) { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.keypadVisible) {
        if (state.keypadVisible) keyboardController?.hide()
    }
    LaunchedEffect(state.selectedTool) {
        if (state.selectedTool != null) keyboardController?.hide()
    }

    BackHandler(enabled = state.selectedTool != null) {
        if (state.keypadVisible) {
            vm.hideKeypad()
        } else {
            vm.selectTool(null)
        }
    }

    val activeDescriptor = state.selectedTool?.let { ToolsCatalog.descriptor(it) }

    Scaffold(
        modifier = Modifier.testTag(UiTestTags.SCREEN_TOOLS),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (activeDescriptor != null) {
                        IconButton(onClick = { vm.selectTool(null) }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (isPt) "Todas as ferramentas" else "All tools"
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag(UiTestTags.NAV_DRAWER_BUTTON)
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = strings.openNavigationDrawer)
                        }
                    }
                },
                title = {
                    if (activeDescriptor != null) {
                        Column {
                            Text(
                                text = activeDescriptor.title(isPt),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isPt) "← Todas as ferramentas" else "← All tools",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    } else {
                        Text(
                            text = strings.toolsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = strings.navSettings)
                    }
                }
            )
        }
    ) { innerPadding ->
        CompositionLocalProvider(
            LocalActiveEditorCursorProgress provides state.activeEditorCursorProgress
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (!sympyReady) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.selectedTool == null) {
                ToolsHubView(
                    query = state.searchQuery,
                    isPt = isPt,
                    onQueryChange = vm::setSearchQuery,
                    onSelectTool = vm::selectTool
                )
            } else {
                val toolId = state.selectedTool!!
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (toolId) {
                        ToolId.FUNC_ANALYZE -> FuncAnalyzeSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onEditExpr = { vm.openFieldEditor(ActiveEditorField.AnalyzeExpr, state.analyzeExpr) },
                            onPreset = { vm.applyAnalyzePreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.TAYLOR_FOURIER -> TaylorFourierSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectMode = vm::setSeriesMode,
                            onStepOrder = vm::stepSeriesOrder,
                            onEditExpr = { vm.openFieldEditor(ActiveEditorField.SeriesExpr, state.seriesExpr) },
                            onEditParam = { vm.openFieldEditor(ActiveEditorField.SeriesParam, state.seriesParam) },
                            onPreset = { vm.applySeriesPreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.TANGENT_AREA -> TangentAreaSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectMode = vm::setTangentAreaMode,
                            onToggleAutoBounds = vm::toggleAreaAutoBounds,
                            onEditF = { vm.openFieldEditor(ActiveEditorField.TanAreaF, state.tanAreaF) },
                            onEditSecond = { vm.openFieldEditor(ActiveEditorField.TanAreaSecond, state.tanAreaSecond) },
                            onEditXMin = { vm.openFieldEditor(ActiveEditorField.TanAreaXMin, state.tanAreaXMin) },
                            onEditXMax = { vm.openFieldEditor(ActiveEditorField.TanAreaXMax, state.tanAreaXMax) },
                            onPreset = { vm.applyTangentAreaPreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.MULTI_INTEGRAL -> MultiIntegralSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectCoord = vm::setMultiCoord,
                            onToggle3d = vm::toggle3dCartesian,
                            onEditIntegrand = { vm.openFieldEditor(ActiveEditorField.MultiIntegrand, state.multiIntegrand) },
                            onEditBound = { idx, isUpper ->
                                val b = state.multiBounds.getOrNull(idx) ?: return@MultiIntegralSection
                                vm.openFieldEditor(
                                    ActiveEditorField.MultiBoundField(idx, isUpper),
                                    if (isUpper) b.hi else b.lo
                                )
                            },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) },
                            onSwapOrder = { vm.swapMultiOrder(sympyBridge, lang) }
                        )
                        ToolId.VECTOR_CALC -> VectorCalcSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectOp = vm::setVectorCalcOp,
                            onToggle3d = vm::toggleVectorCalc3d,
                            onEditScalar = { vm.openFieldEditor(ActiveEditorField.VecScalar, state.vecScalarExpr) },
                            onEditFx = { vm.openFieldEditor(ActiveEditorField.VecFx, state.vecFx) },
                            onEditFy = { vm.openFieldEditor(ActiveEditorField.VecFy, state.vecFy) },
                            onEditFz = { vm.openFieldEditor(ActiveEditorField.VecFz, state.vecFz) },
                            onPreset = { sc, fx, fy, fz ->
                                vm.applyVectorCalcPreset(sc, fx, fy, fz, sympyBridge, lang)
                            },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.VECTORS_3D -> Vectors3dSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectOp = vm::setVector3dOp,
                            onEditComp = { isSecond, axis ->
                                val v = if (!isSecond) {
                                    when (axis) { 0 -> state.uX; 1 -> state.uY; else -> state.uZ }
                                } else {
                                    when (axis) { 0 -> state.vX; 1 -> state.vY; else -> state.vZ }
                                }
                                vm.openFieldEditor(ActiveEditorField.Vec3dComp(isSecond, axis), v)
                            },
                            onPreset = { ux, uy, uz, vx, vy, vz ->
                                vm.applyVectors3dPreset(ux, uy, uz, vx, vy, vz, sympyBridge, lang)
                            },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.MATRIX -> MatrixSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onResize = vm::resizeMatrix,
                            onEditCell = { r, c ->
                                val v = state.matrixGrid.getOrNull(r)?.getOrNull(c).orEmpty()
                                vm.openFieldEditor(ActiveEditorField.MatrixCell(r, c), v)
                            },
                            onEditRhs = { r ->
                                val v = state.matrixRhs.getOrNull(r).orEmpty()
                                vm.openFieldEditor(ActiveEditorField.MatrixRhsCell(r), v)
                            },
                            onSelectOp = vm::selectMatrixOp,
                            onPreset = { grid, op, rhs ->
                                vm.applyMatrixPreset(grid, op, rhs, sympyBridge, lang)
                            },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.BEAM -> BeamSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onEditSpan = { vm.openFieldEditor(ActiveEditorField.BeamSpan, state.beamSpanL) },
                            onEditLoad = { idx, part ->
                                val ld = state.beamLoads.getOrNull(idx) ?: return@BeamSection
                                val cur = when (part) {
                                    0 -> ld.magnitude
                                    1 -> ld.posOrStart
                                    else -> ld.endPos
                                }
                                vm.openFieldEditor(ActiveEditorField.BeamLoadField(idx, part), cur)
                            },
                            onAddLoad = vm::addBeamLoad,
                            onRemoveLoad = vm::removeBeamLoad,
                            onPreset = { vm.applyBeamPreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.FORCES -> ForcesSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onEditForce = { idx, isAngle ->
                                val row = state.forceRows.getOrNull(idx) ?: return@ForcesSection
                                vm.openFieldEditor(
                                    ActiveEditorField.ForceField(idx, isAngle),
                                    if (isAngle) row.angleDeg else row.magnitude
                                )
                            },
                            onAddForce = vm::addForceRow,
                            onRemoveForce = vm::removeForceRow,
                            onPreset = { vm.applyForcesPreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.KINEMATICS -> KinematicsSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectMode = vm::setKinematicsMode,
                            onEditSuvat = { sym ->
                                val cur = when (sym) {
                                    "s" -> state.suvatS
                                    "u" -> state.suvatU
                                    "v" -> state.suvatV
                                    "a" -> state.suvatA
                                    else -> state.suvatT
                                }
                                vm.openFieldEditor(ActiveEditorField.SuvatField(sym), cur)
                            },
                            onClearSuvat = vm::clearSuvatField,
                            onEditProj = { key ->
                                val cur = when (key) {
                                    "v0" -> state.projV0
                                    "angle" -> state.projAngle
                                    "h0" -> state.projH0
                                    else -> state.projG
                                }
                                vm.openFieldEditor(ActiveEditorField.ProjectileField(key), cur)
                            },
                            onSuvatPreset = { vm.applySuvatPreset(it, sympyBridge, lang) },
                            onProjPreset = { vm.applyProjectilePreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.ODE_TRANSFORMS -> OdeTransformSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onSelectOp = vm::selectOdeOp,
                            onPreset = { vm.applyOdePreset(it, sympyBridge, lang) },
                            onEditExpr = { vm.openFieldEditor(ActiveEditorField.OdeExpr, state.odeExpr) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.COMPLEX_PHASOR -> ComplexPhasorSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            onEditExpr = { vm.openFieldEditor(ActiveEditorField.ComplexExpr, state.complexExpr) },
                            onPreset = { vm.applyComplexPreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.STATS -> StatsSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            decimalSeparator = settings.decimalSeparator,
                            onDigit = vm::appendStatsDigit,
                            onCommitValue = vm::commitStatsEntry,
                            onRemoveValue = vm::removeStatsValue,
                            onClearAll = vm::clearAllStatsValues,
                            onPreset = { vm.applyStatsPreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.UNITS -> UnitsSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            decimalSeparator = settings.decimalSeparator,
                            onSelectCategory = vm::selectUnitCategory,
                            onSelectFrom = vm::setUnitFrom,
                            onSelectTo = vm::setUnitTo,
                            onSwapUnits = vm::swapUnits,
                            onDigit = vm::appendUnitDigit,
                            onPreset = { vm.applyUnitPreset(it, sympyBridge, lang) },
                            onCompute = { vm.computeCurrentTool(sympyBridge, lang) }
                        )
                        ToolId.PRACTICE -> PracticeSection(
                            state = state,
                            strings = strings,
                            isPt = isPt,
                            lang = lang,
                            translator = translator,
                            onSelectTopic = vm::selectPracticeTopic,
                            onSelectLevel = vm::selectPracticeLevel,
                            onNewProblem = { vm.generatePracticeProblem(sympyBridge, lang) },
                            onEditAnswer = { vm.openFieldEditor(ActiveEditorField.PracticeAnswer, state.practiceUserAnswer) },
                            onCheckAnswer = { vm.checkPracticeAnswer(sympyBridge, lang) },
                            onRequestHint = { vm.requestPracticeHint(sympyBridge, lang) },
                            onRevealAnswer = { vm.revealPracticeAnswer(sympyBridge, lang) },
                            onOpenSteps = {
                                vm.openPracticeSteps(sympyBridge, lang) { stepsRes ->
                                    stepsSheetResult = stepsRes
                                    stepsSheetPlotHandoff = null
                                }
                            }
                        )
                    }

                    if (state.isLoading) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (isPt) "Calculando..." else "Computing...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    if (toolId != ToolId.PRACTICE) {
                        state.result?.let { res ->
                            val cleanRes = remember(res, state.resultLang, lang, translator) {
                                resolveLocalizedSympyResult(res, state.resultLang, lang, translator)
                            }
                            val plotHandoff = resolvePlotCandidate(toolId, state, cleanRes)
                            val calcHandoff = resolveCalcCandidate(toolId, state, cleanRes)
                            SymbolicResultCard(
                                result = cleanRes,
                                strings = strings,
                                isPt = isPt,
                                plotCandidate = plotHandoff,
                                calcCandidate = calcHandoff,
                                isExportingPdf = exportingPdf,
                                pdfExportError = pdfExportError,
                                onDismissPdfError = { pdfExportError = false },
                                onOpenSteps = {
                                    stepsSheetResult = cleanRes
                                    stepsSheetResultLang = if (translator != null) lang else state.resultLang
                                    stepsSheetPlotHandoff = plotHandoff
                                },
                                onExportPdf = {
                                    if (!exportingPdf) {
                                        scope.launch {
                                            exportingPdf = true
                                            pdfExportError = false
                                            try {
                                                val exported = SolutionExporter.shareSolutionPdf(
                                                    context = context,
                                                    result = cleanRes,
                                                    isPt = isPt,
                                                    settings = settings
                                                )
                                                if (!exported) {
                                                    pdfExportError = true
                                                    snackbarHostState.showSnackbar(strings.pdfExportError)
                                                }
                                            } finally {
                                                exportingPdf = false
                                            }
                                        }
                                    }
                                },
                                onPlotInGraph = onPlotInGraph,
                                onOpenInCalculator = onOpenInCalculator
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                }

                // Dedicated MathKeypad Dock for symbolic/numeric fields
                val usesInlineKeypad = toolId == ToolId.UNITS || toolId == ToolId.STATS
                AnimatedVisibility(visible = state.keypadVisible && !usesInlineKeypad) {
                    val quickTokens = remember(toolId) { toolsQuickTokensFor(toolId) }
                    MathKeypadDock(
                        editorLatex = state.activeEditorLatex,
                        settings = settings,
                        strings = strings,
                        quickTokens = quickTokens,
                        isSolving = state.isLoading,
                        onHide = vm::hideKeypad,
                        onInsertToken = vm::onInsertToken,
                        onBackspace = vm::onBackspace,
                        onClear = vm::onClearEditor,
                        onSubmit = { vm.onKeypadSubmit(sympyBridge, lang) },
                        cursorProgress = state.activeEditorCursorProgress
                    )
                }
            }
        }
        }
    }

    stepsSheetResult?.let { sheetRes ->
        val localizedSheetRes = remember(sheetRes, stepsSheetResultLang, lang, translator) {
            resolveLocalizedSympyResult(sheetRes, stepsSheetResultLang, lang, translator)
        }
        StepsBottomSheet(
            result = localizedSheetRes,
            strings = strings,
            settings = settings,
            graphHandoff = stepsSheetPlotHandoff,
            onDismiss = {
                stepsSheetResult = null
                stepsSheetResultLang = null
            },
            onPlotInGraph = onPlotInGraph
        )
    }
}

internal fun resolvePlotCandidate(
    toolId: ToolId,
    state: ToolsUiState,
    res: SympyResult
): GraphHandoffPayload? {
    if (res.error || !res.ok) return null
    return when (toolId) {
        ToolId.FUNC_ANALYZE -> HandoffSanitizer.sanitizeGraphPayload(
            raw = state.analyzeExpr,
            allowConstant = false
        )
        ToolId.TAYLOR_FOURIER -> {
            val baseCurve = HandoffSanitizer.sanitize2dCurve(
                raw = state.seriesExpr,
                allowConstant = false
            )
            val computedCurve = HandoffSanitizer.sanitize2dCurve(
                raw = res.result,
                allowConstant = true
            )
            HandoffSanitizer.buildMultiCurve2dPayload(listOf(baseCurve, computedCurve))
        }
        ToolId.TANGENT_AREA -> when (state.tanAreaMode) {
            TangentAreaMode.TANGENT -> {
                val baseCurve = HandoffSanitizer.sanitize2dCurve(
                    raw = state.tanAreaF,
                    allowConstant = false
                )
                val tangentCurve = HandoffSanitizer.sanitize2dCurve(
                    raw = res.result,
                    allowConstant = true
                )
                HandoffSanitizer.buildMultiCurve2dPayload(listOf(baseCurve, tangentCurve))
            }
            TangentAreaMode.AREA -> {
                val bounds = if (!state.tanAreaAutoBounds) {
                    val lo = HandoffSanitizer.normalizeUnicodeMath(state.tanAreaXMin)
                    val hi = HandoffSanitizer.normalizeUnicodeMath(state.tanAreaXMax)
                    if (GraphExprHelper.resolveDomainBounds(lo, hi) != null) {
                        GraphIntegralBounds(lo, hi)
                    } else {
                        null
                    }
                } else {
                    null
                }
                val fCurve = HandoffSanitizer.sanitize2dCurve(
                    raw = state.tanAreaF,
                    allowConstant = true,
                    integralBounds = bounds
                )
                val gCurve = HandoffSanitizer.sanitize2dCurve(
                    raw = state.tanAreaSecond,
                    allowConstant = true,
                    integralBounds = bounds
                )
                HandoffSanitizer.buildMultiCurve2dPayload(listOf(fCurve, gCurve))
            }
        }
        ToolId.MULTI_INTEGRAL -> {
            val raw = state.multiIntegrand
            if (HandoffSanitizer.containsVarX(raw) && HandoffSanitizer.containsVarY(raw)) {
                HandoffSanitizer.sanitizeGraphPayload(
                    raw = raw,
                    allowConstant = false,
                    preferredMode = GraphHandoffMode.THREE_D
                )
            } else {
                HandoffSanitizer.sanitizeGraphPayload(
                    raw = raw,
                    allowConstant = false
                )
            }
        }
        ToolId.ODE_TRANSFORMS -> {
            if (state.odeOp in setOf("laplace", "ftrans", "ztrans", "iztrans")) {
                null
            } else {
                HandoffSanitizer.sanitizeGraphPayload(
                    raw = res.result,
                    allowConstant = false,
                    rejectOdeConstants = true
                )
            }
        }
        else -> null
    }
}

internal fun resolveCalcCandidate(
    toolId: ToolId,
    state: ToolsUiState,
    res: SympyResult
): CalculatorHandoffPayload? {
    if (res.error || !res.ok) return null
    val rawCandidate = when (toolId) {
        ToolId.FUNC_ANALYZE -> state.analyzeExpr
        ToolId.TAYLOR_FOURIER -> state.seriesExpr
        ToolId.TANGENT_AREA -> state.tanAreaF
        ToolId.MULTI_INTEGRAL -> state.multiIntegrand
        ToolId.ODE_TRANSFORMS -> state.odeExpr
        ToolId.COMPLEX_PHASOR -> state.complexExpr
        ToolId.BEAM,
        ToolId.FORCES,
        ToolId.KINEMATICS,
        ToolId.STATS,
        ToolId.UNITS,
        ToolId.PRACTICE -> null
        else -> res.result.takeIf { it.isNotBlank() }
    } ?: return null
    return HandoffSanitizer.sanitizeCalcPayload(rawCandidate)
}

// =============================================================================
// Hub Mode: Instant Search + Virtualized Categorized M3E Tonal Card Grid
// =============================================================================

private val ToolHubGridSpacing = 10.dp
private const val ToolHubCardMinHeightDp = 126f
private const val ToolHubCardIconBadgeDp = 38f
private const val ToolHubCardIconSpacerDp = 10f
private const val ToolHubCardTextGapDp = 2f
private const val ToolHubCardSafetyBufferDp = 4f
private const val ToolHubCardMathLineHeightFactor = 1.65f
private const val ToolHubCardSubtitleMathSizeSp = 12.5f

internal fun computeToolHubCardHeightDp(
    cardPaddingDp: Float,
    titleLineHeightSp: Float,
    subtitleLineHeightSp: Float,
    mathSizeSp: Float = ToolHubCardSubtitleMathSizeSp,
    mathFontScale: Float = 1f,
    systemFontScale: Float = 1f
): Float {
    val safeSystemScale = systemFontScale.coerceAtLeast(0.5f)
    val safeMathScale = mathFontScale.coerceAtLeast(0.5f)
    val chromeDp = cardPaddingDp * 2f +
        ToolHubCardIconBadgeDp +
        ToolHubCardIconSpacerDp +
        ToolHubCardTextGapDp +
        ToolHubCardSafetyBufferDp
    val titleHeightDp = titleLineHeightSp * safeSystemScale
    val subtitleLineSp = maxOf(
        subtitleLineHeightSp,
        mathSizeSp * safeMathScale * ToolHubCardMathLineHeightFactor
    )
    val subtitleHeightDp = subtitleLineSp * 2f * safeSystemScale
    return (chromeDp + titleHeightDp + subtitleHeightDp).coerceAtLeast(ToolHubCardMinHeightDp)
}

@Composable
private fun ToolsHubView(
    query: String,
    isPt: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectTool: (ToolId) -> Unit
) {
    val layout = LocalAdaptiveLayout.current
    val grouped = remember(query, isPt) {
        ToolsCatalog.groupedByCategory(query, isPt)
    }
    val sectionTopExtraSpacing = (layout.categorySectionSpacing - ToolHubGridSpacing).coerceAtLeast(0.dp)

    LazyVerticalGrid(
        columns = GridCells.Fixed(layout.toolGridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = layout.screenHorizontalPadding,
            top = 8.dp,
            end = layout.screenHorizontalPadding,
            bottom = 24.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(ToolHubGridSpacing),
        verticalArrangement = Arrangement.spacedBy(ToolHubGridSpacing)
    ) {
        // Instant M3E Search Bar
        item(
            key = "search",
            span = { GridItemSpan(maxLineSpan) },
            contentType = "search"
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = if (isPt) "Limpar" else "Clear")
                        }
                    }
                },
                placeholder = {
                    Text(
                        text = if (isPt) "Buscar entre 15 ferramentas (vigas, Laplace, vetores...)"
                        else "Search 15 tools (beams, Laplace, vectors...)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
            )
        }

        if (grouped.isEmpty()) {
            item(
                key = "empty",
                span = { GridItemSpan(maxLineSpan) },
                contentType = "empty"
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = sectionTopExtraSpacing)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (isPt) "Nenhuma ferramenta encontrada para \"$query\""
                            else "No tools matched \"$query\"",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        } else {
            grouped.forEach { (category, tools) ->
                item(
                    key = "header_${category.name}",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "header"
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 4.dp,
                                end = 4.dp,
                                top = sectionTopExtraSpacing
                            )
                    ) {
                        Icon(
                            imageVector = category.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = category.title(isPt),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Adaptive M3E tonal card grid (2 columns < 600dp, 3 columns >= 600dp)
                items(
                    items = tools,
                    key = { tool -> tool.id.name },
                    contentType = { "tool_card" }
                ) { tool ->
                    ToolHubCard(
                        tool = tool,
                        isPt = isPt,
                        onClick = { onSelectTool(tool.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolHubCard(
    tool: ToolDescriptor,
    isPt: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalCalculusDesignTokens.current
    val density = LocalDensity.current
    val mathFontScale = LocalMathFontScale.current
    val titleStyle = MaterialTheme.typography.titleSmall
    val subtitleStyle = MaterialTheme.typography.bodySmall
    val titleLineHeightSp = if (titleStyle.lineHeight.isSp) {
        titleStyle.lineHeight.value
    } else {
        20f * mathFontScale
    }
    val subtitleLineHeightSp = if (subtitleStyle.lineHeight.isSp) {
        subtitleStyle.lineHeight.value
    } else {
        17f * mathFontScale
    }
    val cardHeight = remember(
        tokens.toolCardPadding,
        titleLineHeightSp,
        subtitleLineHeightSp,
        mathFontScale,
        density.fontScale
    ) {
        computeToolHubCardHeightDp(
            cardPaddingDp = tokens.toolCardPadding.value,
            titleLineHeightSp = titleLineHeightSp,
            subtitleLineHeightSp = subtitleLineHeightSp,
            mathSizeSp = ToolHubCardSubtitleMathSizeSp,
            mathFontScale = mathFontScale,
            systemFontScale = density.fontScale
        ).dp
    }

    Surface(
        onClick = onClick,
        modifier = modifier.height(cardHeight),
        shape = RoundedCornerShape(tokens.toolCardCornerRadius),
        color = tokens.toolCardContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(tokens.toolCardPadding),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = null,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tool.title(isPt),
                    style = titleStyle,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MixedLatexText(
                    text = tool.subtitleDisplay(isPt),
                    textStyle = subtitleStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textSizeSp = 12f,
                    mathSizeSp = ToolHubCardSubtitleMathSizeSp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    paddingPx = 1
                )
            }
        }
    }
}

// =============================================================================
// 1. FUNC_ANALYZE
// =============================================================================

@Composable
private fun FuncAnalyzeSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onEditExpr: () -> Unit,
    onPreset: (ExprPreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PresetChipRow(
                presets = ToolsCatalog.analyzePresets,
                isPt = isPt,
                onSelect = onPreset
            )
            FieldLabel(if (isPt) "Função \$f(x)\$" else "Function \$f(x)\$")
            ClickableLatexField(
                rawExpr = state.analyzeExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.AnalyzeExpr,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditExpr,
                fieldLabel = if (isPt) "Função f(x)" else "Function f(x)"
            )
            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(if (isPt) "Analisar função" else "Analyze function")
            }
        }
    }
}

// =============================================================================
// 2. TAYLOR_FOURIER
// =============================================================================

@Composable
private fun TaylorFourierSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectMode: (SeriesMode) -> Unit,
    onStepOrder: (Int) -> Unit,
    onEditExpr: () -> Unit,
    onEditParam: () -> Unit,
    onPreset: (ExprPreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.seriesMode == SeriesMode.TAYLOR,
                    onClick = { onSelectMode(SeriesMode.TAYLOR) },
                    label = { Text(if (isPt) "Série de Taylor" else "Taylor Series") }
                )
                FilterChip(
                    selected = state.seriesMode == SeriesMode.FOURIER,
                    onClick = { onSelectMode(SeriesMode.FOURIER) },
                    label = { Text(if (isPt) "Série de Fourier" else "Fourier Series") }
                )
            }

            PresetChipRow(
                presets = if (state.seriesMode == SeriesMode.TAYLOR) ToolsCatalog.taylorPresets else ToolsCatalog.fourierPresets,
                isPt = isPt,
                onSelect = onPreset
            )

            FieldLabel(if (isPt) "Função \$f(x)\$" else "Function \$f(x)\$")
            ClickableLatexField(
                rawExpr = state.seriesExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.SeriesExpr,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditExpr,
                fieldLabel = if (isPt) "Função f(x)" else "Function f(x)"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val seriesParamLabel = if (state.seriesMode == SeriesMode.TAYLOR) {
                        if (isPt) "Centro \$x_0\$" else "Center \$x_0\$"
                    } else {
                        if (isPt) "Meio-período \$L\$" else "Half-period \$L\$"
                    }
                    val seriesParamSpoken = if (state.seriesMode == SeriesMode.TAYLOR) {
                        if (isPt) "Centro x₀" else "Center x₀"
                    } else {
                        if (isPt) "Meio-período L" else "Half-period L"
                    }
                    FieldLabel(seriesParamLabel)
                    ClickableLatexField(
                        rawExpr = state.seriesParam,
                        isActive = state.keypadVisible && state.activeField == ActiveEditorField.SeriesParam,
                        activeEditorLatex = state.activeEditorLatex,
                        onClick = onEditParam,
                        fieldLabel = seriesParamSpoken
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FieldLabel(
                        if (state.seriesMode == SeriesMode.TAYLOR) {
                            if (isPt) "Ordem \$n\$" else "Order \$n\$"
                        } else {
                            if (isPt) "Harmônicos \$N\$" else "Terms \$N\$"
                        }
                    )
                    DimensionStepper(
                        label = "${state.seriesOrder}",
                        canMinus = state.seriesOrder > 1,
                        canPlus = state.seriesOrder < (if (state.seriesMode == SeriesMode.TAYLOR) 10 else 6),
                        onMinus = { onStepOrder(-1) },
                        onPlus = { onStepOrder(1) }
                    )
                }
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// 3. TANGENT_AREA
// =============================================================================

@Composable
private fun TangentAreaSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectMode: (TangentAreaMode) -> Unit,
    onToggleAutoBounds: () -> Unit,
    onEditF: () -> Unit,
    onEditSecond: () -> Unit,
    onEditXMin: () -> Unit,
    onEditXMax: () -> Unit,
    onPreset: (ExprPreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.tanAreaMode == TangentAreaMode.TANGENT,
                    onClick = { onSelectMode(TangentAreaMode.TANGENT) },
                    label = { Text(if (isPt) "Reta Tangente" else "Tangent Line") }
                )
                FilterChip(
                    selected = state.tanAreaMode == TangentAreaMode.AREA,
                    onClick = { onSelectMode(TangentAreaMode.AREA) },
                    label = { Text(if (isPt) "Área entre Curvas" else "Area Between Curves") }
                )
            }

            PresetChipRow(
                presets = if (state.tanAreaMode == TangentAreaMode.TANGENT) ToolsCatalog.tangentPresets else ToolsCatalog.areaPresets,
                isPt = isPt,
                onSelect = onPreset
            )

            FieldLabel(if (isPt) "Curva \$f(x)\$" else "Curve \$f(x)\$")
            ClickableLatexField(
                rawExpr = state.tanAreaF,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaF,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditF,
                fieldLabel = if (isPt) "Curva f(x)" else "Curve f(x)"
            )

            val secondFieldLabel = if (state.tanAreaMode == TangentAreaMode.TANGENT) {
                if (isPt) "Ponto de tangência \$x_0\$" else "Tangent point \$x_0\$"
            } else {
                if (isPt) "Segunda curva \$g(x)\$" else "Second curve \$g(x)\$"
            }
            val secondFieldSpoken = if (state.tanAreaMode == TangentAreaMode.TANGENT) {
                if (isPt) "Ponto de tangência x₀" else "Tangent point x₀"
            } else {
                if (isPt) "Segunda curva g(x)" else "Second curve g(x)"
            }
            FieldLabel(secondFieldLabel)
            ClickableLatexField(
                rawExpr = state.tanAreaSecond,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaSecond,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditSecond,
                fieldLabel = secondFieldSpoken
            )

            if (state.tanAreaMode == TangentAreaMode.AREA) {
                FilterChip(
                    selected = state.tanAreaAutoBounds,
                    onClick = onToggleAutoBounds,
                    label = {
                        Text(
                            if (isPt) "Usar interseções automáticas" else "Auto-find intersections"
                        )
                    }
                )
                if (!state.tanAreaAutoBounds) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FieldLabel("\$x_{\\mathrm{min}}\$")
                            ClickableLatexField(
                                rawExpr = state.tanAreaXMin,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaXMin,
                                activeEditorLatex = state.activeEditorLatex,
                                onClick = onEditXMin,
                                fieldLabel = if (isPt) "x mínimo" else "x minimum"
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FieldLabel("\$x_{\\mathrm{max}}\$")
                            ClickableLatexField(
                                rawExpr = state.tanAreaXMax,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaXMax,
                                activeEditorLatex = state.activeEditorLatex,
                                onClick = onEditXMax,
                                fieldLabel = if (isPt) "x máximo" else "x maximum"
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// 4. MULTI_INTEGRAL
// =============================================================================

@Composable
private fun MultiIntegralSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectCoord: (MultiCoord) -> Unit,
    onToggle3d: () -> Unit,
    onEditIntegrand: () -> Unit,
    onEditBound: (Int, Boolean) -> Unit,
    onCompute: () -> Unit,
    onSwapOrder: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FieldLabel(strings.coordinates)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    MultiCoord.CART to strings.coordCart,
                    MultiCoord.POLAR to strings.coordPolar,
                    MultiCoord.CYL to strings.coordCyl,
                    MultiCoord.SPH to strings.coordSph
                ).forEach { (c, label) ->
                    FilterChip(
                        selected = state.multiCoord == c,
                        onClick = { onSelectCoord(c) },
                        label = { Text(label) }
                    )
                }
                if (state.multiCoord == MultiCoord.CART) {
                    FilterChip(
                        selected = state.multiBounds.size == 3,
                        onClick = onToggle3d,
                        label = {
                            MathChipLabel(
                                if (state.multiBounds.size == 3) "3D (\$dz\\,dy\\,dx\$)" else "2D (\$dy\\,dx\$)"
                            )
                        }
                    )
                }
            }

            FieldLabel(if (isPt) "Integrando \$f\$" else "Integrand \$f\$")
            ClickableLatexField(
                rawExpr = state.multiIntegrand,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.MultiIntegrand,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditIntegrand,
                fieldLabel = if (isPt) "Integrando f" else "Integrand f"
            )

            FieldLabel(if (isPt) "Limites (de dentro para fora)" else "Bounds (inner to outer)")
            state.multiBounds.forEachIndexed { idx, bound ->
                val varTex = when (bound.variable) {
                    "theta" -> "\\theta"
                    "phi" -> "\\phi"
                    "rho" -> "\\rho"
                    else -> bound.variable
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LatexView(
                                tex = "d$varTex",
                                textSizeSp = 15f,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                displayMode = false,
                                paddingPx = 1,
                                fallbackText = "d${bound.variable}",
                                scaleWithMathFont = false
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ClickableLatexField(
                            rawExpr = bound.lo,
                            isActive = state.keypadVisible &&
                                state.activeField == ActiveEditorField.MultiBoundField(idx, false),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditBound(idx, false) },
                            fieldLabel = if (isPt) "Limite inferior de ${bound.variable}" else "Lower bound of ${bound.variable}"
                        )
                    }
                    LatexView(
                        tex = "\\to",
                        textSizeSp = 14f,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        displayMode = false,
                        spokenDescription = if (isPt) "até" else "to",
                        paddingPx = 1,
                        fallbackText = "→",
                        scaleWithMathFont = false
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        ClickableLatexField(
                            rawExpr = bound.hi,
                            isActive = state.keypadVisible &&
                                state.activeField == ActiveEditorField.MultiBoundField(idx, true),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditBound(idx, true) },
                            fieldLabel = if (isPt) "Limite superior de ${bound.variable}" else "Upper bound of ${bound.variable}"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCompute,
                    modifier = Modifier.weight(1f),
                    enabled = !state.isLoading
                ) {
                    Text(strings.compute)
                }
                if (state.multiCoord == MultiCoord.CART && state.multiBounds.size == 2) {
                    FilledTonalButton(
                        onClick = onSwapOrder,
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(strings.swapOrder)
                    }
                }
            }
        }
    }
}

// =============================================================================
// 5. VECTOR_CALC (Grad, Div, Curl, Laplacian with friendly Fx, Fy, Fz fields)
// =============================================================================

@Composable
private fun VectorCalcSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectOp: (VectorCalcOp) -> Unit,
    onToggle3d: () -> Unit,
    onEditScalar: () -> Unit,
    onEditFx: () -> Unit,
    onEditFy: () -> Unit,
    onEditFz: () -> Unit,
    onPreset: (scalar: String, fx: String, fy: String, fz: String) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val ops = listOf(
                VectorCalcOp.GRAD to if (isPt) "\$\\nabla f\$ Gradiente" else "\$\\nabla f\$ Gradient",
                VectorCalcOp.DIV to if (isPt) "\$\\nabla\\cdot\\mathbf{F}\$ Divergente" else "\$\\nabla\\cdot\\mathbf{F}\$ Divergence",
                VectorCalcOp.CURL to if (isPt) "\$\\nabla\\times\\mathbf{F}\$ Rotacional" else "\$\\nabla\\times\\mathbf{F}\$ Curl",
                VectorCalcOp.LAP to if (isPt) "\$\\nabla^{2}f\$ Laplaciano" else "\$\\nabla^{2}f\$ Laplacian"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.vectorCalcOp == op,
                        onClick = { onSelectOp(op) },
                        label = { MathChipLabel(label) }
                    )
                }
            }

            // Presets tailored to the active differential operator
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (state.vectorCalcOp) {
                    VectorCalcOp.GRAD -> {
                        AssistChip(
                            onClick = { onPreset("x^2*y + y*z^2", "", "", "") },
                            label = { MathChipLabel("\$x^{2}y + yz^{2}\$") }
                        )
                        AssistChip(
                            onClick = { onPreset("sin(x*y) + z^2", "", "", "") },
                            label = { MathChipLabel("\$\\sin(xy) + z^{2}\$") }
                        )
                    }
                    VectorCalcOp.LAP -> {
                        AssistChip(
                            onClick = { onPreset("x^2 + y^2 + z^2", "", "", "") },
                            label = { MathChipLabel("\$x^{2} + y^{2} + z^{2}\$") }
                        )
                        AssistChip(
                            onClick = { onPreset("x^3 - 3*x*y^2", "", "", "") },
                            label = {
                                MathChipLabel(
                                    if (isPt) "Harmônica (\$x^{3}-3xy^{2}\$)" else "Harmonic (\$x^{3}-3xy^{2}\$)"
                                )
                            }
                        )
                    }
                    VectorCalcOp.DIV -> {
                        AssistChip(
                            onClick = { onPreset("", "x^2*y", "y^2*z", "z^2*x") },
                            label = { MathChipLabel("\$(x^{2}y, y^{2}z, z^{2}x)\$") }
                        )
                        AssistChip(
                            onClick = { onPreset("", "x", "y", "z") },
                            label = { MathChipLabel("Radial (\$(x, y, z)\$)") }
                        )
                    }
                    VectorCalcOp.CURL -> {
                        AssistChip(
                            onClick = { onPreset("", "-y", "x", "0") },
                            label = {
                                MathChipLabel(
                                    if (isPt) "Vórtice (\$(-y, x, 0)\$)" else "Vortex (\$(-y, x, 0)\$)"
                                )
                            }
                        )
                        AssistChip(
                            onClick = { onPreset("", "x*z", "y*z", "-(x^2+y^2)") },
                            label = { MathChipLabel("\$(xz, yz, -x^{2}-y^{2})\$") }
                        )
                    }
                }
            }

            if (state.vectorCalcOp != VectorCalcOp.CURL) {
                FilterChip(
                    selected = state.vectorCalc3d,
                    onClick = onToggle3d,
                    label = { MathChipLabel(if (state.vectorCalc3d) "3D (\$(x, y, z)\$)" else "2D (\$(x, y)\$)") }
                )
            }

            if (!state.vectorCalcOp.isVectorField) {
                val scalarLabel = if (isPt) {
                    "Campo escalar \$f(${if (state.vectorCalc3d) "x, y, z" else "x, y"})\$"
                } else {
                    "Scalar field \$f(${if (state.vectorCalc3d) "x, y, z" else "x, y"})\$"
                }
                val scalarSpoken = if (isPt) {
                    "Campo escalar f(${if (state.vectorCalc3d) "x, y, z" else "x, y"})"
                } else {
                    "Scalar field f(${if (state.vectorCalc3d) "x, y, z" else "x, y"})"
                }
                FieldLabel(scalarLabel)
                ClickableLatexField(
                    rawExpr = state.vecScalarExpr,
                    isActive = state.keypadVisible && state.activeField == ActiveEditorField.VecScalar,
                    activeEditorLatex = state.activeEditorLatex,
                    onClick = onEditScalar,
                    fieldLabel = scalarSpoken
                )
            } else {
                FieldLabel(
                    if (isPt) "Componentes de \$\\mathbf{F} = (F_x, F_y, F_z)\$"
                    else "Vector field \$\\mathbf{F} = (F_x, F_y, F_z)\$"
                )
                LabeledLatexRow("Fx", state.vecFx, state.keypadVisible && state.activeField == ActiveEditorField.VecFx, state.activeEditorLatex, onEditFx, labelLatex = "F_x")
                LabeledLatexRow("Fy", state.vecFy, state.keypadVisible && state.activeField == ActiveEditorField.VecFy, state.activeEditorLatex, onEditFy, labelLatex = "F_y")
                if (state.vectorCalc3d || state.vectorCalcOp == VectorCalcOp.CURL) {
                    LabeledLatexRow("Fz", state.vecFz, state.keypadVisible && state.activeField == ActiveEditorField.VecFz, state.activeEditorLatex, onEditFz, labelLatex = "F_z")
                }
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// 6. VECTORS_3D
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Vectors3dSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectOp: (Vector3dOp) -> Unit,
    onEditComp: (isSecond: Boolean, axis: Int) -> Unit,
    onPreset: (String, String, String, String, String, String) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val ops = listOf(
                Vector3dOp.DOT to if (isPt) "Escalar \$\\mathbf{u}\\cdot\\mathbf{v}\$" else "Dot \$\\mathbf{u}\\cdot\\mathbf{v}\$",
                Vector3dOp.CROSS to if (isPt) "Vetorial \$\\mathbf{u}\\times\\mathbf{v}\$" else "Cross \$\\mathbf{u}\\times\\mathbf{v}\$",
                Vector3dOp.ANGLE to if (isPt) "Ângulo \$\\theta\$" else "Angle \$\\theta\$",
                Vector3dOp.PROJ to if (isPt) "Projeção \$\\mathrm{proj}_{\\mathbf{v}}(\\mathbf{u})\$" else "\$\\mathrm{proj}_{\\mathbf{v}}(\\mathbf{u})\$",
                Vector3dOp.NORM to if (isPt) "Norma \$\\|\\mathbf{u}\\|\$" else "Norm \$\\|\\mathbf{u}\\|\$",
                Vector3dOp.UNIT to if (isPt) "Versor \$\\hat{\\mathbf{u}}\$" else "Unit \$\\hat{\\mathbf{u}}\$"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.vec3dOp == op,
                        onClick = { onSelectOp(op) },
                        label = { MathChipLabel(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = { onPreset("1", "2", "3", "4", "-1", "2") },
                    label = { MathChipLabel("\$(1,2,3)\$ & \$(4,-1,2)\$") }
                )
                AssistChip(
                    onClick = { onPreset("3", "4", "12", "1", "0", "0") },
                    label = { MathChipLabel(if (isPt) "Pitagórico \$(3,4,12)\$" else "Pythagorean \$(3,4,12)\$") }
                )
                AssistChip(
                    onClick = { onPreset("1", "0", "0", "0", "1", "0") },
                    label = { MathChipLabel(if (isPt) "Ortogonais \$\\hat{i},\\,\\hat{j}\$" else "Orthogonal \$\\hat{i},\\,\\hat{j}\$") }
                )
            }

            FieldLabel(if (isPt) "Vetor \$\\mathbf{u} = (u_x, u_y, u_z)\$" else "Vector \$\\mathbf{u} = (u_x, u_y, u_z)\$")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(Triple("ux", "u_x", state.uX), Triple("uy", "u_y", state.uY), Triple("uz", "u_z", state.uZ)).forEachIndexed { idx, (lbl, tex, v) ->
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LatexView(
                            tex = tex,
                            textSizeSp = 13f,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            displayMode = false,
                            paddingPx = 1,
                            fallbackText = lbl,
                            scaleWithMathFont = false
                        )
                        ClickableLatexField(
                            rawExpr = v,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.Vec3dComp(false, idx),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditComp(false, idx) },
                            fieldLabel = lbl
                        )
                    }
                }
            }

            if (state.vec3dOp.usesSecondVector) {
                FieldLabel(if (isPt) "Vetor \$\\mathbf{v} = (v_x, v_y, v_z)\$" else "Vector \$\\mathbf{v} = (v_x, v_y, v_z)\$")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(Triple("vx", "v_x", state.vX), Triple("vy", "v_y", state.vY), Triple("vz", "v_z", state.vZ)).forEachIndexed { idx, (lbl, tex, v) ->
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LatexView(
                                tex = tex,
                                textSizeSp = 13f,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                displayMode = false,
                                paddingPx = 1,
                                fallbackText = lbl,
                                scaleWithMathFont = false
                            )
                            ClickableLatexField(
                                rawExpr = v,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.Vec3dComp(true, idx),
                                activeEditorLatex = state.activeEditorLatex,
                                onClick = { onEditComp(true, idx) },
                                fieldLabel = lbl
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// 7. MATRIX & LINEAR SYSTEMS
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatrixSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onResize: (Int, Int) -> Unit,
    onEditCell: (Int, Int) -> Unit,
    onEditRhs: (Int) -> Unit,
    onSelectOp: (String) -> Unit,
    onPreset: (List<List<String>>, String, List<String>) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = { onPreset(listOf(listOf("1", "2"), listOf("3", "4")), "det", listOf("5", "7")) },
                    label = { MathChipLabel("\$2\\times 2\\;\\det\$") }
                )
                AssistChip(
                    onClick = { onPreset(listOf(listOf("2", "1"), listOf("1", "3")), "solve", listOf("5", "7")) },
                    label = { MathChipLabel(if (isPt) "Sistema \$2\\times 2\\;Ax=b\$" else "\$2\\times 2\$ System \$Ax=b\$") }
                )
                AssistChip(
                    onClick = {
                        onPreset(
                            listOf(listOf("2", "1", "-1"), listOf("-3", "-1", "2"), listOf("-2", "1", "2")),
                            "solve",
                            listOf("8", "-11", "-3")
                        )
                    },
                    label = { MathChipLabel(if (isPt) "Sistema \$3\\times 3\\;Ax=b\$" else "\$3\\times 3\$ System \$Ax=b\$") }
                )
                AssistChip(
                    onClick = { onPreset(listOf(listOf("4", "1"), listOf("1", "4")), "eig", listOf("1", "1")) },
                    label = { MathChipLabel(if (isPt) "Autovalores \$2\\times 2\$" else "\$2\\times 2\$ Eigen") }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DimensionStepper(
                    label = "${strings.matrixRows}: ${state.matrixRows}",
                    canMinus = state.matrixRows > 1,
                    canPlus = state.matrixRows < 5,
                    onMinus = { onResize(-1, 0) },
                    onPlus = { onResize(1, 0) }
                )
                DimensionStepper(
                    label = "${strings.matrixCols}: ${state.matrixCols}",
                    canMinus = state.matrixCols > 1,
                    canPlus = state.matrixCols < 5,
                    onMinus = { onResize(0, -1) },
                    onPlus = { onResize(0, 1) }
                )
            }

            val showRhs = state.selectedMatrixOp == "solve"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (r in 0 until state.matrixRows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until state.matrixCols) {
                                val valText = state.matrixGrid.getOrNull(r)?.getOrNull(c).orEmpty()
                                val isEditing = state.keypadVisible && state.activeField == ActiveEditorField.MatrixCell(r, c)
                                val isError = MatrixCellCoord.Grid(r, c) in state.invalidMatrixCells
                                val cellDescription = remember(r, c, valText, isError, isPt) {
                                    matrixCellAccessibilityDescription(
                                        row = r,
                                        col = c,
                                        value = valText,
                                        isError = isError,
                                        isPt = isPt
                                    )
                                }
                                MatrixCellBox(
                                    text = valText,
                                    isEditing = isEditing,
                                    isError = isError,
                                    cellDescription = cellDescription,
                                    isPt = isPt,
                                    onClick = { onEditCell(r, c) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (showRhs) {
                    Text("=", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Column(
                        modifier = Modifier
                            .width(72.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (r in 0 until state.matrixRows) {
                            val bVal = state.matrixRhs.getOrNull(r).orEmpty()
                            val isEditing = state.keypadVisible && state.activeField == ActiveEditorField.MatrixRhsCell(r)
                            val isError = MatrixCellCoord.Rhs(r) in state.invalidMatrixCells
                            val cellDescription = remember(r, bVal, isError, isPt) {
                                matrixCellAccessibilityDescription(
                                    row = r,
                                    col = null,
                                    value = bVal,
                                    isError = isError,
                                    isPt = isPt
                                )
                            }
                            MatrixCellBox(
                                text = bVal,
                                isEditing = isEditing,
                                isError = isError,
                                cellDescription = cellDescription,
                                isPt = isPt,
                                onClick = { onEditRhs(r) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            val ops = listOf(
                "det" to "\$\\det(A)\$",
                "inv" to "\$A^{-1}\$",
                "rref" to "\$\\mathrm{RREF}\$",
                "solve" to "\$Ax = b\$",
                "eig" to if (isPt) "Autovalores" else "Eigen",
                "rank" to if (isPt) "Posto" else "Rank",
                "transpose" to "\$A^{T}\$",
                "trace" to "\$\\mathrm{tr}(A)\$",
                "lu" to "\$LU\$",
                "qr" to "\$QR\$"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.selectedMatrixOp == op,
                        onClick = { onSelectOp(op) },
                        label = { MathChipLabel(label) }
                    )
                }
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

internal fun matrixCellAccessibilityDescription(
    row: Int,
    col: Int?,
    value: String,
    isError: Boolean,
    isPt: Boolean
): String {
    val coordLabel = if (col != null) {
        if (isPt) {
            "Célula linha ${row + 1}, coluna ${col + 1}"
        } else {
            "Cell row ${row + 1}, column ${col + 1}"
        }
    } else {
        if (isPt) {
            "Vetor b, linha ${row + 1}"
        } else {
            "Vector b, row ${row + 1}"
        }
    }
    val trimmed = value.trim()
    val valueLabel = if (trimmed.isEmpty()) {
        if (isPt) {
            if (isError) "vazia, obrigatória" else "vazia"
        } else {
            if (isError) "empty, required" else "empty"
        }
    } else if (trimmed.matches(Regex("^-?\\d+(\\.\\d+)?$"))) {
        trimmed
    } else {
        MathSpeechFormatter.fromLatex(ExprBuffer.toLatexDisplay(trimmed), isPt)
    }
    return "$coordLabel: $valueLabel"
}

@Composable
private fun MatrixCellBox(
    text: String,
    isEditing: Boolean,
    isError: Boolean,
    cellDescription: String,
    isPt: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isError -> MaterialTheme.colorScheme.error
        isEditing -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isEditing -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = cellDescription
                if (isError) {
                    error(if (isPt) "Célula vazia obrigatória" else "Required cell is empty")
                }
            }
            .border(
                width = if (isError || isEditing) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            ),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) {
                Text(
                    text = "—",
                    modifier = Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isError) {
                        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            } else {
                val isPlainNumber = remember(trimmed) {
                    trimmed.matches(Regex("^-?\\d+(\\.\\d+)?$"))
                }
                if (isPlainNumber) {
                    Text(
                        text = trimmed,
                        modifier = Modifier.clearAndSetSemantics {},
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                } else {
                    val cellTex = remember(trimmed) { ExprBuffer.toLatexDisplay(trimmed) }
                    LatexView(
                        tex = cellTex,
                        modifier = Modifier.clearAndSetSemantics {},
                        textSizeSp = 14f,
                        displayMode = false,
                        paddingPx = 1,
                        fallbackText = trimmed,
                        scaleWithMathFont = false
                    )
                }
            }
        }
    }
}

// =============================================================================
// 8. BEAM (Simply Supported Beam Builder + 3 Engineering Presets)
// =============================================================================

@Composable
private fun BeamSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onEditSpan: () -> Unit,
    onEditLoad: (index: Int, part: Int) -> Unit,
    onAddLoad: (BeamLoadKind) -> Unit,
    onRemoveLoad: (Int) -> Unit,
    onPreset: (BeamPreset) -> Unit,
    onCompute: () -> Unit
) {
    val previewSpec = remember(state.beamSpanL, state.beamLoads) {
        ToolsPayloadBuilder.serializeBeamSpec(state.beamSpanL, state.beamLoads)
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolsCatalog.beamPresets.forEach { preset ->
                    AssistChip(
                        onClick = { onPreset(preset) },
                        label = { MathChipLabel(preset.displayLabel(isPt)) }
                    )
                }
            }

            LabeledLatexRow(
                label = if (isPt) "Vão L (m)" else "Span L (m)",
                value = state.beamSpanL,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamSpan,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditSpan,
                labelLatex = "L\\;(\\mathrm{m})"
            )

            FieldLabel(if (isPt) "Carregamentos (Apoio \$A\$ em \$x=0\$, \$B\$ em \$x=L\$)" else "Loads (Support \$A\$ at \$x=0\$, \$B\$ at \$x=L\$)")

            state.beamLoads.forEachIndexed { idx, load ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MixedLatexText(
                                text = if (load.kind == BeamLoadKind.POINT) {
                                    if (isPt) "Carga Pontual \$P\$ #${idx + 1}" else "Point Load \$P\$ #${idx + 1}"
                                } else {
                                    if (isPt) "Carga Distribuída \$w\$ #${idx + 1}" else "Distributed Load \$w\$ #${idx + 1}"
                                },
                                textStyle = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                textSizeSp = 13f,
                                mathSizeSp = 13.5f,
                                singleLine = true,
                                paddingPx = 1
                            )
                            if (state.beamLoads.size > 1) {
                                IconButton(
                                    onClick = { onRemoveLoad(idx) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.removeItem,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val magLabel = if (load.kind == BeamLoadKind.POINT) "P (kN)" else "w (kN/m)"
                                val magTex = if (load.kind == BeamLoadKind.POINT) "P\\;(\\mathrm{kN})" else "w\\;(\\mathrm{kN/m})"
                                LatexView(
                                    tex = magTex,
                                    textSizeSp = 12f,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    displayMode = false,
                                    paddingPx = 1,
                                    fallbackText = magLabel,
                                    scaleWithMathFont = false
                                )
                                ClickableLatexField(
                                    rawExpr = load.magnitude,
                                    isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamLoadField(idx, 0),
                                    activeEditorLatex = state.activeEditorLatex,
                                    onClick = { onEditLoad(idx, 0) },
                                    fieldLabel = magLabel
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val posLabel = if (load.kind == BeamLoadKind.POINT) "x (m)" else "x₁ (m)"
                                val posTex = if (load.kind == BeamLoadKind.POINT) "x\\;(\\mathrm{m})" else "x_1\\;(\\mathrm{m})"
                                LatexView(
                                    tex = posTex,
                                    textSizeSp = 12f,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    displayMode = false,
                                    paddingPx = 1,
                                    fallbackText = posLabel,
                                    scaleWithMathFont = false
                                )
                                ClickableLatexField(
                                    rawExpr = load.posOrStart,
                                    isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamLoadField(idx, 1),
                                    activeEditorLatex = state.activeEditorLatex,
                                    onClick = { onEditLoad(idx, 1) },
                                    fieldLabel = posLabel
                                )
                            }
                            if (load.kind == BeamLoadKind.DISTRIBUTED) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    LatexView(
                                        tex = "x_2\\;(\\mathrm{m})",
                                        textSizeSp = 12f,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        displayMode = false,
                                        paddingPx = 1,
                                        fallbackText = "x₂ (m)",
                                        scaleWithMathFont = false
                                    )
                                    ClickableLatexField(
                                        rawExpr = load.endPos,
                                        isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamLoadField(idx, 2),
                                        activeEditorLatex = state.activeEditorLatex,
                                        onClick = { onEditLoad(idx, 2) },
                                        fieldLabel = "x₂ (m)"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onAddLoad(BeamLoadKind.POINT) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    MathChipLabel(if (isPt) "Pontual (\$P\$)" else "Point (\$P\$)")
                }
                OutlinedButton(
                    onClick = { onAddLoad(BeamLoadKind.DISTRIBUTED) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    MathChipLabel(if (isPt) "Distribuída (\$w\$)" else "UDL (\$w\$)")
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                val beamTex = remember(state.beamSpanL, state.beamLoads) {
                    buildString {
                        append("L = ").append(state.beamSpanL.trim().ifBlank { "0" })
                        for (ld in state.beamLoads) {
                            append(";\\; ")
                            val mag = ld.magnitude.trim().ifBlank { "0" }
                            val start = ld.posOrStart.trim().ifBlank { "0" }
                            if (ld.kind == BeamLoadKind.POINT) {
                                append("P = ").append(mag).append("\\;@\\;").append(start)
                            } else {
                                val end = ld.endPos.trim().ifBlank { "0" }
                                append("w = ").append(mag).append("\\;@\\;[").append(start).append(", ").append(end).append("]")
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    LatexView(
                        tex = beamTex,
                        textSizeSp = 13f,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        displayMode = false,
                        paddingPx = 1,
                        fallbackText = previewSpec,
                        scaleWithMathFont = false
                    )
                }
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                MixedLatexText(
                    text = if (isPt) "Calcular Reações e \$M_{\\mathrm{max}}\$" else "Compute Reactions & \$M_{\\mathrm{max}}\$",
                    textStyle = MaterialTheme.typography.labelLarge,
                    textSizeSp = 14f,
                    mathSizeSp = 14f,
                    singleLine = true,
                    paddingPx = 1
                )
            }
        }
    }
}

// =============================================================================
// 9. FORCES (Coplanar Forces Resultant)
// =============================================================================

@Composable
private fun ForcesSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onEditForce: (index: Int, isAngle: Boolean) -> Unit,
    onAddForce: () -> Unit,
    onRemoveForce: (Int) -> Unit,
    onPreset: (ForcesPreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolsCatalog.forcesPresets.forEach { preset ->
                    AssistChip(
                        onClick = { onPreset(preset) },
                        label = { MathChipLabel(preset.displayLabel(isPt)) }
                    )
                }
            }

            FieldLabel(
                if (isPt) "Forças Coplanares (Módulo \$F\$ e Ângulo \$\\theta^{\\circ}\$ a partir de \$+x\$)"
                else "Coplanar Forces (Magnitude \$F\$ & Angle \$\\theta^{\\circ}\$ from \$+x\$)"
            )

            state.forceRows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            LatexView(
                                tex = "F_${idx + 1}",
                                textSizeSp = 12f,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                displayMode = false,
                                paddingPx = 0,
                                fallbackText = "F${idx + 1}",
                                scaleWithMathFont = false
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val magLbl = if (isPt) "Módulo (N)" else "Mag (N)"
                        Text(magLbl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ClickableLatexField(
                            rawExpr = row.magnitude,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ForceField(idx, false),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditForce(idx, false) },
                            fieldLabel = magLbl
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LatexView(
                            tex = "\\theta\\;({}^{\\circ})",
                            textSizeSp = 12f,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            displayMode = false,
                            paddingPx = 1,
                            fallbackText = "θ (°)",
                            scaleWithMathFont = false
                        )
                        ClickableLatexField(
                            rawExpr = row.angleDeg,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ForceField(idx, true),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditForce(idx, true) },
                            fieldLabel = "θ (°)"
                        )
                    }
                    if (state.forceRows.size > 1) {
                        IconButton(
                            onClick = { onRemoveForce(idx) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = strings.removeItem,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onAddForce,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isPt) "Adicionar força" else "Add force")
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// 10. KINEMATICS (SUVAT & Projectiles)
// =============================================================================

@Composable
private fun KinematicsSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectMode: (KinematicsMode) -> Unit,
    onEditSuvat: (String) -> Unit,
    onClearSuvat: (String) -> Unit,
    onEditProj: (String) -> Unit,
    onSuvatPreset: (SuvatPreset) -> Unit,
    onProjPreset: (ProjectilePreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.kinematicsMode == KinematicsMode.SUVAT,
                    onClick = { onSelectMode(KinematicsMode.SUVAT) },
                    label = { Text(if (isPt) "MRUV (SUVAT)" else "SUVAT Motion") }
                )
                FilterChip(
                    selected = state.kinematicsMode == KinematicsMode.PROJECTILE,
                    onClick = { onSelectMode(KinematicsMode.PROJECTILE) },
                    label = { Text(if (isPt) "Lançamento Oblíquo" else "Projectile") }
                )
            }

            if (state.kinematicsMode == KinematicsMode.SUVAT) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolsCatalog.suvatPresets.forEach { preset ->
                        AssistChip(
                            onClick = { onSuvatPreset(preset) },
                            label = { MathChipLabel(preset.displayLabel(isPt)) }
                        )
                    }
                }

                val filledCount = listOf(state.suvatS, state.suvatU, state.suvatV, state.suvatA, state.suvatT)
                    .count { it.isNotBlank() }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (filledCount == 3) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isPt) "Preencha exatamente 3 grandezas ($filledCount/3 preenchidas)"
                        else "Fill in exactly 3 quantities ($filledCount/3 filled)",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                val suvatFields = listOf(
                    Triple("s", if (isPt) "\$s\$ — Deslocamento (\$\\mathrm{m}\$)" else "\$s\$ — Displacement (\$\\mathrm{m}\$)", state.suvatS),
                    Triple("u", if (isPt) "\$u\$ — Vel. inicial (\$\\mathrm{m/s}\$)" else "\$u\$ — Initial vel. (\$\\mathrm{m/s}\$)", state.suvatU),
                    Triple("v", if (isPt) "\$v\$ — Vel. final (\$\\mathrm{m/s}\$)" else "\$v\$ — Final vel. (\$\\mathrm{m/s}\$)", state.suvatV),
                    Triple("a", if (isPt) "\$a\$ — Aceleração (\$\\mathrm{m/s^{2}}\$)" else "\$a\$ — Acceleration (\$\\mathrm{m/s^{2}}\$)", state.suvatA),
                    Triple("t", if (isPt) "\$t\$ — Tempo (\$\\mathrm{s}\$)" else "\$t\$ — Time (\$\\mathrm{s}\$)", state.suvatT)
                )
                suvatFields.forEach { (sym, label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            FieldLabel(label)
                            ClickableLatexField(
                                rawExpr = value,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.SuvatField(sym),
                                activeEditorLatex = state.activeEditorLatex,
                                onClick = { onEditSuvat(sym) },
                                fieldLabel = sym
                            )
                        }
                        if (value.isNotBlank()) {
                            IconButton(
                                onClick = { onClearSuvat(sym) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = strings.clearField,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onCompute,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isLoading && filledCount == 3
                ) {
                    Text(strings.compute)
                }
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolsCatalog.projectilePresets.forEach { preset ->
                        AssistChip(
                            onClick = { onProjPreset(preset) },
                            label = { MathChipLabel(preset.displayLabel(isPt)) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FieldLabel("\$v_0\\;(\\mathrm{m/s})\$")
                        ClickableLatexField(
                            rawExpr = state.projV0,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("v0"),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditProj("v0") },
                            fieldLabel = "v₀ (m/s)"
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val angleLbl = if (isPt) "Ângulo \$\\theta\\;({}^{\\circ})\$" else "Angle \$\\theta\\;({}^{\\circ})\$"
                        FieldLabel(angleLbl)
                        ClickableLatexField(
                            rawExpr = state.projAngle,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("angle"),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditProj("angle") },
                            fieldLabel = if (isPt) "Ângulo θ (°)" else "Angle θ (°)"
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val h0Lbl = if (isPt) "Altura inicial \$h_0\\;(\\mathrm{m})\$" else "Initial height \$h_0\\;(\\mathrm{m})\$"
                        FieldLabel(h0Lbl)
                        ClickableLatexField(
                            rawExpr = state.projH0,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("h0"),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditProj("h0") },
                            fieldLabel = if (isPt) "Altura inicial h₀ (m)" else "Initial height h₀ (m)"
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FieldLabel("\$g\\;(\\mathrm{m/s^{2}})\$")
                        ClickableLatexField(
                            rawExpr = state.projG,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("g"),
                            activeEditorLatex = state.activeEditorLatex,
                            onClick = { onEditProj("g") },
                            fieldLabel = "g (m/s²)"
                        )
                    }
                }

                Button(
                    onClick = onCompute,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isLoading
                ) {
                    Text(strings.compute)
                }
            }
        }
    }
}

// =============================================================================
// 11. ODE_TRANSFORMS
// =============================================================================

internal data class OdeTransformOpSpec(
    val id: String,
    val visualLabel: String,
    val spokenLabelPt: String,
    val spokenLabelEn: String
) {
    fun spokenLabel(isPt: Boolean): String = if (isPt) spokenLabelPt else spokenLabelEn
}

internal fun odeTransformOpSpecs(isPt: Boolean): List<OdeTransformOpSpec> = listOf(
    OdeTransformOpSpec("ode", if (isPt) "EDO" else "ODE", "Equação diferencial ordinária", "Ordinary differential equation"),
    OdeTransformOpSpec("laplace", "Laplace", "Transformada de Laplace", "Laplace transform"),
    OdeTransformOpSpec("ilaplace", "\$\\mathcal{L}^{-1}\$", "Transformada inversa de Laplace", "Inverse Laplace transform"),
    OdeTransformOpSpec("ftrans", "Fourier", "Transformada de Fourier", "Fourier transform"),
    OdeTransformOpSpec("iftrans", "\$\\mathcal{F}^{-1}\$", "Transformada inversa de Fourier", "Inverse Fourier transform"),
    OdeTransformOpSpec("ztrans", "\$Z\$", "Transformada Z", "Z transform"),
    OdeTransformOpSpec("iztrans", "\$Z^{-1}\$", "Transformada Z inversa", "Inverse Z transform")
)

internal fun odeTransformSpokenLabel(op: String, isPt: Boolean): String =
    odeTransformOpSpecs(isPt).firstOrNull { it.id == op }?.spokenLabel(isPt).orEmpty()

@Composable
private fun OdeTransformSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectOp: (String) -> Unit,
    onPreset: (String) -> Unit,
    onEditExpr: () -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val ops = remember(isPt) { odeTransformOpSpecs(isPt) }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ops.forEach { spec ->
                    FilterChip(
                        selected = state.odeOp == spec.id,
                        onClick = { onSelectOp(spec.id) },
                        modifier = Modifier.semantics {
                            contentDescription = spec.spokenLabel(isPt)
                        },
                        label = { MathChipLabel(spec.visualLabel) }
                    )
                }
            }

            val presets = when (state.odeOp) {
                "ode" -> listOf(
                    "y' + 2*y = e^(-x)" to "y' + 2y = e^{-x}",
                    "y'' + 4*y = 0" to "y'' + 4y = 0",
                    "y' + 2*y = 0, y(0) = 3" to "y' + 2y = 0,\\; y(0)=3",
                    "y' - 2*x*y = 0" to "y' - 2xy = 0"
                )
                "laplace" -> listOf(
                    "t^2*e^(-3*t)" to "t^{2}e^{-3t}",
                    "sin(2*t)" to "\\sin(2t)",
                    "cos(3*t)*e^(-t)" to "\\cos(3t)e^{-t}"
                )
                "ilaplace" -> listOf(
                    "1/(s^2+4)" to "\\frac{1}{s^{2}+4}",
                    "s/(s^2+2*s+5)" to "\\frac{s}{s^{2}+2s+5}",
                    "1/(s*(s+1))" to "\\frac{1}{s(s+1)}"
                )
                "ftrans" -> listOf(
                    "e^(-abs(t))" to "e^{-|t|}",
                    "e^(-t^2)" to "e^{-t^{2}}"
                )
                "iftrans" -> listOf(
                    "1/(1+w^2)" to "\\frac{1}{1+\\omega^{2}}",
                    "e^(-w^2)" to "e^{-\\omega^{2}}"
                )
                "ztrans" -> listOf(
                    "2^n" to "2^{n}",
                    "n*(1/2)^n" to "n\\left(\\frac{1}{2}\\right)^{n}",
                    "cos(n*pi/3)" to "\\cos\\left(\\frac{n\\pi}{3}\\right)"
                )
                "iztrans" -> listOf(
                    "z/(z-2)" to "\\frac{z}{z-2}",
                    "z/((z-1)*(z-2))" to "\\frac{z}{(z-1)(z-2)}"
                )
                else -> emptyList()
            }
            if (presets.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { (presetRaw, presetTex) ->
                        AssistChip(
                            onClick = { onPreset(presetRaw) },
                            label = {
                                LatexView(
                                    tex = presetTex,
                                    textSizeSp = 13f,
                                    displayMode = false,
                                    spokenDescription = presetRaw,
                                    paddingPx = 1,
                                    fallbackText = presetRaw,
                                    scaleWithMathFont = false
                                )
                            }
                        )
                    }
                }
            }

            ClickableLatexField(
                rawExpr = state.odeExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.OdeExpr,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditExpr,
                fieldLabel = odeTransformSpokenLabel(state.odeOp, isPt)
            )

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// 12. COMPLEX_PHASOR
// =============================================================================

@Composable
private fun ComplexPhasorSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onEditExpr: () -> Unit,
    onPreset: (ExprPreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PresetChipRow(
                presets = ToolsCatalog.complexPresets,
                isPt = isPt,
                onSelect = onPreset
            )
            val complexLabel = if (isPt) "Expressão complexa / fasor (use \$i\$)" else "Complex / phasor expression (use \$i\$)"
            FieldLabel(complexLabel)
            ClickableLatexField(
                rawExpr = state.complexExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.ComplexExpr,
                activeEditorLatex = state.activeEditorLatex,
                onClick = onEditExpr,
                fieldLabel = if (isPt) "Expressão complexa / fasor (use i)" else "Complex / phasor expression (use i)"
            )
            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// 13. STATS (Interactive Sample Chips + Inline Numeric Pad)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    decimalSeparator: DecimalSeparator,
    onDigit: (String) -> Unit,
    onCommitValue: () -> Unit,
    onRemoveValue: (Int) -> Unit,
    onClearAll: () -> Unit,
    onPreset: (ExprPreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PresetChipRow(
                presets = ToolsCatalog.statsPresets,
                isPt = isPt,
                onSelect = onPreset
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FieldLabel(
                    if (isPt) "Amostra (\$n = ${state.statsValues.size}\$)"
                    else "Sample (\$n = ${state.statsValues.size}\$)"
                )
                if (state.statsValues.isNotEmpty()) {
                    AssistChip(
                        onClick = onClearAll,
                        label = { Text(if (isPt) "Limpar tudo" else "Clear all") }
                    )
                }
            }

            if (state.statsValues.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    state.statsValues.forEachIndexed { idx, v ->
                        InputChip(
                            selected = false,
                            onClick = { onRemoveValue(idx) },
                            label = { Text(v.replace('.', decimalSeparator.char)) },
                            trailingIcon = {
                                if (state.statsValues.size > 1) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        )
                    }
                }
            }

            // Entry preview + Add button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = state.statsEntryBuffer
                            .replace('.', decimalSeparator.char)
                            .ifBlank { if (isPt) "Digite um valor..." else "Enter value..." },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.statsEntryBuffer.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                FilledTonalButton(
                    onClick = onCommitValue,
                    enabled = state.statsEntryBuffer.isNotBlank()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPt) "Adicionar" else "Add")
                }
            }

            InlineNumericPad(
                actionLabel = strings.compute,
                decimalSeparator = decimalSeparator,
                layout = InlineNumericPadLayout.TOOLS,
                onKey = onDigit,
                onAction = onCompute
            )
        }
    }
}

// =============================================================================
// 14. UNITS (Mechanical Engineering Presets + Dimensional Converter)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitsSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    decimalSeparator: DecimalSeparator,
    onSelectCategory: (UnitCategory) -> Unit,
    onSelectFrom: (String) -> Unit,
    onSelectTo: (String) -> Unit,
    onSwapUnits: () -> Unit,
    onDigit: (String) -> Unit,
    onPreset: (UnitPreset) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FieldLabel(if (isPt) "Atalhos de Engenharia Mecânica" else "Mechanical Engineering Presets")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolsCatalog.unitPresets.forEach { preset ->
                    AssistChip(
                        onClick = { onPreset(preset) },
                        label = { MathChipLabel(preset.displayLabel(isPt)) }
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnitCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = state.unitCustomExpr.isBlank() && state.unitCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat.label(isPt)) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.unitCustomExpr.isNotBlank()) {
                        val exprTex = remember(state.unitCustomExpr) {
                            state.unitCustomExpr
                                .replace(" to ", " \\to ")
                                .replace("*", "\\cdot ")
                        }
                        LatexView(
                            tex = exprTex,
                            textSizeSp = 16f,
                            color = MaterialTheme.colorScheme.primary,
                            displayMode = false,
                            paddingPx = 1,
                            fallbackText = state.unitCustomExpr,
                            scaleWithMathFont = false
                        )
                    } else {
                        Text(
                            text = state.unitValue.ifBlank { "0" }.replace('.', decimalSeparator.char),
                            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold
                        )
                        val previewTex = remember(state.unitFrom, state.unitTo) {
                            formatUnitConversionPreviewTex(state.unitFrom, state.unitTo)
                        }
                        val previewSpoken = remember(state.unitFrom, state.unitTo, isPt) {
                            formatUnitConversionPreviewSpoken(state.unitFrom, state.unitTo, isPt)
                        }
                        val previewFallback = remember(state.unitFrom, state.unitTo) {
                            "${formatUnitDisplay(state.unitFrom).fallbackText} → ${formatUnitDisplay(state.unitTo).fallbackText}"
                        }
                        LatexView(
                            tex = previewTex,
                            textSizeSp = 16f,
                            color = MaterialTheme.colorScheme.primary,
                            displayMode = false,
                            spokenDescription = previewSpoken,
                            paddingPx = 1,
                            fallbackText = previewFallback,
                            scaleWithMathFont = false
                        )
                    }
                }
            }

            FieldLabel(if (isPt) "De:" else "From:")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.unitCategory.units.forEach { u ->
                    FilterChip(
                        selected = state.unitCustomExpr.isBlank() && state.unitFrom == u,
                        onClick = { onSelectFrom(u) },
                        label = { UnitChipLabel(unit = u, isPt = isPt) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FieldLabel(if (isPt) "Para:" else "To:")
                FilledTonalIconButton(onClick = onSwapUnits, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = strings.swapUnits)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.unitCategory.units.forEach { u ->
                    FilterChip(
                        selected = state.unitCustomExpr.isBlank() && state.unitTo == u,
                        onClick = { onSelectTo(u) },
                        label = { UnitChipLabel(unit = u, isPt = isPt) }
                    )
                }
            }

            InlineNumericPad(
                actionLabel = strings.compute,
                decimalSeparator = decimalSeparator,
                layout = InlineNumericPadLayout.TOOLS,
                onKey = onDigit,
                onAction = onCompute
            )
        }
    }
}

internal data class FormattedUnit(
    val tex: String,
    val fallbackText: String,
    val spokenPt: String,
    val spokenEn: String,
    val usesLatexChip: Boolean
) {
    fun spoken(isPt: Boolean): String = if (isPt) spokenPt else spokenEn
}

internal fun formatUnitDisplay(unit: String): FormattedUnit = when (unit) {
    "C" -> FormattedUnit(
        tex = "{}^{\\circ}\\mathrm{C}",
        fallbackText = "°C",
        spokenPt = "graus Celsius",
        spokenEn = "degrees Celsius",
        usesLatexChip = true
    )
    "F" -> FormattedUnit(
        tex = "{}^{\\circ}\\mathrm{F}",
        fallbackText = "°F",
        spokenPt = "graus Fahrenheit",
        spokenEn = "degrees Fahrenheit",
        usesLatexChip = true
    )
    "N*m" -> FormattedUnit(
        tex = "\\mathrm{N\\cdot m}",
        fallbackText = "N·m",
        spokenPt = "newton-metro",
        spokenEn = "newton-meter",
        usesLatexChip = true
    )
    "K" -> FormattedUnit(
        tex = "\\mathrm{K}",
        fallbackText = "K",
        spokenPt = "Kelvin",
        spokenEn = "Kelvin",
        usesLatexChip = false
    )
    else -> {
        val texBody = unit.replace("*", "\\cdot ")
        val fallback = unit.replace("*", "·")
        FormattedUnit(
            tex = "\\mathrm{$texBody}",
            fallbackText = fallback,
            spokenPt = fallback,
            spokenEn = fallback,
            usesLatexChip = unit.contains("*")
        )
    }
}

internal fun formatUnitConversionPreviewTex(fromUnit: String, toUnit: String): String {
    val fromFmt = formatUnitDisplay(fromUnit)
    val toFmt = formatUnitDisplay(toUnit)
    return "${fromFmt.tex} \\to ${toFmt.tex}"
}

internal fun formatUnitConversionPreviewSpoken(
    fromUnit: String,
    toUnit: String,
    isPt: Boolean
): String {
    val fromSpoken = formatUnitDisplay(fromUnit).spoken(isPt)
    val toSpoken = formatUnitDisplay(toUnit).spoken(isPt)
    return if (isPt) "$fromSpoken para $toSpoken" else "$fromSpoken to $toSpoken"
}

@Composable
private fun UnitChipLabel(
    unit: String,
    isPt: Boolean
) {
    val formatted = remember(unit) { formatUnitDisplay(unit) }
    if (formatted.usesLatexChip) {
        LatexView(
            tex = formatted.tex,
            textSizeSp = 13f,
            displayMode = false,
            spokenDescription = formatted.spoken(isPt),
            paddingPx = 1,
            fallbackText = formatted.fallbackText,
            scaleWithMathFont = false
        )
    } else {
        Text(formatted.fallbackText)
    }
}

// =============================================================================
// 15. PRACTICE
// =============================================================================

@Composable
private fun PracticeSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    lang: String,
    translator: Translator?,
    onSelectTopic: (String) -> Unit,
    onSelectLevel: (Int) -> Unit,
    onNewProblem: () -> Unit,
    onEditAnswer: () -> Unit,
    onCheckAnswer: () -> Unit,
    onRequestHint: () -> Unit,
    onRevealAnswer: () -> Unit,
    onOpenSteps: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val topics = listOf(
                "diff" to if (isPt) "Derivadas" else "Derivatives",
                "int" to if (isPt) "Integrais" else "Integrals",
                "limit" to if (isPt) "Limites" else "Limits",
                "solve" to if (isPt) "Equações" else "Equations"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                topics.forEach { (t, label) ->
                    FilterChip(
                        selected = state.practiceTopic == t,
                        onClick = { onSelectTopic(t) },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val levels = listOf(
                    1 to if (isPt) "Fácil" else "Easy",
                    2 to if (isPt) "Médio" else "Medium",
                    3 to if (isPt) "Difícil" else "Hard"
                )
                levels.forEach { (lv, label) ->
                    FilterChip(
                        selected = state.practiceLevel == lv,
                        onClick = { onSelectLevel(lv) },
                        label = { Text(label) }
                    )
                }
            }

            Button(
                onClick = onNewProblem,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.practiceNewProblem)
            }

            state.practiceError?.let { errMsg ->
                val cleanErr = Translator.sanitizeZeroArabic(errMsg).ifBlank {
                    if (isPt) "Não foi possível gerar um exercício agora. Tente novamente."
                    else "Could not generate a practice problem right now. Please try again."
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isPt) "Erro ao gerar exercício" else "Error generating problem",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = cleanErr,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        FilledTonalButton(
                            onClick = onNewProblem,
                            enabled = !state.isLoading
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPt) "Tentar novamente" else "Try again")
                        }
                    }
                }
            }

            if (state.practiceProblemExpr.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val localizedPrompt = remember(
                            state.practiceProblemText,
                            state.practiceProblemLang,
                            lang,
                            translator
                        ) {
                            resolveLocalizedPracticePrompt(
                                problemText = state.practiceProblemText,
                                problemLang = state.practiceProblemLang,
                                targetLang = lang,
                                translator = translator
                            )
                        }
                        Text(
                            text = localizedPrompt,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val cleanTex = remember(state.practiceProblemExpr) {
                            ExprBuffer.toLatexDisplay(state.practiceProblemExpr.substringBefore('@'))
                        }
                        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            LatexView(
                                tex = cleanTex,
                                textSizeSp = 20f,
                                displayMode = true,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                val answerLabel = if (isPt) "Sua resposta:" else "Your answer:"
                FieldLabel(answerLabel)
                ClickableLatexField(
                    rawExpr = state.practiceUserAnswer,
                    isActive = state.keypadVisible && state.activeField == ActiveEditorField.PracticeAnswer,
                    activeEditorLatex = state.activeEditorLatex,
                    onClick = onEditAnswer,
                    fieldLabel = answerLabel.removeSuffix(":")
                )

                if (state.practiceActiveTopic == "solve") {
                    Text(
                        text = strings.practiceCommaHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onCheckAnswer,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isLoading && state.practiceUserAnswer.isNotBlank()
                ) {
                    Text(strings.practiceCheckAnswer)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onRequestHint,
                        modifier = Modifier.weight(1f),
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.practiceHint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onRevealAnswer,
                        modifier = Modifier.weight(1f),
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(strings.practiceShowAnswer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            state.practiceHintResult?.let { hintRes ->
                val cleanHintRes = remember(hintRes, state.practiceHintLang, lang, translator) {
                    resolveLocalizedSympyResult(hintRes, state.practiceHintLang, lang, translator)
                }
                val hintBody = Translator.sanitizeZeroArabic(
                    cleanHintRes.hintText.ifBlank { cleanHintRes.result }.trim()
                )
                if (hintBody.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = strings.practiceHint,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Text(
                                text = hintBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            state.practiceCheckResult?.let { chk ->
                val clean = remember(chk, state.practiceCheckLang, lang, translator) {
                    resolveLocalizedSympyResult(chk, state.practiceCheckLang, lang, translator)
                }
                val isSyntaxError = !clean.ok || clean.error
                val isRevealed = !isSyntaxError && state.practiceAnswerRevealed
                val isOk = !isSyntaxError && !isRevealed && clean.correct

                val containerColor = when {
                    isSyntaxError -> MaterialTheme.colorScheme.tertiaryContainer
                    isRevealed -> MaterialTheme.colorScheme.secondaryContainer
                    isOk -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.errorContainer
                }
                val contentColor = when {
                    isSyntaxError -> MaterialTheme.colorScheme.onTertiaryContainer
                    isRevealed -> MaterialTheme.colorScheme.onSecondaryContainer
                    isOk -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onErrorContainer
                }
                val badgeIcon = when {
                    isSyntaxError -> Icons.Rounded.WarningAmber
                    isRevealed -> Icons.Rounded.Visibility
                    isOk -> Icons.Rounded.CheckCircle
                    else -> Icons.Rounded.ErrorOutline
                }
                val badgeTitle = when {
                    isSyntaxError -> strings.practiceSyntaxError
                    isRevealed -> strings.practiceExpectedAnswer
                    isOk -> strings.practiceCorrect
                    else -> strings.practiceIncorrect
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = containerColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = null,
                                tint = contentColor
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = badgeTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = contentColor
                            )
                        }
                        if (isSyntaxError) {
                            val syntaxDetail = Translator.sanitizeZeroArabic(
                                clean.errorMessage.ifBlank { clean.result }.trim()
                            ).ifBlank { strings.practiceSyntaxErrorDetail }
                            Text(
                                text = syntaxDetail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor
                            )
                        } else {
                            val localizedExpected = Translator.sanitizeZeroArabic(clean.expected).trim()
                            if (localizedExpected.isNotBlank()) {
                                if (!isRevealed) {
                                    Text(
                                        text = strings.practiceExpectedAnswer,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = contentColor
                                    )
                                }
                                val expTex = remember(localizedExpected) {
                                    ExprBuffer.toLatexDisplay(localizedExpected)
                                }
                                Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                    LatexView(
                                        tex = expTex,
                                        textSizeSp = 18f,
                                        color = contentColor
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = onOpenSteps,
                                enabled = !state.isLoading
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.practiceViewSteps)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// Shared UI Helpers & Docked MathKeypad Tokens
// =============================================================================

internal fun toolsQuickTokensFor(toolId: ToolId): List<QuickKeypadToken> = when (toolId) {
    ToolId.MULTI_INTEGRAL -> listOf(
        QuickKeypadToken("z", MathKeyToken.Variable("z"), latex = "z"),
        QuickKeypadToken("r", MathKeyToken.Variable("r"), latex = "r"),
        QuickKeypadToken("θ", MathKeyToken.Variable("theta"), latex = "\\theta"),
        QuickKeypadToken("φ", MathKeyToken.Variable("phi"), latex = "\\phi"),
        QuickKeypadToken("ρ", MathKeyToken.Variable("rho"), latex = "\\rho")
    )
    ToolId.VECTOR_CALC -> listOf(
        QuickKeypadToken("x", MathKeyToken.Variable("x"), latex = "x"),
        QuickKeypadToken("y", MathKeyToken.Variable("y"), latex = "y"),
        QuickKeypadToken("z", MathKeyToken.Variable("z"), latex = "z")
    )
    ToolId.ODE_TRANSFORMS -> listOf(
        QuickKeypadToken("s", MathKeyToken.Variable("s"), latex = "s"),
        QuickKeypadToken("w", MathKeyToken.Variable("w"), latex = "w"),
        QuickKeypadToken("n", MathKeyToken.Variable("n"), latex = "n"),
        QuickKeypadToken("z", MathKeyToken.Variable("z"), latex = "z"),
        QuickKeypadToken("'", MathKeyToken.Operator(OpKind.PRIME), latex = "\\square'"),
        QuickKeypadToken("=", MathKeyToken.Operator(OpKind.EQ)),
        QuickKeypadToken(",", MathKeyToken.Operator(OpKind.COMMA))
    )
    ToolId.COMPLEX_PHASOR -> listOf(
        QuickKeypadToken("i", MathKeyToken.Variable("i"), latex = "i"),
        QuickKeypadToken("e", MathKeyToken.Constant(ConstKind.E), latex = "e"),
        QuickKeypadToken("π", MathKeyToken.Constant(ConstKind.PI), latex = "\\pi")
    )
    ToolId.MATRIX -> listOf(
        QuickKeypadToken("a", MathKeyToken.Variable("a"), latex = "a"),
        QuickKeypadToken("b", MathKeyToken.Variable("b"), latex = "b"),
        QuickKeypadToken("k", MathKeyToken.Variable("k"), latex = "k")
    )
    ToolId.PRACTICE -> listOf(
        QuickKeypadToken("x", MathKeyToken.Variable("x"), latex = "x"),
        QuickKeypadToken("y", MathKeyToken.Variable("y"), latex = "y"),
        QuickKeypadToken("t", MathKeyToken.Variable("t"), latex = "t"),
        QuickKeypadToken(",", MathKeyToken.Operator(OpKind.COMMA))
    )
    else -> listOf(
        QuickKeypadToken("x", MathKeyToken.Variable("x"), latex = "x"),
        QuickKeypadToken("y", MathKeyToken.Variable("y"), latex = "y"),
        QuickKeypadToken("t", MathKeyToken.Variable("t"), latex = "t")
    )
}

@Composable
private fun MathChipLabel(text: String) {
    MixedLatexText(
        text = text,
        textStyle = MaterialTheme.typography.labelLarge,
        textSizeSp = 13f,
        mathSizeSp = 13.5f,
        singleLine = true,
        paddingPx = 1,
        scaleWithMathFont = false
    )
}

@Composable
private fun PresetChipRow(
    presets: List<ExprPreset>,
    isPt: Boolean,
    onSelect: (ExprPreset) -> Unit
) {
    if (presets.isEmpty()) return
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        presets.forEach { preset ->
            AssistChip(
                onClick = { onSelect(preset) },
                label = { MathChipLabel(preset.displayLabel(isPt)) }
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    MixedLatexText(
        text = text,
        textStyle = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textSizeSp = 12f,
        mathSizeSp = 13.5f,
        paddingPx = 1
    )
}

@Composable
private fun LabeledLatexRow(
    label: String,
    value: String,
    isActive: Boolean,
    activeEditorLatex: String = "",
    onClick: () -> Unit,
    labelLatex: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (labelLatex != null) {
                    LatexView(
                        tex = labelLatex,
                        textSizeSp = 14f,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        displayMode = false,
                        spokenDescription = label,
                        paddingPx = 1,
                        fallbackText = label,
                        scaleWithMathFont = false
                    )
                } else {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            ClickableLatexField(
                rawExpr = value,
                isActive = isActive,
                activeEditorLatex = activeEditorLatex,
                onClick = onClick,
                fieldLabel = label
            )
        }
    }
}

@Composable
private fun DimensionStepper(
    label: String,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val strings = LocalUiStrings.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onMinus, enabled = canMinus, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Remove, contentDescription = strings.decreaseValue(label))
        }
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = onPlus, enabled = canPlus, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = strings.increaseValue(label))
        }
    }
}

@Composable
private fun ClickableLatexField(
    rawExpr: String,
    isActive: Boolean,
    activeEditorLatex: String = "",
    onClick: () -> Unit,
    fieldLabel: String = "",
    cursorProgress: Float = LocalActiveEditorCursorProgress.current
) {
    val isPortuguese = LocalIsPortuguese.current
    val tokens = LocalCalculusDesignTokens.current
    val (tex, spokenExpr) = remember(rawExpr, isActive, activeEditorLatex, isPortuguese, tokens.latexCursorTex) {
        if (isActive) {
            val active = activeEditorLatex.ifBlank { tokens.latexCursorTex }
            active to MathSpeechFormatter.fromLatex(activeEditorLatex.ifBlank { "\\square" }, isPortuguese)
        } else {
            ExprBuffer.toDisplayLatexAndSpoken(rawExpr, isPortuguese)
        }
    }
    val combinedDescription = if (fieldLabel.isNotBlank()) {
        "$fieldLabel: $spokenExpr"
    } else {
        spokenExpr
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = combinedDescription
            }
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        if (isActive) {
            LiveLatexEditorViewport(
                tex = tex,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
                textSizeSp = 18f,
                color = MaterialTheme.colorScheme.onSurface,
                spokenDescription = spokenExpr,
                latexModifier = Modifier.clearAndSetSemantics {},
                cursorProgress = cursorProgress
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                contentAlignment = Alignment.CenterStart
            ) {
                LatexView(
                    tex = tex,
                    modifier = Modifier.clearAndSetSemantics {},
                    textSizeSp = 18f,
                    color = MaterialTheme.colorScheme.onSurface,
                    spokenDescription = spokenExpr
                )
            }
        }
    }
}

internal fun resolveLocalizedSympyResult(
    result: SympyResult,
    resultLang: String?,
    targetLang: String,
    translator: Translator?
): SympyResult {
    return if (resultLang == targetLang) {
        result
    } else {
        translator?.translateSympyResult(result, targetLang) ?: result
    }
}

internal fun resolveLocalizedPracticePrompt(
    problemText: String,
    problemLang: String?,
    targetLang: String,
    translator: Translator?
): String {
    return if (problemLang == targetLang) {
        problemText
    } else {
        Translator.sanitizeZeroArabic(
            translator?.translateText(problemText, targetLang) ?: problemText
        )
    }
}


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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ahmed.calculus.core.export.SolutionExporter
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.MathSpeechFormatter
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.components.MathKeypad
import com.ahmed.calculus.ui.components.StepsBottomSheet
import com.ahmed.calculus.ui.theme.LocalIsPortuguese
import com.ahmed.calculus.ui.theme.LocalUiStrings
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun ToolsScreen(
    settings: AppSettings,
    sympyBridge: SympyBridge,
    translatorDeferred: Deferred<Translator>,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlotInGraph: (String) -> Unit,
    onOpenInCalculator: (String) -> Unit,
) {
    val vm: ToolsViewModel = viewModel()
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
    var stepsSheetPlotExpr by remember { mutableStateOf<String?>(null) }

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
                            modifier = Modifier.size(48.dp)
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
                                val v = state.matrixGrid.getOrNull(r)?.getOrNull(c) ?: "0"
                                vm.openFieldEditor(ActiveEditorField.MatrixCell(r, c), v)
                            },
                            onEditRhs = { r ->
                                val v = state.matrixRhs.getOrNull(r) ?: "0"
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
                            onCheckAnswer = { vm.checkPracticeAnswer(sympyBridge, lang) }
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
                            val plotExpr = resolvePlotCandidate(toolId, state, cleanRes)
                            val calcExpr = resolveCalcCandidate(toolId, state, cleanRes)
                            RichToolResultCard(
                                result = cleanRes,
                                strings = strings,
                                isPt = isPt,
                                plotCandidate = plotExpr,
                                calcCandidate = calcExpr,
                                onOpenSteps = {
                                    stepsSheetResult = res
                                    stepsSheetPlotExpr = plotExpr
                                },
                                onExportPdf = {
                                    scope.launch {
                                        SolutionExporter.shareSolutionPdf(context, res, isPt)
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
                    ToolMathKeypadDock(
                        toolId = toolId,
                        state = state,
                        settings = settings,
                        strings = strings,
                        onHide = vm::hideKeypad,
                        onInsertToken = vm::onInsertToken,
                        onInsertPrime = vm::onInsertPrime,
                        onBackspace = vm::onBackspace,
                        onClear = vm::onClearEditor,
                        onSubmit = { vm.onKeypadSubmit(sympyBridge, lang) }
                    )
                }
            }
        }
    }

    stepsSheetResult?.let { sheetRes ->
        StepsBottomSheet(
            result = sheetRes,
            strings = strings,
            settings = settings,
            graphableExpr = stepsSheetPlotExpr,
            onDismiss = { stepsSheetResult = null },
            onPlotInGraph = onPlotInGraph
        )
    }
}

private fun resolvePlotCandidate(
    toolId: ToolId,
    state: ToolsUiState,
    res: SympyResult
): String? {
    if (res.error || !res.ok) return null
    return when (toolId) {
        ToolId.FUNC_ANALYZE -> state.analyzeExpr.takeIf { it.isNotBlank() }
        ToolId.TAYLOR_FOURIER -> state.seriesExpr.takeIf { it.isNotBlank() }
        ToolId.TANGENT_AREA -> state.tanAreaF.takeIf { it.isNotBlank() }
        ToolId.MULTI_INTEGRAL -> state.multiIntegrand.takeIf { it.isNotBlank() }
        ToolId.ODE_TRANSFORMS -> res.result.takeIf { it.isNotBlank() }
        else -> null
    }
}

private fun resolveCalcCandidate(
    toolId: ToolId,
    state: ToolsUiState,
    res: SympyResult
): String? {
    if (res.error || !res.ok) return null
    return when (toolId) {
        ToolId.FUNC_ANALYZE -> state.analyzeExpr
        ToolId.TAYLOR_FOURIER -> state.seriesExpr
        ToolId.TANGENT_AREA -> state.tanAreaF
        ToolId.MULTI_INTEGRAL -> state.multiIntegrand
        ToolId.ODE_TRANSFORMS -> state.odeExpr
        ToolId.COMPLEX_PHASOR -> state.complexExpr
        else -> res.result.takeIf { it.isNotBlank() }
    }
}

// =============================================================================
// Hub Mode: Instant Search + 4 Categorized 2-Column M3E Tonal Card Grids
// =============================================================================

@Composable
private fun ToolsHubView(
    query: String,
    isPt: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectTool: (ToolId) -> Unit
) {
    val grouped = remember(query, isPt) {
        ToolsCatalog.groupedByCategory(query, isPt)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Instant M3E Search Bar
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

        if (grouped.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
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
        } else {
            grouped.forEach { (category, tools) ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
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

                    // 2-column M3E tonal card grid
                    tools.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { tool ->
                                ToolHubCard(
                                    tool = tool,
                                    isPt = isPt,
                                    onClick = { onSelectTool(tool.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ToolHubCard(
    tool: ToolDescriptor,
    isPt: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(126.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tool.title(isPt),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle(isPt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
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
            FieldLabel(if (isPt) "Função f(x)" else "Function f(x)")
            ClickableLatexField(
                rawExpr = state.analyzeExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.AnalyzeExpr,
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

            FieldLabel(if (isPt) "Função f(x)" else "Function f(x)")
            ClickableLatexField(
                rawExpr = state.seriesExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.SeriesExpr,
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
                        if (isPt) "Centro x₀" else "Center x₀"
                    } else {
                        if (isPt) "Meio-período L" else "Half-period L"
                    }
                    FieldLabel(seriesParamLabel)
                    ClickableLatexField(
                        rawExpr = state.seriesParam,
                        isActive = state.keypadVisible && state.activeField == ActiveEditorField.SeriesParam,
                        onClick = onEditParam,
                        fieldLabel = seriesParamLabel
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FieldLabel(
                        if (state.seriesMode == SeriesMode.TAYLOR) {
                            if (isPt) "Ordem n" else "Order n"
                        } else {
                            if (isPt) "Harmônicos N" else "Terms N"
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

            FieldLabel(if (isPt) "Curva f(x)" else "Curve f(x)")
            ClickableLatexField(
                rawExpr = state.tanAreaF,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaF,
                onClick = onEditF,
                fieldLabel = if (isPt) "Curva f(x)" else "Curve f(x)"
            )

            val secondFieldLabel = if (state.tanAreaMode == TangentAreaMode.TANGENT) {
                if (isPt) "Ponto de tangência x₀" else "Tangent point x₀"
            } else {
                if (isPt) "Segunda curva g(x)" else "Second curve g(x)"
            }
            FieldLabel(secondFieldLabel)
            ClickableLatexField(
                rawExpr = state.tanAreaSecond,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaSecond,
                onClick = onEditSecond,
                fieldLabel = secondFieldLabel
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
                            FieldLabel("xₘᵢₙ")
                            ClickableLatexField(
                                rawExpr = state.tanAreaXMin,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaXMin,
                                onClick = onEditXMin,
                                fieldLabel = if (isPt) "x mínimo" else "x minimum"
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FieldLabel("xₘₐₓ")
                            ClickableLatexField(
                                rawExpr = state.tanAreaXMax,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.TanAreaXMax,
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
                        label = { Text(if (state.multiBounds.size == 3) "3D (dz dy dx)" else "2D (dy dx)") }
                    )
                }
            }

            FieldLabel(if (isPt) "Integrando f" else "Integrand f")
            ClickableLatexField(
                rawExpr = state.multiIntegrand,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.MultiIntegrand,
                onClick = onEditIntegrand,
                fieldLabel = if (isPt) "Integrando f" else "Integrand f"
            )

            FieldLabel(if (isPt) "Limites (de dentro para fora)" else "Bounds (inner to outer)")
            state.multiBounds.forEachIndexed { idx, bound ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "d${bound.variable}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ClickableLatexField(
                            rawExpr = bound.lo,
                            isActive = state.keypadVisible &&
                                state.activeField == ActiveEditorField.MultiBoundField(idx, false),
                            onClick = { onEditBound(idx, false) },
                            fieldLabel = if (isPt) "Limite inferior de ${bound.variable}" else "Lower bound of ${bound.variable}"
                        )
                    }
                    Text("→", style = MaterialTheme.typography.bodyMedium)
                    Box(modifier = Modifier.weight(1f)) {
                        ClickableLatexField(
                            rawExpr = bound.hi,
                            isActive = state.keypadVisible &&
                                state.activeField == ActiveEditorField.MultiBoundField(idx, true),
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
                VectorCalcOp.GRAD to if (isPt) "∇f Gradiente" else "∇f Gradient",
                VectorCalcOp.DIV to if (isPt) "∇·F Divergente" else "∇·F Divergence",
                VectorCalcOp.CURL to if (isPt) "∇×F Rotacional" else "∇×F Curl",
                VectorCalcOp.LAP to if (isPt) "∇²f Laplaciano" else "∇²f Laplacian"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.vectorCalcOp == op,
                        onClick = { onSelectOp(op) },
                        label = { Text(label) }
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
                            label = { Text("x²y + yz²") }
                        )
                        AssistChip(
                            onClick = { onPreset("sin(x*y) + z^2", "", "", "") },
                            label = { Text("sin(xy) + z²") }
                        )
                    }
                    VectorCalcOp.LAP -> {
                        AssistChip(
                            onClick = { onPreset("x^2 + y^2 + z^2", "", "", "") },
                            label = { Text("x² + y² + z²") }
                        )
                        AssistChip(
                            onClick = { onPreset("x^3 - 3*x*y^2", "", "", "") },
                            label = { Text(if (isPt) "Harmônica (x³−3xy²)" else "Harmonic (x³−3xy²)") }
                        )
                    }
                    VectorCalcOp.DIV -> {
                        AssistChip(
                            onClick = { onPreset("", "x^2*y", "y^2*z", "z^2*x") },
                            label = { Text("(x²y, y²z, z²x)") }
                        )
                        AssistChip(
                            onClick = { onPreset("", "x", "y", "z") },
                            label = { Text(if (isPt) "Radial (x, y, z)" else "Radial (x, y, z)") }
                        )
                    }
                    VectorCalcOp.CURL -> {
                        AssistChip(
                            onClick = { onPreset("", "-y", "x", "0") },
                            label = { Text(if (isPt) "Vórtice (−y, x, 0)" else "Vortex (−y, x, 0)") }
                        )
                        AssistChip(
                            onClick = { onPreset("", "x*z", "y*z", "-(x^2+y^2)") },
                            label = { Text("(xz, yz, −x²−y²)") }
                        )
                    }
                }
            }

            if (state.vectorCalcOp != VectorCalcOp.CURL) {
                FilterChip(
                    selected = state.vectorCalc3d,
                    onClick = onToggle3d,
                    label = { Text(if (state.vectorCalc3d) "3D (x, y, z)" else "2D (x, y)") }
                )
            }

            if (!state.vectorCalcOp.isVectorField) {
                val scalarLabel = if (isPt) {
                    "Campo escalar f(${if (state.vectorCalc3d) "x, y, z" else "x, y"})"
                } else {
                    "Scalar field f(${if (state.vectorCalc3d) "x, y, z" else "x, y"})"
                }
                FieldLabel(scalarLabel)
                ClickableLatexField(
                    rawExpr = state.vecScalarExpr,
                    isActive = state.keypadVisible && state.activeField == ActiveEditorField.VecScalar,
                    onClick = onEditScalar,
                    fieldLabel = scalarLabel
                )
            } else {
                FieldLabel(if (isPt) "Componentes do campo vetorial F = (Fx, Fy, Fz)" else "Vector field components F = (Fx, Fy, Fz)")
                LabeledLatexRow("Fx", state.vecFx, state.keypadVisible && state.activeField == ActiveEditorField.VecFx, onEditFx)
                LabeledLatexRow("Fy", state.vecFy, state.keypadVisible && state.activeField == ActiveEditorField.VecFy, onEditFy)
                if (state.vectorCalc3d || state.vectorCalcOp == VectorCalcOp.CURL) {
                    LabeledLatexRow("Fz", state.vecFz, state.keypadVisible && state.activeField == ActiveEditorField.VecFz, onEditFz)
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
                Vector3dOp.DOT to if (isPt) "Escalar u·v" else "Dot u·v",
                Vector3dOp.CROSS to if (isPt) "Vetorial u×v" else "Cross u×v",
                Vector3dOp.ANGLE to if (isPt) "Ângulo θ" else "Angle θ",
                Vector3dOp.PROJ to if (isPt) "Projeção proj_v(u)" else "Proj_v(u)",
                Vector3dOp.NORM to if (isPt) "Norma ‖u‖" else "Norm ‖u‖",
                Vector3dOp.UNIT to if (isPt) "Versor û" else "Unit û"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.vec3dOp == op,
                        onClick = { onSelectOp(op) },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = { onPreset("1", "2", "3", "4", "-1", "2") },
                    label = { Text("(1,2,3) & (4,-1,2)") }
                )
                AssistChip(
                    onClick = { onPreset("3", "4", "12", "1", "0", "0") },
                    label = { Text(if (isPt) "Pitagórico (3,4,12)" else "Pythagorean (3,4,12)") }
                )
                AssistChip(
                    onClick = { onPreset("1", "0", "0", "0", "1", "0") },
                    label = { Text(if (isPt) "Ortogonais î, ĵ" else "Orthogonal î, ĵ") }
                )
            }

            FieldLabel(if (isPt) "Vetor u = (ux, uy, uz)" else "Vector u = (ux, uy, uz)")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ux" to state.uX, "uy" to state.uY, "uz" to state.uZ).forEachIndexed { idx, (lbl, v) ->
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(lbl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ClickableLatexField(
                            rawExpr = v,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.Vec3dComp(false, idx),
                            onClick = { onEditComp(false, idx) },
                            fieldLabel = lbl
                        )
                    }
                }
            }

            if (state.vec3dOp.usesSecondVector) {
                FieldLabel(if (isPt) "Vetor v = (vx, vy, vz)" else "Vector v = (vx, vy, vz)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("vx" to state.vX, "vy" to state.vY, "vz" to state.vZ).forEachIndexed { idx, (lbl, v) ->
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(lbl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ClickableLatexField(
                                rawExpr = v,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.Vec3dComp(true, idx),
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
                    label = { Text("2×2 det") }
                )
                AssistChip(
                    onClick = { onPreset(listOf(listOf("2", "1"), listOf("1", "3")), "solve", listOf("5", "7")) },
                    label = { Text(if (isPt) "Sistema 2×2 Ax=b" else "2×2 System Ax=b") }
                )
                AssistChip(
                    onClick = {
                        onPreset(
                            listOf(listOf("2", "1", "-1"), listOf("-3", "-1", "2"), listOf("-2", "1", "2")),
                            "solve",
                            listOf("8", "-11", "-3")
                        )
                    },
                    label = { Text(if (isPt) "Sistema 3×3 Ax=b" else "3×3 System Ax=b") }
                )
                AssistChip(
                    onClick = { onPreset(listOf(listOf("4", "1"), listOf("1", "4")), "eig", listOf("1", "1")) },
                    label = { Text(if (isPt) "Autovalores 2×2" else "2×2 Eigen") }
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
                                val valText = state.matrixGrid.getOrNull(r)?.getOrNull(c) ?: "0"
                                val isEditing = state.keypadVisible && state.activeField == ActiveEditorField.MatrixCell(r, c)
                                MatrixCellBox(
                                    text = valText,
                                    isEditing = isEditing,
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
                            val bVal = state.matrixRhs.getOrNull(r) ?: "0"
                            val isEditing = state.keypadVisible && state.activeField == ActiveEditorField.MatrixRhsCell(r)
                            MatrixCellBox(
                                text = bVal,
                                isEditing = isEditing,
                                onClick = { onEditRhs(r) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            val ops = listOf(
                "det" to "det(A)",
                "inv" to "A⁻¹",
                "rref" to "RREF",
                "solve" to "Ax = b",
                "eig" to if (isPt) "Autovalores" else "Eigen",
                "rank" to if (isPt) "Posto" else "Rank",
                "transpose" to "Aᵀ",
                "trace" to "tr(A)",
                "lu" to "LU",
                "qr" to "QR"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.selectedMatrixOp == op,
                        onClick = { onSelectOp(op) },
                        label = { Text(label) }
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

@Composable
private fun MatrixCellBox(
    text: String,
    isEditing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .border(
                width = if (isEditing) 1.5.dp else 1.dp,
                color = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(10.dp)
            ),
        shape = RoundedCornerShape(10.dp),
        color = if (isEditing) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text.ifBlank { "0" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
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
                        label = { Text(preset.label(isPt), maxLines = 1) }
                    )
                }
            }

            LabeledLatexRow(
                label = if (isPt) "Vão L (m)" else "Span L (m)",
                value = state.beamSpanL,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamSpan,
                onClick = onEditSpan
            )

            FieldLabel(if (isPt) "Carregamentos (Apoio A em x=0, B em x=L)" else "Loads (Support A at x=0, B at x=L)")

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
                            Text(
                                text = if (load.kind == BeamLoadKind.POINT) {
                                    if (isPt) "Carga Pontual P #${idx + 1}" else "Point Load P #${idx + 1}"
                                } else {
                                    if (isPt) "Carga Distribuída w #${idx + 1}" else "Distributed Load w #${idx + 1}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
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
                                Text(
                                    text = magLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ClickableLatexField(
                                    rawExpr = load.magnitude,
                                    isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamLoadField(idx, 0),
                                    onClick = { onEditLoad(idx, 0) },
                                    fieldLabel = magLabel
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                val posLabel = if (load.kind == BeamLoadKind.POINT) "x (m)" else "x₁ (m)"
                                Text(
                                    text = posLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ClickableLatexField(
                                    rawExpr = load.posOrStart,
                                    isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamLoadField(idx, 1),
                                    onClick = { onEditLoad(idx, 1) },
                                    fieldLabel = posLabel
                                )
                            }
                            if (load.kind == BeamLoadKind.DISTRIBUTED) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "x₂ (m)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    ClickableLatexField(
                                        rawExpr = load.endPos,
                                        isActive = state.keypadVisible && state.activeField == ActiveEditorField.BeamLoadField(idx, 2),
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
                    Text(if (isPt) "Pontual (P)" else "Point (P)", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onAddLoad(BeamLoadKind.DISTRIBUTED) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isPt) "Distribuída (w)" else "UDL (w)", maxLines = 1)
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = previewSpec,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(if (isPt) "Calcular Reações e Mmáx" else "Compute Reactions & Mmax")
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
                        label = { Text(preset.label(isPt), maxLines = 1) }
                    )
                }
            }

            FieldLabel(if (isPt) "Forças Coplanares (Módulo F e Ângulo θ° a partir de +x)" else "Coplanar Forces (Magnitude F & Angle θ° from +x)")

            state.forceRows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("F${idx + 1}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val magLbl = if (isPt) "Módulo (N)" else "Mag (N)"
                        Text(magLbl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ClickableLatexField(
                            rawExpr = row.magnitude,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ForceField(idx, false),
                            onClick = { onEditForce(idx, false) },
                            fieldLabel = magLbl
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("θ (°)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ClickableLatexField(
                            rawExpr = row.angleDeg,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ForceField(idx, true),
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
                            label = { Text(preset.label(isPt), maxLines = 1) }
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
                    Triple("s", if (isPt) "s — Deslocamento (m)" else "s — Displacement (m)", state.suvatS),
                    Triple("u", if (isPt) "u — Vel. inicial (m/s)" else "u — Initial vel. (m/s)", state.suvatU),
                    Triple("v", if (isPt) "v — Vel. final (m/s)" else "v — Final vel. (m/s)", state.suvatV),
                    Triple("a", if (isPt) "a — Aceleração (m/s²)" else "a — Acceleration (m/s²)", state.suvatA),
                    Triple("t", if (isPt) "t — Tempo (s)" else "t — Time (s)", state.suvatT)
                )
                suvatFields.forEach { (sym, label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ClickableLatexField(
                                rawExpr = value,
                                isActive = state.keypadVisible && state.activeField == ActiveEditorField.SuvatField(sym),
                                onClick = { onEditSuvat(sym) },
                                fieldLabel = label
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
                            label = { Text(preset.label(isPt), maxLines = 1) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FieldLabel("v₀ (m/s)")
                        ClickableLatexField(
                            rawExpr = state.projV0,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("v0"),
                            onClick = { onEditProj("v0") },
                            fieldLabel = "v₀ (m/s)"
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val angleLbl = if (isPt) "Ângulo θ (°)" else "Angle θ (°)"
                        FieldLabel(angleLbl)
                        ClickableLatexField(
                            rawExpr = state.projAngle,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("angle"),
                            onClick = { onEditProj("angle") },
                            fieldLabel = angleLbl
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val h0Lbl = if (isPt) "Altura inicial h₀ (m)" else "Initial height h₀ (m)"
                        FieldLabel(h0Lbl)
                        ClickableLatexField(
                            rawExpr = state.projH0,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("h0"),
                            onClick = { onEditProj("h0") },
                            fieldLabel = h0Lbl
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FieldLabel("g (m/s²)")
                        ClickableLatexField(
                            rawExpr = state.projG,
                            isActive = state.keypadVisible && state.activeField == ActiveEditorField.ProjectileField("g"),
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
            val ops = listOf(
                "ode" to if (isPt) "EDO" else "ODE",
                "laplace" to "Laplace",
                "ilaplace" to "L⁻¹",
                "ftrans" to "Fourier",
                "iftrans" to "F⁻¹",
                "ztrans" to "Z",
                "iztrans" to "Z⁻¹"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.odeOp == op,
                        onClick = { onSelectOp(op) },
                        label = { Text(label) }
                    )
                }
            }

            val presets = when (state.odeOp) {
                "ode" -> listOf("y' + 2*y = e^(-x)", "y'' + 4*y = 0", "y' + 2*y = 0, y(0) = 3", "y' - 2*x*y = 0")
                "laplace" -> listOf("t^2*e^(-3*t)", "sin(2*t)", "cos(3*t)*e^(-t)")
                "ilaplace" -> listOf("1/(s^2+4)", "s/(s^2+2*s+5)", "1/(s*(s+1))")
                "ftrans" -> listOf("e^(-abs(t))", "e^(-t^2)")
                "iftrans" -> listOf("1/(1+w^2)", "e^(-w^2)")
                "ztrans" -> listOf("2^n", "n*(1/2)^n", "cos(n*pi/3)")
                "iztrans" -> listOf("z/(z-2)", "z/((z-1)*(z-2))")
                else -> emptyList()
            }
            if (presets.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = { onPreset(preset) },
                            label = { Text(preset, maxLines = 1) }
                        )
                    }
                }
            }

            ClickableLatexField(
                rawExpr = state.odeExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.OdeExpr,
                onClick = onEditExpr,
                fieldLabel = ops.firstOrNull { it.first == state.odeOp }?.second
                    ?: strings.toolOdeLaplace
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
            val complexLabel = if (isPt) "Expressão complexa / fasor (use i)" else "Complex / phasor expression (use i)"
            FieldLabel(complexLabel)
            ClickableLatexField(
                rawExpr = state.complexExpr,
                isActive = state.keypadVisible && state.activeField == ActiveEditorField.ComplexExpr,
                onClick = onEditExpr,
                fieldLabel = complexLabel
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
                    if (isPt) "Amostra (n = ${state.statsValues.size})"
                    else "Sample (n = ${state.statsValues.size})"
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
                onDigit = onDigit,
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
                        label = { Text(preset.label(isPt), maxLines = 1) }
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
                        Text(
                            text = state.unitCustomExpr,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = state.unitValue.ifBlank { "0" }.replace('.', decimalSeparator.char),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${state.unitFrom} → ${state.unitTo}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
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
                        label = { Text(u) }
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
                        label = { Text(u) }
                    )
                }
            }

            InlineNumericPad(
                actionLabel = strings.compute,
                decimalSeparator = decimalSeparator,
                onDigit = onDigit,
                onAction = onCompute
            )
        }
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
    onCheckAnswer: () -> Unit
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
                            runCatching {
                                val raw = state.practiceProblemExpr.substringBefore('@')
                                val buf = ExprBuffer()
                                buf.setExpression(raw)
                                buf.toLatex(showCursor = false)
                            }.getOrElse { state.practiceProblemExpr }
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
                    onClick = onEditAnswer,
                    fieldLabel = answerLabel.removeSuffix(":")
                )

                Button(
                    onClick = onCheckAnswer,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isLoading && state.practiceUserAnswer.isNotBlank()
                ) {
                    Text(strings.practiceCheckAnswer)
                }
            }

            state.practiceCheckResult?.let { chk ->
                val clean = remember(chk, state.practiceCheckLang, lang, translator) {
                    resolveLocalizedSympyResult(chk, state.practiceCheckLang, lang, translator)
                }
                val isOk = clean.correct
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOk) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (isOk) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isOk) strings.practiceCorrect else strings.practiceIncorrect,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (chk.expected.isNotBlank()) {
                            val expTex = remember(chk.expected) {
                                runCatching {
                                    val buf = ExprBuffer()
                                    buf.setExpression(chk.expected)
                                    buf.toLatex(showCursor = false)
                                }.getOrElse { chk.expected }
                            }
                            LatexView(
                                tex = expTex,
                                textSizeSp = 18f,
                                color = if (isOk) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// Shared Rich Result Card (LaTeX + Sections + StepsBottomSheet + Export PDF)
// =============================================================================

@Composable
private fun RichToolResultCard(
    result: SympyResult,
    strings: UiStrings,
    isPt: Boolean,
    plotCandidate: String?,
    calcCandidate: String?,
    onOpenSteps: () -> Unit,
    onExportPdf: () -> Unit,
    onPlotInGraph: (String) -> Unit,
    onOpenInCalculator: (String) -> Unit
) {
    val isError = result.error || !result.ok

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = result.title.ifBlank { if (isPt) "Resultado" else "Result" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                val verif = result.verificationText.ifBlank {
                    if (isPt) result.verificationPt else result.verificationEn
                }.ifBlank { result.check }
                if (verif.isNotBlank() && !isError) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = verif,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (result.latex.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        LatexView(
                            tex = result.latex,
                            textSizeSp = 21f,
                            displayMode = true,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (result.result.isNotBlank()) {
                Text(
                    text = result.result,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }

            if (result.decimal.isNotBlank()) {
                Text(
                    text = "≈ ${result.decimal}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (result.sections.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    result.sections.forEach { sec ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (sec.title.isNotBlank()) {
                                    Text(
                                        text = sec.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (sec.latex.isNotBlank()) {
                                    Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                        LatexView(
                                            tex = sec.latex,
                                            textSizeSp = 16f,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                } else if (sec.value.isNotBlank()) {
                                    Text(
                                        text = sec.value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!isError) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (result.steps.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = onOpenSteps,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPt) "Ver passo a passo" else "Step-by-step",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onExportPdf,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isPt) "Exportar PDF" else "Export PDF",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (plotCandidate != null || calcCandidate != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (plotCandidate != null) {
                            FilledTonalButton(
                                onClick = { onPlotInGraph(plotCandidate) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.plotInGraph, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (calcCandidate != null) {
                            OutlinedButton(
                                onClick = { onOpenInCalculator(calcCandidate) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.openInCalculator, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// Shared UI Helpers & Docked MathKeypad
// =============================================================================

@Composable
private fun ToolMathKeypadDock(
    toolId: ToolId,
    state: ToolsUiState,
    settings: AppSettings,
    strings: UiStrings,
    onHide: () -> Unit,
    onInsertToken: (MathKeyToken) -> Unit,
    onInsertPrime: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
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
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .horizontalScroll(rememberScrollState())
            ) {
                LatexView(
                    tex = state.activeEditorLatex.ifBlank { "\\fgcolor{#FFA451}{\\vert}" },
                    textSizeSp = 18f,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.width(6.dp))
            FilledTonalIconButton(onClick = onHide) {
                Icon(Icons.Rounded.Check, contentDescription = strings.close)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val extraVars = when (toolId) {
                ToolId.MULTI_INTEGRAL -> listOf("z", "r", "theta", "phi", "rho")
                ToolId.VECTOR_CALC -> listOf("x", "y", "z")
                ToolId.ODE_TRANSFORMS -> listOf("s", "w", "n", "z")
                ToolId.COMPLEX_PHASOR -> listOf("i", "e", "pi")
                ToolId.MATRIX -> listOf("a", "b", "k")
                else -> listOf("x", "y", "t")
            }
            extraVars.forEach { v ->
                val label = when (v) {
                    "theta" -> "θ"
                    "phi" -> "φ"
                    "rho" -> "ρ"
                    "pi" -> "π"
                    else -> v
                }
                FilterChip(
                    selected = false,
                    onClick = { onInsertToken(MathKeyToken.Variable(v)) },
                    label = { Text(label) }
                )
            }
            if (toolId == ToolId.ODE_TRANSFORMS) {
                FilterChip(selected = false, onClick = onInsertPrime, label = { Text("'") })
                FilterChip(
                    selected = false,
                    onClick = { onInsertToken(MathKeyToken.Operator(OpKind.EQ)) },
                    label = { Text("=") }
                )
                FilterChip(
                    selected = false,
                    onClick = { onInsertToken(MathKeyToken.Operator(OpKind.COMMA)) },
                    label = { Text(",") }
                )
            }
            FilterChip(selected = false, onClick = { onInsertToken(MathKeyToken.MoveLeft) }, label = { Text("◀") })
            FilterChip(selected = false, onClick = { onInsertToken(MathKeyToken.MoveRight) }, label = { Text("▶") })
        }

        MathKeypad(
            keyShapeStyle = settings.keyShapeStyle,
            hapticsEnabled = settings.hapticsEnabled,
            showGraphKeys = true,
            showCalculusStrip = false,
            decimalSeparator = settings.decimalSeparator,
            isSolving = state.isLoading,
            onInsertToken = onInsertToken,
            onBackspace = onBackspace,
            onClear = onClear,
            onSubmit = onSubmit
        )
    }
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
                label = { Text(preset.label(isPt), maxLines = 1) }
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun LabeledLatexRow(
    label: String,
    value: String,
    isActive: Boolean,
    onClick: () -> Unit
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
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            ClickableLatexField(
                rawExpr = value,
                isActive = isActive,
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
private fun InlineNumericPad(
    actionLabel: String,
    decimalSeparator: DecimalSeparator = DecimalSeparator.DOT,
    onDigit: (String) -> Unit,
    onAction: () -> Unit
) {
    val strings = LocalUiStrings.current
    val decKey = decimalSeparator.char.toString()
    val rows = listOf(
        listOf("7", "8", "9", "DEL"),
        listOf("4", "5", "6", "AC"),
        listOf("1", "2", "3", "-"),
        listOf("0", decKey, "=")
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { key ->
                    val weight = if (key == "=") 2f else 1f
                    val isAction = key == "="
                    val keySpoken = when {
                        isAction -> actionLabel
                        key == "DEL" -> strings.backspace
                        else -> strings.keyLabelSpoken(key)
                    }
                    Surface(
                        onClick = { if (isAction) onAction() else onDigit(key) },
                        modifier = Modifier
                            .weight(weight)
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = keySpoken },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isAction) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (key == "DEL") {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = strings.backspace,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Text(
                                    text = if (isAction) actionLabel else key,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isAction) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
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

@Composable
private fun ClickableLatexField(
    rawExpr: String,
    isActive: Boolean,
    onClick: () -> Unit,
    fieldLabel: String = ""
) {
    val isPortuguese = LocalIsPortuguese.current
    val (tex, spokenExpr) = remember(rawExpr, isPortuguese) {
        if (rawExpr.isBlank()) {
            "\\square" to MathSpeechFormatter.fromLatex("\\square", isPortuguese)
        } else {
            runCatching {
                val buf = ExprBuffer()
                buf.setExpression(rawExpr)
                val latex = buf.toLatex(showCursor = false).ifBlank { "\\square" }
                val spoken = buf.toSpokenText(isPortuguese)
                latex to spoken
            }.getOrElse {
                rawExpr to MathSpeechFormatter.fromLatex(rawExpr, isPortuguese)
            }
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


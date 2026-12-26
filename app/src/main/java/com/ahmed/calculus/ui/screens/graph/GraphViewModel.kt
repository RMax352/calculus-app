package com.ahmed.calculus.ui.screens.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.handoff.GraphCurvePayload
import com.ahmed.calculus.core.handoff.GraphHandoffMode
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.handoff.HandoffSanitizer
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.rust.ControlRequest
import com.ahmed.calculus.core.rust.ControlResult
import com.ahmed.calculus.core.rust.CriticalPoint
import com.ahmed.calculus.core.rust.Eval2dRequest
import com.ahmed.calculus.core.rust.Eval3dRequest
import com.ahmed.calculus.core.rust.Eval3dResult
import com.ahmed.calculus.core.rust.EvalTableRequest
import com.ahmed.calculus.core.rust.GraphEvaluator
import com.ahmed.calculus.core.rust.RustGraphEvaluator
import com.ahmed.calculus.core.rust.Trace2dRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.floor

private val VIEWMODEL_TWO_D_MODES = setOf(
    GraphMode.TWO_D,
    GraphMode.IMPLICIT,
    GraphMode.POLAR,
    GraphMode.PARAM
)

private val VIEWMODEL_TABLE_MODES = setOf(
    GraphMode.TWO_D,
    GraphMode.POLAR,
    GraphMode.PARAM
)

class GraphViewModel(
    private val evaluator: GraphEvaluator,
    private val evalDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    constructor() : this(RustGraphEvaluator, Dispatchers.Default)

    private var curveSeq = 1
    private var languageCode: String = "pt-BR"
    private val editBuffer = ExprBuffer()

    private val modeCurves = mutableMapOf<GraphMode, List<GraphCurveEntry>>(
        GraphMode.TWO_D to listOf(
            createEntry("sin(x)", colorIndex = 0)
        ),
        GraphMode.IMPLICIT to listOf(
            createEntry("x^2 + y^2 = 9", colorIndex = 0)
        ),
        GraphMode.POLAR to listOf(
            createEntry("2*cos(3*theta)", colorIndex = 0)
        ),
        GraphMode.PARAM to listOf(
            createEntry("2*cos(t)", exprYRaw = "2*sin(2*t)", colorIndex = 0)
        ),
        GraphMode.THREE_D to listOf(
            createEntry("sin(sqrt(x^2+y^2))", colorIndex = 0)
        )
    )

    private val _uiState = MutableStateFlow(
        GraphUiState(
            mode = GraphMode.TWO_D,
            curves = modeCurves[GraphMode.TWO_D].orEmpty(),
            selectedCurveId = modeCurves[GraphMode.TWO_D]?.firstOrNull()?.id
        )
    )
    val uiState: StateFlow<GraphUiState> = _uiState.asStateFlow()

    private val _renderState = MutableStateFlow(GraphRenderState())
    val renderState: StateFlow<GraphRenderState> = _renderState.asStateFlow()

    private val _paramState = MutableStateFlow(GraphParamState())
    val paramState: StateFlow<GraphParamState> = _paramState.asStateFlow()

    private val _settledViewport = MutableStateFlow(GraphViewport.Default)
    val settledViewport: StateFlow<GraphViewport> = _settledViewport.asStateFlow()

    private val evalRequests = Channel<Boolean>(Channel.CONFLATED)
    private var settleJob: Job? = null
    private var traceJob: Job? = null
    private var inspectJob: Job? = null
    private var tableJob: Job? = null
    private var lastAnimNanos: Long = 0L
    private val paramDirection = mutableMapOf<String, Double>()

    init {
        viewModelScope.launch {
            evalRequests.receiveAsFlow().collect { interactive ->
                evaluateNow(interactive)
            }
        }
        syncParamsFromState()
        requestEvaluate()
    }

    private fun createEntry(
        exprRaw: String,
        exprYRaw: String = "",
        colorIndex: Int? = null
    ): GraphCurveEntry {
        val idx = colorIndex ?: (curveSeq - 1)
        val color = GraphPalette.CurveColors[idx % GraphPalette.CurveColors.size]
        val id = "c${curveSeq++}"
        return GraphCurveEntry(
            id = id,
            exprRaw = exprRaw,
            exprYRaw = exprYRaw,
            latex = GraphExprHelper.toLatexDisplay(exprRaw),
            colorArgb = color
        )
    }

    fun setLanguage(langCode: String) {
        if (languageCode == langCode) return
        languageCode = langCode
        val snap = _uiState.value
        if (snap.mode == GraphMode.BODE &&
            snap.controlSubMode != ControlSubMode.PHASE &&
            _renderState.value.controlResult?.ok == false
        ) {
            requestEvaluate()
        }
    }

    fun requestEvaluate(interactive: Boolean = false) {
        if (interactive) {
            evalRequests.trySend(true)
            settleJob?.cancel()
            settleJob = viewModelScope.launch {
                delay(120L)
                _settledViewport.value = _renderState.value.viewport
                evalRequests.trySend(false)
            }
        } else {
            settleJob?.cancel()
            settleJob = null
            evalRequests.trySend(false)
        }
    }

    private fun clearInspectedPointIfPresent() {
        if (_renderState.value.inspectedPoint != null) {
            _renderState.update { it.copy(inspectedPoint = null) }
        }
    }

    private suspend fun evaluateNow(interactive: Boolean) {
        val snap = _uiState.value
        val renderSnap = _renderState.value
        val paramsSnap = _paramState.value.params
        _renderState.update { it.copy(isEvaluating = true) }
        when (snap.mode) {
            GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM -> {
                val specs = snap.curves
                    .filter { it.visible }
                    .mapNotNull { GraphExprHelper.toCurveSpec(it, snap.mode) }
                if (specs.isEmpty()) {
                    invalidateTrace()
                    _renderState.update {
                        it.copy(
                            eval2dResult = null,
                            inspectedPoint = null,
                            isEvaluating = false
                        )
                    }
                    if (_uiState.value.curveErrors.isNotEmpty()) {
                        _uiState.update { it.copy(curveErrors = emptyMap()) }
                    }
                    return
                }
                val samples = if (interactive) {
                    if (snap.mode == GraphMode.IMPLICIT) 240 else 180
                } else {
                    if (snap.mode == GraphMode.IMPLICIT) 560 else 360
                }
                val req = Eval2dRequest(
                    exprs = specs,
                    params = paramsSnap,
                    xMin = renderSnap.viewport.xMin,
                    xMax = renderSnap.viewport.xMax,
                    yMin = renderSnap.viewport.yMin,
                    yMax = renderSnap.viewport.yMax,
                    samples = samples,
                    interactive = interactive
                )
                val res = withContext(evalDispatcher) {
                    evaluator.eval2d(req)
                }
                _renderState.update { it.copy(eval2dResult = res, isEvaluating = false) }
                val nextErrors = res.curves
                    .mapNotNull { c -> c.error?.takeIf { it.isNotBlank() }?.let { c.id to it } }
                    .toMap()
                if (_uiState.value.curveErrors != nextErrors) {
                    _uiState.update { it.copy(curveErrors = nextErrors) }
                }
            }
            GraphMode.THREE_D -> {
                val active = snap.curves.firstOrNull { it.visible && it.exprRaw.isNotBlank() }
                if (active == null) {
                    _renderState.update { it.copy(eval3dResult = null, isEvaluating = false) }
                    if (_uiState.value.eval3dError != null) {
                        _uiState.update { it.copy(eval3dError = null) }
                    }
                    return
                }
                val xBounds = GraphExprHelper.resolveDomainBounds(snap.domain3dXMin, snap.domain3dXMax)
                val yBounds = GraphExprHelper.resolveDomainBounds(snap.domain3dYMin, snap.domain3dYMax)
                if (xBounds == null || yBounds == null) {
                    val errMsg = ERROR_INVALID_3D_DOMAIN
                    _renderState.update {
                        it.copy(
                            eval3dResult = Eval3dResult(
                                ok = false,
                                error = errMsg
                            ),
                            isEvaluating = false
                        )
                    }
                    if (_uiState.value.eval3dError != errMsg) {
                        _uiState.update { it.copy(eval3dError = errMsg) }
                    }
                    return
                }
                val req = Eval3dRequest(
                    expr = GraphExprHelper.normalizeForRust(active.exprRaw),
                    params = paramsSnap,
                    xMin = xBounds.first,
                    xMax = xBounds.second,
                    yMin = yBounds.first,
                    yMax = yBounds.second,
                    grid = 32
                )
                val res = withContext(evalDispatcher) {
                    evaluator.eval3d(req)
                }
                _renderState.update { it.copy(eval3dResult = res, isEvaluating = false) }
                val next3dErr = if (!res.ok) res.error?.takeIf { it.isNotBlank() } ?: "" else null
                if (_uiState.value.eval3dError != next3dErr) {
                    _uiState.update { it.copy(eval3dError = next3dErr) }
                }
            }
            GraphMode.BODE -> {
                val req = when (snap.controlSubMode) {
                    ControlSubMode.BODE, ControlSubMode.NYQUIST -> {
                        val numValidation = GraphExprHelper.parseCoeffListStrict(
                            snap.bodeNum,
                            requireNonZero = false
                        )
                        val denValidation = GraphExprHelper.parseCoeffListStrict(
                            snap.bodeDen,
                            requireNonZero = true
                        )
                        val validationError = formatBodeValidationError(numValidation, denValidation)
                        if (validationError != null) {
                            _renderState.update {
                                it.copy(
                                    controlResult = ControlResult(ok = false, error = validationError),
                                    isEvaluating = false
                                )
                            }
                            if (_uiState.value.controlError != validationError) {
                                _uiState.update { it.copy(controlError = validationError) }
                            }
                            return
                        }
                        val num = (numValidation as CoeffListValidation.Valid).coeffs
                        val den = (denValidation as CoeffListValidation.Valid).coeffs
                        ControlRequest(
                            kind = snap.controlSubMode.wireKind,
                            num = num,
                            den = den
                        )
                    }
                    ControlSubMode.PHASE -> {
                        ControlRequest(
                            kind = ControlSubMode.PHASE.wireKind,
                            dx = GraphExprHelper.normalizeForRust(snap.phaseDx).ifBlank { "y" },
                            dy = GraphExprHelper.normalizeForRust(snap.phaseDy).ifBlank { "-x" },
                            xMin = renderSnap.viewport.xMin,
                            xMax = renderSnap.viewport.xMax,
                            yMin = renderSnap.viewport.yMin,
                            yMax = renderSnap.viewport.yMax,
                            params = paramsSnap,
                            interactive = interactive
                        )
                    }
                }
                val res = withContext(evalDispatcher) {
                    evaluator.evalControl(req)
                }
                _renderState.update { it.copy(controlResult = res, isEvaluating = false) }
                val nextControlErr = res.error?.takeIf { it.isNotBlank() }
                if (_uiState.value.controlError != nextControlErr) {
                    _uiState.update { it.copy(controlError = nextControlErr) }
                }
            }
        }
    }

    private fun formatBodeValidationError(
        numValidation: CoeffListValidation,
        denValidation: CoeffListValidation
    ): String? {
        val strings = AppStrings.forLanguage(languageCode)
        if (numValidation is CoeffListValidation.Invalid) {
            return when (numValidation.reason) {
                CoeffListError.EMPTY -> strings.bodeErrorEmptyNum
                CoeffListError.INVALID_TOKEN -> strings.bodeErrorInvalidNum(numValidation.token.orEmpty())
                CoeffListError.NON_FINITE -> strings.bodeErrorNonFiniteNum(numValidation.token.orEmpty())
                CoeffListError.ALL_ZERO -> strings.bodeErrorEmptyNum
            }
        }
        if (denValidation is CoeffListValidation.Invalid) {
            return when (denValidation.reason) {
                CoeffListError.EMPTY -> strings.bodeErrorEmptyDen
                CoeffListError.INVALID_TOKEN -> strings.bodeErrorInvalidDen(denValidation.token.orEmpty())
                CoeffListError.NON_FINITE -> strings.bodeErrorNonFiniteDen(denValidation.token.orEmpty())
                CoeffListError.ALL_ZERO -> strings.bodeErrorZeroDen
            }
        }
        return null
    }

    fun setMode(newMode: GraphMode) {
        val current = _uiState.value
        if (current.mode == newMode) return
        if (current.mode != GraphMode.BODE) {
            modeCurves[current.mode] = current.curves
        }
        val nextCurves = modeCurves[newMode].orEmpty()
        val nextSelectedId = nextCurves.firstOrNull()?.id
        val baseViewport = when (newMode) {
            GraphMode.BODE -> GraphViewport.PhaseDefault
            else -> GraphViewport.Default
        }
        val (defStart, defEnd, defStep) = defaultTableRangeFor(newMode, nextCurves, nextSelectedId)
        traceJob?.cancel()
        traceJob = null
        inspectJob?.cancel()
        val renderCur = _renderState.value
        val nextViewport = baseViewport.fitAspect(renderCur.canvasWidthPx, renderCur.canvasHeightPx)
        _renderState.update {
            it.copy(
                viewport = nextViewport,
                traceResult = null,
                traceCurveId = null,
                inspectedPoint = null
            )
        }
        _settledViewport.value = nextViewport
        _uiState.update {
            it.copy(
                mode = newMode,
                curves = nextCurves,
                selectedCurveId = nextSelectedId,
                traceMode = false,
                keypadVisible = false,
                showTableSheet = false,
                playingParam = null,
                tableStart = defStart,
                tableEnd = defEnd,
                tableStep = defStep,
                curveErrors = emptyMap(),
                eval3dError = null,
                controlError = null
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun setControlSubMode(subMode: ControlSubMode) {
        if (subMode == ControlSubMode.PHASE) {
            val renderCur = _renderState.value
            val nextViewport = GraphViewport.PhaseDefault.fitAspect(renderCur.canvasWidthPx, renderCur.canvasHeightPx)
            _renderState.update {
                it.copy(
                    inspectedPoint = null,
                    viewport = nextViewport
                )
            }
            _settledViewport.value = nextViewport
        } else {
            clearInspectedPointIfPresent()
        }
        _uiState.update {
            it.copy(
                controlSubMode = subMode,
                keypadVisible = false
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun consumeInitialExpression(rawExpr: String) {
        val payload = HandoffSanitizer.sanitizeGraphPayload(rawExpr) ?: return
        consumeInitialExpression(payload)
    }

    fun consumeInitialExpression(payload: GraphHandoffPayload) {
        val targetMode = when (payload.mode) {
            GraphHandoffMode.TWO_D -> GraphMode.TWO_D
            GraphHandoffMode.IMPLICIT -> GraphMode.IMPLICIT
            GraphHandoffMode.THREE_D -> GraphMode.THREE_D
        }

        val cleanedCurves = payload.curves.mapNotNull { curve ->
            val cleaned = GraphExprHelper.sanitizeIncomingExpr(curve.expression)
            if (cleaned.isBlank()) null else curve.copy(expression = cleaned)
        }
        if (cleanedCurves.isEmpty()) return

        val cur = _uiState.value
        if (cur.mode != targetMode && cur.mode != GraphMode.BODE) {
            modeCurves[cur.mode] = cur.curves
        }

        val existingList = modeCurves[targetMode].orEmpty()
        val updatedList: List<GraphCurveEntry>
        val targetId: String

        when {
            targetMode == GraphMode.THREE_D -> {
                val first = cleanedCurves.first()
                val entry = createEntry(first.expression, colorIndex = 0)
                updatedList = listOf(entry)
                targetId = entry.id
            }
            cleanedCurves.size > 1 -> {
                updatedList = cleanedCurves.mapIndexed { idx, curve ->
                    createEntryWithBounds(curve, targetMode, colorIndex = idx)
                }
                targetId = updatedList.first().id
            }
            else -> {
                val single = cleanedCurves.first()
                val duplicate = existingList.firstOrNull { it.exprRaw.trim() == single.expression }
                val defaultSeed = if (targetMode == GraphMode.IMPLICIT) "x^2 + y^2 = 9" else "sin(x)"
                updatedList = if (duplicate != null) {
                    existingList.map { entry ->
                        if (entry.id == duplicate.id) {
                            applyIntegralBounds(entry.copy(visible = true), single, targetMode)
                        } else {
                            entry
                        }
                    }
                } else {
                    val newEntry = createEntryWithBounds(single, targetMode, colorIndex = existingList.size)
                    if (existingList.size == 1 && existingList.first().exprRaw == defaultSeed) {
                        listOf(newEntry)
                    } else {
                        existingList + newEntry
                    }
                }
                targetId = duplicate?.id ?: updatedList.last().id
            }
        }

        modeCurves[targetMode] = updatedList
        val (defStart, defEnd, defStep) = defaultTableRangeFor(targetMode, updatedList, targetId)
        traceJob?.cancel()
        traceJob = null
        val renderCur = _renderState.value
        val nextViewport = GraphViewport.Default.fitAspect(renderCur.canvasWidthPx, renderCur.canvasHeightPx)
        _renderState.update {
            it.copy(
                viewport = nextViewport,
                traceResult = null,
                traceCurveId = null,
                inspectedPoint = null
            )
        }
        _settledViewport.value = nextViewport
        _uiState.update {
            it.copy(
                mode = targetMode,
                curves = updatedList,
                selectedCurveId = targetId,
                traceMode = false,
                keypadVisible = false,
                showTableSheet = false,
                playingParam = null,
                tableStart = defStart,
                tableEnd = defEnd,
                tableStep = defStep
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    private fun createEntryWithBounds(
        curve: GraphCurvePayload,
        targetMode: GraphMode,
        colorIndex: Int
    ): GraphCurveEntry {
        val base = createEntry(curve.expression, colorIndex = colorIndex)
        return applyIntegralBounds(base, curve, targetMode)
    }

    private fun applyIntegralBounds(
        entry: GraphCurveEntry,
        curve: GraphCurvePayload,
        targetMode: GraphMode
    ): GraphCurveEntry {
        val bounds = curve.integralBounds
        return if (targetMode == GraphMode.TWO_D && bounds != null) {
            entry.copy(
                integralEnabled = true,
                integralA = bounds.lower,
                integralB = bounds.upper
            )
        } else {
            entry
        }
    }

    fun togglePanelExpanded() {
        _uiState.update { it.copy(panelExpanded = !it.panelExpanded) }
    }

    fun addNewCurve() {
        val state = _uiState.value
        val defaultExpr = when (state.mode) {
            GraphMode.TWO_D -> "x^2"
            GraphMode.IMPLICIT -> "x^2 - y^2 = 1"
            GraphMode.POLAR -> "1+cos(theta)"
            GraphMode.PARAM -> "cos(t)"
            GraphMode.THREE_D -> "cos(x)*sin(y)"
            GraphMode.BODE -> return
        }
        val defaultY = if (state.mode == GraphMode.PARAM) "sin(t)" else ""
        val entry = createEntry(defaultExpr, exprYRaw = defaultY, colorIndex = state.curves.size)
        val nextList = if (state.mode == GraphMode.THREE_D) listOf(entry) else state.curves + entry
        modeCurves[state.mode] = nextList
        _uiState.update {
            it.copy(
                curves = nextList,
                selectedCurveId = entry.id,
                panelExpanded = true
            )
        }
        startEditing(entry.id, GraphEditField.EXPR_X)
        syncParamsFromState()
        requestEvaluate()
    }

    fun deleteCurve(id: String) {
        val state = _uiState.value
        val next = state.curves.filterNot { it.id == id }
        modeCurves[state.mode] = next
        if (_renderState.value.traceCurveId == id) {
            traceJob?.cancel()
            traceJob = null
        }
        _renderState.update {
            it.copy(
                traceResult = if (it.traceCurveId == id) null else it.traceResult,
                traceCurveId = if (it.traceCurveId == id) null else it.traceCurveId,
                inspectedPoint = if (it.inspectedPoint?.curveIds?.contains(id) == true) null else it.inspectedPoint
            )
        }
        _uiState.update {
            it.copy(
                curves = next,
                selectedCurveId = if (it.selectedCurveId == id) next.firstOrNull()?.id else it.selectedCurveId,
                keypadVisible = if (it.selectedCurveId == id) false else it.keypadVisible
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun toggleCurveVisible(id: String) {
        val state = _uiState.value
        val next = state.curves.map { if (it.id == id) it.copy(visible = !it.visible) else it }
        val nowHidden = next.firstOrNull { it.id == id }?.visible == false
        modeCurves[state.mode] = next
        invalidateTrace()
        if (nowHidden && _renderState.value.inspectedPoint?.curveIds?.contains(id) == true) {
            _renderState.update { it.copy(inspectedPoint = null) }
        }
        _uiState.update {
            it.copy(curves = next)
        }
        requestEvaluate()
    }

    fun toggleDerivative(id: String) {
        updateCurve(id) { it.copy(showDeriv = !it.showDeriv) }
        requestEvaluate()
    }

    fun toggleIntegral(id: String) {
        updateCurve(id) { it.copy(integralEnabled = !it.integralEnabled) }
        requestEvaluate()
    }

    private fun updateCurve(id: String, transform: (GraphCurveEntry) -> GraphCurveEntry) {
        val state = _uiState.value
        val next = state.curves.map { if (it.id == id) transform(it) else it }
        modeCurves[state.mode] = next
        _uiState.update { it.copy(curves = next) }
    }

    fun startEditing(curveId: String?, field: GraphEditField) {
        val state = _uiState.value
        val initialRaw = when (field) {
            GraphEditField.EXPR_X -> state.curves.firstOrNull { it.id == curveId }?.exprRaw.orEmpty()
            GraphEditField.EXPR_Y -> state.curves.firstOrNull { it.id == curveId }?.exprYRaw.orEmpty()
            GraphEditField.INTEGRAL_A -> state.curves.firstOrNull { it.id == curveId }?.integralA.orEmpty()
            GraphEditField.INTEGRAL_B -> state.curves.firstOrNull { it.id == curveId }?.integralB.orEmpty()
            GraphEditField.DOMAIN_T_MIN -> state.curves.firstOrNull { it.id == curveId }?.tMinRaw.orEmpty()
            GraphEditField.DOMAIN_T_MAX -> state.curves.firstOrNull { it.id == curveId }?.tMaxRaw.orEmpty()
            GraphEditField.DOMAIN_3D_X_MIN -> state.domain3dXMin
            GraphEditField.DOMAIN_3D_X_MAX -> state.domain3dXMax
            GraphEditField.DOMAIN_3D_Y_MIN -> state.domain3dYMin
            GraphEditField.DOMAIN_3D_Y_MAX -> state.domain3dYMax
            GraphEditField.BODE_NUM -> state.bodeNum
            GraphEditField.BODE_DEN -> state.bodeDen
            GraphEditField.PHASE_DX -> state.phaseDx
            GraphEditField.PHASE_DY -> state.phaseDy
        }
        editBuffer.setExpression(initialRaw)
        _uiState.update {
            it.copy(
                selectedCurveId = curveId ?: it.selectedCurveId,
                editingField = field,
                keypadVisible = true,
                panelExpanded = true,
                editorLatex = editBuffer.toLatex(showCursor = true),
                editorPlain = initialRaw,
                editorCursorProgress = editBuffer.cursorProgress()
            )
        }
    }

    fun closeKeypad() {
        _uiState.update { it.copy(keypadVisible = false) }
    }

    fun onInsertToken(token: MathKeyToken) {
        editBuffer.insertToken(token)
        applyEditBuffer()
    }

    fun onBackspace() {
        editBuffer.backspace()
        applyEditBuffer()
    }

    fun onClearEditor() {
        editBuffer.clear()
        applyEditBuffer()
    }

    fun onSubmitEditor() {
        applyEditBuffer()
        _uiState.update { it.copy(keypadVisible = false) }
    }

    private fun applyEditBuffer() {
        val rawText = (editBuffer.toRustExpr() ?: editBuffer.toSympyCmd())
            .replace(", ", ",")
        val cursorLatex = editBuffer.toLatex(showCursor = true)
        val cursorProgress = editBuffer.cursorProgress()
        val displayLatex = editBuffer.toLatex(showCursor = false).ifBlank { "\\square" }
        val state = _uiState.value
        val cid = state.selectedCurveId

        when (state.editingField) {
            GraphEditField.EXPR_X -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(exprRaw = rawText, latex = displayLatex) else it
                }
                modeCurves[state.mode] = next
                invalidateTrace()
                if (_renderState.value.inspectedPoint?.curveIds?.contains(cid) == true) {
                    _renderState.update { it.copy(inspectedPoint = null) }
                }
                _uiState.update {
                    it.copy(
                        curves = next,
                        editorLatex = cursorLatex,
                        editorPlain = rawText,
                        editorCursorProgress = cursorProgress
                    )
                }
            }
            GraphEditField.EXPR_Y -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(exprYRaw = rawText) else it
                }
                modeCurves[state.mode] = next
                invalidateTrace()
                if (_renderState.value.inspectedPoint?.curveIds?.contains(cid) == true) {
                    _renderState.update { it.copy(inspectedPoint = null) }
                }
                _uiState.update {
                    it.copy(
                        curves = next,
                        editorLatex = cursorLatex,
                        editorPlain = rawText,
                        editorCursorProgress = cursorProgress
                    )
                }
            }
            GraphEditField.INTEGRAL_A -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(integralA = rawText) else it
                }
                modeCurves[state.mode] = next
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.INTEGRAL_B -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(integralB = rawText) else it
                }
                modeCurves[state.mode] = next
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.DOMAIN_T_MIN -> if (cid != null) {
                val next = state.curves.map { c ->
                    if (c.id == cid) {
                        val resolved = GraphExprHelper.resolveDomainBounds(rawText, c.tMaxRaw)
                        if (resolved != null) {
                            c.copy(tMinRaw = rawText, tMin = resolved.first, tMax = resolved.second)
                        } else {
                            c.copy(tMinRaw = rawText)
                        }
                    } else {
                        c
                    }
                }
                modeCurves[state.mode] = next
                invalidateTrace()
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.DOMAIN_T_MAX -> if (cid != null) {
                val next = state.curves.map { c ->
                    if (c.id == cid) {
                        val resolved = GraphExprHelper.resolveDomainBounds(c.tMinRaw, rawText)
                        if (resolved != null) {
                            c.copy(tMaxRaw = rawText, tMin = resolved.first, tMax = resolved.second)
                        } else {
                            c.copy(tMaxRaw = rawText)
                        }
                    } else {
                        c
                    }
                }
                modeCurves[state.mode] = next
                invalidateTrace()
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.DOMAIN_3D_X_MIN -> {
                _uiState.update { it.copy(domain3dXMin = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.DOMAIN_3D_X_MAX -> {
                _uiState.update { it.copy(domain3dXMax = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.DOMAIN_3D_Y_MIN -> {
                _uiState.update { it.copy(domain3dYMin = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.DOMAIN_3D_Y_MAX -> {
                _uiState.update { it.copy(domain3dYMax = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.BODE_NUM -> {
                _uiState.update { it.copy(bodeNum = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.BODE_DEN -> {
                _uiState.update { it.copy(bodeDen = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.PHASE_DX -> {
                _uiState.update { it.copy(phaseDx = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
            GraphEditField.PHASE_DY -> {
                _uiState.update { it.copy(phaseDy = rawText, editorLatex = cursorLatex, editorPlain = rawText, editorCursorProgress = cursorProgress) }
            }
        }
        syncParamsFromState()
        requestEvaluate()
    }

    private fun syncParamsFromState() {
        val state = _uiState.value
        val paramSnap = _paramState.value
        val activeExprs = when (state.mode) {
            GraphMode.BODE -> if (state.controlSubMode == ControlSubMode.PHASE) {
                listOf(state.phaseDx, state.phaseDy)
            } else {
                emptyList()
            }
            else -> state.curves.flatMap { listOf(it.exprRaw, it.exprYRaw) }
        }
        val names = GraphExprHelper.extractParameters(activeExprs)
        val nextParams = LinkedHashMap<String, Double>()
        val nextConfigs = LinkedHashMap<String, ParamConfig>()
        for (name in names) {
            val config = paramSnap.paramConfigs[name] ?: ParamConfig(
                value = paramSnap.params[name] ?: ParamConfig.DEFAULT_VALUE
            )
            nextConfigs[name] = config
            nextParams[name] = config.value
        }
        val nextPlaying = if (state.playingParam in nextParams) state.playingParam else null
        _paramState.update {
            it.copy(
                params = nextParams,
                paramConfigs = nextConfigs
            )
        }
        if (state.playingParam != nextPlaying) {
            _uiState.update { it.copy(playingParam = nextPlaying) }
        }
    }

    fun updateParam(
        name: String,
        value: Double,
        snapToStep: Boolean = true,
        interactive: Boolean = true,
        pauseAnimation: Boolean = true
    ) {
        invalidateTrace()
        if (pauseAnimation && _uiState.value.playingParam != null) {
            lastAnimNanos = 0L
            _uiState.update { it.copy(playingParam = null) }
        }
        _paramState.update { paramSnap ->
            val currentCfg = paramSnap.paramConfigs[name] ?: ParamConfig(
                value = paramSnap.params[name] ?: ParamConfig.DEFAULT_VALUE
            )
            val nextVal = if (snapToStep) {
                currentCfg.snapAndClamp(value)
            } else {
                currentCfg.clamp(value)
            }
            val updatedCfg = currentCfg.copy(value = nextVal)
            val updatedParams = LinkedHashMap(paramSnap.params).apply { put(name, nextVal) }
            val updatedConfigs = LinkedHashMap(paramSnap.paramConfigs).apply { put(name, updatedCfg) }
            paramSnap.copy(
                params = updatedParams,
                paramConfigs = updatedConfigs
            )
        }
        clearInspectedPointIfPresent()
        requestEvaluate(interactive = interactive)
    }

    fun updateParamConfig(
        name: String,
        min: Double,
        max: Double,
        step: Double,
        value: Double? = null
    ): Boolean {
        val paramSnap = _paramState.value
        val currentCfg = paramSnap.paramConfigs[name] ?: ParamConfig(
            value = paramSnap.params[name] ?: ParamConfig.DEFAULT_VALUE
        )
        val validation = ParamConfig.validate(
            min = min,
            max = max,
            step = step,
            value = value ?: currentCfg.value
        )
        if (validation !is ParamBoundsValidation.Valid) return false
        val nextCfg = validation.config
        invalidateTrace()
        _paramState.update { current ->
            val updatedParams = LinkedHashMap(current.params).apply { put(name, nextCfg.value) }
            val updatedConfigs = LinkedHashMap(current.paramConfigs).apply { put(name, nextCfg) }
            current.copy(
                params = updatedParams,
                paramConfigs = updatedConfigs
            )
        }
        clearInspectedPointIfPresent()
        requestEvaluate()
        return true
    }

    fun pauseParamAnimation() {
        if (_uiState.value.playingParam == null) return
        lastAnimNanos = 0L
        _uiState.update { it.copy(playingParam = null) }
        requestEvaluate(interactive = false)
    }

    fun togglePlayParam(name: String) {
        lastAnimNanos = 0L
        var stopped = false
        _uiState.update { state ->
            val next = if (state.playingParam == name) null else name
            stopped = next == null
            state.copy(playingParam = next)
        }
        if (stopped) {
            requestEvaluate(interactive = false)
        }
    }

    fun stepParamAnimation(frameTimeNanos: Long) {
        val name = _uiState.value.playingParam ?: return
        if (lastAnimNanos == 0L) {
            lastAnimNanos = frameTimeNanos
            return
        }
        val dt = ((frameTimeNanos - lastAnimNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
        lastAnimNanos = frameTimeNanos
        val paramSnap = _paramState.value
        val cfg = paramSnap.paramConfigs[name] ?: ParamConfig(
            value = paramSnap.params[name] ?: ParamConfig.DEFAULT_VALUE
        )
        val curDir = paramDirection[name] ?: 1.0
        val (nextVal, nextDir) = cfg.stepBounce(curDir, dt)
        paramDirection[name] = nextDir
        updateParam(name, nextVal, snapToStep = false, interactive = true, pauseAnimation = false)
    }

    fun applyImplicitPreset(expr: String) {
        val state = _uiState.value
        if (state.mode != GraphMode.IMPLICIT) return
        val targetId = state.selectedCurveId ?: state.curves.firstOrNull()?.id
        val nextList = if (targetId != null && state.curves.isNotEmpty()) {
            state.curves.map { c ->
                if (c.id == targetId) {
                    c.copy(
                        exprRaw = expr,
                        latex = GraphExprHelper.toLatexDisplay(expr),
                        visible = true
                    )
                } else {
                    c
                }
            }
        } else {
            listOf(createEntry(expr, colorIndex = 0))
        }
        val finalId = targetId ?: nextList.first().id
        modeCurves[GraphMode.IMPLICIT] = nextList
        if (state.keypadVisible && state.editingField == GraphEditField.EXPR_X) {
            editBuffer.setExpression(expr)
        }
        invalidateTrace()
        clearInspectedPointIfPresent()
        _uiState.update {
            it.copy(
                curves = nextList,
                selectedCurveId = finalId,
                editorLatex = if (it.keypadVisible && it.editingField == GraphEditField.EXPR_X) {
                    editBuffer.toLatex(showCursor = true)
                } else {
                    it.editorLatex
                },
                editorPlain = if (it.keypadVisible && it.editingField == GraphEditField.EXPR_X) {
                    expr
                } else {
                    it.editorPlain
                },
                editorCursorProgress = if (it.keypadVisible && it.editingField == GraphEditField.EXPR_X) {
                    editBuffer.cursorProgress()
                } else {
                    it.editorCursorProgress
                }
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    // -------------------------------------------------------------------------
    // Table of Values (x | f(x), theta | r(theta), t | x(t) | y(t))
    // -------------------------------------------------------------------------

    private fun defaultTableRangeFor(
        mode: GraphMode,
        curves: List<GraphCurveEntry>,
        selectedCurveId: String?
    ): Triple<String, String, String> = when (mode) {
        GraphMode.POLAR, GraphMode.PARAM -> {
            val target = curves.firstOrNull { it.id == selectedCurveId && it.visible }
                ?: curves.firstOrNull { it.id == selectedCurveId }
                ?: curves.firstOrNull { it.visible }
                ?: curves.firstOrNull()
            val start = target?.tMinRaw?.ifBlank { "0" } ?: "0"
            val end = target?.tMaxRaw?.ifBlank { "2*pi" } ?: "2*pi"
            Triple(start, end, "pi/6")
        }
        else -> Triple("-5", "5", "0.5")
    }

    fun openTableSheet() {
        val state = _uiState.value
        if (state.mode !in VIEWMODEL_TABLE_MODES) return
        val (defStart, defEnd, defStep) = defaultTableRangeFor(state.mode, state.curves, state.selectedCurveId)
        _uiState.update {
            it.copy(
                tableStart = defStart,
                tableEnd = defEnd,
                tableStep = defStep,
                showTableSheet = true,
                keypadVisible = false
            )
        }
        evaluateTable()
    }

    fun closeTableSheet() {
        _uiState.update { it.copy(showTableSheet = false) }
    }

    fun updateTableRange(
        start: String = _uiState.value.tableStart,
        end: String = _uiState.value.tableEnd,
        step: String = _uiState.value.tableStep
    ) {
        _uiState.update {
            it.copy(tableStart = start, tableEnd = end, tableStep = step)
        }
        evaluateTable()
    }

    fun evaluateTable() {
        val state = _uiState.value
        if (state.mode !in VIEWMODEL_TABLE_MODES) return

        val paramHeader = when (state.mode) {
            GraphMode.TWO_D -> "x"
            GraphMode.POLAR -> "θ"
            GraphMode.PARAM -> "t"
            else -> "x"
        }

        val activeSpecs = state.curves.mapIndexedNotNull { idx, entry ->
            if (!entry.visible) return@mapIndexedNotNull null
            val spec = GraphExprHelper.toCurveSpec(entry, state.mode) ?: return@mapIndexedNotNull null
            if (spec.mode == "implicit") return@mapIndexedNotNull null
            Triple(idx, entry, spec)
        }

        val columns = buildList {
            for ((idx, entry, _) in activeSpecs) {
                when (state.mode) {
                    GraphMode.TWO_D -> add(
                        GraphTableColumn(
                            curveId = entry.id,
                            header = "f${idx + 1}(x)",
                            colorArgb = entry.colorArgb
                        )
                    )
                    GraphMode.POLAR -> add(
                        GraphTableColumn(
                            curveId = entry.id,
                            header = if (activeSpecs.size == 1) "r(θ)" else "r${idx + 1}(θ)",
                            colorArgb = entry.colorArgb
                        )
                    )
                    GraphMode.PARAM -> {
                        val suffix = if (activeSpecs.size == 1) "" else "${idx + 1}"
                        add(
                            GraphTableColumn(
                                curveId = entry.id,
                                header = "x$suffix(t)",
                                colorArgb = entry.colorArgb
                            )
                        )
                        add(
                            GraphTableColumn(
                                curveId = entry.id,
                                header = "y$suffix(t)",
                                colorArgb = entry.colorArgb
                            )
                        )
                    }
                    else -> Unit
                }
            }
        }

        val startVal = GraphExprHelper.parseBoundScalar(state.tableStart)
        val endVal = GraphExprHelper.parseBoundScalar(state.tableEnd)
        val stepVal = GraphExprHelper.parseBoundScalar(state.tableStep)

        if (activeSpecs.isEmpty() ||
            startVal == null || endVal == null || stepVal == null ||
            !startVal.isFinite() || !endVal.isFinite() || !stepVal.isFinite() ||
            stepVal <= 1e-9 || endVal < startVal - 1e-12
        ) {
            tableJob?.cancel()
            _uiState.update {
                it.copy(
                    tableData = GraphTableData(
                        paramHeader = paramHeader,
                        columns = columns,
                        rows = emptyList(),
                        cappedAt200 = false
                    ),
                    isTableEvaluating = false
                )
            }
            return
        }

        val rawCount = floor((endVal - startVal) / stepVal + 1e-9).toLong() + 1L
        val capped = rawCount > 200L
        val rowCount = rawCount.coerceIn(0L, 200L).toInt()
        val paramsSnapshot = _paramState.value.params
        val curveSpecs = activeSpecs.map { it.third }

        tableJob?.cancel()
        _uiState.update { it.copy(isTableEvaluating = true) }
        tableJob = viewModelScope.launch {
            val rows = withContext(evalDispatcher) {
                val startBd = BigDecimal.valueOf(startVal)
                val stepBd = BigDecimal.valueOf(stepVal)
                val pVals = List(rowCount) { rowIdx ->
                    val rawP = startBd.add(stepBd.multiply(BigDecimal.valueOf(rowIdx.toLong()))).toDouble()
                    if (abs(rawP) < 1e-12) 0.0 else rawP
                }
                val batchRes = evaluator.evalTable(
                    EvalTableRequest(
                        exprs = curveSpecs,
                        params = paramsSnapshot,
                        values = pVals
                    )
                )
                val fallbackCells = List(columns.size) { "\u2014" }
                List(rowCount) { rowIdx ->
                    val pVal = pVals[rowIdx]
                    val cells = if (batchRes.ok && rowIdx < batchRes.rows.size) {
                        val row = batchRes.rows[rowIdx]
                        if (row.size == columns.size) row else fallbackCells
                    } else {
                        fallbackCells
                    }
                    GraphTableRow(
                        paramValue = pVal,
                        paramFormatted = GraphExprHelper.formatTableValue(pVal),
                        cells = cells
                    )
                }
            }
            _uiState.update {
                it.copy(
                    tableData = GraphTableData(
                        paramHeader = paramHeader,
                        columns = columns,
                        rows = rows,
                        cappedAt200 = capped
                    ),
                    isTableEvaluating = false
                )
            }
        }
    }

    fun jumpTraceToParam(paramValue: Double) {
        val state = _uiState.value
        if (state.mode !in VIEWMODEL_TABLE_MODES) return
        val targetCurve = state.curves.firstOrNull { it.id == state.selectedCurveId && it.visible }
            ?: state.curves.firstOrNull { it.visible }
            ?: return
        val spec = GraphExprHelper.toCurveSpec(targetCurve, state.mode) ?: return
        if (spec.mode == "implicit") return

        clearInspectedPointIfPresent()
        _uiState.update {
            it.copy(showTableSheet = false, traceMode = true)
        }

        val paramsSnapshot = _paramState.value.params
        val viewportSnapshot = _renderState.value.viewport
        traceJob?.cancel()
        traceJob = viewModelScope.launch {
            val res = withContext(evalDispatcher) {
                evaluator.trace2d(
                    Trace2dRequest(
                        expr = spec.expr,
                        mode = spec.mode,
                        exprY = spec.exprY,
                        params = paramsSnapshot,
                        x = paramValue,
                        xMin = viewportSnapshot.xMin,
                        xMax = viewportSnapshot.xMax,
                        snapPoints = emptyList(),
                        snapRadius = 0.0
                    )
                )
            }
            if (res.ok) {
                val enriched = if ((spec.mode == "polar" || spec.mode == "param") &&
                    res.param == null && paramValue.isFinite()
                ) {
                    res.copy(param = paramValue)
                } else {
                    res
                }
                var didPan = false
                var settledVp: GraphViewport? = null
                _renderState.update { cur ->
                    val vp = cur.viewport
                    val outX = enriched.x.isFinite() && (enriched.x < vp.xMin || enriched.x > vp.xMax)
                    val outY = enriched.y.isFinite() && (enriched.y < vp.yMin || enriched.y > vp.yMax)
                    val nextVp = if (outX || outY) {
                        didPan = true
                        vp.panByWorld(
                            dx = if (enriched.x.isFinite()) enriched.x - vp.centerX else 0.0,
                            dy = if (enriched.y.isFinite()) enriched.y - vp.centerY else 0.0
                        ).also { settledVp = it }
                    } else {
                        vp
                    }
                    cur.copy(
                        viewport = nextVp,
                        traceResult = enriched,
                        traceCurveId = targetCurve.id
                    )
                }
                if (!_uiState.value.traceMode) {
                    _uiState.update { it.copy(traceMode = true) }
                }
                if (didPan) {
                    settledVp?.let { _settledViewport.value = it }
                    requestEvaluate()
                }
            }
        }
    }

    fun zoomAtWorld(worldX: Double, worldY: Double, zoomFactor: Double) {
        _renderState.update { render ->
            render.copy(viewport = render.viewport.zoomAt(worldX, worldY, zoomFactor))
        }
        requestEvaluate(interactive = true)
    }

    fun zoomCenter(zoomFactor: Double) {
        val state = _uiState.value
        if (state.mode == GraphMode.THREE_D) {
            _renderState.update {
                it.copy(zoom3d = (it.zoom3d * zoomFactor.toFloat()).coerceIn(0.4f, 3.0f))
            }
            return
        }
        var nextVp = _renderState.value.viewport
        _renderState.update {
            nextVp = it.viewport.zoomCenter(zoomFactor)
            it.copy(viewport = nextVp)
        }
        _settledViewport.value = nextVp
        requestEvaluate()
    }

    fun panWorld(dxWorld: Double, dyWorld: Double) {
        _renderState.update { it.copy(viewport = it.viewport.panByWorld(dxWorld, dyWorld)) }
        requestEvaluate(interactive = true)
    }

    fun onCanvasSizeChanged(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        var changed = false
        var nextVp = _renderState.value.viewport
        _renderState.update { render ->
            val hadSize = render.canvasWidthPx > 0 && render.canvasHeightPx > 0
            if (hadSize &&
                abs(render.canvasWidthPx - widthPx) < 2 &&
                abs(render.canvasHeightPx - heightPx) < 2
            ) {
                return@update render
            }
            changed = true
            nextVp = render.viewport.fitAspect(widthPx, heightPx)
            render.copy(
                canvasWidthPx = widthPx,
                canvasHeightPx = heightPx,
                viewport = nextVp
            )
        }
        if (changed) {
            _settledViewport.value = nextVp
            requestEvaluate()
        }
    }

    fun resetViewport() {
        val state = _uiState.value
        if (state.mode == GraphMode.THREE_D) {
            _renderState.update { it.copy(yawRad = 0.65f, pitchRad = 0.48f, zoom3d = 1.0f, inspectedPoint = null) }
            return
        }
        val def = if (state.mode == GraphMode.BODE) GraphViewport.PhaseDefault else GraphViewport.Default
        var nextVp = def
        _renderState.update {
            nextVp = def.fitAspect(it.canvasWidthPx, it.canvasHeightPx)
            it.copy(
                viewport = nextVp,
                inspectedPoint = null
            )
        }
        _settledViewport.value = nextVp
        requestEvaluate()
    }

    fun orbit3d(dYaw: Float, dPitch: Float, zoomFactor: Float = 1f) {
        _renderState.update { render ->
            render.copy(
                yawRad = render.yawRad + dYaw,
                pitchRad = (render.pitchRad + dPitch).coerceIn(-1.45f, 1.45f),
                zoom3d = (render.zoom3d * zoomFactor).coerceIn(0.4f, 3.0f)
            )
        }
    }

    fun inspectPointAtScreen(
        screenX: Float,
        screenY: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        hitRadiusPx: Float
    ) {
        inspectJob?.cancel()
        val state = _uiState.value
        val render = _renderState.value
        if (state.traceMode || state.mode !in VIEWMODEL_TWO_D_MODES) {
            clearInspectedPointIfPresent()
            return
        }
        val criticalHit = GraphHitTest.findNearestPoint2d(
            tapX = screenX,
            tapY = screenY,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            viewport = render.viewport,
            curves = state.curves,
            eval2dResult = render.eval2dResult,
            hitRadiusPx = hitRadiusPx
        )
        if (criticalHit != null) {
            _renderState.update { it.copy(inspectedPoint = criticalHit) }
            return
        }

        val implicitIds = visibleImplicitCurveIds(state)
        val contourHit = if (implicitIds.isNotEmpty()) {
            GraphHitTest.findNearestCurvePoint2d(
                tapX = screenX,
                tapY = screenY,
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                viewport = render.viewport,
                curves = state.curves,
                eval2dResult = render.eval2dResult,
                hitRadiusPx = hitRadiusPx,
                allowedCurveIds = implicitIds
            )
        } else {
            null
        }
        _renderState.update { it.copy(inspectedPoint = contourHit) }

        if (contourHit != null) {
            val curveId = contourHit.curveIds.firstOrNull()
            val targetCurve = state.curves.firstOrNull { it.id == curveId && it.visible } ?: return
            val spec = GraphExprHelper.toCurveSpec(targetCurve, state.mode) ?: return
            if (spec.mode != "implicit") return
            val paramsSnapshot = _paramState.value.params
            val viewportSnapshot = render.viewport
            inspectJob = viewModelScope.launch {
                val res = withContext(evalDispatcher) {
                    evaluator.trace2d(
                        Trace2dRequest(
                            expr = spec.expr,
                            mode = spec.mode,
                            exprY = spec.exprY,
                            params = paramsSnapshot,
                            x = contourHit.x,
                            y = contourHit.y,
                            xMin = viewportSnapshot.xMin,
                            xMax = viewportSnapshot.xMax,
                            snapPoints = emptyList(),
                            snapRadius = 0.0
                        )
                    )
                }
                if (res.ok && res.x.isFinite() && res.y.isFinite()) {
                    _renderState.update { cur ->
                        if (!_uiState.value.traceMode && cur.inspectedPoint == contourHit) {
                            cur.copy(inspectedPoint = contourHit.copy(x = res.x, y = res.y))
                        } else {
                            cur
                        }
                    }
                }
            }
        }
    }

    fun clearInspectedPoint() {
        inspectJob?.cancel()
        clearInspectedPointIfPresent()
    }
    private fun invalidateTrace() {
        traceJob?.cancel()
        traceJob = null
        _renderState.update { render ->
            if (render.traceResult == null && render.traceCurveId == null) {
                render
            } else {
                render.copy(traceResult = null, traceCurveId = null)
            }
        }
    }

    private fun resolveActiveVisibleCurve(state: GraphUiState): GraphCurveEntry? =
        state.curves.firstOrNull { it.id == state.selectedCurveId && it.visible }
            ?: state.curves.firstOrNull { it.visible }

    fun toggleTraceMode() {
        inspectJob?.cancel()
        val next = !_uiState.value.traceMode
        if (!next) {
            traceJob?.cancel()
            traceJob = null
        }
        _uiState.update { it.copy(traceMode = next) }
        _renderState.update { render ->
            render.copy(
                traceResult = if (!next) null else render.traceResult,
                traceCurveId = if (!next) null else render.traceCurveId,
                inspectedPoint = if (next) null else render.inspectedPoint
            )
        }
    }

    fun traceAtScreen(
        screenX: Float,
        screenY: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        hitRadiusPx: Float
    ) {
        val state = _uiState.value
        val render = _renderState.value
        if (state.mode !in VIEWMODEL_TWO_D_MODES) return

        val criticalHit = GraphHitTest.findNearestPoint2d(
            tapX = screenX,
            tapY = screenY,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            viewport = render.viewport,
            curves = state.curves,
            eval2dResult = render.eval2dResult,
            hitRadiusPx = hitRadiusPx
        )
        val activeCurve = resolveActiveVisibleCurve(state)
        val implicitIds = visibleImplicitCurveIds(state)
        val hit2d = criticalHit ?: if (implicitIds.isNotEmpty() &&
            (state.mode == GraphMode.IMPLICIT || activeCurve?.id in implicitIds)
        ) {
            GraphHitTest.findNearestCurvePoint2d(
                tapX = screenX,
                tapY = screenY,
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                viewport = render.viewport,
                curves = state.curves,
                eval2dResult = render.eval2dResult,
                hitRadiusPx = hitRadiusPx,
                allowedCurveIds = implicitIds
            ) ?: GraphHitTest.findNearestCurvePoint2d(
                tapX = screenX,
                tapY = screenY,
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                viewport = render.viewport,
                curves = state.curves,
                eval2dResult = render.eval2dResult,
                hitRadiusPx = Float.POSITIVE_INFINITY,
                allowedCurveIds = implicitIds
            )
        } else {
            null
        }
        val worldX = GraphHitTest.screenXToWorld(screenX, canvasWidthPx, render.viewport)
        val worldY = GraphHitTest.screenYToWorld(screenY, canvasHeightPx, render.viewport)
        traceInternal(state = state, render = render, worldX = worldX, worldY = worldY, hit2d = hit2d)
    }

    fun traceAtWorldX(worldX: Double) {
        val state = _uiState.value
        val render = _renderState.value
        if (state.mode !in VIEWMODEL_TWO_D_MODES) return
        val fallbackY = render.traceResult?.y?.takeIf { it.isFinite() } ?: render.viewport.centerY
        val activeCurve = resolveActiveVisibleCurve(state)
        val implicitIds = visibleImplicitCurveIds(state)
        val hit2d = if (implicitIds.isNotEmpty() &&
            (state.mode == GraphMode.IMPLICIT || activeCurve?.id in implicitIds)
        ) {
            findNearestImplicitPointForWorldX(state, render, implicitIds, worldX, fallbackY)
        } else {
            null
        }
        traceInternal(state = state, render = render, worldX = worldX, worldY = fallbackY, hit2d = hit2d)
    }

    private fun visibleImplicitCurveIds(state: GraphUiState): Set<String> =
        state.curves.asSequence()
            .filter { it.visible && GraphExprHelper.toCurveSpec(it, state.mode)?.mode == "implicit" }
            .map { it.id }
            .toSet()

    private fun findNearestImplicitPointForWorldX(
        state: GraphUiState,
        render: GraphRenderState,
        implicitIds: Set<String>,
        worldX: Double,
        referenceY: Double
    ): InspectedGraphPoint? {
        val eval = render.eval2dResult ?: return null
        if (!eval.ok) return null
        val visibleById = state.curves
            .filter { it.visible && it.id in implicitIds }
            .associateBy { it.id }
        if (visibleById.isEmpty()) return null

        val preferredId = state.selectedCurveId?.takeIf { it in visibleById }
        val targetCurves = if (preferredId != null) {
            eval.curves.filter { it.id == preferredId }
        } else {
            eval.curves.filter { it.id in visibleById }
        }

        var best: InspectedGraphPoint? = null
        var bestScore = Double.POSITIVE_INFINITY
        for (curveData in targetCurves) {
            val entry = visibleById[curveData.id] ?: continue
            for (seg in curveData.segments) {
                for (pt in seg) {
                    if (!pt.x.isFinite() || !pt.y.isFinite()) continue
                    val dx = abs(pt.x - worldX)
                    val dy = abs(pt.y - referenceY)
                    val score = dx + 0.15 * dy
                    if (score < bestScore) {
                        bestScore = score
                        best = InspectedGraphPoint(
                            kind = "curve",
                            x = pt.x,
                            y = pt.y,
                            colorArgb = entry.colorArgb,
                            curveIds = listOf(curveData.id)
                        )
                    }
                }
            }
        }
        return best
    }

    private fun traceInternal(
        state: GraphUiState,
        render: GraphRenderState,
        worldX: Double,
        worldY: Double?,
        hit2d: InspectedGraphPoint?
    ) {
        val targetCurve = GraphHitTest.resolveTraceCurve(
            hit = hit2d,
            curves = state.curves,
            selectedCurveId = state.selectedCurveId
        ) ?: return
        val spec = GraphExprHelper.toCurveSpec(targetCurve, state.mode) ?: return
        val isImplicit = spec.mode == "implicit"

        val snapPoints = if (isImplicit) {
            emptyList()
        } else if (hit2d != null && hit2d.kind != "curve") {
            listOf(CriticalPoint(kind = hit2d.kind, x = hit2d.x, y = hit2d.y))
        } else {
            val evalData = render.eval2dResult
            val visibleIds = state.curves.asSequence().filter { it.visible }.map { it.id }.toSet()
            buildList {
                evalData?.curves?.firstOrNull { it.id == targetCurve.id }?.criticalPoints?.let { addAll(it) }
                evalData?.intersections?.forEach { inter ->
                    val aVisible = inter.a.isBlank() || inter.a in visibleIds
                    val bVisible = inter.b.isBlank() || inter.b in visibleIds
                    if (aVisible && bVisible && (inter.a == targetCurve.id || inter.b == targetCurve.id)) {
                        add(CriticalPoint(kind = "intersection", x = inter.x, y = inter.y))
                    }
                }
            }
        }
        val queryX = when (state.mode) {
            GraphMode.POLAR -> {
                val frac = ((worldX - render.viewport.xMin) / render.viewport.width).coerceIn(0.0, 1.0)
                targetCurve.tMin + frac * (targetCurve.tMax - targetCurve.tMin)
            }
            GraphMode.PARAM -> {
                val frac = ((worldX - render.viewport.xMin) / render.viewport.width).coerceIn(0.0, 1.0)
                targetCurve.tMin + frac * (targetCurve.tMax - targetCurve.tMin)
            }
            else -> hit2d?.x ?: worldX
        }
        val queryY = if (isImplicit) (hit2d?.y ?: worldY) else null
        val snapRadius = if (isImplicit) 0.0 else render.viewport.width * 0.035
        val paramsSnapshot = _paramState.value.params

        traceJob?.cancel()
        traceJob = viewModelScope.launch {
            val res = withContext(evalDispatcher) {
                evaluator.trace2d(
                    Trace2dRequest(
                        expr = spec.expr,
                        mode = spec.mode,
                        exprY = spec.exprY,
                        params = paramsSnapshot,
                        x = queryX,
                        y = queryY,
                        xMin = render.viewport.xMin,
                        xMax = render.viewport.xMax,
                        snapPoints = snapPoints,
                        snapRadius = snapRadius
                    )
                )
            }
            if (res.ok) {
                val enriched = if ((spec.mode == "polar" || spec.mode == "param") &&
                    res.param == null && queryX.isFinite()
                ) {
                    res.copy(param = queryX)
                } else {
                    res
                }
                _renderState.update {
                    it.copy(traceResult = enriched, traceCurveId = targetCurve.id)
                }
            }
        }
    }

    companion object {
        const val ERROR_INVALID_3D_DOMAIN = "INVALID_3D_DOMAIN"
    }
}

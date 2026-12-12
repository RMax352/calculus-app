package com.ahmed.calculus.ui.screens.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.rust.ControlRequest
import com.ahmed.calculus.core.rust.CriticalPoint
import com.ahmed.calculus.core.rust.Eval2dRequest
import com.ahmed.calculus.core.rust.Eval3dRequest
import com.ahmed.calculus.core.rust.RustBridge
import com.ahmed.calculus.core.rust.Trace2dRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GraphViewModel : ViewModel() {

    private var curveSeq = 1
    private val editBuffer = ExprBuffer()

    private val modeCurves = mutableMapOf<GraphMode, List<GraphCurveEntry>>(
        GraphMode.TWO_D to listOf(
            createEntry("sin(x)", colorIndex = 0)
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

    private val evalRequests = Channel<Unit>(Channel.CONFLATED)
    private var traceJob: Job? = null
    private var lastAnimNanos: Long = 0L
    private val paramDirection = mutableMapOf<String, Double>()

    init {
        viewModelScope.launch {
            evalRequests.receiveAsFlow().collect {
                evaluateNow()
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

    fun requestEvaluate() {
        evalRequests.trySend(Unit)
    }

    private suspend fun evaluateNow() {
        val snap = _uiState.value
        _uiState.update { it.copy(isEvaluating = true) }
        when (snap.mode) {
            GraphMode.TWO_D, GraphMode.POLAR, GraphMode.PARAM -> {
                val specs = snap.curves
                    .filter { it.visible }
                    .mapNotNull { GraphExprHelper.toCurveSpec(it, snap.mode) }
                if (specs.isEmpty()) {
                    _uiState.update { it.copy(eval2dResult = null, isEvaluating = false) }
                    return
                }
                val req = Eval2dRequest(
                    exprs = specs,
                    params = snap.params,
                    xMin = snap.viewport.xMin,
                    xMax = snap.viewport.xMax,
                    yMin = snap.viewport.yMin,
                    yMax = snap.viewport.yMax,
                    samples = 360
                )
                val res = withContext(Dispatchers.Default) {
                    RustBridge.eval2d(req)
                }
                _uiState.update { it.copy(eval2dResult = res, isEvaluating = false) }
            }
            GraphMode.THREE_D -> {
                val active = snap.curves.firstOrNull { it.visible && it.exprRaw.isNotBlank() }
                if (active == null) {
                    _uiState.update { it.copy(eval3dResult = null, isEvaluating = false) }
                    return
                }
                val req = Eval3dRequest(
                    expr = GraphExprHelper.normalizeForRust(active.exprRaw),
                    params = snap.params,
                    xMin = -3.0,
                    xMax = 3.0,
                    yMin = -3.0,
                    yMax = 3.0,
                    grid = 32
                )
                val res = withContext(Dispatchers.Default) {
                    RustBridge.eval3d(req)
                }
                _uiState.update { it.copy(eval3dResult = res, isEvaluating = false) }
            }
            GraphMode.BODE -> {
                val req = when (snap.controlSubMode) {
                    ControlSubMode.BODE, ControlSubMode.NYQUIST -> {
                        val num = GraphExprHelper.parseCoeffList(snap.bodeNum).ifEmpty { listOf(1.0) }
                        val den = GraphExprHelper.parseCoeffList(snap.bodeDen).ifEmpty { listOf(1.0, 1.0) }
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
                            xMin = snap.viewport.xMin,
                            xMax = snap.viewport.xMax,
                            yMin = snap.viewport.yMin,
                            yMax = snap.viewport.yMax,
                            params = snap.params
                        )
                    }
                }
                val res = withContext(Dispatchers.Default) {
                    RustBridge.evalControl(req)
                }
                _uiState.update { it.copy(controlResult = res, isEvaluating = false) }
            }
        }
    }

    fun setMode(newMode: GraphMode) {
        val current = _uiState.value
        if (current.mode == newMode) return
        if (current.mode != GraphMode.BODE) {
            modeCurves[current.mode] = current.curves
        }
        val nextCurves = modeCurves[newMode].orEmpty()
        val nextViewport = when (newMode) {
            GraphMode.BODE -> GraphViewport.PhaseDefault
            else -> GraphViewport.Default
        }
        _uiState.update {
            it.copy(
                mode = newMode,
                curves = nextCurves,
                selectedCurveId = nextCurves.firstOrNull()?.id,
                viewport = nextViewport,
                traceMode = false,
                traceResult = null,
                keypadVisible = false,
                playingParam = null
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun setControlSubMode(subMode: ControlSubMode) {
        _uiState.update {
            it.copy(
                controlSubMode = subMode,
                keypadVisible = false,
                viewport = if (subMode == ControlSubMode.PHASE) GraphViewport.PhaseDefault else it.viewport
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun consumeInitialExpression(rawExpr: String) {
        val cleaned = GraphExprHelper.sanitizeIncomingExpr(rawExpr)
        if (cleaned.isBlank()) return

        val cur = _uiState.value
        if (cur.mode != GraphMode.TWO_D) {
            if (cur.mode != GraphMode.BODE) {
                modeCurves[cur.mode] = cur.curves
            }
        }
        val existingTwoD = modeCurves[GraphMode.TWO_D].orEmpty()
        val duplicate = existingTwoD.firstOrNull { it.exprRaw.trim() == cleaned }
        val updatedList = if (duplicate != null) {
            existingTwoD.map { if (it.id == duplicate.id) it.copy(visible = true) else it }
        } else {
            val newEntry = createEntry(cleaned, colorIndex = existingTwoD.size)
            if (existingTwoD.size == 1 && existingTwoD.first().exprRaw == "sin(x)") {
                listOf(newEntry)
            } else {
                existingTwoD + newEntry
            }
        }
        modeCurves[GraphMode.TWO_D] = updatedList
        val targetId = duplicate?.id ?: updatedList.last().id
        _uiState.update {
            it.copy(
                mode = GraphMode.TWO_D,
                curves = updatedList,
                selectedCurveId = targetId,
                viewport = GraphViewport.Default,
                traceMode = false,
                traceResult = null,
                keypadVisible = false
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun togglePanelExpanded() {
        _uiState.update { it.copy(panelExpanded = !it.panelExpanded) }
    }

    fun addNewCurve() {
        val state = _uiState.value
        val defaultExpr = when (state.mode) {
            GraphMode.TWO_D -> "x^2"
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
        _uiState.update {
            it.copy(
                curves = next,
                selectedCurveId = if (it.selectedCurveId == id) next.firstOrNull()?.id else it.selectedCurveId,
                keypadVisible = if (it.selectedCurveId == id) false else it.keypadVisible,
                traceResult = if (it.traceCurveId == id) null else it.traceResult
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun toggleCurveVisible(id: String) {
        updateCurve(id) { it.copy(visible = !it.visible) }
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
                editorPlain = initialRaw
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
        val displayLatex = editBuffer.toLatex(showCursor = false).ifBlank { "\\square" }
        val state = _uiState.value
        val cid = state.selectedCurveId

        when (state.editingField) {
            GraphEditField.EXPR_X -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(exprRaw = rawText, latex = displayLatex) else it
                }
                modeCurves[state.mode] = next
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText) }
            }
            GraphEditField.EXPR_Y -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(exprYRaw = rawText) else it
                }
                modeCurves[state.mode] = next
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText) }
            }
            GraphEditField.INTEGRAL_A -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(integralA = rawText) else it
                }
                modeCurves[state.mode] = next
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText) }
            }
            GraphEditField.INTEGRAL_B -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(integralB = rawText) else it
                }
                modeCurves[state.mode] = next
                _uiState.update { it.copy(curves = next, editorLatex = cursorLatex, editorPlain = rawText) }
            }
            GraphEditField.BODE_NUM -> {
                _uiState.update { it.copy(bodeNum = rawText, editorLatex = cursorLatex, editorPlain = rawText) }
            }
            GraphEditField.BODE_DEN -> {
                _uiState.update { it.copy(bodeDen = rawText, editorLatex = cursorLatex, editorPlain = rawText) }
            }
            GraphEditField.PHASE_DX -> {
                _uiState.update { it.copy(phaseDx = rawText, editorLatex = cursorLatex, editorPlain = rawText) }
            }
            GraphEditField.PHASE_DY -> {
                _uiState.update { it.copy(phaseDy = rawText, editorLatex = cursorLatex, editorPlain = rawText) }
            }
        }
        syncParamsFromState()
        requestEvaluate()
    }

    private fun syncParamsFromState() {
        val state = _uiState.value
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
        for (name in names) {
            nextParams[name] = state.params[name] ?: 1.0
        }
        val nextPlaying = if (state.playingParam in nextParams) state.playingParam else null
        _uiState.update { it.copy(params = nextParams, playingParam = nextPlaying) }
    }

    fun updateParam(name: String, value: Double) {
        val clamped = value.coerceIn(-5.0, 5.0)
        _uiState.update { state ->
            val updated = state.params.toMutableMap()
            updated[name] = clamped
            state.copy(params = updated)
        }
        requestEvaluate()
    }

    fun togglePlayParam(name: String) {
        lastAnimNanos = 0L
        _uiState.update { state ->
            val next = if (state.playingParam == name) null else name
            state.copy(playingParam = next)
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
        val curVal = _uiState.value.params[name] ?: 1.0
        var dir = paramDirection[name] ?: 1.0
        var nextVal = curVal + dir * 2.2 * dt
        if (nextVal >= 5.0) {
            nextVal = 5.0
            dir = -1.0
        } else if (nextVal <= -5.0) {
            nextVal = -5.0
            dir = 1.0
        }
        paramDirection[name] = dir
        updateParam(name, nextVal)
    }

    // -------------------------------------------------------------------------
    // Viewport, 3D Orbit & Trace
    // -------------------------------------------------------------------------

    fun zoomAtWorld(worldX: Double, worldY: Double, zoomFactor: Double) {
        _uiState.update { state ->
            state.copy(viewport = state.viewport.zoomAt(worldX, worldY, zoomFactor))
        }
        requestEvaluate()
    }

    fun zoomCenter(zoomFactor: Double) {
        val state = _uiState.value
        if (state.mode == GraphMode.THREE_D) {
            _uiState.update {
                it.copy(zoom3d = (it.zoom3d * zoomFactor.toFloat()).coerceIn(0.4f, 3.0f))
            }
            return
        }
        _uiState.update { it.copy(viewport = it.viewport.zoomCenter(zoomFactor)) }
        requestEvaluate()
    }

    fun panWorld(dxWorld: Double, dyWorld: Double) {
        _uiState.update { it.copy(viewport = it.viewport.panByWorld(dxWorld, dyWorld)) }
        requestEvaluate()
    }

    fun resetViewport() {
        val state = _uiState.value
        if (state.mode == GraphMode.THREE_D) {
            _uiState.update { it.copy(yawRad = 0.65f, pitchRad = 0.48f, zoom3d = 1.0f) }
            return
        }
        val def = if (state.mode == GraphMode.BODE) GraphViewport.PhaseDefault else GraphViewport.Default
        _uiState.update { it.copy(viewport = def) }
        requestEvaluate()
    }

    fun orbit3d(dYaw: Float, dPitch: Float, zoomFactor: Float = 1f) {
        _uiState.update { state ->
            state.copy(
                yawRad = state.yawRad + dYaw,
                pitchRad = (state.pitchRad + dPitch).coerceIn(-1.45f, 1.45f),
                zoom3d = (state.zoom3d * zoomFactor).coerceIn(0.4f, 3.0f)
            )
        }
    }

    fun toggleTraceMode() {
        _uiState.update { state ->
            val next = !state.traceMode
            state.copy(
                traceMode = next,
                traceResult = if (!next) null else state.traceResult
            )
        }
    }

    fun traceAtWorldX(worldX: Double) {
        val state = _uiState.value
        if (state.mode !in setOf(GraphMode.TWO_D, GraphMode.POLAR, GraphMode.PARAM)) return
        val targetCurve = state.curves.firstOrNull { it.id == state.selectedCurveId && it.visible }
            ?: state.curves.firstOrNull { it.visible }
            ?: return
        val spec = GraphExprHelper.toCurveSpec(targetCurve, state.mode) ?: return
        if (spec.mode == "implicit") return

        val evalData = state.eval2dResult
        val snapPoints = buildList {
            evalData?.curves?.firstOrNull { it.id == targetCurve.id }?.criticalPoints?.let { addAll(it) }
            evalData?.intersections?.forEach { inter ->
                add(CriticalPoint(kind = "intersection", x = inter.x, y = inter.y))
            }
        }
        val queryX = when (state.mode) {
            GraphMode.POLAR -> {
                val frac = ((worldX - state.viewport.xMin) / state.viewport.width).coerceIn(0.0, 1.0)
                targetCurve.tMin + frac * (targetCurve.tMax - targetCurve.tMin)
            }
            GraphMode.PARAM -> {
                val frac = ((worldX - state.viewport.xMin) / state.viewport.width).coerceIn(0.0, 1.0)
                targetCurve.tMin + frac * (targetCurve.tMax - targetCurve.tMin)
            }
            else -> worldX
        }
        val snapRadius = state.viewport.width * 0.035

        traceJob?.cancel()
        traceJob = viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                RustBridge.trace2d(
                    Trace2dRequest(
                        expr = spec.expr,
                        mode = spec.mode,
                        exprY = spec.exprY,
                        params = state.params,
                        x = queryX,
                        xMin = state.viewport.xMin,
                        xMax = state.viewport.xMax,
                        snapPoints = snapPoints,
                        snapRadius = snapRadius
                    )
                )
            }
            if (res.ok) {
                _uiState.update {
                    it.copy(traceResult = res, traceCurveId = targetCurve.id)
                }
            }
        }
    }
}

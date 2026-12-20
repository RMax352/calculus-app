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
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.floor

class GraphViewModel : ViewModel() {

    private var curveSeq = 1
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

    private val evalRequests = Channel<Unit>(Channel.CONFLATED)
    private var traceJob: Job? = null
    private var tableJob: Job? = null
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
            GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM -> {
                val specs = snap.curves
                    .filter { it.visible }
                    .mapNotNull { GraphExprHelper.toCurveSpec(it, snap.mode) }
                if (specs.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            eval2dResult = null,
                            inspectedPoint = null,
                            isEvaluating = false
                        )
                    }
                    return
                }
                val req = Eval2dRequest(
                    exprs = specs,
                    params = snap.params,
                    xMin = snap.viewport.xMin,
                    xMax = snap.viewport.xMax,
                    yMin = snap.viewport.yMin,
                    yMax = snap.viewport.yMax,
                    samples = if (snap.mode == GraphMode.IMPLICIT) 560 else 360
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
        val baseViewport = when (newMode) {
            GraphMode.BODE -> GraphViewport.PhaseDefault
            else -> GraphViewport.Default
        }
        _uiState.update {
            it.copy(
                mode = newMode,
                curves = nextCurves,
                selectedCurveId = nextCurves.firstOrNull()?.id,
                viewport = baseViewport.fitAspect(it.canvasWidthPx, it.canvasHeightPx),
                traceMode = false,
                traceResult = null,
                inspectedPoint = null,
                keypadVisible = false,
                showTableSheet = false,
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
                inspectedPoint = null,
                keypadVisible = false,
                viewport = if (subMode == ControlSubMode.PHASE) {
                    GraphViewport.PhaseDefault.fitAspect(it.canvasWidthPx, it.canvasHeightPx)
                } else {
                    it.viewport
                }
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    fun consumeInitialExpression(rawExpr: String) {
        val cleaned = GraphExprHelper.sanitizeIncomingExpr(rawExpr)
        if (cleaned.isBlank()) return

        val isImplicitEq = cleaned.contains('=') &&
            GraphExprHelper.containsVarY(cleaned) &&
            !cleaned.matches(Regex("^\\s*y\\s*=.*", RegexOption.IGNORE_CASE))
        val targetMode = if (isImplicitEq) GraphMode.IMPLICIT else GraphMode.TWO_D

        val cur = _uiState.value
        if (cur.mode != targetMode) {
            if (cur.mode != GraphMode.BODE) {
                modeCurves[cur.mode] = cur.curves
            }
        }
        val existingList = modeCurves[targetMode].orEmpty()
        val duplicate = existingList.firstOrNull { it.exprRaw.trim() == cleaned }
        val defaultSeed = if (targetMode == GraphMode.IMPLICIT) "x^2 + y^2 = 9" else "sin(x)"
        val updatedList = if (duplicate != null) {
            existingList.map { if (it.id == duplicate.id) it.copy(visible = true) else it }
        } else {
            val newEntry = createEntry(cleaned, colorIndex = existingList.size)
            if (existingList.size == 1 && existingList.first().exprRaw == defaultSeed) {
                listOf(newEntry)
            } else {
                existingList + newEntry
            }
        }
        modeCurves[targetMode] = updatedList
        val targetId = duplicate?.id ?: updatedList.last().id
        _uiState.update {
            it.copy(
                mode = targetMode,
                curves = updatedList,
                selectedCurveId = targetId,
                viewport = GraphViewport.Default.fitAspect(it.canvasWidthPx, it.canvasHeightPx),
                traceMode = false,
                traceResult = null,
                inspectedPoint = null,
                keypadVisible = false,
                showTableSheet = false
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
        _uiState.update {
            it.copy(
                curves = next,
                selectedCurveId = if (it.selectedCurveId == id) next.firstOrNull()?.id else it.selectedCurveId,
                keypadVisible = if (it.selectedCurveId == id) false else it.keypadVisible,
                traceResult = if (it.traceCurveId == id) null else it.traceResult,
                inspectedPoint = if (it.inspectedPoint?.curveIds?.contains(id) == true) null else it.inspectedPoint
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
        _uiState.update {
            it.copy(
                curves = next,
                inspectedPoint = if (nowHidden && it.inspectedPoint?.curveIds?.contains(id) == true) {
                    null
                } else {
                    it.inspectedPoint
                }
            )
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
                _uiState.update {
                    it.copy(
                        curves = next,
                        inspectedPoint = if (it.inspectedPoint?.curveIds?.contains(cid) == true) null else it.inspectedPoint,
                        editorLatex = cursorLatex,
                        editorPlain = rawText
                    )
                }
            }
            GraphEditField.EXPR_Y -> if (cid != null) {
                val next = state.curves.map {
                    if (it.id == cid) it.copy(exprYRaw = rawText) else it
                }
                modeCurves[state.mode] = next
                _uiState.update {
                    it.copy(
                        curves = next,
                        inspectedPoint = if (it.inspectedPoint?.curveIds?.contains(cid) == true) null else it.inspectedPoint,
                        editorLatex = cursorLatex,
                        editorPlain = rawText
                    )
                }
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
        val nextConfigs = LinkedHashMap<String, ParamConfig>()
        for (name in names) {
            val config = state.paramConfigs[name] ?: ParamConfig(
                value = state.params[name] ?: ParamConfig.DEFAULT_VALUE
            )
            nextConfigs[name] = config
            nextParams[name] = config.value
        }
        val nextPlaying = if (state.playingParam in nextParams) state.playingParam else null
        _uiState.update {
            it.copy(
                params = nextParams,
                paramConfigs = nextConfigs,
                playingParam = nextPlaying
            )
        }
    }

    fun updateParam(name: String, value: Double, snapToStep: Boolean = true) {
        _uiState.update { state ->
            val currentCfg = state.paramConfigs[name] ?: ParamConfig(
                value = state.params[name] ?: ParamConfig.DEFAULT_VALUE
            )
            val nextVal = if (snapToStep) {
                currentCfg.snapAndClamp(value)
            } else {
                currentCfg.clamp(value)
            }
            val updatedCfg = currentCfg.copy(value = nextVal)
            val updatedParams = LinkedHashMap(state.params).apply { put(name, nextVal) }
            val updatedConfigs = LinkedHashMap(state.paramConfigs).apply { put(name, updatedCfg) }
            state.copy(
                params = updatedParams,
                paramConfigs = updatedConfigs,
                inspectedPoint = null
            )
        }
        requestEvaluate()
    }

    fun updateParamConfig(
        name: String,
        min: Double,
        max: Double,
        step: Double,
        value: Double? = null
    ): Boolean {
        val snap = _uiState.value
        val currentCfg = snap.paramConfigs[name] ?: ParamConfig(
            value = snap.params[name] ?: ParamConfig.DEFAULT_VALUE
        )
        val validation = ParamConfig.validate(
            min = min,
            max = max,
            step = step,
            value = value ?: currentCfg.value
        )
        if (validation !is ParamBoundsValidation.Valid) return false
        val nextCfg = validation.config
        _uiState.update { state ->
            val updatedParams = LinkedHashMap(state.params).apply { put(name, nextCfg.value) }
            val updatedConfigs = LinkedHashMap(state.paramConfigs).apply { put(name, nextCfg) }
            state.copy(
                params = updatedParams,
                paramConfigs = updatedConfigs,
                inspectedPoint = null
            )
        }
        requestEvaluate()
        return true
    }

    fun togglePlayParam(name: String) {
        lastAnimNanos = 0L
        _uiState.update { state ->
            val next = if (state.playingParam == name) null else name
            state.copy(playingParam = next)
        }
    }

    fun stepParamAnimation(frameTimeNanos: Long) {
        val snap = _uiState.value
        val name = snap.playingParam ?: return
        if (lastAnimNanos == 0L) {
            lastAnimNanos = frameTimeNanos
            return
        }
        val dt = ((frameTimeNanos - lastAnimNanos) / 1_000_000_000.0).coerceIn(0.0, 0.05)
        lastAnimNanos = frameTimeNanos
        val cfg = snap.paramConfigs[name] ?: ParamConfig(
            value = snap.params[name] ?: ParamConfig.DEFAULT_VALUE
        )
        val curDir = paramDirection[name] ?: 1.0
        val (nextVal, nextDir) = cfg.stepBounce(curDir, dt)
        paramDirection[name] = nextDir
        updateParam(name, nextVal, snapToStep = false)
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
        _uiState.update {
            it.copy(
                curves = nextList,
                selectedCurveId = finalId,
                inspectedPoint = null,
                editorLatex = if (it.keypadVisible && it.editingField == GraphEditField.EXPR_X) {
                    editBuffer.toLatex(showCursor = true)
                } else {
                    it.editorLatex
                },
                editorPlain = if (it.keypadVisible && it.editingField == GraphEditField.EXPR_X) {
                    expr
                } else {
                    it.editorPlain
                }
            )
        }
        syncParamsFromState()
        requestEvaluate()
    }

    // -------------------------------------------------------------------------
    // Table of Values (x | f(x), theta | r(theta), t | x(t) | y(t))
    // -------------------------------------------------------------------------

    fun openTableSheet() {
        val state = _uiState.value
        if (state.mode !in setOf(GraphMode.TWO_D, GraphMode.POLAR, GraphMode.PARAM)) return
        _uiState.update { it.copy(showTableSheet = true, keypadVisible = false) }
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
        if (state.mode !in setOf(GraphMode.TWO_D, GraphMode.POLAR, GraphMode.PARAM)) return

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
        val paramsSnapshot = state.params
        val modeSnapshot = state.mode

        tableJob?.cancel()
        _uiState.update { it.copy(isTableEvaluating = true) }
        tableJob = viewModelScope.launch {
            val rows = withContext(Dispatchers.Default) {
                val startBd = BigDecimal.valueOf(startVal)
                val stepBd = BigDecimal.valueOf(stepVal)
                List(rowCount) { rowIdx ->
                    val rawP = startBd.add(stepBd.multiply(BigDecimal.valueOf(rowIdx.toLong()))).toDouble()
                    val pVal = if (abs(rawP) < 1e-12) 0.0 else rawP
                    val cells = ArrayList<String>(columns.size)
                    for ((_, _, spec) in activeSpecs) {
                        when (modeSnapshot) {
                            GraphMode.TWO_D -> {
                                val tr = RustBridge.trace2d(
                                    Trace2dRequest(
                                        expr = spec.expr,
                                        mode = "cart",
                                        params = paramsSnapshot,
                                        x = pVal,
                                        xMin = startVal,
                                        xMax = endVal.coerceAtLeast(startVal + 1e-6),
                                        snapPoints = emptyList(),
                                        snapRadius = 0.0
                                    )
                                )
                                cells.add(
                                    if (tr.ok && tr.y.isFinite()) GraphExprHelper.formatTableValue(tr.y) else "—"
                                )
                            }
                            GraphMode.POLAR -> {
                                val evalParams = HashMap(paramsSnapshot).apply {
                                    put("theta", pVal)
                                    put("t", pVal)
                                    put("x", pVal)
                                }
                                val sc = RustBridge.evalScalarWithParams(
                                    expr = spec.expr,
                                    params = evalParams
                                )
                                cells.add(
                                    if (sc.ok && sc.value != null && sc.value.isFinite()) {
                                        GraphExprHelper.formatTableValue(sc.value)
                                    } else {
                                        "—"
                                    }
                                )
                            }
                            GraphMode.PARAM -> {
                                val tr = RustBridge.trace2d(
                                    Trace2dRequest(
                                        expr = spec.expr,
                                        mode = "param",
                                        exprY = spec.exprY,
                                        params = paramsSnapshot,
                                        x = pVal,
                                        xMin = startVal,
                                        xMax = endVal.coerceAtLeast(startVal + 1e-6),
                                        snapPoints = emptyList(),
                                        snapRadius = 0.0
                                    )
                                )
                                cells.add(
                                    if (tr.ok && tr.x.isFinite()) GraphExprHelper.formatTableValue(tr.x) else "—"
                                )
                                cells.add(
                                    if (tr.ok && tr.y.isFinite()) GraphExprHelper.formatTableValue(tr.y) else "—"
                                )
                            }
                            else -> Unit
                        }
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
        if (state.mode !in setOf(GraphMode.TWO_D, GraphMode.POLAR, GraphMode.PARAM)) return
        val targetCurve = state.curves.firstOrNull { it.id == state.selectedCurveId && it.visible }
            ?: state.curves.firstOrNull { it.visible }
            ?: return
        val spec = GraphExprHelper.toCurveSpec(targetCurve, state.mode) ?: return
        if (spec.mode == "implicit") return

        _uiState.update {
            it.copy(showTableSheet = false, traceMode = true, inspectedPoint = null)
        }

        traceJob?.cancel()
        traceJob = viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                RustBridge.trace2d(
                    Trace2dRequest(
                        expr = spec.expr,
                        mode = spec.mode,
                        exprY = spec.exprY,
                        params = state.params,
                        x = paramValue,
                        xMin = state.viewport.xMin,
                        xMax = state.viewport.xMax,
                        snapPoints = emptyList(),
                        snapRadius = 0.0
                    )
                )
            }
            if (res.ok) {
                var didPan = false
                _uiState.update { cur ->
                    val vp = cur.viewport
                    val outX = res.x.isFinite() && (res.x < vp.xMin || res.x > vp.xMax)
                    val outY = res.y.isFinite() && (res.y < vp.yMin || res.y > vp.yMax)
                    val nextVp = if (outX || outY) {
                        didPan = true
                        vp.panByWorld(
                            dx = if (res.x.isFinite()) res.x - vp.centerX else 0.0,
                            dy = if (res.y.isFinite()) res.y - vp.centerY else 0.0
                        )
                    } else {
                        vp
                    }
                    cur.copy(
                        viewport = nextVp,
                        traceMode = true,
                        traceResult = res,
                        traceCurveId = targetCurve.id
                    )
                }
                if (didPan) {
                    requestEvaluate()
                }
            }
        }
    }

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

    fun onCanvasSizeChanged(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        var changed = false
        _uiState.update { state ->
            val hadSize = state.canvasWidthPx > 0 && state.canvasHeightPx > 0
            if (hadSize &&
                abs(state.canvasWidthPx - widthPx) < 2 &&
                abs(state.canvasHeightPx - heightPx) < 2
            ) {
                return@update state
            }
            changed = true
            state.copy(
                canvasWidthPx = widthPx,
                canvasHeightPx = heightPx,
                viewport = state.viewport.fitAspect(widthPx, heightPx)
            )
        }
        if (changed) {
            requestEvaluate()
        }
    }

    fun resetViewport() {
        val state = _uiState.value
        if (state.mode == GraphMode.THREE_D) {
            _uiState.update { it.copy(yawRad = 0.65f, pitchRad = 0.48f, zoom3d = 1.0f, inspectedPoint = null) }
            return
        }
        val def = if (state.mode == GraphMode.BODE) GraphViewport.PhaseDefault else GraphViewport.Default
        _uiState.update {
            it.copy(
                viewport = def.fitAspect(it.canvasWidthPx, it.canvasHeightPx),
                inspectedPoint = null
            )
        }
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

    fun inspectPointAtScreen(
        screenX: Float,
        screenY: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        hitRadiusPx: Float
    ) {
        val state = _uiState.value
        if (state.traceMode ||
            state.mode !in setOf(GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM)
        ) {
            if (state.inspectedPoint != null) {
                _uiState.update { it.copy(inspectedPoint = null) }
            }
            return
        }
        val hit = GraphHitTest.findNearestPoint2d(
            tapX = screenX,
            tapY = screenY,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            viewport = state.viewport,
            curves = state.curves,
            eval2dResult = state.eval2dResult,
            hitRadiusPx = hitRadiusPx
        )
        _uiState.update { it.copy(inspectedPoint = hit) }
    }

    fun clearInspectedPoint() {
        if (_uiState.value.inspectedPoint != null) {
            _uiState.update { it.copy(inspectedPoint = null) }
        }
    }

    fun toggleTraceMode() {
        _uiState.update { state ->
            val next = !state.traceMode
            state.copy(
                traceMode = next,
                traceResult = if (!next) null else state.traceResult,
                inspectedPoint = if (next) null else state.inspectedPoint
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
        if (state.mode !in setOf(GraphMode.TWO_D, GraphMode.POLAR, GraphMode.PARAM)) return

        val hit2d = GraphHitTest.findNearestPoint2d(
            tapX = screenX,
            tapY = screenY,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            viewport = state.viewport,
            curves = state.curves,
            eval2dResult = state.eval2dResult,
            hitRadiusPx = hitRadiusPx
        )
        val worldX = GraphHitTest.screenXToWorld(screenX, canvasWidthPx, state.viewport)
        traceInternal(state = state, worldX = worldX, hit2d = hit2d)
    }

    fun traceAtWorldX(worldX: Double) {
        val state = _uiState.value
        if (state.mode !in setOf(GraphMode.TWO_D, GraphMode.POLAR, GraphMode.PARAM)) return
        traceInternal(state = state, worldX = worldX, hit2d = null)
    }

    private fun traceInternal(
        state: GraphUiState,
        worldX: Double,
        hit2d: InspectedGraphPoint?
    ) {
        val targetCurve = GraphHitTest.resolveTraceCurve(
            hit = hit2d,
            curves = state.curves,
            selectedCurveId = state.selectedCurveId
        ) ?: return
        val spec = GraphExprHelper.toCurveSpec(targetCurve, state.mode) ?: return
        if (spec.mode == "implicit") return

        val snapPoints = if (hit2d != null) {
            listOf(CriticalPoint(kind = hit2d.kind, x = hit2d.x, y = hit2d.y))
        } else {
            val evalData = state.eval2dResult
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
                val frac = ((worldX - state.viewport.xMin) / state.viewport.width).coerceIn(0.0, 1.0)
                targetCurve.tMin + frac * (targetCurve.tMax - targetCurve.tMin)
            }
            GraphMode.PARAM -> {
                val frac = ((worldX - state.viewport.xMin) / state.viewport.width).coerceIn(0.0, 1.0)
                targetCurve.tMin + frac * (targetCurve.tMax - targetCurve.tMin)
            }
            else -> hit2d?.x ?: worldX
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

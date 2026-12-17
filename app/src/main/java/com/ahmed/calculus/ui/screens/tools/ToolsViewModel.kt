package com.ahmed.calculus.ui.screens.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ActiveEditorField {
    data object AnalyzeExpr : ActiveEditorField
    data object SeriesExpr : ActiveEditorField
    data object SeriesParam : ActiveEditorField
    data object TanAreaF : ActiveEditorField
    data object TanAreaSecond : ActiveEditorField
    data object TanAreaXMin : ActiveEditorField
    data object TanAreaXMax : ActiveEditorField
    data object MultiIntegrand : ActiveEditorField
    data class MultiBoundField(val index: Int, val isUpper: Boolean) : ActiveEditorField
    data object VecScalar : ActiveEditorField
    data object VecFx : ActiveEditorField
    data object VecFy : ActiveEditorField
    data object VecFz : ActiveEditorField
    data class Vec3dComp(val isSecondVector: Boolean, val axis: Int) : ActiveEditorField
    data class MatrixCell(val row: Int, val col: Int) : ActiveEditorField
    data class MatrixRhsCell(val row: Int) : ActiveEditorField
    data object BeamSpan : ActiveEditorField
    data class BeamLoadField(val index: Int, val part: Int) : ActiveEditorField // 0=mag, 1=posOrStart, 2=endPos
    data class ForceField(val index: Int, val isAngle: Boolean) : ActiveEditorField
    data class SuvatField(val symbol: String) : ActiveEditorField // s, u, v, a, t
    data class ProjectileField(val key: String) : ActiveEditorField // v0, angle, h0, g
    data object OdeExpr : ActiveEditorField
    data object ComplexExpr : ActiveEditorField
    data object PracticeAnswer : ActiveEditorField
}

data class ToolsUiState(
    val selectedTool: ToolId? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val result: SympyResult? = null,
    val resultLang: String? = null,
    val keypadVisible: Boolean = false,
    val activeField: ActiveEditorField? = null,
    val activeEditorLatex: String = "",

    // 1. FUNC_ANALYZE
    val analyzeExpr: String = "x^3 - 3*x",

    // 2. TAYLOR_FOURIER
    val seriesMode: SeriesMode = SeriesMode.TAYLOR,
    val seriesExpr: String = "sin(x)",
    val seriesParam: String = "0",
    val seriesOrder: Int = 5,

    // 3. TANGENT_AREA
    val tanAreaMode: TangentAreaMode = TangentAreaMode.TANGENT,
    val tanAreaF: String = "x^2 + 1",
    val tanAreaSecond: String = "2",
    val tanAreaXMin: String = "0",
    val tanAreaXMax: String = "1",
    val tanAreaAutoBounds: Boolean = false,

    // 4. MULTI_INTEGRAL
    val multiIntegrand: String = "x*y",
    val multiCoord: MultiCoord = MultiCoord.CART,
    val multiBounds: List<MultiBound> = listOf(
        MultiBound("y", "0", "x"),
        MultiBound("x", "0", "1")
    ),

    // 5. VECTOR_CALC
    val vectorCalcOp: VectorCalcOp = VectorCalcOp.GRAD,
    val vectorCalc3d: Boolean = true,
    val vecScalarExpr: String = "x^2*y + y*z^2",
    val vecFx: String = "x^2*y",
    val vecFy: String = "y^2*z",
    val vecFz: String = "z^2*x",

    // 6. VECTORS_3D
    val vec3dOp: Vector3dOp = Vector3dOp.DOT,
    val uX: String = "1",
    val uY: String = "2",
    val uZ: String = "3",
    val vX: String = "4",
    val vY: String = "-1",
    val vZ: String = "2",

    // 7. MATRIX
    val matrixRows: Int = 2,
    val matrixCols: Int = 2,
    val matrixGrid: List<List<String>> = listOf(
        listOf("1", "2"),
        listOf("3", "4")
    ),
    val matrixRhs: List<String> = listOf("5", "7"),
    val selectedMatrixOp: String = "det",

    // 8. BEAM
    val beamSpanL: String = ToolsCatalog.beamPresets[2].spanL,
    val beamLoads: List<BeamLoad> = ToolsCatalog.beamPresets[2].loads,

    // 9. FORCES
    val forceRows: List<ForceRow> = ToolsCatalog.forcesPresets[0].rows,

    // 10. KINEMATICS
    val kinematicsMode: KinematicsMode = KinematicsMode.SUVAT,
    val suvatS: String = "",
    val suvatU: String = "0",
    val suvatV: String = "",
    val suvatA: String = "9.81",
    val suvatT: String = "3",
    val projV0: String = "25",
    val projAngle: String = "45",
    val projH0: String = "0",
    val projG: String = "9.81",

    // 11. ODE_TRANSFORMS
    val odeOp: String = "ode",
    val odeExpr: String = "y' + 2*y = e^(-x)",

    // 12. COMPLEX_PHASOR
    val complexExpr: String = "(3 + 4*i)/(1 - 2*i)",

    // 13. STATS
    val statsValues: List<String> = listOf("12", "15", "18", "22", "22", "25", "30"),
    val statsEntryBuffer: String = "",

    // 14. UNITS
    val unitCategory: UnitCategory = UnitCategory.PRESSURE,
    val unitValue: String = "10",
    val unitFrom: String = "MPa",
    val unitTo: String = "psi",
    val unitCustomExpr: String = "",

    // 15. PRACTICE
    val practiceTopic: String = "diff",
    val practiceLevel: Int = 2,
    val practiceProblemText: String = "",
    val practiceProblemLang: String? = null,
    val practiceProblemExpr: String = "",
    val practiceActiveTopic: String = "diff",
    val practiceUserAnswer: String = "",
    val practiceCheckResult: SympyResult? = null,
    val practiceCheckLang: String? = null
)

class ToolsViewModel : ViewModel() {

    private data class CachedToolResult(
        val result: SympyResult,
        val lang: String
    )

    private val editBuffer = ExprBuffer()
    private val toolResults = mutableMapOf<ToolId, CachedToolResult>()

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    // -------------------------------------------------------------------------
    // Hub Navigation & Search
    // -------------------------------------------------------------------------

    fun selectTool(tool: ToolId?) {
        val cached = if (tool != null) toolResults[tool] else null
        _uiState.update {
            it.copy(
                selectedTool = tool,
                result = cached?.result,
                resultLang = cached?.lang,
                keypadVisible = false,
                activeField = null
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    // -------------------------------------------------------------------------
    // Shared MathKeypad Editor Binding
    // -------------------------------------------------------------------------

    fun hideKeypad() {
        _uiState.update {
            it.copy(
                keypadVisible = false,
                activeField = null
            )
        }
    }

    fun openFieldEditor(field: ActiveEditorField, initialValue: String) {
        editBuffer.setExpression(initialValue)
        _uiState.update {
            it.copy(
                keypadVisible = true,
                activeField = field,
                activeEditorLatex = editBuffer.toLatex(showCursor = true)
            )
        }
    }

    fun onInsertToken(token: MathKeyToken) {
        editBuffer.insertToken(token)
        syncEditorToActiveField()
    }

    fun onBackspace() {
        editBuffer.backspace()
        syncEditorToActiveField()
    }

    fun onClearEditor() {
        editBuffer.clear()
        syncEditorToActiveField()
    }

    fun onInsertPrime() {
        editBuffer.insertToken(MathKeyToken.Operator(OpKind.PRIME))
        syncEditorToActiveField()
    }

    fun onKeypadSubmit(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        when (val field = state.activeField) {
            is ActiveEditorField.MatrixCell -> {
                val nextC = (field.col + 1) % state.matrixCols
                val nextR = if (nextC == 0) (field.row + 1) % state.matrixRows else field.row
                if (field.row == state.matrixRows - 1 && field.col == state.matrixCols - 1) {
                    if (state.selectedMatrixOp == "solve") {
                        openFieldEditor(ActiveEditorField.MatrixRhsCell(0), state.matrixRhs.getOrElse(0) { "0" })
                    } else {
                        hideKeypad()
                        computeCurrentTool(sympyBridge, lang)
                    }
                } else {
                    val v = state.matrixGrid.getOrNull(nextR)?.getOrNull(nextC) ?: "0"
                    openFieldEditor(ActiveEditorField.MatrixCell(nextR, nextC), v)
                }
            }
            is ActiveEditorField.MatrixRhsCell -> {
                if (field.row + 1 < state.matrixRows) {
                    val nr = field.row + 1
                    openFieldEditor(ActiveEditorField.MatrixRhsCell(nr), state.matrixRhs.getOrElse(nr) { "0" })
                } else {
                    hideKeypad()
                    computeCurrentTool(sympyBridge, lang)
                }
            }
            else -> {
                hideKeypad()
                computeCurrentTool(sympyBridge, lang)
            }
        }
    }

    private fun syncEditorToActiveField() {
        val text = (editBuffer.toRustExpr() ?: editBuffer.toSympyCmd())
            .replace(", ", ",")
        val tex = editBuffer.toLatex(showCursor = true)
        val field = _uiState.value.activeField ?: return

        _uiState.update { s ->
            when (field) {
                ActiveEditorField.AnalyzeExpr -> s.copy(analyzeExpr = text, activeEditorLatex = tex)
                ActiveEditorField.SeriesExpr -> s.copy(seriesExpr = text, activeEditorLatex = tex)
                ActiveEditorField.SeriesParam -> s.copy(seriesParam = text, activeEditorLatex = tex)
                ActiveEditorField.TanAreaF -> s.copy(tanAreaF = text, activeEditorLatex = tex)
                ActiveEditorField.TanAreaSecond -> s.copy(tanAreaSecond = text, activeEditorLatex = tex)
                ActiveEditorField.TanAreaXMin -> s.copy(tanAreaXMin = text, activeEditorLatex = tex)
                ActiveEditorField.TanAreaXMax -> s.copy(tanAreaXMax = text, activeEditorLatex = tex)
                ActiveEditorField.MultiIntegrand -> s.copy(multiIntegrand = text, activeEditorLatex = tex)
                is ActiveEditorField.MultiBoundField -> {
                    val updated = s.multiBounds.mapIndexed { idx, b ->
                        if (idx == field.index) {
                            if (field.isUpper) b.copy(hi = text) else b.copy(lo = text)
                        } else b
                    }
                    s.copy(multiBounds = updated, activeEditorLatex = tex)
                }
                ActiveEditorField.VecScalar -> s.copy(vecScalarExpr = text, activeEditorLatex = tex)
                ActiveEditorField.VecFx -> s.copy(vecFx = text, activeEditorLatex = tex)
                ActiveEditorField.VecFy -> s.copy(vecFy = text, activeEditorLatex = tex)
                ActiveEditorField.VecFz -> s.copy(vecFz = text, activeEditorLatex = tex)
                is ActiveEditorField.Vec3dComp -> {
                    if (!field.isSecondVector) {
                        when (field.axis) {
                            0 -> s.copy(uX = text, activeEditorLatex = tex)
                            1 -> s.copy(uY = text, activeEditorLatex = tex)
                            else -> s.copy(uZ = text, activeEditorLatex = tex)
                        }
                    } else {
                        when (field.axis) {
                            0 -> s.copy(vX = text, activeEditorLatex = tex)
                            1 -> s.copy(vY = text, activeEditorLatex = tex)
                            else -> s.copy(vZ = text, activeEditorLatex = tex)
                        }
                    }
                }
                is ActiveEditorField.MatrixCell -> {
                    val updated = s.matrixGrid.mapIndexed { ri, row ->
                        if (ri == field.row) {
                            row.mapIndexed { ci, cell -> if (ci == field.col) text else cell }
                        } else row
                    }
                    s.copy(matrixGrid = updated, activeEditorLatex = tex)
                }
                is ActiveEditorField.MatrixRhsCell -> {
                    val updated = s.matrixRhs.mapIndexed { ri, v ->
                        if (ri == field.row) text else v
                    }
                    s.copy(matrixRhs = updated, activeEditorLatex = tex)
                }
                ActiveEditorField.BeamSpan -> s.copy(beamSpanL = text, activeEditorLatex = tex)
                is ActiveEditorField.BeamLoadField -> {
                    val updated = s.beamLoads.mapIndexed { idx, ld ->
                        if (idx == field.index) {
                            when (field.part) {
                                0 -> ld.copy(magnitude = text)
                                1 -> ld.copy(posOrStart = text)
                                else -> ld.copy(endPos = text)
                            }
                        } else ld
                    }
                    s.copy(beamLoads = updated, activeEditorLatex = tex)
                }
                is ActiveEditorField.ForceField -> {
                    val updated = s.forceRows.mapIndexed { idx, row ->
                        if (idx == field.index) {
                            if (field.isAngle) row.copy(angleDeg = text) else row.copy(magnitude = text)
                        } else row
                    }
                    s.copy(forceRows = updated, activeEditorLatex = tex)
                }
                is ActiveEditorField.SuvatField -> when (field.symbol) {
                    "s" -> s.copy(suvatS = text, activeEditorLatex = tex)
                    "u" -> s.copy(suvatU = text, activeEditorLatex = tex)
                    "v" -> s.copy(suvatV = text, activeEditorLatex = tex)
                    "a" -> s.copy(suvatA = text, activeEditorLatex = tex)
                    else -> s.copy(suvatT = text, activeEditorLatex = tex)
                }
                is ActiveEditorField.ProjectileField -> when (field.key) {
                    "v0" -> s.copy(projV0 = text, activeEditorLatex = tex)
                    "angle" -> s.copy(projAngle = text, activeEditorLatex = tex)
                    "h0" -> s.copy(projH0 = text, activeEditorLatex = tex)
                    else -> s.copy(projG = text, activeEditorLatex = tex)
                }
                ActiveEditorField.OdeExpr -> s.copy(odeExpr = text, activeEditorLatex = tex)
                ActiveEditorField.ComplexExpr -> s.copy(complexExpr = text, activeEditorLatex = tex)
                ActiveEditorField.PracticeAnswer -> s.copy(practiceUserAnswer = text, activeEditorLatex = tex)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Unified Tool Execution Dispatcher
    // -------------------------------------------------------------------------

    fun computeCurrentTool(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        val tool = state.selectedTool ?: return
        if (tool == ToolId.PRACTICE) {
            if (state.practiceProblemExpr.isBlank()) {
                generatePracticeProblem(sympyBridge, lang)
            } else {
                checkPracticeAnswer(sympyBridge, lang)
            }
            return
        }
        if (tool == ToolId.UNITS &&
            state.unitCustomExpr.isBlank() &&
            state.unitCategory == UnitCategory.TEMP &&
            state.unitFrom == state.unitTo
        ) {
            val v = state.unitValue.trim().ifEmpty { "1" }
            val res = SympyResult(
                ok = true,
                title = if (lang.startsWith("pt")) "Conversão de temperatura" else "Temperature conversion",
                result = "$v ${state.unitTo}",
                latex = "$v\\,\\text{${state.unitTo}}"
            )
            toolResults[ToolId.UNITS] = CachedToolResult(res, lang)
            _uiState.update { it.copy(result = res, resultLang = lang) }
            return
        }

        val payload = buildActivePayload(state, tool)
        executePayload(sympyBridge, tool, payload, lang)
    }

    fun buildActivePayload(state: ToolsUiState = _uiState.value, tool: ToolId): SympyPayload = when (tool) {
        ToolId.FUNC_ANALYZE -> ToolsPayloadBuilder.buildAnalyze(state.analyzeExpr)
        ToolId.TAYLOR_FOURIER -> ToolsPayloadBuilder.buildSeries(
            mode = state.seriesMode,
            expr = state.seriesExpr,
            centerOrHalfPeriod = state.seriesParam,
            orderOrTerms = state.seriesOrder
        )
        ToolId.TANGENT_AREA -> ToolsPayloadBuilder.buildTangentOrArea(
            mode = state.tanAreaMode,
            fExpr = state.tanAreaF,
            x0OrGExpr = state.tanAreaSecond,
            xMin = state.tanAreaXMin,
            xMax = state.tanAreaXMax,
            autoIntersection = state.tanAreaAutoBounds
        )
        ToolId.MULTI_INTEGRAL -> ToolsPayloadBuilder.buildMultiIntegral(
            integrand = state.multiIntegrand,
            coord = state.multiCoord,
            bounds = state.multiBounds
        )
        ToolId.VECTOR_CALC -> ToolsPayloadBuilder.buildVectorCalc(
            op = state.vectorCalcOp,
            scalarExpr = state.vecScalarExpr,
            fx = state.vecFx,
            fy = state.vecFy,
            fz = state.vecFz,
            use3d = state.vectorCalc3d
        )
        ToolId.VECTORS_3D -> ToolsPayloadBuilder.buildVectors3d(
            op = state.vec3dOp,
            ux = state.uX, uy = state.uY, uz = state.uZ,
            vx = state.vX, vy = state.vY, vz = state.vZ
        )
        ToolId.MATRIX -> ToolsPayloadBuilder.buildMatrix(
            grid = state.matrixGrid,
            op = state.selectedMatrixOp,
            rhsVector = state.matrixRhs
        )
        ToolId.BEAM -> ToolsPayloadBuilder.buildBeam(state.beamSpanL, state.beamLoads)
        ToolId.FORCES -> ToolsPayloadBuilder.buildForces(state.forceRows)
        ToolId.KINEMATICS -> ToolsPayloadBuilder.buildKinematics(
            mode = state.kinematicsMode,
            s = state.suvatS, u = state.suvatU, v = state.suvatV, a = state.suvatA, t = state.suvatT,
            projV0 = state.projV0, projAngle = state.projAngle, projH0 = state.projH0, projG = state.projG
        )
        ToolId.ODE_TRANSFORMS -> ToolsPayloadBuilder.buildOdeOrTransform(state.odeOp, state.odeExpr)
        ToolId.COMPLEX_PHASOR -> ToolsPayloadBuilder.buildComplex(state.complexExpr)
        ToolId.STATS -> ToolsPayloadBuilder.buildStats(state.statsValues.joinToString(", "))
        ToolId.UNITS -> ToolsPayloadBuilder.buildUnits(
            category = state.unitCategory,
            value = state.unitValue,
            fromUnit = state.unitFrom,
            toUnit = state.unitTo,
            customExpression = state.unitCustomExpr
        )
        ToolId.PRACTICE -> ToolsPayloadBuilder.buildPracticeGenerate(state.practiceTopic, state.practiceLevel)
    }

    private fun executePayload(
        sympyBridge: SympyBridge,
        targetTool: ToolId,
        payload: SympyPayload,
        lang: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = sympyBridge.run(
                kind = payload.kind,
                a = payload.a,
                b = payload.b,
                c = payload.c,
                d = payload.d,
                lang = lang
            )
            toolResults[targetTool] = CachedToolResult(res, lang)
            _uiState.update {
                if (it.selectedTool == targetTool) {
                    it.copy(
                        isLoading = false,
                        result = res,
                        resultLang = lang
                    )
                } else {
                    it.copy(isLoading = false)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 1. FUNC_ANALYZE
    // -------------------------------------------------------------------------

    fun applyAnalyzePreset(preset: ExprPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update { it.copy(analyzeExpr = preset.expr, keypadVisible = false, activeField = null) }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 2. TAYLOR_FOURIER
    // -------------------------------------------------------------------------

    fun setSeriesMode(mode: SeriesMode) {
        _uiState.update {
            if (mode == SeriesMode.TAYLOR) {
                it.copy(seriesMode = mode, seriesExpr = "sin(x)", seriesParam = "0", seriesOrder = 5, keypadVisible = false, activeField = null)
            } else {
                it.copy(seriesMode = mode, seriesExpr = "x", seriesParam = "pi", seriesOrder = 3, keypadVisible = false, activeField = null)
            }
        }
    }

    fun stepSeriesOrder(delta: Int) {
        _uiState.update {
            val maxOrd = if (it.seriesMode == SeriesMode.TAYLOR) 10 else 6
            it.copy(seriesOrder = (it.seriesOrder + delta).coerceIn(1, maxOrd))
        }
    }

    fun applySeriesPreset(preset: ExprPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update {
            it.copy(
                seriesExpr = preset.expr,
                seriesParam = preset.b.ifEmpty { if (it.seriesMode == SeriesMode.TAYLOR) "0" else "pi" },
                seriesOrder = preset.c.toIntOrNull() ?: it.seriesOrder,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 3. TANGENT_AREA
    // -------------------------------------------------------------------------

    fun setTangentAreaMode(mode: TangentAreaMode) {
        _uiState.update {
            if (mode == TangentAreaMode.TANGENT) {
                it.copy(
                    tanAreaMode = mode,
                    tanAreaF = "x^2 + 1",
                    tanAreaSecond = "2",
                    keypadVisible = false,
                    activeField = null
                )
            } else {
                it.copy(
                    tanAreaMode = mode,
                    tanAreaF = "x",
                    tanAreaSecond = "x^2",
                    tanAreaXMin = "0",
                    tanAreaXMax = "1",
                    tanAreaAutoBounds = false,
                    keypadVisible = false,
                    activeField = null
                )
            }
        }
    }

    fun toggleAreaAutoBounds() {
        _uiState.update { it.copy(tanAreaAutoBounds = !it.tanAreaAutoBounds) }
    }

    fun applyTangentAreaPreset(preset: ExprPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update { s ->
            val autoBounds = s.tanAreaMode == TangentAreaMode.AREA && preset.c.isBlank() && preset.d.isBlank()
            s.copy(
                tanAreaF = preset.expr,
                tanAreaSecond = preset.b,
                tanAreaXMin = preset.c.ifBlank { s.tanAreaXMin },
                tanAreaXMax = preset.d.ifBlank { s.tanAreaXMax },
                tanAreaAutoBounds = autoBounds,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 4. MULTI_INTEGRAL
    // -------------------------------------------------------------------------

    fun setMultiCoord(coord: MultiCoord) {
        val (integrand, bounds) = when (coord) {
            MultiCoord.CART -> "x*y" to listOf(
                MultiBound("y", "0", "x"),
                MultiBound("x", "0", "1")
            )
            MultiCoord.POLAR -> "x^2 + y^2" to listOf(
                MultiBound("r", "0", "2"),
                MultiBound("theta", "0", "2*pi")
            )
            MultiCoord.CYL -> "z*r" to listOf(
                MultiBound("z", "0", "1"),
                MultiBound("r", "0", "2"),
                MultiBound("theta", "0", "2*pi")
            )
            MultiCoord.SPH -> "1" to listOf(
                MultiBound("rho", "0", "1"),
                MultiBound("phi", "0", "pi"),
                MultiBound("theta", "0", "2*pi")
            )
        }
        _uiState.update {
            it.copy(
                multiCoord = coord,
                multiIntegrand = integrand,
                multiBounds = bounds,
                keypadVisible = false,
                activeField = null
            )
        }
    }

    fun toggle3dCartesian() {
        val cur = _uiState.value
        if (cur.multiCoord != MultiCoord.CART) return
        val nextBounds = if (cur.multiBounds.size == 2) {
            listOf(MultiBound("z", "0", "1")) + cur.multiBounds
        } else {
            listOf(MultiBound("y", "0", "x"), MultiBound("x", "0", "1"))
        }
        _uiState.update { it.copy(multiBounds = nextBounds, keypadVisible = false, activeField = null) }
    }

    fun swapMultiOrder(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        if (state.multiBounds.size != 2 || state.multiCoord != MultiCoord.CART) return
        val payload = ToolsPayloadBuilder.buildMultiSwap(state.multiIntegrand, state.multiBounds)
        executePayload(sympyBridge, ToolId.MULTI_INTEGRAL, payload, lang)
    }

    // -------------------------------------------------------------------------
    // 5. VECTOR_CALC
    // -------------------------------------------------------------------------

    fun setVectorCalcOp(op: VectorCalcOp) {
        _uiState.update { s ->
            when (op) {
                VectorCalcOp.GRAD -> s.copy(
                    vectorCalcOp = op,
                    vecScalarExpr = "x^2*y + y*z^2",
                    keypadVisible = false,
                    activeField = null
                )
                VectorCalcOp.LAP -> s.copy(
                    vectorCalcOp = op,
                    vecScalarExpr = "x^2 + y^2 + z^2",
                    keypadVisible = false,
                    activeField = null
                )
                VectorCalcOp.DIV -> s.copy(
                    vectorCalcOp = op,
                    vecFx = "x^2*y",
                    vecFy = "y^2*z",
                    vecFz = "z^2*x",
                    keypadVisible = false,
                    activeField = null
                )
                VectorCalcOp.CURL -> s.copy(
                    vectorCalcOp = op,
                    vectorCalc3d = true,
                    vecFx = "-y",
                    vecFy = "x",
                    vecFz = "0",
                    keypadVisible = false,
                    activeField = null
                )
            }
        }
    }

    fun toggleVectorCalc3d() {
        _uiState.update { s ->
            if (s.vectorCalcOp == VectorCalcOp.CURL) s else s.copy(vectorCalc3d = !s.vectorCalc3d)
        }
    }

    fun applyVectorCalcPreset(
        scalar: String = "",
        fx: String = "",
        fy: String = "",
        fz: String = "",
        sympyBridge: SympyBridge,
        lang: String
    ) {
        _uiState.update { s ->
            s.copy(
                vecScalarExpr = scalar.ifEmpty { s.vecScalarExpr },
                vecFx = fx.ifEmpty { s.vecFx },
                vecFy = fy.ifEmpty { s.vecFy },
                vecFz = fz.ifEmpty { s.vecFz },
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 6. VECTORS_3D
    // -------------------------------------------------------------------------

    fun setVector3dOp(op: Vector3dOp) {
        _uiState.update { it.copy(vec3dOp = op, keypadVisible = false, activeField = null) }
    }

    fun applyVectors3dPreset(
        ux: String, uy: String, uz: String,
        vx: String, vy: String, vz: String,
        sympyBridge: SympyBridge,
        lang: String
    ) {
        _uiState.update {
            it.copy(
                uX = ux, uY = uy, uZ = uz,
                vX = vx, vY = vy, vZ = vz,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 7. MATRIX
    // -------------------------------------------------------------------------

    fun resizeMatrix(dRows: Int, dCols: Int) {
        val state = _uiState.value
        val newR = (state.matrixRows + dRows).coerceIn(1, 5)
        val newC = (state.matrixCols + dCols).coerceIn(1, 5)
        val newGrid = List(newR) { r ->
            List(newC) { c ->
                state.matrixGrid.getOrNull(r)?.getOrNull(c) ?: if (r == c) "1" else "0"
            }
        }
        val newRhs = List(newR) { r ->
            state.matrixRhs.getOrNull(r) ?: "1"
        }
        _uiState.update {
            it.copy(
                matrixRows = newR,
                matrixCols = newC,
                matrixGrid = newGrid,
                matrixRhs = newRhs,
                keypadVisible = false,
                activeField = null
            )
        }
    }

    fun selectMatrixOp(op: String) {
        _uiState.update { it.copy(selectedMatrixOp = op, keypadVisible = false, activeField = null) }
    }

    fun applyMatrixPreset(
        grid: List<List<String>>,
        op: String,
        rhs: List<String> = emptyList(),
        sympyBridge: SympyBridge,
        lang: String
    ) {
        val r = grid.size
        val c = grid.firstOrNull()?.size ?: 2
        val cleanRhs = List(r) { idx -> rhs.getOrNull(idx) ?: "1" }
        _uiState.update {
            it.copy(
                matrixRows = r,
                matrixCols = c,
                matrixGrid = grid,
                matrixRhs = cleanRhs,
                selectedMatrixOp = op,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 8. BEAM
    // -------------------------------------------------------------------------

    fun addBeamLoad(kind: BeamLoadKind) {
        _uiState.update { s ->
            val span = s.beamSpanL.ifBlank { "6" }
            val newLoad = if (kind == BeamLoadKind.POINT) {
                BeamLoad(BeamLoadKind.POINT, magnitude = "10", posOrStart = "3")
            } else {
                BeamLoad(BeamLoadKind.DISTRIBUTED, magnitude = "4", posOrStart = "0", endPos = span)
            }
            s.copy(beamLoads = s.beamLoads + newLoad)
        }
    }

    fun removeBeamLoad(index: Int) {
        _uiState.update { s ->
            if (s.beamLoads.size <= 1) return@update s
            s.copy(
                beamLoads = s.beamLoads.filterIndexed { i, _ -> i != index },
                keypadVisible = false,
                activeField = null
            )
        }
    }

    fun applyBeamPreset(preset: BeamPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update {
            it.copy(
                beamSpanL = preset.spanL,
                beamLoads = preset.loads,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 9. FORCES
    // -------------------------------------------------------------------------

    fun addForceRow() {
        _uiState.update { s ->
            s.copy(forceRows = s.forceRows + ForceRow("50", "90"))
        }
    }

    fun removeForceRow(index: Int) {
        _uiState.update { s ->
            if (s.forceRows.size <= 1) return@update s
            s.copy(
                forceRows = s.forceRows.filterIndexed { i, _ -> i != index },
                keypadVisible = false,
                activeField = null
            )
        }
    }

    fun applyForcesPreset(preset: ForcesPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update {
            it.copy(
                forceRows = preset.rows,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 10. KINEMATICS
    // -------------------------------------------------------------------------

    fun setKinematicsMode(mode: KinematicsMode) {
        _uiState.update { it.copy(kinematicsMode = mode, keypadVisible = false, activeField = null) }
    }

    fun clearSuvatField(symbol: String) {
        _uiState.update { s ->
            when (symbol) {
                "s" -> s.copy(suvatS = "")
                "u" -> s.copy(suvatU = "")
                "v" -> s.copy(suvatV = "")
                "a" -> s.copy(suvatA = "")
                else -> s.copy(suvatT = "")
            }
        }
    }

    fun applySuvatPreset(preset: SuvatPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update {
            it.copy(
                kinematicsMode = KinematicsMode.SUVAT,
                suvatS = preset.s,
                suvatU = preset.u,
                suvatV = preset.v,
                suvatA = preset.a,
                suvatT = preset.t,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    fun applyProjectilePreset(preset: ProjectilePreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update {
            it.copy(
                kinematicsMode = KinematicsMode.PROJECTILE,
                projV0 = preset.v0,
                projAngle = preset.angleDeg,
                projH0 = preset.h0,
                projG = preset.g,
                keypadVisible = false,
                activeField = null
            )
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 11. ODE_TRANSFORMS
    // -------------------------------------------------------------------------

    fun selectOdeOp(op: String) {
        val defaultExpr = when (op) {
            "ode" -> "y' + 2*y = e^(-x)"
            "laplace" -> "t^2*e^(-3*t)"
            "ilaplace" -> "1/(s^2+4)"
            "ftrans" -> "e^(-abs(t))"
            "iftrans" -> "1/(1+w^2)"
            "ztrans" -> "2^n"
            "iztrans" -> "z/(z-2)"
            else -> "y' + 2*y = e^(-x)"
        }
        _uiState.update { it.copy(odeOp = op, odeExpr = defaultExpr, keypadVisible = false, activeField = null) }
    }

    fun applyOdePreset(expr: String, sympyBridge: SympyBridge, lang: String) {
        _uiState.update { it.copy(odeExpr = expr, keypadVisible = false, activeField = null) }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 12. COMPLEX_PHASOR
    // -------------------------------------------------------------------------

    fun applyComplexPreset(preset: ExprPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update { it.copy(complexExpr = preset.expr, keypadVisible = false, activeField = null) }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 13. STATS
    // -------------------------------------------------------------------------

    fun appendStatsDigit(ch: String) {
        _uiState.update { s ->
            val cur = s.statsEntryBuffer
            val next = when (ch) {
                "AC" -> ""
                "DEL" -> if (cur.isNotEmpty()) cur.dropLast(1) else ""
                "-" -> if (cur.startsWith("-")) cur.drop(1) else "-$cur"
                "." -> if (cur.contains('.')) cur else if (cur.isEmpty() || cur == "-") "${cur}0." else "$cur."
                else -> cur + ch
            }
            s.copy(statsEntryBuffer = next)
        }
    }

    fun commitStatsEntry() {
        _uiState.update { s ->
            val v = s.statsEntryBuffer.trim()
            if (v.isEmpty() || v == "-" || v == ".") return@update s
            s.copy(statsValues = s.statsValues + v, statsEntryBuffer = "")
        }
    }

    fun removeStatsValue(index: Int) {
        _uiState.update { s ->
            if (s.statsValues.size <= 1) return@update s
            s.copy(statsValues = s.statsValues.filterIndexed { i, _ -> i != index })
        }
    }

    fun clearAllStatsValues() {
        _uiState.update { it.copy(statsValues = emptyList(), statsEntryBuffer = "") }
    }

    fun applyStatsPreset(preset: ExprPreset, sympyBridge: SympyBridge, lang: String) {
        val list = preset.expr.split(Regex("[,;\\s]+")).map { it.trim() }.filter { it.isNotEmpty() }
        _uiState.update { it.copy(statsValues = list, statsEntryBuffer = "") }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 14. UNITS
    // -------------------------------------------------------------------------

    fun selectUnitCategory(cat: UnitCategory) {
        val from = cat.units.first()
        val to = cat.units.getOrElse(1) { cat.units.first() }
        _uiState.update {
            it.copy(unitCategory = cat, unitFrom = from, unitTo = to, unitCustomExpr = "")
        }
    }

    fun setUnitFrom(unit: String) {
        _uiState.update { it.copy(unitFrom = unit, unitCustomExpr = "") }
    }

    fun setUnitTo(unit: String) {
        _uiState.update { it.copy(unitTo = unit, unitCustomExpr = "") }
    }

    fun swapUnits() {
        _uiState.update { it.copy(unitFrom = it.unitTo, unitTo = it.unitFrom, unitCustomExpr = "") }
    }

    fun appendUnitDigit(ch: String) {
        _uiState.update { state ->
            val cur = state.unitValue
            val next = when (ch) {
                "AC" -> ""
                "DEL" -> if (cur.isNotEmpty()) cur.dropLast(1) else ""
                "-" -> if (cur.startsWith("-")) cur.drop(1) else "-$cur"
                "." -> if (cur.contains('.')) cur else if (cur.isEmpty() || cur == "-") "${cur}0." else "$cur."
                else -> cur + ch
            }
            state.copy(unitValue = next, unitCustomExpr = "")
        }
    }

    fun applyUnitPreset(preset: UnitPreset, sympyBridge: SympyBridge, lang: String) {
        _uiState.update { s ->
            if (preset.category != null) {
                s.copy(
                    unitCategory = preset.category,
                    unitValue = preset.value,
                    unitFrom = preset.fromUnit,
                    unitTo = preset.toUnit,
                    unitCustomExpr = ""
                )
            } else {
                s.copy(unitCustomExpr = preset.expressionQuery)
            }
        }
        computeCurrentTool(sympyBridge, lang)
    }

    // -------------------------------------------------------------------------
    // 15. PRACTICE
    // -------------------------------------------------------------------------

    fun selectPracticeTopic(topic: String) {
        _uiState.update { it.copy(practiceTopic = topic) }
    }

    fun selectPracticeLevel(level: Int) {
        _uiState.update { it.copy(practiceLevel = level.coerceIn(1, 3)) }
    }

    fun generatePracticeProblem(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        val payload = ToolsPayloadBuilder.buildPracticeGenerate(state.practiceTopic, state.practiceLevel)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    practiceCheckResult = null,
                    practiceCheckLang = null,
                    keypadVisible = false,
                    activeField = null
                )
            }
            val res = sympyBridge.run(
                kind = payload.kind,
                a = payload.a,
                lang = lang
            )
            _uiState.update {
                it.copy(
                    isLoading = false,
                    practiceProblemText = res.problem,
                    practiceProblemLang = lang,
                    practiceProblemExpr = res.expr,
                    practiceActiveTopic = res.topic.ifBlank { state.practiceTopic },
                    practiceUserAnswer = "",
                    practiceCheckResult = null,
                    practiceCheckLang = null
                )
            }
        }
    }

    fun checkPracticeAnswer(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        if (state.practiceProblemExpr.isBlank() || state.practiceUserAnswer.isBlank()) return
        val payload = ToolsPayloadBuilder.buildPracticeCheck(
            topic = state.practiceActiveTopic,
            problemExpr = state.practiceProblemExpr,
            userAnswer = state.practiceUserAnswer
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = sympyBridge.run(
                kind = payload.kind,
                a = payload.a,
                b = payload.b,
                c = payload.c,
                lang = lang
            )
            _uiState.update {
                it.copy(
                    isLoading = false,
                    practiceCheckResult = res,
                    practiceCheckLang = lang
                )
            }
        }
    }

    companion object {
        fun parseMultiSpec(specText: String): List<List<String>> {
            return specText.split(',')
                .mapNotNull { part ->
                    val colonIdx = part.indexOf(':')
                    val dotsIdx = part.indexOf("..")
                    if (colonIdx > 0 && dotsIdx > colonIdx) {
                        val v = part.substring(0, colonIdx).trim()
                        val lo = part.substring(colonIdx + 1, dotsIdx).trim()
                        val hi = part.substring(dotsIdx + 2).trim()
                        if (v.isNotEmpty() && lo.isNotEmpty() && hi.isNotEmpty()) {
                            listOf(v, lo, hi)
                        } else null
                    } else null
                }
        }
    }
}

package com.ahmed.calculus.ui.screens.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.Job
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

sealed interface MatrixCellCoord {
    data class Grid(val row: Int, val col: Int) : MatrixCellCoord
    data class Rhs(val row: Int) : MatrixCellCoord
}

internal fun findInvalidMatrixCells(state: ToolsUiState): Set<MatrixCellCoord> {
    val invalid = linkedSetOf<MatrixCellCoord>()
    for (r in 0 until state.matrixRows) {
        val row = state.matrixGrid.getOrNull(r)
        for (c in 0 until state.matrixCols) {
            if (row?.getOrNull(c).isNullOrBlank()) {
                invalid.add(MatrixCellCoord.Grid(r, c))
            }
        }
    }
    if (state.selectedMatrixOp == "solve") {
        for (r in 0 until state.matrixRows) {
            if (state.matrixRhs.getOrNull(r).isNullOrBlank()) {
                invalid.add(MatrixCellCoord.Rhs(r))
            }
        }
    }
    return invalid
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
    val activeEditorCursorProgress: Float = 1f,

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
    val invalidMatrixCells: Set<MatrixCellCoord> = emptySet(),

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
    val practiceCheckLang: String? = null,
    val practiceAnswerRevealed: Boolean = false,
    val practiceHintResult: SympyResult? = null,
    val practiceHintLang: String? = null,
    val practiceStepsResult: SympyResult? = null,
    val practiceStepsLang: String? = null,
    val practiceError: String? = null
)

class ToolsViewModel : ViewModel() {

    private data class CachedToolResult(
        val result: SympyResult,
        val lang: String
    )

    private val editBuffer = ExprBuffer()
    private val toolResults = mutableMapOf<ToolId, CachedToolResult>()
    private var activeJob: Job? = null
    private var activeSympyBridge: SympyBridge? = null
    private var requestToken: Long = 0L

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
                activeEditorLatex = editBuffer.toLatex(showCursor = true),
                activeEditorCursorProgress = editBuffer.cursorProgress()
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
        val cursorProgress = editBuffer.cursorProgress()
        val field = _uiState.value.activeField ?: return

        _uiState.update { s ->
            val updated = when (field) {
                ActiveEditorField.AnalyzeExpr -> s.copy(analyzeExpr = text)
                ActiveEditorField.SeriesExpr -> s.copy(seriesExpr = text)
                ActiveEditorField.SeriesParam -> s.copy(seriesParam = text)
                ActiveEditorField.TanAreaF -> s.copy(tanAreaF = text)
                ActiveEditorField.TanAreaSecond -> s.copy(tanAreaSecond = text)
                ActiveEditorField.TanAreaXMin -> s.copy(tanAreaXMin = text)
                ActiveEditorField.TanAreaXMax -> s.copy(tanAreaXMax = text)
                ActiveEditorField.MultiIntegrand -> s.copy(multiIntegrand = text)
                is ActiveEditorField.MultiBoundField -> {
                    val updatedBounds = s.multiBounds.mapIndexed { idx, b ->
                        if (idx == field.index) {
                            if (field.isUpper) b.copy(hi = text) else b.copy(lo = text)
                        } else b
                    }
                    s.copy(multiBounds = updatedBounds)
                }
                ActiveEditorField.VecScalar -> s.copy(vecScalarExpr = text)
                ActiveEditorField.VecFx -> s.copy(vecFx = text)
                ActiveEditorField.VecFy -> s.copy(vecFy = text)
                ActiveEditorField.VecFz -> s.copy(vecFz = text)
                is ActiveEditorField.Vec3dComp -> {
                    if (!field.isSecondVector) {
                        when (field.axis) {
                            0 -> s.copy(uX = text)
                            1 -> s.copy(uY = text)
                            else -> s.copy(uZ = text)
                        }
                    } else {
                        when (field.axis) {
                            0 -> s.copy(vX = text)
                            1 -> s.copy(vY = text)
                            else -> s.copy(vZ = text)
                        }
                    }
                }
                is ActiveEditorField.MatrixCell -> {
                    val updatedGrid = s.matrixGrid.mapIndexed { ri, row ->
                        if (ri == field.row) {
                            row.mapIndexed { ci, cell -> if (ci == field.col) text else cell }
                        } else row
                    }
                    val coord = MatrixCellCoord.Grid(field.row, field.col)
                    val remainingInvalid = if (text.isNotBlank()) s.invalidMatrixCells - coord else s.invalidMatrixCells
                    val clearValidationBanner = s.invalidMatrixCells.isNotEmpty() &&
                        remainingInvalid.isEmpty() &&
                        s.selectedTool == ToolId.MATRIX &&
                        s.result?.error == true
                    if (clearValidationBanner) {
                        toolResults.remove(ToolId.MATRIX)
                    }
                    s.copy(
                        matrixGrid = updatedGrid,
                        invalidMatrixCells = remainingInvalid,
                        result = if (clearValidationBanner) null else s.result,
                        resultLang = if (clearValidationBanner) null else s.resultLang
                    )
                }
                is ActiveEditorField.MatrixRhsCell -> {
                    val updatedRhs = s.matrixRhs.mapIndexed { ri, v ->
                        if (ri == field.row) text else v
                    }
                    val coord = MatrixCellCoord.Rhs(field.row)
                    val remainingInvalid = if (text.isNotBlank()) s.invalidMatrixCells - coord else s.invalidMatrixCells
                    val clearValidationBanner = s.invalidMatrixCells.isNotEmpty() &&
                        remainingInvalid.isEmpty() &&
                        s.selectedTool == ToolId.MATRIX &&
                        s.result?.error == true
                    if (clearValidationBanner) {
                        toolResults.remove(ToolId.MATRIX)
                    }
                    s.copy(
                        matrixRhs = updatedRhs,
                        invalidMatrixCells = remainingInvalid,
                        result = if (clearValidationBanner) null else s.result,
                        resultLang = if (clearValidationBanner) null else s.resultLang
                    )
                }
                ActiveEditorField.BeamSpan -> s.copy(beamSpanL = text)
                is ActiveEditorField.BeamLoadField -> {
                    val updatedLoads = s.beamLoads.mapIndexed { idx, ld ->
                        if (idx == field.index) {
                            when (field.part) {
                                0 -> ld.copy(magnitude = text)
                                1 -> ld.copy(posOrStart = text)
                                else -> ld.copy(endPos = text)
                            }
                        } else ld
                    }
                    s.copy(beamLoads = updatedLoads)
                }
                is ActiveEditorField.ForceField -> {
                    val updatedForces = s.forceRows.mapIndexed { idx, row ->
                        if (idx == field.index) {
                            if (field.isAngle) row.copy(angleDeg = text) else row.copy(magnitude = text)
                        } else row
                    }
                    s.copy(forceRows = updatedForces)
                }
                is ActiveEditorField.SuvatField -> when (field.symbol) {
                    "s" -> s.copy(suvatS = text)
                    "u" -> s.copy(suvatU = text)
                    "v" -> s.copy(suvatV = text)
                    "a" -> s.copy(suvatA = text)
                    else -> s.copy(suvatT = text)
                }
                is ActiveEditorField.ProjectileField -> when (field.key) {
                    "v0" -> s.copy(projV0 = text)
                    "angle" -> s.copy(projAngle = text)
                    "h0" -> s.copy(projH0 = text)
                    else -> s.copy(projG = text)
                }
                ActiveEditorField.OdeExpr -> s.copy(odeExpr = text)
                ActiveEditorField.ComplexExpr -> s.copy(complexExpr = text)
                ActiveEditorField.PracticeAnswer -> s.copy(practiceUserAnswer = text)
            }
            updated.copy(
                activeEditorLatex = tex,
                activeEditorCursorProgress = cursorProgress
            )
        }
    }

    // -------------------------------------------------------------------------
    // Unified Tool Execution Dispatcher & Validation
    // -------------------------------------------------------------------------

    private fun clearActiveToolResult(tool: ToolId? = _uiState.value.selectedTool) {
        val target = tool ?: return
        toolResults.remove(target)
        _uiState.update { s ->
            if (s.selectedTool == target) s.copy(result = null) else s
        }
    }

    internal fun commitPendingStatsBufferIfValid(): ToolsUiState {
        val cur = _uiState.value
        val normalized = normalizeDecimalInput(cur.statsEntryBuffer).trim()
        if (normalized.isEmpty() || !NUMERIC_INPUT_REGEX.matches(normalized)) {
            return cur
        }
        val updated = cur.copy(
            statsValues = cur.statsValues + normalized,
            statsEntryBuffer = ""
        )
        _uiState.value = updated
        return updated
    }

    fun validateToolInputs(state: ToolsUiState, tool: ToolId, lang: String): SympyResult? {
        val isPt = lang.trim().lowercase().startsWith("pt")
        fun err(pt: String, en: String): SympyResult {
            val msg = if (isPt) pt else en
            return SympyResult(
                ok = false,
                title = if (isPt) "Entrada incompleta" else "Incomplete input",
                result = msg,
                error = true,
                errorMessage = msg
            )
        }

        return when (tool) {
            ToolId.FUNC_ANALYZE -> {
                if (state.analyzeExpr.isBlank()) {
                    err("Informe uma função f(x) para analisar.", "Enter a function f(x) to analyze.")
                } else null
            }
            ToolId.TAYLOR_FOURIER -> {
                when {
                    state.seriesExpr.isBlank() -> err(
                        "Informe a função f(x) para expandir a série.",
                        "Enter the function f(x) to expand the series."
                    )
                    state.seriesParam.isBlank() -> if (state.seriesMode == SeriesMode.TAYLOR) {
                        err("Informe o ponto de expansão x₀.", "Enter the expansion center x₀.")
                    } else {
                        err("Informe o semiperíodo L da série de Fourier.", "Enter the half-period L for the Fourier series.")
                    }
                    else -> null
                }
            }
            ToolId.TANGENT_AREA -> when (state.tanAreaMode) {
                TangentAreaMode.TANGENT -> when {
                    state.tanAreaF.isBlank() -> err("Informe a função f(x).", "Enter the function f(x).")
                    state.tanAreaSecond.isBlank() -> err("Informe o ponto x₀ da reta tangente.", "Enter the tangent point x₀.")
                    else -> null
                }
                TangentAreaMode.AREA -> when {
                    state.tanAreaF.isBlank() || state.tanAreaSecond.isBlank() -> err(
                        "Informe as duas funções f(x) e g(x).",
                        "Enter both functions f(x) and g(x)."
                    )
                    !state.tanAreaAutoBounds && (state.tanAreaXMin.isBlank() || state.tanAreaXMax.isBlank()) -> err(
                        "Informe os limites de integração ou ative a interseção automática.",
                        "Enter integration bounds or enable automatic intersection."
                    )
                    else -> null
                }
            }
            ToolId.MULTI_INTEGRAL -> when {
                state.multiIntegrand.isBlank() -> err("Informe o integrando.", "Enter the integrand.")
                state.multiBounds.isEmpty() || state.multiBounds.any {
                    it.variable.isBlank() || it.lo.isBlank() || it.hi.isBlank()
                } -> err("Preencha todos os limites de integração.", "Fill in all integration bounds.")
                else -> null
            }
            ToolId.VECTOR_CALC -> when (state.vectorCalcOp) {
                VectorCalcOp.GRAD, VectorCalcOp.LAP -> {
                    if (state.vecScalarExpr.isBlank()) {
                        err("Informe o campo escalar f.", "Enter the scalar field f.")
                    } else null
                }
                VectorCalcOp.DIV -> {
                    val missing = if (state.vectorCalc3d) {
                        state.vecFx.isBlank() || state.vecFy.isBlank() || state.vecFz.isBlank()
                    } else {
                        state.vecFx.isBlank() || state.vecFy.isBlank()
                    }
                    if (missing) {
                        err("Preencha todos os componentes do campo vetorial.", "Fill in all vector field components.")
                    } else null
                }
                VectorCalcOp.CURL -> {
                    if (state.vecFx.isBlank() || state.vecFy.isBlank() || state.vecFz.isBlank()) {
                        err("Preencha os 3 componentes do campo vetorial (Fx, Fy, Fz).", "Fill in all 3 vector field components (Fx, Fy, Fz).")
                    } else null
                }
            }
            ToolId.VECTORS_3D -> {
                val uMissing = state.uX.isBlank() || state.uY.isBlank() || state.uZ.isBlank()
                val vMissing = state.vec3dOp.usesSecondVector &&
                    (state.vX.isBlank() || state.vY.isBlank() || state.vZ.isBlank())
                if (uMissing || vMissing) {
                    err("Preencha todos os componentes dos vetores.", "Fill in all vector components.")
                } else null
            }
            ToolId.MATRIX -> {
                if (findInvalidMatrixCells(state).isNotEmpty()) {
                    err("Preencha todas as células da matriz.", "Fill in all matrix cells.")
                } else null
            }
            ToolId.BEAM -> when {
                state.beamSpanL.isBlank() -> err("Informe o vão L da viga.", "Enter the beam span L.")
                state.beamLoads.isEmpty() -> err("Adicione ao menos uma carga na viga.", "Add at least one beam load.")
                state.beamLoads.any { ld ->
                    ld.magnitude.isBlank() || ld.posOrStart.isBlank() ||
                        (ld.kind == BeamLoadKind.DISTRIBUTED && ld.endPos.isBlank())
                } -> err("Preencha todos os campos das cargas da viga.", "Fill in all beam load fields.")
                else -> null
            }
            ToolId.FORCES -> when {
                state.forceRows.isEmpty() -> err("Adicione ao menos uma força.", "Add at least one force.")
                state.forceRows.any { it.magnitude.isBlank() || it.angleDeg.isBlank() } -> err(
                    "Preencha intensidade e ângulo de todas as forças.",
                    "Fill in magnitude and angle for all forces."
                )
                else -> null
            }
            ToolId.KINEMATICS -> when (state.kinematicsMode) {
                KinematicsMode.SUVAT -> {
                    val filledCount = listOf(
                        state.suvatS,
                        state.suvatU,
                        state.suvatV,
                        state.suvatA,
                        state.suvatT
                    ).count { it.isNotBlank() }
                    if (filledCount != 3) {
                        err(
                            "Preencha exatamente 3 grandezas SUVAT ($filledCount/3 preenchidas).",
                            "Fill in exactly 3 SUVAT quantities ($filledCount/3 filled)."
                        )
                    } else null
                }
                KinematicsMode.PROJECTILE -> {
                    if (state.projV0.isBlank() || state.projAngle.isBlank() ||
                        state.projH0.isBlank() || state.projG.isBlank()
                    ) {
                        err("Preencha v₀, ângulo, h₀ e g.", "Fill in v₀, angle, h₀, and g.")
                    } else null
                }
            }
            ToolId.ODE_TRANSFORMS -> {
                if (state.odeExpr.isBlank()) {
                    err("Informe a equação ou expressão para calcular.", "Enter the equation or expression to compute.")
                } else null
            }
            ToolId.COMPLEX_PHASOR -> {
                if (state.complexExpr.isBlank()) {
                    err("Informe uma expressão complexa.", "Enter a complex expression.")
                } else null
            }
            ToolId.STATS -> {
                val pending = normalizeDecimalInput(state.statsEntryBuffer).trim()
                when {
                    pending.isNotEmpty() && !NUMERIC_INPUT_REGEX.matches(pending) -> err(
                        "Digite um valor numérico válido antes de calcular.",
                        "Enter a valid numeric value before computing."
                    )
                    state.statsValues.isEmpty() -> err(
                        "Adicione ao menos um valor à amostra antes de calcular.",
                        "Add at least one value to the sample before computing."
                    )
                    else -> null
                }
            }
            ToolId.UNITS -> {
                if (state.unitCustomExpr.isNotBlank()) {
                    null
                } else {
                    val raw = normalizeDecimalInput(state.unitValue).trim()
                    if (raw.isNotEmpty() && !NUMERIC_INPUT_REGEX.matches(raw)) {
                        err(
                            "Digite um valor numérico completo para converter.",
                            "Enter a complete numeric value to convert."
                        )
                    } else null
                }
            }
            ToolId.PRACTICE -> null
        }
    }

    fun computeCurrentTool(sympyBridge: SympyBridge, lang: String) {
        val initialState = _uiState.value
        val tool = initialState.selectedTool ?: return
        if (tool == ToolId.PRACTICE) {
            if (initialState.practiceProblemExpr.isBlank()) {
                generatePracticeProblem(sympyBridge, lang)
            } else {
                checkPracticeAnswer(sympyBridge, lang)
            }
            return
        }

        val state = if (tool == ToolId.STATS) {
            commitPendingStatsBufferIfValid()
        } else {
            initialState
        }

        val validationError = validateToolInputs(state, tool, lang)
        if (validationError != null) {
            val invalidMatrix = if (tool == ToolId.MATRIX) findInvalidMatrixCells(state) else state.invalidMatrixCells
            toolResults[tool] = CachedToolResult(validationError, lang)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    result = validationError,
                    resultLang = lang,
                    invalidMatrixCells = invalidMatrix
                )
            }
            return
        }
        if (tool == ToolId.MATRIX && state.invalidMatrixCells.isNotEmpty()) {
            _uiState.update { it.copy(invalidMatrixCells = emptySet()) }
        }

        if (tool == ToolId.UNITS &&
            state.unitCustomExpr.isBlank() &&
            state.unitCategory == UnitCategory.TEMP &&
            state.unitFrom == state.unitTo
        ) {
            val v = normalizeDecimalInput(state.unitValue).trim().ifEmpty { "0" }
            val res = SympyResult(
                ok = true,
                title = if (lang.startsWith("pt")) "Conversão de temperatura" else "Temperature conversion",
                result = "$v ${state.unitTo}",
                latex = "$v\\,\\text{${state.unitTo}}"
            )
            cancelActiveSolve(sympyBridge)
            requestToken++
            toolResults[ToolId.UNITS] = CachedToolResult(res, lang)
            _uiState.update { it.copy(isLoading = false, result = res, resultLang = lang) }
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

    private fun cancelActiveSolve(sympyBridge: SympyBridge? = activeSympyBridge) {
        val wasActive = activeJob?.isCompleted == false || activeSympyBridge != null
        val bridgeToCancel = activeSympyBridge ?: sympyBridge
        activeJob?.cancel()
        activeJob = null
        activeSympyBridge = null
        if (wasActive) {
            bridgeToCancel?.cancelAll()
        }
    }

    override fun onCleared() {
        cancelActiveSolve()
        super.onCleared()
    }

    private fun executePayload(
        sympyBridge: SympyBridge,
        targetTool: ToolId,
        payload: SympyPayload,
        lang: String
    ) {
        cancelActiveSolve(sympyBridge)
        val token = ++requestToken
        activeSympyBridge = sympyBridge
        activeJob = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val res = sympyBridge.run(
                    kind = payload.kind,
                    a = payload.a,
                    b = payload.b,
                    c = payload.c,
                    d = payload.d,
                    lang = lang
                )
                if (token != requestToken) return@launch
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
            } finally {
                if (token == requestToken) {
                    activeSympyBridge = null
                    activeJob = null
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
        clearActiveToolResult(ToolId.TAYLOR_FOURIER)
        _uiState.update { s ->
            val prevDefaultExpr = if (s.seriesMode == SeriesMode.TAYLOR) DEFAULT_TAYLOR_EXPR else DEFAULT_FOURIER_EXPR
            val prevDefaultParam = if (s.seriesMode == SeriesMode.TAYLOR) DEFAULT_TAYLOR_PARAM else DEFAULT_FOURIER_PARAM
            val prevDefaultOrder = if (s.seriesMode == SeriesMode.TAYLOR) 5 else 3
            val nextDefaultExpr = if (mode == SeriesMode.TAYLOR) DEFAULT_TAYLOR_EXPR else DEFAULT_FOURIER_EXPR
            val nextDefaultParam = if (mode == SeriesMode.TAYLOR) DEFAULT_TAYLOR_PARAM else DEFAULT_FOURIER_PARAM
            val nextDefaultOrder = if (mode == SeriesMode.TAYLOR) 5 else 3
            val maxOrd = if (mode == SeriesMode.TAYLOR) 10 else 6

            val nextExpr = if (s.seriesExpr.trim().isEmpty() || s.seriesExpr.trim() == prevDefaultExpr) {
                nextDefaultExpr
            } else {
                s.seriesExpr
            }
            val nextParam = if (s.seriesParam.trim().isEmpty() || s.seriesParam.trim() == prevDefaultParam) {
                nextDefaultParam
            } else {
                s.seriesParam
            }
            val nextOrder = if (s.seriesOrder == prevDefaultOrder) {
                nextDefaultOrder
            } else {
                s.seriesOrder.coerceIn(1, maxOrd)
            }
            s.copy(
                seriesMode = mode,
                seriesExpr = nextExpr,
                seriesParam = nextParam,
                seriesOrder = nextOrder,
                keypadVisible = false,
                activeField = null
            )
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
        clearActiveToolResult(ToolId.TANGENT_AREA)
        _uiState.update { s ->
            val prevDefaultF = if (s.tanAreaMode == TangentAreaMode.TANGENT) DEFAULT_TANGENT_F else DEFAULT_AREA_F
            val prevDefaultSecond = if (s.tanAreaMode == TangentAreaMode.TANGENT) DEFAULT_TANGENT_X0 else DEFAULT_AREA_G
            val nextDefaultF = if (mode == TangentAreaMode.TANGENT) DEFAULT_TANGENT_F else DEFAULT_AREA_F
            val nextDefaultSecond = if (mode == TangentAreaMode.TANGENT) DEFAULT_TANGENT_X0 else DEFAULT_AREA_G

            val nextF = if (s.tanAreaF.trim().isEmpty() || s.tanAreaF.trim() == prevDefaultF) {
                nextDefaultF
            } else {
                s.tanAreaF
            }
            val nextSecond = if (s.tanAreaSecond.trim().isEmpty() || s.tanAreaSecond.trim() == prevDefaultSecond) {
                nextDefaultSecond
            } else {
                s.tanAreaSecond
            }

            if (mode == TangentAreaMode.TANGENT) {
                s.copy(
                    tanAreaMode = mode,
                    tanAreaF = nextF,
                    tanAreaSecond = nextSecond,
                    keypadVisible = false,
                    activeField = null
                )
            } else {
                s.copy(
                    tanAreaMode = mode,
                    tanAreaF = nextF,
                    tanAreaSecond = nextSecond,
                    tanAreaXMin = s.tanAreaXMin.ifBlank { "0" },
                    tanAreaXMax = s.tanAreaXMax.ifBlank { "1" },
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
        clearActiveToolResult(ToolId.MULTI_INTEGRAL)
        val (defaultIntegrand, bounds) = when (coord) {
            MultiCoord.CART -> DEFAULT_MULTI_CART to listOf(
                MultiBound("y", "0", "x"),
                MultiBound("x", "0", "1")
            )
            MultiCoord.POLAR -> DEFAULT_MULTI_POLAR to listOf(
                MultiBound("r", "0", "2"),
                MultiBound("theta", "0", "2*pi")
            )
            MultiCoord.CYL -> DEFAULT_MULTI_CYL to listOf(
                MultiBound("z", "0", "1"),
                MultiBound("r", "0", "2"),
                MultiBound("theta", "0", "2*pi")
            )
            MultiCoord.SPH -> DEFAULT_MULTI_SPH to listOf(
                MultiBound("rho", "0", "1"),
                MultiBound("phi", "0", "pi"),
                MultiBound("theta", "0", "2*pi")
            )
        }
        _uiState.update { s ->
            val prevDefaultIntegrand = multiDefaultIntegrand(s.multiCoord)
            val nextIntegrand = if (s.multiIntegrand.trim().isEmpty() || s.multiIntegrand.trim() == prevDefaultIntegrand) {
                defaultIntegrand
            } else {
                s.multiIntegrand
            }
            s.copy(
                multiCoord = coord,
                multiIntegrand = nextIntegrand,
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
        val validationError = validateToolInputs(state, ToolId.MULTI_INTEGRAL, lang)
        if (validationError != null) {
            toolResults[ToolId.MULTI_INTEGRAL] = CachedToolResult(validationError, lang)
            _uiState.update { it.copy(isLoading = false, result = validationError, resultLang = lang) }
            return
        }
        val payload = ToolsPayloadBuilder.buildMultiSwap(state.multiIntegrand, state.multiBounds)
        executePayload(sympyBridge, ToolId.MULTI_INTEGRAL, payload, lang)
    }

    // -------------------------------------------------------------------------
    // 5. VECTOR_CALC
    // -------------------------------------------------------------------------

    fun setVectorCalcOp(op: VectorCalcOp) {
        clearActiveToolResult(ToolId.VECTOR_CALC)
        _uiState.update { s ->
            val scalarIsDefault = s.vecScalarExpr.trim() in setOf("", DEFAULT_VEC_GRAD, DEFAULT_VEC_LAP)
            val vectorTriple = Triple(s.vecFx.trim(), s.vecFy.trim(), s.vecFz.trim())
            val vectorIsDefault = vectorTriple == Triple("", "", "") ||
                vectorTriple == Triple("x^2*y", "y^2*z", "z^2*x") ||
                vectorTriple == Triple("-y", "x", "0")
            when (op) {
                VectorCalcOp.GRAD -> s.copy(
                    vectorCalcOp = op,
                    vecScalarExpr = if (scalarIsDefault) DEFAULT_VEC_GRAD else s.vecScalarExpr,
                    keypadVisible = false,
                    activeField = null
                )
                VectorCalcOp.LAP -> s.copy(
                    vectorCalcOp = op,
                    vecScalarExpr = if (scalarIsDefault) DEFAULT_VEC_LAP else s.vecScalarExpr,
                    keypadVisible = false,
                    activeField = null
                )
                VectorCalcOp.DIV -> s.copy(
                    vectorCalcOp = op,
                    vecFx = if (vectorIsDefault) "x^2*y" else s.vecFx,
                    vecFy = if (vectorIsDefault) "y^2*z" else s.vecFy,
                    vecFz = if (vectorIsDefault) "z^2*x" else s.vecFz,
                    keypadVisible = false,
                    activeField = null
                )
                VectorCalcOp.CURL -> s.copy(
                    vectorCalcOp = op,
                    vectorCalc3d = true,
                    vecFx = if (vectorIsDefault) "-y" else s.vecFx,
                    vecFy = if (vectorIsDefault) "x" else s.vecFy,
                    vecFz = if (vectorIsDefault) "0" else s.vecFz,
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
        clearActiveToolResult(ToolId.VECTORS_3D)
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
                invalidMatrixCells = emptySet(),
                keypadVisible = false,
                activeField = null
            )
        }
    }

    fun selectMatrixOp(op: String) {
        clearActiveToolResult(ToolId.MATRIX)
        _uiState.update {
            it.copy(
                selectedMatrixOp = op,
                invalidMatrixCells = emptySet(),
                keypadVisible = false,
                activeField = null
            )
        }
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
                invalidMatrixCells = emptySet(),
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
        clearActiveToolResult(ToolId.KINEMATICS)
        _uiState.update { it.copy(kinematicsMode = mode, keypadVisible = false, activeField = null) }
    }

    fun clearSuvatField(symbol: String) {
        val isClearingActive = (_uiState.value.activeField as? ActiveEditorField.SuvatField)?.symbol == symbol
        if (isClearingActive) {
            editBuffer.clear()
        }
        _uiState.update { s ->
            val updated = when (symbol) {
                "s" -> s.copy(suvatS = "")
                "u" -> s.copy(suvatU = "")
                "v" -> s.copy(suvatV = "")
                "a" -> s.copy(suvatA = "")
                else -> s.copy(suvatT = "")
            }
            if (isClearingActive) {
                updated.copy(
                    keypadVisible = false,
                    activeField = null,
                    activeEditorLatex = "",
                    activeEditorCursorProgress = 1f
                )
            } else {
                updated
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
        clearActiveToolResult(ToolId.ODE_TRANSFORMS)
        val nextDefaultExpr = odeDefaultExpr(op)
        _uiState.update { s ->
            val prevDefaultExpr = odeDefaultExpr(s.odeOp)
            val nextExpr = if (s.odeExpr.trim().isEmpty() || s.odeExpr.trim() == prevDefaultExpr) {
                nextDefaultExpr
            } else {
                s.odeExpr
            }
            s.copy(odeOp = op, odeExpr = nextExpr, keypadVisible = false, activeField = null)
        }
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
        val token = if (ch == ",") "." else ch
        _uiState.update { s ->
            val cur = s.statsEntryBuffer
            val next = when (token) {
                "AC" -> ""
                "DEL" -> if (cur.isNotEmpty()) cur.dropLast(1) else ""
                "-" -> if (cur.startsWith("-")) cur.drop(1) else "-$cur"
                "." -> if (cur.contains('.')) cur else if (cur.isEmpty() || cur == "-") "${cur}0." else "$cur."
                else -> cur + token
            }
            s.copy(statsEntryBuffer = next)
        }
    }

    fun commitStatsEntry() {
        _uiState.update { s ->
            val v = normalizeDecimalInput(s.statsEntryBuffer).trim()
            if (v.isEmpty() || !NUMERIC_INPUT_REGEX.matches(v)) return@update s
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
        clearActiveToolResult(ToolId.UNITS)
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
        val token = if (ch == ",") "." else ch
        _uiState.update { state ->
            val cur = state.unitValue
            val next = when (token) {
                "AC" -> ""
                "DEL" -> if (cur.isNotEmpty()) cur.dropLast(1) else ""
                "-" -> if (cur.startsWith("-")) cur.drop(1) else "-$cur"
                "." -> if (cur.contains('.')) cur else if (cur.isEmpty() || cur == "-") "${cur}0." else "$cur."
                else -> cur + token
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
        cancelActiveSolve(sympyBridge)
        val token = ++requestToken
        activeSympyBridge = sympyBridge
        activeJob = viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        practiceError = null,
                        practiceCheckResult = null,
                        practiceCheckLang = null,
                        practiceAnswerRevealed = false,
                        practiceHintResult = null,
                        practiceHintLang = null,
                        practiceStepsResult = null,
                        practiceStepsLang = null,
                        keypadVisible = false,
                        activeField = null
                    )
                }
                val res = sympyBridge.run(
                    kind = payload.kind,
                    a = payload.a,
                    lang = lang
                )
                if (token != requestToken) return@launch
                applyPracticeGenerationResult(res, state.practiceTopic, lang)
            } finally {
                if (token == requestToken) {
                    activeSympyBridge = null
                    activeJob = null
                }
            }
        }
    }

    internal fun applyPracticeGenerationResult(res: SympyResult, requestedTopic: String, lang: String) {
        if (!res.ok || res.error || res.expr.isBlank()) {
            val isPt = lang.trim().lowercase().startsWith("pt")
            val rawDetail = Translator.sanitizeZeroArabic(
                res.errorMessage.ifBlank { res.result }.trim()
            )
            val errorMsg = rawDetail.ifBlank {
                if (isPt) "Não foi possível gerar um exercício agora. Tente novamente."
                else "Could not generate a practice problem right now. Please try again."
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    practiceError = errorMsg,
                    practiceProblemText = "",
                    practiceProblemLang = null,
                    practiceProblemExpr = "",
                    practiceUserAnswer = "",
                    practiceCheckResult = null,
                    practiceCheckLang = null,
                    practiceAnswerRevealed = false,
                    practiceHintResult = null,
                    practiceHintLang = null,
                    practiceStepsResult = null,
                    practiceStepsLang = null
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                isLoading = false,
                practiceError = null,
                practiceProblemText = res.problem,
                practiceProblemLang = lang,
                practiceProblemExpr = res.expr,
                practiceActiveTopic = res.topic.ifBlank { requestedTopic },
                practiceUserAnswer = "",
                practiceCheckResult = null,
                practiceCheckLang = null,
                practiceAnswerRevealed = false,
                practiceHintResult = null,
                practiceHintLang = null,
                practiceStepsResult = null,
                practiceStepsLang = null
            )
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
        cancelActiveSolve(sympyBridge)
        val token = ++requestToken
        activeSympyBridge = sympyBridge
        activeJob = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val res = sympyBridge.run(
                    kind = payload.kind,
                    a = payload.a,
                    b = payload.b,
                    c = payload.c,
                    lang = lang
                )
                if (token != requestToken) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        practiceCheckResult = res,
                        practiceCheckLang = lang,
                        practiceAnswerRevealed = false
                    )
                }
            } finally {
                if (token == requestToken) {
                    activeSympyBridge = null
                    activeJob = null
                }
            }
        }
    }

    fun requestPracticeHint(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        if (state.practiceProblemExpr.isBlank()) return
        val payload = ToolsPayloadBuilder.buildPracticeHint(
            topic = state.practiceActiveTopic,
            problemExpr = state.practiceProblemExpr
        )
        cancelActiveSolve(sympyBridge)
        val token = ++requestToken
        activeSympyBridge = sympyBridge
        activeJob = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val res = sympyBridge.run(
                    kind = payload.kind,
                    a = payload.a,
                    b = payload.b,
                    lang = lang
                )
                if (token != requestToken) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        practiceHintResult = res,
                        practiceHintLang = lang
                    )
                }
            } finally {
                if (token == requestToken) {
                    activeSympyBridge = null
                    activeJob = null
                }
            }
        }
    }

    fun revealPracticeAnswer(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        if (state.practiceProblemExpr.isBlank()) return
        val payload = ToolsPayloadBuilder.buildPracticeReveal(
            topic = state.practiceActiveTopic,
            problemExpr = state.practiceProblemExpr
        )
        cancelActiveSolve(sympyBridge)
        val token = ++requestToken
        activeSympyBridge = sympyBridge
        activeJob = viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        keypadVisible = false,
                        activeField = null
                    )
                }
                val res = sympyBridge.run(
                    kind = payload.kind,
                    a = payload.a,
                    b = payload.b,
                    lang = lang
                )
                if (token != requestToken) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        practiceCheckResult = res,
                        practiceCheckLang = lang,
                        practiceAnswerRevealed = res.ok && !res.error
                    )
                }
            } finally {
                if (token == requestToken) {
                    activeSympyBridge = null
                    activeJob = null
                }
            }
        }
    }

    fun openPracticeSteps(
        sympyBridge: SympyBridge,
        lang: String,
        onStepsReady: (SympyResult) -> Unit = {}
    ) {
        val state = _uiState.value
        if (state.practiceProblemExpr.isBlank()) return
        val cached = state.practiceStepsResult
        if (cached != null && state.practiceStepsLang == lang && cached.ok && !cached.error) {
            onStepsReady(cached)
            return
        }
        val payload = ToolsPayloadBuilder.buildPracticeSteps(
            topic = state.practiceActiveTopic,
            problemExpr = state.practiceProblemExpr
        )
        cancelActiveSolve(sympyBridge)
        val token = ++requestToken
        activeSympyBridge = sympyBridge
        activeJob = viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val res = sympyBridge.run(
                    kind = payload.kind,
                    a = payload.a,
                    b = payload.b,
                    c = payload.c,
                    d = payload.d,
                    lang = lang
                )
                if (token != requestToken) return@launch
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        practiceStepsResult = res,
                        practiceStepsLang = lang
                    )
                }
                if (res.ok && !res.error) {
                    onStepsReady(res)
                }
            } finally {
                if (token == requestToken) {
                    activeSympyBridge = null
                    activeJob = null
                }
            }
        }
    }

    companion object {
        private const val DEFAULT_TAYLOR_EXPR = "sin(x)"
        private const val DEFAULT_TAYLOR_PARAM = "0"
        private const val DEFAULT_FOURIER_EXPR = "x"
        private const val DEFAULT_FOURIER_PARAM = "pi"
        private const val DEFAULT_TANGENT_F = "x^2 + 1"
        private const val DEFAULT_TANGENT_X0 = "2"
        private const val DEFAULT_AREA_F = "x"
        private const val DEFAULT_AREA_G = "x^2"
        private const val DEFAULT_MULTI_CART = "x*y"
        private const val DEFAULT_MULTI_POLAR = "x^2 + y^2"
        private const val DEFAULT_MULTI_CYL = "z*r"
        private const val DEFAULT_MULTI_SPH = "1"
        private const val DEFAULT_VEC_GRAD = "x^2*y + y*z^2"
        private const val DEFAULT_VEC_LAP = "x^2 + y^2 + z^2"

        internal val NUMERIC_INPUT_REGEX = Regex("^[+-]?\\d+(?:\\.\\d+)?$")

        internal fun normalizeDecimalInput(raw: String): String =
            raw.replace(',', '.')

        private fun multiDefaultIntegrand(coord: MultiCoord): String = when (coord) {
            MultiCoord.CART -> DEFAULT_MULTI_CART
            MultiCoord.POLAR -> DEFAULT_MULTI_POLAR
            MultiCoord.CYL -> DEFAULT_MULTI_CYL
            MultiCoord.SPH -> DEFAULT_MULTI_SPH
        }

        private fun odeDefaultExpr(op: String): String = when (op) {
            "ode" -> "y' + 2*y = e^(-x)"
            "laplace" -> "t^2*e^(-3*t)"
            "ilaplace" -> "1/(s^2+4)"
            "ftrans" -> "e^(-abs(t))"
            "iftrans" -> "1/(1+w^2)"
            "ztrans" -> "2^n"
            "iztrans" -> "z/(z-2)"
            else -> "y' + 2*y = e^(-x)"
        }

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

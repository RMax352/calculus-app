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
import org.json.JSONArray
import org.json.JSONObject

enum class ToolTab {
    MULTI,
    MATRIX,
    ODE_TRANS,
    UNITS,
    PRACTICE
}

enum class MultiCoord(val wire: String) {
    CART("cart"),
    POLAR("polar"),
    CYL("cyl"),
    SPH("sph")
}

data class MultiBound(
    val variable: String,
    val lo: String,
    val hi: String
)

enum class MultiEditTarget {
    NONE,
    INTEGRAND,
    BOUND_LO,
    BOUND_HI
}

enum class UnitCategory(val units: List<String>) {
    LENGTH(listOf("m", "cm", "mm", "km", "in", "ft", "yd", "mi")),
    SPEED(listOf("m/s", "km/h", "mph", "knot")),
    TEMP(listOf("C", "F", "K")),
    PRESSURE(listOf("Pa", "kPa", "MPa", "bar", "atm", "psi")),
    MASS(listOf("kg", "g", "mg", "ton", "lb")),
    ENERGY(listOf("J", "kJ", "MJ", "cal", "Wh", "kWh"))
}

data class ToolsUiState(
    val activeTab: ToolTab = ToolTab.MULTI,
    val isLoading: Boolean = false,
    val result: SympyResult? = null,
    val keypadVisible: Boolean = false,
    val activeEditorLatex: String = "",

    // Multi-integral state
    val multiIntegrand: String = "x*y",
    val multiCoord: MultiCoord = MultiCoord.CART,
    val multiBounds: List<MultiBound> = listOf(
        MultiBound("x", "0", "1"),
        MultiBound("y", "0", "x")
    ),
    val multiEditTarget: MultiEditTarget = MultiEditTarget.NONE,
    val multiEditBoundIndex: Int = 0,

    // Matrix state (1x1..5x5)
    val matrixRows: Int = 2,
    val matrixCols: Int = 2,
    val matrixGrid: List<List<String>> = listOf(
        listOf("1", "2"),
        listOf("3", "4")
    ),
    val selectedMatrixOp: String = "det",
    val editingCell: Pair<Int, Int>? = null,

    // ODEs & Transforms state
    val odeOp: String = "ode",
    val odeExpr: String = "y' + y = 0",

    // Units state
    val unitCategory: UnitCategory = UnitCategory.SPEED,
    val unitValue: String = "100",
    val unitFrom: String = "km/h",
    val unitTo: String = "m/s",

    // Practice state
    val practiceTopic: String = "diff",
    val practiceLevel: Int = 1,
    val practiceProblemText: String = "",
    val practiceProblemExpr: String = "",
    val practiceActiveTopic: String = "diff",
    val practiceUserAnswer: String = "",
    val practiceCheckResult: SympyResult? = null
)

class ToolsViewModel : ViewModel() {

    private val editBuffer = ExprBuffer()
    private val tabResults = mutableMapOf<ToolTab, SympyResult?>()

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    fun selectTab(tab: ToolTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                result = tabResults[tab],
                keypadVisible = false,
                multiEditTarget = MultiEditTarget.NONE,
                editingCell = null
            )
        }
    }

    fun hideKeypad() {
        _uiState.update {
            it.copy(
                keypadVisible = false,
                multiEditTarget = MultiEditTarget.NONE,
                editingCell = null
            )
        }
    }

    private fun openEditorWith(raw: String) {
        editBuffer.setExpression(raw)
        _uiState.update {
            it.copy(
                keypadVisible = true,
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
        when (state.activeTab) {
            ToolTab.MULTI -> {
                hideKeypad()
                computeMulti(sympyBridge, lang)
            }
            ToolTab.MATRIX -> {
                val cell = state.editingCell
                if (cell != null) {
                    val (r, c) = cell
                    val nextC = (c + 1) % state.matrixCols
                    val nextR = if (nextC == 0) (r + 1) % state.matrixRows else r
                    if (r == state.matrixRows - 1 && c == state.matrixCols - 1) {
                        hideKeypad()
                        computeMatrix(sympyBridge, lang)
                    } else {
                        editMatrixCell(nextR, nextC)
                    }
                } else {
                    hideKeypad()
                }
            }
            ToolTab.ODE_TRANS -> {
                hideKeypad()
                computeOdeOrTransform(sympyBridge, lang)
            }
            ToolTab.UNITS -> {
                computeUnits(sympyBridge, lang)
            }
            ToolTab.PRACTICE -> {
                hideKeypad()
                checkPracticeAnswer(sympyBridge, lang)
            }
        }
    }

    private fun syncEditorToActiveField() {
        val text = (editBuffer.toRustExpr() ?: editBuffer.toSympyCmd())
            .replace(", ", ",")
        val tex = editBuffer.toLatex(showCursor = true)
        val state = _uiState.value

        when (state.activeTab) {
            ToolTab.MULTI -> {
                when (state.multiEditTarget) {
                    MultiEditTarget.INTEGRAND -> _uiState.update {
                        it.copy(multiIntegrand = text, activeEditorLatex = tex)
                    }
                    MultiEditTarget.BOUND_LO -> {
                        val idx = state.multiEditBoundIndex
                        val updated = state.multiBounds.mapIndexed { i, b ->
                            if (i == idx) b.copy(lo = text) else b
                        }
                        _uiState.update { it.copy(multiBounds = updated, activeEditorLatex = tex) }
                    }
                    MultiEditTarget.BOUND_HI -> {
                        val idx = state.multiEditBoundIndex
                        val updated = state.multiBounds.mapIndexed { i, b ->
                            if (i == idx) b.copy(hi = text) else b
                        }
                        _uiState.update { it.copy(multiBounds = updated, activeEditorLatex = tex) }
                    }
                    MultiEditTarget.NONE -> Unit
                }
            }
            ToolTab.MATRIX -> {
                val cell = state.editingCell ?: return
                val (r, c) = cell
                val updated = state.matrixGrid.mapIndexed { ri, row ->
                    if (ri == r) {
                        row.mapIndexed { ci, v -> if (ci == c) text else v }
                    } else {
                        row
                    }
                }
                _uiState.update { it.copy(matrixGrid = updated, activeEditorLatex = tex) }
            }
            ToolTab.ODE_TRANS -> {
                _uiState.update { it.copy(odeExpr = text, activeEditorLatex = tex) }
            }
            ToolTab.UNITS -> {
                _uiState.update { it.copy(unitValue = text, activeEditorLatex = tex) }
            }
            ToolTab.PRACTICE -> {
                _uiState.update { it.copy(practiceUserAnswer = text, activeEditorLatex = tex) }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tool 1: Multiple Integrals
    // -------------------------------------------------------------------------

    fun setMultiCoord(coord: MultiCoord) {
        val (integrand, bounds) = when (coord) {
            MultiCoord.CART -> "x*y" to listOf(MultiBound("x", "0", "1"), MultiBound("y", "0", "x"))
            MultiCoord.POLAR -> "x^2+y^2" to listOf(MultiBound("r", "0", "2"), MultiBound("theta", "0", "2*pi"))
            MultiCoord.CYL -> "z*r" to listOf(
                MultiBound("z", "0", "1"),
                MultiBound("r", "0", "2"),
                MultiBound("theta", "0", "2*pi")
            )
            MultiCoord.SPH -> "rho^2" to listOf(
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
                multiEditTarget = MultiEditTarget.NONE
            )
        }
    }

    fun toggle3dCartesian() {
        val cur = _uiState.value
        if (cur.multiCoord != MultiCoord.CART) return
        val nextBounds = if (cur.multiBounds.size == 2) {
            cur.multiBounds + MultiBound("z", "0", "1")
        } else {
            cur.multiBounds.take(2)
        }
        _uiState.update { it.copy(multiBounds = nextBounds) }
    }

    fun editMultiIntegrand() {
        _uiState.update { it.copy(multiEditTarget = MultiEditTarget.INTEGRAND) }
        openEditorWith(_uiState.value.multiIntegrand)
    }

    fun editMultiBound(index: Int, isUpper: Boolean) {
        val bound = _uiState.value.multiBounds.getOrNull(index) ?: return
        _uiState.update {
            it.copy(
                multiEditTarget = if (isUpper) MultiEditTarget.BOUND_HI else MultiEditTarget.BOUND_LO,
                multiEditBoundIndex = index
            )
        }
        openEditorWith(if (isUpper) bound.hi else bound.lo)
    }

    fun computeMulti(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        val integrand = state.multiIntegrand.ifBlank { "1" }
        val specArray = buildSpecJsonArray(state.multiBounds)
        val payload = JSONObject()
            .put("coord", state.multiCoord.wire)
            .put("spec", specArray)
            .toString()
        runSympyTool(sympyBridge, "multi", integrand, payload, lang)
    }

    fun swapMultiOrder(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        if (state.multiBounds.size != 2 || state.multiCoord != MultiCoord.CART) return
        val integrand = state.multiIntegrand.ifBlank { "1" }
        val specArray = buildSpecJsonArray(state.multiBounds)
        runSympyTool(sympyBridge, "swap", integrand, specArray.toString(), lang)
    }

    private fun buildSpecJsonArray(bounds: List<MultiBound>): JSONArray {
        val arr = JSONArray()
        for (b in bounds) {
            arr.put(JSONArray().apply {
                put(b.variable)
                put(b.lo.ifBlank { "0" })
                put(b.hi.ifBlank { "1" })
            })
        }
        return arr
    }

    // -------------------------------------------------------------------------
    // Tool 2: Matrices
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
        _uiState.update {
            it.copy(
                matrixRows = newR,
                matrixCols = newC,
                matrixGrid = newGrid,
                editingCell = null,
                keypadVisible = false
            )
        }
    }

    fun editMatrixCell(row: Int, col: Int) {
        val valStr = _uiState.value.matrixGrid.getOrNull(row)?.getOrNull(col) ?: "0"
        _uiState.update { it.copy(editingCell = row to col) }
        openEditorWith(valStr)
    }

    fun selectMatrixOp(op: String) {
        _uiState.update { it.copy(selectedMatrixOp = op) }
    }

    fun computeMatrix(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        val serialized = state.matrixGrid.joinToString(prefix = "[", postfix = "]", separator = ",") { row ->
            row.joinToString(prefix = "[", postfix = "]", separator = ",") { cell ->
                cell.trim().ifEmpty { "0" }
            }
        }
        runSympyTool(sympyBridge, "matrix", serialized, state.selectedMatrixOp, lang)
    }

    // -------------------------------------------------------------------------
    // Tool 3: ODEs & Transforms
    // -------------------------------------------------------------------------

    fun selectOdeOp(op: String) {
        val defaultExpr = when (op) {
            "ode" -> "y' + y = 0"
            "laplace" -> "t^2*e^(-3*t)"
            "ilaplace" -> "1/(s^2+4)"
            "ftrans" -> "e^(-abs(t))"
            "iftrans" -> "1/(1+w^2)"
            "ztrans" -> "2^n"
            "iztrans" -> "z/(z-2)"
            else -> "y' + y = 0"
        }
        _uiState.update { it.copy(odeOp = op, odeExpr = defaultExpr, keypadVisible = false) }
    }

    fun setOdePreset(expr: String) {
        _uiState.update { it.copy(odeExpr = expr, keypadVisible = false) }
    }

    fun editOdeExpr() {
        openEditorWith(_uiState.value.odeExpr)
    }

    fun computeOdeOrTransform(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        if (state.odeExpr.isBlank()) return
        runSympyTool(sympyBridge, state.odeOp, state.odeExpr, "", lang)
    }

    // -------------------------------------------------------------------------
    // Tool 4: Units
    // -------------------------------------------------------------------------

    fun selectUnitCategory(cat: UnitCategory) {
        val from = cat.units.first()
        val to = cat.units.getOrElse(1) { cat.units.first() }
        _uiState.update {
            it.copy(unitCategory = cat, unitFrom = from, unitTo = to)
        }
    }

    fun setUnitFrom(unit: String) {
        _uiState.update { it.copy(unitFrom = unit) }
    }

    fun setUnitTo(unit: String) {
        _uiState.update { it.copy(unitTo = unit) }
    }

    fun swapUnits() {
        _uiState.update { it.copy(unitFrom = it.unitTo, unitTo = it.unitFrom) }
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
            state.copy(unitValue = next)
        }
    }

    fun computeUnits(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        val v = state.unitValue.trim().ifEmpty { "1" }
        if (state.unitCategory == UnitCategory.TEMP) {
            if (state.unitFrom == state.unitTo) {
                val res = SympyResult(
                    ok = true,
                    title = if (lang.startsWith("pt")) "Conversão de temperatura" else "Temperature conversion",
                    result = "$v ${state.unitTo}"
                )
                tabResults[ToolTab.UNITS] = res
                _uiState.update { it.copy(result = res) }
                return
            }
            runSympyTool(sympyBridge, "smart", "$v ${state.unitFrom} to ${state.unitTo}", "", lang)
        } else {
            runSympyTool(sympyBridge, "units", "$v ${state.unitFrom} to ${state.unitTo}", "", lang)
        }
    }

    // -------------------------------------------------------------------------
    // Tool 5: Practice
    // -------------------------------------------------------------------------

    fun selectPracticeTopic(topic: String) {
        _uiState.update { it.copy(practiceTopic = topic) }
    }

    fun selectPracticeLevel(level: Int) {
        _uiState.update { it.copy(practiceLevel = level.coerceIn(1, 3)) }
    }

    fun editPracticeAnswer() {
        openEditorWith(_uiState.value.practiceUserAnswer)
    }

    fun generatePracticeProblem(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, practiceCheckResult = null) }
            val res = sympyBridge.run(
                kind = "practice",
                a = "${state.practiceTopic}:${state.practiceLevel}",
                lang = lang
            )
            _uiState.update {
                it.copy(
                    isLoading = false,
                    practiceProblemText = res.problem,
                    practiceProblemExpr = res.expr,
                    practiceActiveTopic = res.topic.ifBlank { state.practiceTopic },
                    practiceUserAnswer = "",
                    practiceCheckResult = null
                )
            }
        }
    }

    fun checkPracticeAnswer(sympyBridge: SympyBridge, lang: String) {
        val state = _uiState.value
        if (state.practiceProblemExpr.isBlank() || state.practiceUserAnswer.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = sympyBridge.run(
                kind = "check",
                a = state.practiceActiveTopic,
                b = state.practiceProblemExpr,
                c = state.practiceUserAnswer,
                lang = lang
            )
            _uiState.update { it.copy(isLoading = false, practiceCheckResult = res) }
        }
    }

    private fun runSympyTool(
        sympyBridge: SympyBridge,
        kind: String,
        a: String,
        b: String,
        lang: String
    ) {
        val targetTab = _uiState.value.activeTab
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val res = sympyBridge.run(kind = kind, a = a, b = b, lang = lang)
            tabResults[targetTab] = res
            _uiState.update {
                it.copy(
                    isLoading = false,
                    result = if (it.activeTab == targetTab) res else it.result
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

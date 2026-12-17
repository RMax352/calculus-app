package com.ahmed.calculus.ui.screens.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.history.HistoryItem
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.rust.RustBridge
import com.ahmed.calculus.core.rust.ScalarEvaluator
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.sympy.SuggestItem
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CalculatorUiState(
    val exprLatex: String = "",
    val exprRaw: String = "",
    val isEmpty: Boolean = true,
    val liveScalar: String = "",
    val sympyResult: SympyResult? = null,
    val isSolving: Boolean = false,
    val showStepsSheet: Boolean = false,
    val showInlineHistory: Boolean = false,
    val graphableExpr: String? = null
)

class CalculatorViewModel(
    private val sympyBridge: SympyBridge,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
    private val scalarEvaluator: ScalarEvaluator = ScalarEvaluator(RustBridge::evalScalar),
    private val evalDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val exprBuffer = ExprBuffer()
    private var currentSettings = AppSettings()
    private var liveEvalJob: Job? = null
    private var solveJob: Job? = null

    private val _uiState = MutableStateFlow(CalculatorUiState(exprLatex = exprBuffer.toLatex(true)))
    val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

    val history = historyRepository.history
    val isSympyReady = sympyBridge.isReady

    fun onSettingsUpdated(settings: AppSettings) {
        val calcSettingsChanged = settings.angleMode != currentSettings.angleMode ||
            settings.outputNotation != currentSettings.outputNotation ||
            settings.precision != currentSettings.precision ||
            settings.decimalSeparator != currentSettings.decimalSeparator
        currentSettings = settings
        if (calcSettingsChanged) {
            triggerLiveScalarEval()
        }
    }

    fun onInsertToken(token: MathKeyToken) {
        exprBuffer.insertToken(token)
        syncBufferState(clearSympyResult = true)
        triggerLiveScalarEval()
    }

    fun onBackspace() {
        if (exprBuffer.backspace()) {
            syncBufferState(clearSympyResult = true)
            triggerLiveScalarEval()
        }
    }

    fun onClear() {
        liveEvalJob?.cancel()
        solveJob?.cancel()
        exprBuffer.clear()
        _uiState.value = CalculatorUiState(
            exprLatex = exprBuffer.toLatex(showCursor = true),
            exprRaw = "",
            isEmpty = true,
            liveScalar = "",
            sympyResult = null,
            isSolving = false,
            showStepsSheet = false,
            showInlineHistory = false,
            graphableExpr = null
        )
    }

    fun setExpression(rawText: String, autoSubmit: Boolean = false) {
        if (rawText.isBlank()) return
        exprBuffer.setExpression(rawText)
        syncBufferState(clearSympyResult = true, closeHistory = true)
        triggerLiveScalarEval()
        if (autoSubmit) {
            onSubmit()
        }
    }

    fun insertHistoryItem(item: HistoryItem) {
        setExpression(item.expression, autoSubmit = false)
    }

    fun toggleInlineHistory(forceShow: Boolean? = null) {
        _uiState.update { state ->
            state.copy(showInlineHistory = forceShow ?: !state.showInlineHistory)
        }
    }

    fun setShowStepsSheet(show: Boolean) {
        _uiState.update { it.copy(showStepsSheet = show) }
    }

    fun cycleAngleMode() {
        val next = currentSettings.angleMode.next()
        viewModelScope.launch {
            settingsRepository.setAngleMode(next)
            sympyBridge.setAngle(next.wireValue)
        }
    }

    fun onSubmit() {
        val cmd = exprBuffer.toSympyCmd().trim()
        if (cmd.isEmpty()) return
        val plainLatex = exprBuffer.toLatex(showCursor = false)
        val rustExpr = exprBuffer.toRustExpr()
        val settingsSnap = currentSettings

        solveJob?.cancel()
        solveJob = viewModelScope.launch {
            // Immediate Rust evaluation first when scalar-compatible
            val immediateScalar = if (rustExpr != null) {
                withContext(evalDispatcher) {
                    scalarEvaluator.evalScalar(
                        expr = rustExpr,
                        angleMode = settingsSnap.angleMode,
                        notation = settingsSnap.outputNotation,
                        precision = settingsSnap.precision,
                        decimalSeparator = settingsSnap.decimalSeparator
                    )
                }
            } else {
                null
            }

            if (immediateScalar != null && immediateScalar.ok) {
                _uiState.update {
                    it.copy(
                        liveScalar = immediateScalar.formatted,
                        isSolving = true,
                        showInlineHistory = false
                    )
                }
            } else {
                _uiState.update { it.copy(isSolving = true, showInlineHistory = false) }
            }

            val res = sympyBridge.run(
                kind = "smart",
                a = cmd,
                lang = settingsSnap.language.code
            )

            val displayResult = res.result.ifBlank {
                if (immediateScalar?.ok == true) immediateScalar.formatted else ""
            }
            val graphExpr = inferGraphableExpr(cmd, res)

            _uiState.update {
                it.copy(
                    sympyResult = res,
                    isSolving = false,
                    graphableExpr = graphExpr
                )
            }

            if (res.ok && !res.error && displayResult.isNotBlank()) {
                val commitVal = res.decimal.ifBlank { res.result }
                launch { sympyBridge.commitAns(commitVal) }
                launch {
                    historyRepository.addEntry(
                        expression = cmd,
                        latex = plainLatex,
                        result = displayResult,
                        resultLatex = res.latex,
                        graphableExpr = graphExpr
                    )
                }
            } else if (immediateScalar?.ok == true) {
                launch {
                    historyRepository.addEntry(
                        expression = cmd,
                        latex = plainLatex,
                        result = immediateScalar.formatted,
                        resultLatex = "",
                        graphableExpr = graphExpr
                    )
                }
            }
        }
    }

    fun runSuggestion(item: SuggestItem) {
        if (item.k.isBlank()) return
        val settingsSnap = currentSettings
        solveJob?.cancel()
        solveJob = viewModelScope.launch {
            _uiState.update { it.copy(isSolving = true) }
            val res = sympyBridge.run(
                kind = item.k,
                a = item.a,
                b = item.b,
                c = item.c,
                lang = settingsSnap.language.code
            )
            val graphExpr = inferGraphableExpr(item.a.ifBlank { _uiState.value.exprRaw }, res)
            _uiState.update {
                it.copy(
                    sympyResult = res,
                    isSolving = false,
                    graphableExpr = graphExpr
                )
            }
        }
    }

    private fun syncBufferState(clearSympyResult: Boolean, closeHistory: Boolean = false) {
        val raw = exprBuffer.toSympyCmd()
        val latex = exprBuffer.toLatex(showCursor = true)
        _uiState.update { state ->
            state.copy(
                exprLatex = latex,
                exprRaw = raw,
                isEmpty = exprBuffer.isEmpty(),
                sympyResult = if (clearSympyResult) null else state.sympyResult,
                showStepsSheet = if (clearSympyResult) false else state.showStepsSheet,
                showInlineHistory = if (closeHistory) false else state.showInlineHistory,
                graphableExpr = inferGraphableExpr(raw, null)
            )
        }
    }

    private fun triggerLiveScalarEval() {
        val rustExpr = exprBuffer.toRustExpr()
        if (rustExpr == null) {
            liveEvalJob?.cancel()
            _uiState.update { it.copy(liveScalar = "") }
            return
        }
        val settingsSnap = currentSettings
        liveEvalJob?.cancel()
        liveEvalJob = viewModelScope.launch {
            val res = withContext(evalDispatcher) {
                scalarEvaluator.evalScalar(
                    expr = rustExpr,
                    angleMode = settingsSnap.angleMode,
                    notation = settingsSnap.outputNotation,
                    precision = settingsSnap.precision,
                    decimalSeparator = settingsSnap.decimalSeparator
                )
            }
            _uiState.update { state ->
                state.copy(liveScalar = if (res.ok) res.formatted else "")
            }
        }
    }

    internal fun inferGraphableExpr(cmd: String, res: SympyResult?): String? {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty()) return null
        // Extract inner integrand/body if calculus wrapper, or direct expression with x
        val derivMatch = Regex("""^\s*d\s*/\s*d[a-zA-Z]\s*\((.+)\)\s*$""").matchEntire(trimmed)
        if (derivMatch != null) return derivMatch.groupValues[1].trim()

        val intMatch = Regex("""^\s*integral\s+(?:from\s+.+?\s+to\s+.+?\s+(?:of\s+)?)?(.+?)\s*dx\s*$""", RegexOption.IGNORE_CASE)
            .matchEntire(trimmed)
        if (intMatch != null) return intMatch.groupValues[1].trim()

        if (STANDALONE_X_REGEX.containsMatchIn(trimmed) && !trimmed.startsWith("lim ", ignoreCase = true) && !trimmed.startsWith("sum ", ignoreCase = true)) {
            return trimmed
        }
        val r = res?.result?.trim().orEmpty()
        if (STANDALONE_X_REGEX.containsMatchIn(r) && !r.contains("=") && r.length < 80) {
            return r
        }
        return null
    }

    companion object {
        private val STANDALONE_X_REGEX = Regex("""\bx\b""")
    }

    class Factory(
        private val sympyBridge: SympyBridge,
        private val settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CalculatorViewModel(sympyBridge, settingsRepository, historyRepository) as T
        }
    }
}

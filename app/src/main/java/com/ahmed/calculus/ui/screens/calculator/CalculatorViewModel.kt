package com.ahmed.calculus.ui.screens.calculator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.handoff.HandoffSanitizer
import com.ahmed.calculus.core.history.HistoryItem
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.rust.RustBridge
import com.ahmed.calculus.core.rust.ScalarEvalResult
import com.ahmed.calculus.core.rust.ScalarEvaluator
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.sympy.SuggestItem
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CalculatorUiState(
    val exprLatex: String = "",
    val exprSpoken: String = "",
    val exprRaw: String = "",
    val isEmpty: Boolean = true,
    val cursorProgress: Float = 1f,
    val liveScalar: String = "",
    val sympyResult: SympyResult? = null,
    val isSolving: Boolean = false,
    val showStepsSheet: Boolean = false,
    val showInlineHistory: Boolean = false,
    val graphableExpr: String? = null,
    val graphHandoff: GraphHandoffPayload? = null
)

internal typealias ParamScalarEvaluator = (
    expr: String,
    params: Map<String, Double>,
    angleMode: AngleMode,
    notation: OutputNotation,
    precision: Int,
    decimalSeparator: DecimalSeparator
) -> ScalarEvalResult

class CalculatorViewModel internal constructor(
    private val sympyBridge: SympyBridge,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
    private val scalarEvaluator: ParamScalarEvaluator,
    private val scopeOverride: CoroutineScope?,
    private val evalDispatcher: CoroutineDispatcher
) : ViewModel() {

    internal constructor(
        sympyBridge: SympyBridge,
        settingsRepository: SettingsRepository,
        historyRepository: HistoryRepository,
        scalarEvaluator: ScalarEvaluator = ScalarEvaluator(RustBridge::evalScalar),
        evalDispatcher: CoroutineDispatcher = Dispatchers.Default
    ) : this(
        sympyBridge = sympyBridge,
        settingsRepository = settingsRepository,
        historyRepository = historyRepository,
        scalarEvaluator = { expr, _, angleMode, notation, precision, decimalSeparator ->
            scalarEvaluator.evalScalar(expr, angleMode, notation, precision, decimalSeparator)
        },
        scopeOverride = null,
        evalDispatcher = evalDispatcher
    )

    constructor(
        sympyBridge: SympyBridge,
        settingsRepository: SettingsRepository,
        historyRepository: HistoryRepository
    ) : this(
        sympyBridge = sympyBridge,
        settingsRepository = settingsRepository,
        historyRepository = historyRepository,
        scalarEvaluator = defaultScalarEvaluator,
        scopeOverride = null,
        evalDispatcher = Dispatchers.Default
    )

    private val coroutineScope: CoroutineScope
        get() = scopeOverride ?: viewModelScope

    private val exprBuffer = ExprBuffer()
    private var currentSettings = AppSettings()
    private var lastAnsValue: Double? = null
    private var liveEvalJob: Job? = null
    private var solveJob: Job? = null
    private var overviewJob: Job? = null
    private var solveGeneration: Long = 0L

    private val _uiState = MutableStateFlow(
        CalculatorUiState(
            exprSpoken = exprBuffer.toSpokenText(isPortuguese = true)
        )
    )
    val uiState: StateFlow<CalculatorUiState> = _uiState.asStateFlow()

    val history = historyRepository.history
    val isSympyReady = sympyBridge.isReady

    fun onSettingsUpdated(settings: AppSettings) {
        val angleChanged = settings.angleMode != currentSettings.angleMode
        val calcSettingsChanged = angleChanged ||
            settings.outputNotation != currentSettings.outputNotation ||
            settings.precision != currentSettings.precision ||
            settings.decimalSeparator != currentSettings.decimalSeparator
        val languageChanged = settings.language != currentSettings.language
        currentSettings = settings
        if (languageChanged) {
            val isPt = settings.language.code.trim().lowercase().startsWith("pt")
            _uiState.update { it.copy(exprSpoken = exprBuffer.toSpokenText(isPt)) }
        }
        if (angleChanged) {
            cancelActiveSolve()
            overviewJob?.cancel()
            _uiState.update {
                it.copy(
                    sympyResult = null,
                    isSolving = false,
                    showStepsSheet = false
                )
            }
        }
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
        cancelActiveSolve()
        overviewJob?.cancel()
        exprBuffer.clear()
        val isPt = currentSettings.language.code.trim().lowercase().startsWith("pt")
        _uiState.value = CalculatorUiState(
            exprLatex = "",
            exprSpoken = exprBuffer.toSpokenText(isPt),
            exprRaw = "",
            isEmpty = true,
            cursorProgress = exprBuffer.cursorProgress(),
            liveScalar = "",
            sympyResult = null,
            isSolving = false,
            showStepsSheet = false,
            showInlineHistory = false,
            graphableExpr = null,
            graphHandoff = null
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
        sympyBridge.enqueueAngle(next.wireValue)
        onSettingsUpdated(currentSettings.copy(angleMode = next))
        coroutineScope.launch {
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
        val ansSnap = lastAnsValue

        liveEvalJob?.cancel()
        cancelActiveSolve()
        overviewJob?.cancel()
        val generation = ++solveGeneration
        solveJob = coroutineScope.launch {
            // Immediate Rust evaluation first when scalar-compatible
            val immediateScalar = evaluateRustScalarOrNull(
                rustExpr = rustExpr,
                ansValue = ansSnap,
                settings = settingsSnap
            )
            if (generation != solveGeneration) return@launch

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
            if (generation != solveGeneration) return@launch

            val displayResult = res.result.ifBlank {
                if (immediateScalar?.ok == true) immediateScalar.formatted else ""
            }
            val graphHandoff = inferGraphHandoff(cmd, res)
            val graphExpr = graphHandoff?.primaryExpression

            _uiState.update {
                it.copy(
                    sympyResult = res,
                    isSolving = false,
                    graphableExpr = graphExpr,
                    graphHandoff = graphHandoff
                )
            }

            if (res.ok && !res.error && res.pendingOv) {
                fetchOverviewSections(
                    ovArg = res.ovArg.ifBlank { cmd },
                    ovN = res.ovN,
                    lang = settingsSnap.language.code,
                    generation = generation
                )
            }

            if (res.ok && !res.error && displayResult.isNotBlank()) {
                lastAnsValue = parseFiniteDouble(res.decimal)
                    ?: parseFiniteDouble(res.result)
                    ?: immediateScalar?.takeIf { it.ok }?.value?.takeIf { it.isFinite() }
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
                immediateScalar.value?.takeIf { it.isFinite() }?.let { lastAnsValue = it }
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
        cancelActiveSolve()
        overviewJob?.cancel()
        val generation = ++solveGeneration
        solveJob = coroutineScope.launch {
            _uiState.update { it.copy(isSolving = true) }
            val res = sympyBridge.run(
                kind = item.k,
                a = item.a,
                b = item.b,
                c = item.c,
                lang = settingsSnap.language.code
            )
            if (generation != solveGeneration) return@launch
            val graphHandoff = inferGraphHandoff(item.a.ifBlank { _uiState.value.exprRaw }, res)
            _uiState.update {
                it.copy(
                    sympyResult = res,
                    isSolving = false,
                    graphableExpr = graphHandoff?.primaryExpression,
                    graphHandoff = graphHandoff
                )
            }
            if (res.ok && !res.error && res.pendingOv) {
                fetchOverviewSections(
                    ovArg = res.ovArg.ifBlank { item.a.ifBlank { _uiState.value.exprRaw } },
                    ovN = res.ovN,
                    lang = settingsSnap.language.code,
                    generation = generation
                )
            }
        }
    }

    private fun fetchOverviewSections(ovArg: String, ovN: Int, lang: String, generation: Long) {
        if (ovArg.isBlank()) return
        overviewJob?.cancel()
        overviewJob = coroutineScope.launch {
            val indices = if (ovN > 0) (0 until ovN).map { it.toString() } else listOf("")
            for (idx in indices) {
                val secRes = sympyBridge.run(
                    kind = "ovsec",
                    a = ovArg,
                    b = idx,
                    lang = lang,
                    timeoutSeconds = 10
                )
                if (generation != solveGeneration) return@launch
                if (secRes.ok && !secRes.error && secRes.sections.isNotEmpty()) {
                    _uiState.update { state ->
                        val current = state.sympyResult ?: return@update state
                        val activeArg = current.ovArg.ifBlank { current.input }
                        if (activeArg.isNotBlank() && activeArg != ovArg) return@update state
                        val existingTitles = current.sections.map { it.title }.toSet()
                        val newSections = secRes.sections.filter { it.title !in existingTitles }
                        if (newSections.isEmpty()) {
                            state
                        } else {
                            state.copy(sympyResult = current.copy(sections = current.sections + newSections))
                        }
                    }
                }
            }
            if (generation != solveGeneration) return@launch
            _uiState.update { state ->
                val current = state.sympyResult ?: return@update state
                val activeArg = current.ovArg.ifBlank { current.input }
                if (current.pendingOv && (activeArg.isBlank() || activeArg == ovArg)) {
                    state.copy(sympyResult = current.copy(pendingOv = false))
                } else {
                    state
                }
            }
        }
    }

    private fun cancelActiveSolve() {
        solveGeneration++
        val wasActive = solveJob?.isCompleted == false || overviewJob?.isCompleted == false
        solveJob?.cancel()
        solveJob = null
        overviewJob?.cancel()
        overviewJob = null
        if (wasActive) {
            sympyBridge.cancelAll()
        }
    }

    override fun onCleared() {
        cancelActiveSolve()
        super.onCleared()
    }

    private fun syncBufferState(clearSympyResult: Boolean, closeHistory: Boolean = false) {
        if (clearSympyResult) {
            cancelActiveSolve()
        }
        val raw = exprBuffer.toSympyCmd()
        val isEmpty = exprBuffer.isEmpty()
        val latex = if (isEmpty) "" else exprBuffer.toLatex(showCursor = true)
        val cursorProgress = exprBuffer.cursorProgress()
        val isPt = currentSettings.language.code.trim().lowercase().startsWith("pt")
        val spoken = exprBuffer.toSpokenText(isPt)
        val graphHandoff = inferGraphHandoff(raw, null)
        _uiState.update { state ->
            state.copy(
                exprLatex = latex,
                exprSpoken = spoken,
                exprRaw = raw,
                isEmpty = isEmpty,
                cursorProgress = cursorProgress,
                sympyResult = if (clearSympyResult) null else state.sympyResult,
                isSolving = if (clearSympyResult) false else state.isSolving,
                showStepsSheet = if (clearSympyResult) false else state.showStepsSheet,
                showInlineHistory = if (closeHistory) false else state.showInlineHistory,
                graphableExpr = graphHandoff?.primaryExpression,
                graphHandoff = graphHandoff
            )
        }
    }

    private fun triggerLiveScalarEval() {
        val rustExpr = exprBuffer.toRustExpr()
        if (rustExpr == null) {
            liveEvalJob?.cancel()
            if (_uiState.value.liveScalar.isNotEmpty()) {
                _uiState.update { state ->
                    if (state.liveScalar.isEmpty()) state else state.copy(liveScalar = "")
                }
            }
            return
        }
        val ansSnap = lastAnsValue
        if (referencesAns(rustExpr) && ansSnap == null) {
            liveEvalJob?.cancel()
            if (_uiState.value.liveScalar.isNotEmpty()) {
                _uiState.update { state ->
                    if (state.liveScalar.isEmpty()) state else state.copy(liveScalar = "")
                }
            }
            return
        }
        val settingsSnap = currentSettings
        liveEvalJob?.cancel()
        liveEvalJob = coroutineScope.launch {
            delay(LIVE_EVAL_DEBOUNCE_MS)
            val res = evaluateRustScalarOrNull(
                rustExpr = rustExpr,
                ansValue = ansSnap,
                settings = settingsSnap
            )
            val nextScalar = if (res != null && res.ok) res.formatted else ""
            if (_uiState.value.liveScalar != nextScalar) {
                _uiState.update { state ->
                    if (state.liveScalar == nextScalar) state else state.copy(liveScalar = nextScalar)
                }
            }
        }
    }

    private suspend fun evaluateRustScalarOrNull(
        rustExpr: String?,
        ansValue: Double?,
        settings: AppSettings
    ): ScalarEvalResult? {
        if (rustExpr == null) return null
        val params = if (referencesAns(rustExpr)) {
            val numericAns = ansValue ?: return null
            mapOf("ans" to numericAns)
        } else {
            emptyMap()
        }
        return withContext(evalDispatcher) {
            scalarEvaluator(
                rustExpr,
                params,
                settings.angleMode,
                settings.outputNotation,
                settings.precision,
                settings.decimalSeparator
            )
        }
    }

    internal fun inferGraphHandoff(cmd: String, res: SympyResult?): GraphHandoffPayload? =
        HandoffSanitizer.inferCalculatorGraphPayload(cmd, res)

    internal fun inferGraphableExpr(cmd: String, res: SympyResult?): String? =
        HandoffSanitizer.inferGraphableExpr(cmd, res)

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

    companion object {
        private const val LIVE_EVAL_DEBOUNCE_MS = 60L
        private val ANS_REF_REGEX = Regex("""(?<![a-zA-Z_])ans(?![a-zA-Z0-9_])""")

        internal fun referencesAns(rustExpr: String): Boolean = ANS_REF_REGEX.containsMatchIn(rustExpr)

        internal fun parseFiniteDouble(raw: String): Double? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            return trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
        }

        private val defaultScalarEvaluator: ParamScalarEvaluator =
            { expr, params, angleMode, notation, precision, decimalSeparator ->
                if (params.isEmpty()) {
                    RustBridge.evalScalar(
                        expr = expr,
                        angleMode = angleMode,
                        notation = notation,
                        precision = precision,
                        decimalSeparator = decimalSeparator
                    )
                } else {
                    RustBridge.evalScalarWithParams(
                        expr = expr,
                        params = params,
                        angleMode = angleMode,
                        notation = notation,
                        precision = precision,
                        decimalSeparator = decimalSeparator
                    )
                }
            }
    }
}

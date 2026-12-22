package com.ahmed.calculus.ui.screens.calculator

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.format.NumberFormatter
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.rust.ScalarEvalResult
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.sympy.SympyApiExecutor
import com.ahmed.calculus.core.sympy.SympyBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class CalculatorViewModelAnsTest {

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    private class FakeSympyExecutor(
        private val solver: (String, String) -> String
    ) : SympyApiExecutor {
        val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())
        @Volatile
        var currentAngle: String = "rad"

        override fun callRunSettings(payloadJson: String) {
            calls.add("settings:$payloadJson")
            if (payloadJson.contains("deg")) currentAngle = "deg"
            else if (payloadJson.contains("grad")) currentAngle = "grad"
            else currentAngle = "rad"
        }

        override fun callRunLimited(
            kind: String,
            a: String,
            b: String,
            c: String,
            d: String,
            timeoutSeconds: Int
        ): String {
            calls.add("run_limited:$kind:$a@$currentAngle")
            return solver(kind, a)
        }

        override fun callCancelAll() {
            calls.add("cancel_all")
        }
    }

    private suspend fun awaitIdle(predicate: () -> Boolean) {
        repeat(100) {
            if (predicate()) return
            yield()
            Thread.sleep(5)
        }
    }

    @Test
    fun onSettingsUpdated_clearsSympyResultOnAngleChange_andPreservesOnFormatChange() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val executor = FakeSympyExecutor { kind, expr ->
                if (kind == "commit") {
                    """{"ok":true}"""
                } else {
                    """{"ok":true,"result":"sin(90)","decimal":"0.8939966636","latex":"\\sin(90)","steps":[{"t":"step"}]}"""
                }
            }
            val bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(Translator("{}")),
                executorOverride = executor,
                initialReady = true
            )
            val settingsRepo = SettingsRepository(InMemoryPreferencesDataStore())
            val historyRepo = HistoryRepository(InMemoryPreferencesDataStore())

            val vm = CalculatorViewModel(
                sympyBridge = bridge,
                settingsRepository = settingsRepo,
                historyRepository = historyRepo,
                scalarEvaluator = { _, _, angleMode, notation, precision, sep ->
                    val v = if (angleMode == AngleMode.DEG) 1.0 else 0.8939966636
                    ScalarEvalResult(
                        ok = true,
                        value = v,
                        formatted = NumberFormatter.formatDouble(v, notation, precision, sep)
                    )
                },
                scopeOverride = scope,
                evalDispatcher = Dispatchers.Unconfined
            )

            vm.setExpression("sin(90)", autoSubmit = true)
            awaitIdle { vm.uiState.value.sympyResult != null && !vm.uiState.value.isSolving }
            vm.setShowStepsSheet(true)

            assertNotNull(vm.uiState.value.sympyResult)
            assertTrue(vm.uiState.value.showStepsSheet)

            // Formatting-only change: keep sympyResult & showStepsSheet, refresh liveScalar
            val commaSettings = AppSettings(
                angleMode = AngleMode.RAD,
                decimalSeparator = DecimalSeparator.COMMA,
                precision = 4
            )
            vm.onSettingsUpdated(commaSettings)
            awaitIdle { vm.uiState.value.liveScalar == "0,894" }

            assertNotNull(vm.uiState.value.sympyResult)
            assertTrue(vm.uiState.value.showStepsSheet)
            assertEquals("0,894", vm.uiState.value.liveScalar)

            // Angle change: clear sympyResult & close showStepsSheet, refresh liveScalar for DEG
            vm.onSettingsUpdated(commaSettings.copy(angleMode = AngleMode.DEG))
            awaitIdle { vm.uiState.value.sympyResult == null && vm.uiState.value.liveScalar == "1" }

            assertNull(vm.uiState.value.sympyResult)
            assertFalse(vm.uiState.value.showStepsSheet)
            assertEquals("1", vm.uiState.value.liveScalar)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun cycleAngleModeFollowedByImmediateSubmit_syncsAngleBeforeSympyRun() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val executor = FakeSympyExecutor { kind, _ ->
                if (kind == "commit") """{"ok":true}"""
                else """{"ok":true,"result":"1","decimal":"1","latex":"1","steps":[]}"""
            }
            val bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(Translator("{}")),
                executorOverride = executor,
                initialReady = true
            )
            val settingsRepo = SettingsRepository(InMemoryPreferencesDataStore())
            val historyRepo = HistoryRepository(InMemoryPreferencesDataStore())

            val vm = CalculatorViewModel(
                sympyBridge = bridge,
                settingsRepository = settingsRepo,
                historyRepository = historyRepo,
                scalarEvaluator = { _, _, angleMode, notation, precision, sep ->
                    val v = if (angleMode == AngleMode.GRAD) 1.0 else 0.5
                    ScalarEvalResult(
                        ok = true,
                        value = v,
                        formatted = NumberFormatter.formatDouble(v, notation, precision, sep)
                    )
                },
                scopeOverride = scope,
                evalDispatcher = Dispatchers.Unconfined
            )

            // Default is RAD; cycling moves to GRAD
            vm.setExpression("sin(100)", autoSubmit = false)
            vm.cycleAngleMode()
            vm.onSubmit()

            awaitIdle { vm.uiState.value.sympyResult != null && !vm.uiState.value.isSolving }

            assertEquals(AngleMode.GRAD, settingsRepo.settings.first().angleMode)
            val settingsIdx = executor.calls.indexOf("""settings:{"angle":"grad"}""")
            val solveIdx = executor.calls.indexOf("run_limited:smart:sin(100)@grad")
            assertTrue("Expected grad angle applied before solve, calls=${executor.calls}", settingsIdx in 0 until solveIdx)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun ansPreview_emptyWhenUnset_andEvaluatesWithParamsAfterNumericSolve() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var lastEvaluatedParams: Map<String, Double> = emptyMap()
            var evalCallCount = 0
            val executor = FakeSympyExecutor { kind, expr ->
                when {
                    kind == "commit" -> """{"ok":true}"""
                    expr == "d/dx (x^2)" -> """{"ok":true,"result":"2*x","decimal":"","latex":"2x","steps":[]}"""
                    else -> """{"ok":true,"result":"12","decimal":"12","latex":"12","steps":[]}"""
                }
            }
            val bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(Translator("{}")),
                executorOverride = executor,
                initialReady = true
            )
            val settingsRepo = SettingsRepository(InMemoryPreferencesDataStore())
            val historyRepo = HistoryRepository(InMemoryPreferencesDataStore())

            val vm = CalculatorViewModel(
                sympyBridge = bridge,
                settingsRepository = settingsRepo,
                historyRepository = historyRepo,
                scalarEvaluator = { expr, params, _, notation, precision, sep ->
                    evalCallCount++
                    lastEvaluatedParams = params
                    val value = when (expr) {
                        "7+5" -> 12.0
                        "ans+5" -> (params["ans"] ?: Double.NaN) + 5.0
                        "2ans" -> 2.0 * (params["ans"] ?: Double.NaN)
                        else -> Double.NaN
                    }
                    if (value.isFinite()) {
                        ScalarEvalResult(
                            ok = true,
                            value = value,
                            formatted = NumberFormatter.formatDouble(value, notation, precision, sep)
                        )
                    } else {
                        ScalarEvalResult(ok = false, error = "Undefined")
                    }
                },
                scopeOverride = scope,
                evalDispatcher = Dispatchers.Unconfined
            )

            // 1. No numeric Ans stored yet -> liveScalar remains empty and evaluator is not called
            vm.onInsertToken(MathKeyToken.Constant(ConstKind.ANS))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.ADD))
            vm.onInsertToken(MathKeyToken.Digit('5'))
            assertEquals("", vm.uiState.value.liveScalar)
            assertEquals(0, evalCallCount)

            // 2. Solve a numeric expression -> stores lastAnsValue = 12.0
            vm.setExpression("7+5", autoSubmit = true)
            awaitIdle { vm.uiState.value.sympyResult != null && !vm.uiState.value.isSolving }

            // 3. Now Ans + 5 evaluates with params = {"ans": 12.0} -> liveScalar = "17"
            vm.onClear()
            vm.onInsertToken(MathKeyToken.Constant(ConstKind.ANS))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.ADD))
            vm.onInsertToken(MathKeyToken.Digit('5'))
            awaitIdle { vm.uiState.value.liveScalar == "17" }

            assertEquals("17", vm.uiState.value.liveScalar)
            assertEquals(mapOf("ans" to 12.0), lastEvaluatedParams)

            // 4. Implicit multiplication 2Ans -> params = {"ans": 12.0} -> liveScalar = "24"
            vm.onClear()
            vm.onInsertToken(MathKeyToken.Digit('2'))
            vm.onInsertToken(MathKeyToken.Constant(ConstKind.ANS))
            awaitIdle { vm.uiState.value.liveScalar == "24" }
            assertEquals("24", vm.uiState.value.liveScalar)
            assertEquals(mapOf("ans" to 12.0), lastEvaluatedParams)

            // 5. Symbolic non-numeric result clears lastAnsValue -> Ans + 5 leaves liveScalar empty
            vm.setExpression("d/dx (x^2)", autoSubmit = true)
            awaitIdle { vm.uiState.value.sympyResult?.result == "2*x" && !vm.uiState.value.isSolving }

            vm.onClear()
            vm.onInsertToken(MathKeyToken.Constant(ConstKind.ANS))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.ADD))
            vm.onInsertToken(MathKeyToken.Digit('5'))
            assertEquals("", vm.uiState.value.liveScalar)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun fetchOverviewSections_usesScopeOverrideWithoutMain_andCancelsOnAngleChange() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val ovStarted = java.util.concurrent.CountDownLatch(1)
            val releaseOv = java.util.concurrent.CountDownLatch(1)
            var blockOverview = false

            val executor = FakeSympyExecutor { kind, _ ->
                when (kind) {
                    "ovsec" -> {
                        if (blockOverview) {
                            ovStarted.countDown()
                            releaseOv.await(2, java.util.concurrent.TimeUnit.SECONDS)
                        }
                        """{"ok":true,"sections":[{"title":"Domain","body":"All real numbers"}]}"""
                    }
                    else -> """{"ok":true,"result":"sin(x)","latex":"\\sin(x)","pending_ov":true,"ov_arg":"sin(x)","ov_n":1}"""
                }
            }
            val bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(Translator("{}")),
                executorOverride = executor,
                initialReady = true
            )
            val settingsRepo = SettingsRepository(InMemoryPreferencesDataStore())
            val historyRepo = HistoryRepository(InMemoryPreferencesDataStore())

            val vm = CalculatorViewModel(
                sympyBridge = bridge,
                settingsRepository = settingsRepo,
                historyRepository = historyRepo,
                scalarEvaluator = { _, _, _, _, _, _ -> ScalarEvalResult(ok = false) },
                scopeOverride = scope,
                evalDispatcher = Dispatchers.Unconfined
            )

            // 1. Overview fetch runs on scopeOverride (without Dispatchers.Main) and populates sections
            vm.setExpression("sin(x)", autoSubmit = true)
            awaitIdle {
                val res = vm.uiState.value.sympyResult
                res != null && !res.pendingOv && res.sections.isNotEmpty()
            }

            val res = vm.uiState.value.sympyResult
            assertNotNull(res)
            assertFalse(res!!.pendingOv)
            assertEquals(1, res.sections.size)
            assertEquals("Domain", res.sections.first().title)

            // 2. Angle change while overviewJob is in flight invokes cancelAll() and clears sympyResult
            blockOverview = true
            vm.setExpression("sin(x)", autoSubmit = true)
            assertTrue(ovStarted.await(2, java.util.concurrent.TimeUnit.SECONDS))

            vm.onSettingsUpdated(AppSettings(angleMode = AngleMode.DEG))
            releaseOv.countDown()
            awaitIdle { executor.calls.contains("cancel_all") && vm.uiState.value.sympyResult == null }

            assertTrue("Expected cancel_all on angle change during overview fetch, calls=${executor.calls}", executor.calls.contains("cancel_all"))
            assertNull(vm.uiState.value.sympyResult)
        } finally {
            scope.cancel()
        }
    }
}

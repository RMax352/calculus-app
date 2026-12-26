package com.ahmed.calculus.ui.screens.calculator

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.history.HistoryItem
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.rust.ScalarEvalResult
import com.ahmed.calculus.core.rust.ScalarEvaluator
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.sympy.SuggestItem
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyPythonGateway
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class CalculatorViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class StubGateway(
        private val responseJson: String = """{"ok":true,"title":"OK","result":"4","latex":"4","decimal":"4"}""",
        private val runLimitedHandler: ((kind: String, a: String, b: String) -> String)? = null
    ) : SympyPythonGateway {
        val settingsPayloads = mutableListOf<String>()
        val committed = mutableListOf<String>()
        var cancelAllCount = 0
        override fun ensureStarted(context: Context?) = Unit
        override fun runLimited(
            kind: String,
            a: String,
            b: String,
            c: String,
            d: String,
            timeoutSeconds: Int
        ): String {
            if (kind == "commit") committed.add(a)
            return runLimitedHandler?.invoke(kind, a, b) ?: responseJson
        }
        override fun runSettings(payloadJson: String) {
            settingsPayloads.add(payloadJson)
        }
        override fun cancelAll() {
            cancelAllCount++
        }
        override fun isStarted(): Boolean = true
    }

    private fun createDeps(
        scope: TestScope,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        name: String,
        gateway: StubGateway = StubGateway(),
        scalarEvaluator: ScalarEvaluator = ScalarEvaluator { _, _, _, _, _ ->
            ScalarEvalResult(ok = true, value = 4.0, formatted = "4")
        }
    ): Triple<CalculatorViewModel, SettingsRepository, HistoryRepository> {
        val translator = requireNotNull(Translator.fromAssetFileOrNull())
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = scope
        ).apply { startAsync(null) }

        val settingsRepo = SettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = scope.backgroundScope,
                produceFile = { File(tempFolder.root, "${name}_settings.preferences_pb") }
            )
        )
        val historyRepo = HistoryRepository(
            PreferenceDataStoreFactory.create(
                scope = scope.backgroundScope,
                produceFile = { File(tempFolder.root, "${name}_history.preferences_pb") }
            )
        )
        val vm = CalculatorViewModel(
            sympyBridge = bridge,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo,
            scalarEvaluator = scalarEvaluator,
            evalDispatcher = dispatcher
        )
        return Triple(vm, settingsRepo, historyRepo)
    }

    @Test
    fun onClear_cancelsInFlightLiveEvalJobSoStaleScalarNeverAppears() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        var evalCalls = 0
        val (vm, _, _) = createDeps(
            scope = this,
            dispatcher = dispatcher,
            name = "clear_live",
            scalarEvaluator = ScalarEvaluator { _, _, _, _, _ ->
                evalCalls++
                ScalarEvalResult(ok = true, value = 42.0, formatted = "42")
            }
        )
        advanceUntilIdle()

        // Enqueues liveEvalJob on dispatcher without running it yet
        vm.setExpression("2+2", autoSubmit = false)
        // Immediately clear before liveEvalJob executes
        vm.onClear()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isEmpty)
        assertEquals("", vm.uiState.value.liveScalar)
        assertEquals(0, evalCalls)
    }

    @Test
    fun inferGraphableExpr_usesWordBoundariesAndRejectsExpAndMax() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val (vm, _, _) = createDeps(this, dispatcher, "graphable")

        assertNull(vm.inferGraphableExpr("exp(2)", null))
        assertNull(vm.inferGraphableExpr("max(1, 3)", null))
        assertNull(vm.inferGraphableExpr("lim x->0 sin(x)/x", SympyResult(ok = true, result = "1")))
        assertNull(vm.inferGraphableExpr("sum n from 1 to 10 of x", null))

        assertEquals("sin(x)", vm.inferGraphableExpr("sin(x)", null))
        assertEquals("exp(x)", vm.inferGraphableExpr("exp(x)", null))
        assertEquals("x^3", vm.inferGraphableExpr("d/dx (x^3)", null))
        assertEquals("sin(x)", vm.inferGraphableExpr("integral from 0 to pi of sin(x) dx", null))
        assertEquals("2*x", vm.inferGraphableExpr("2+2", SympyResult(ok = true, result = "2*x")))
        assertNull(vm.inferGraphableExpr("2+2", SympyResult(ok = true, result = "exp(2)")))

        // Symbolic command prefixes & 1D x-only equations are sanitized into clean 2D expressions
        assertEquals("x^2-9", vm.inferGraphableExpr("factor x^2-9", null))
        assertEquals("(x+1)^4", vm.inferGraphableExpr("expand (x+1)^4", null))
        assertEquals("x^2-5*x+6", vm.inferGraphableExpr("x^2-5*x+6=0", null))
        val intHandoff = vm.inferGraphHandoff("integral from 0 to pi of sin(x) dx", null)
        assertEquals("0", intHandoff?.curves?.first()?.integralBounds?.lower)
        assertEquals("pi", intHandoff?.curves?.first()?.integralBounds?.upper)
    }

    @Test
    fun onSubmitAndCycleAngleMode_updateStateHistoryAndSettings() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val gateway = StubGateway(
            responseJson = """{"ok":true,"title":"Eval","result":"4","latex":"4","decimal":"4"}"""
        )
        val (vm, settingsRepo, historyRepo) = createDeps(this, dispatcher, "submit", gateway)
        advanceUntilIdle()

        vm.onInsertToken(MathKeyToken.Digit('2'))
        vm.onInsertToken(MathKeyToken.Operator(OpKind.ADD))
        vm.onInsertToken(MathKeyToken.Digit('2'))
        vm.onSubmit()
        advanceUntilIdle()
        testScheduler.runCurrent()

        assertFalse(vm.uiState.value.isSolving)
        assertEquals("4", vm.uiState.value.sympyResult?.result)
        assertTrue(gateway.committed.isEmpty())

        val savedHistory = historyRepo.history.first { it.isNotEmpty() }
        assertEquals(1, savedHistory.size)
        assertEquals("4", savedHistory.first().result)

        vm.onSettingsUpdated(AppSettings(angleMode = AngleMode.RAD))
        vm.cycleAngleMode()
        advanceUntilIdle()

        assertEquals(AngleMode.GRAD, settingsRepo.settings.first { it.angleMode == AngleMode.GRAD }.angleMode)
        advanceUntilIdle()
        assertTrue(gateway.settingsPayloads.any { it.contains("grad") })

        vm.runSuggestion(SuggestItem(l = "Simplify", k = "simplify", a = "x+x"))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSolving)
    }

    @Test
    fun emptyExpression_keepsExprLatexBlankOnInitBackspaceAndClear() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val (vm, _, _) = createDeps(this, dispatcher, "empty_latex")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isEmpty)
        assertEquals("", vm.uiState.value.exprLatex)

        vm.onInsertToken(MathKeyToken.Digit('7'))
        assertFalse(vm.uiState.value.isEmpty)
        assertTrue(vm.uiState.value.exprLatex.isNotBlank())

        vm.onBackspace()
        assertTrue(vm.uiState.value.isEmpty)
        assertEquals("", vm.uiState.value.exprLatex)

        vm.setExpression("2+2", autoSubmit = false)
        assertFalse(vm.uiState.value.isEmpty)
        assertTrue(vm.uiState.value.exprLatex.isNotBlank())

        vm.onClear()
        assertTrue(vm.uiState.value.isEmpty)
        assertEquals("", vm.uiState.value.exprLatex)
    }

    @Test
    fun onSettingsUpdated_angleChangeCancelsActiveSolveAndOverviewAndCallsCancelAll() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val translator = requireNotNull(Translator.fromAssetFileOrNull())
        var vmRef: CalculatorViewModel? = null
        var ovsecCalls = 0
        val gateway = StubGateway(
            runLimitedHandler = { kind, _, _ ->
                if (kind == "ovsec") {
                    ovsecCalls++
                    if (ovsecCalls == 1) {
                        vmRef?.onSettingsUpdated(AppSettings(angleMode = AngleMode.GRAD))
                    }
                    """{"ok":true,"sections":[{"title":"Domain","body":"R"}]}"""
                } else {
                    """{"ok":true,"title":"Eval","result":"sin(x)","latex":"\\sin(x)","pending_ov":true,"ov_arg":"sin(x)","ov_n":2}"""
                }
            }
        )
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = this
        )
        val settingsRepo = SettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(tempFolder.root, "angle_cancel_settings.preferences_pb") }
            )
        )
        val historyRepo = HistoryRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(tempFolder.root, "angle_cancel_history.preferences_pb") }
            )
        )
        val vm = CalculatorViewModel(
            sympyBridge = bridge,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo,
            scalarEvaluator = ScalarEvaluator { _, _, _, _, _ -> ScalarEvalResult(ok = false) },
            evalDispatcher = dispatcher
        )
        vmRef = vm

        // 1. Angle change while solveJob is suspended waiting for SymPy readiness
        vm.setExpression("sin(x)", autoSubmit = true)
        testScheduler.runCurrent()
        assertTrue(vm.uiState.value.isSolving)

        vm.onSettingsUpdated(AppSettings(angleMode = AngleMode.DEG))
        advanceUntilIdle()

        assertEquals(1, gateway.cancelAllCount)
        assertFalse(vm.uiState.value.isSolving)
        assertNull(vm.uiState.value.sympyResult)

        // Starting the bridge later must not deliver the cancelled solve
        bridge.startAsync(null)
        advanceUntilIdle()
        assertNull(vm.uiState.value.sympyResult)

        // 2. Angle change while overviewJob is active cancels overviewJob, skips remaining sections, and calls cancelAll()
        vm.setExpression("sin(x)", autoSubmit = true)
        advanceUntilIdle()

        assertEquals(1, ovsecCalls)
        assertEquals(2, gateway.cancelAllCount)
        assertNull(vm.uiState.value.sympyResult)
    }

    @Test
    fun editOrHistoryLoadDuringSuspendedSolve_cancelsActiveSolveClearsIsSolvingAndDiscardsLateResult() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val translator = requireNotNull(Translator.fromAssetFileOrNull())

        data class EditTrigger(
            val name: String,
            val expectedRaw: String,
            val expectedGraphable: String?,
            val apply: (CalculatorViewModel) -> Unit
        )

        val triggers = listOf(
            EditTrigger(
                name = "onInsertToken",
                expectedRaw = "x+1",
                expectedGraphable = "x+1",
                apply = { vm ->
                    vm.onInsertToken(MathKeyToken.Operator(OpKind.ADD))
                    vm.onInsertToken(MathKeyToken.Digit('1'))
                }
            ),
            EditTrigger(
                name = "onBackspace",
                expectedRaw = "",
                expectedGraphable = null,
                apply = { vm -> vm.onBackspace() }
            ),
            EditTrigger(
                name = "setExpression",
                expectedRaw = "2+3",
                expectedGraphable = null,
                apply = { vm -> vm.setExpression("2+3", autoSubmit = false) }
            ),
            EditTrigger(
                name = "insertHistoryItem",
                expectedRaw = "cos(x)",
                expectedGraphable = "cos(x)",
                apply = { vm ->
                    vm.insertHistoryItem(
                        HistoryItem(
                            id = "h1",
                            expression = "cos(x)",
                            latex = "\\cos(x)",
                            result = "cos(x)",
                            resultLatex = "\\cos(x)",
                            timestampMs = 1L,
                            graphableExpr = "cos(x)"
                        )
                    )
                }
            )
        )

        for (trigger in triggers) {
            val gateway = StubGateway(
                responseJson = """{"ok":true,"title":"Stale","result":"999*x","latex":"999x","decimal":"999"}"""
            )
            val bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(translator),
                gateway = gateway,
                ioDispatcher = dispatcher,
                scope = this
            )
            val settingsRepo = SettingsRepository(
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    produceFile = { File(tempFolder.root, "guard_${trigger.name}_settings.preferences_pb") }
                )
            )
            val historyRepo = HistoryRepository(
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    produceFile = { File(tempFolder.root, "guard_${trigger.name}_history.preferences_pb") }
                )
            )
            val vm = CalculatorViewModel(
                sympyBridge = bridge,
                settingsRepository = settingsRepo,
                historyRepository = historyRepo,
                scalarEvaluator = ScalarEvaluator { _, _, _, _, _ -> ScalarEvalResult(ok = false) },
                evalDispatcher = dispatcher
            )

            vm.setExpression("x", autoSubmit = true)
            testScheduler.runCurrent()
            assertTrue("Expected isSolving=true before ${trigger.name}", vm.uiState.value.isSolving)

            trigger.apply(vm)
            assertFalse("Expected isSolving=false immediately after ${trigger.name}", vm.uiState.value.isSolving)
            assertNull("Expected sympyResult=null after ${trigger.name}", vm.uiState.value.sympyResult)
            testScheduler.runCurrent()
            assertTrue("Expected cancelAll() called on ${trigger.name}", gateway.cancelAllCount >= 1)

            // Let SymPy become ready later; stale solve must be discarded completely.
            bridge.startAsync(null)
            advanceUntilIdle()

            assertFalse("Late solve must not re-enable isSolving for ${trigger.name}", vm.uiState.value.isSolving)
            assertNull("Late solve must not overwrite sympyResult for ${trigger.name}", vm.uiState.value.sympyResult)
            assertEquals("exprRaw must match new input for ${trigger.name}", trigger.expectedRaw, vm.uiState.value.exprRaw)
            assertEquals(
                "graphableExpr must not be overwritten by stale solve for ${trigger.name}",
                trigger.expectedGraphable,
                vm.uiState.value.graphableExpr
            )
            assertTrue(
                "Cancelled solve must not be recorded in history for ${trigger.name}",
                historyRepo.history.first().isEmpty()
            )
        }
    }

    @Test
    fun runSuggestion_discardsStaleResultWhenUserEditsBeforeCompletion() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val translator = requireNotNull(Translator.fromAssetFileOrNull())

        val gateway = StubGateway(
            responseJson = """{"ok":true,"title":"Stale","result":"2*x","latex":"2x"}"""
        )
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = this
        )
        val settingsRepo = SettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(tempFolder.root, "suggest_guard_settings.preferences_pb") }
            )
        )
        val historyRepo = HistoryRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(tempFolder.root, "suggest_guard_history.preferences_pb") }
            )
        )
        val vm = CalculatorViewModel(
            sympyBridge = bridge,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo,
            scalarEvaluator = ScalarEvaluator { _, _, _, _, _ -> ScalarEvalResult(ok = false) },
            evalDispatcher = dispatcher
        )

        vm.runSuggestion(SuggestItem(l = "Simplify", k = "simplify", a = "x+x"))
        testScheduler.runCurrent()
        assertTrue(vm.uiState.value.isSolving)

        vm.onInsertToken(MathKeyToken.Digit('5'))
        assertFalse(vm.uiState.value.isSolving)
        assertNull(vm.uiState.value.sympyResult)
        testScheduler.runCurrent()
        assertEquals(1, gateway.cancelAllCount)

        bridge.startAsync(null)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSolving)
        assertNull(vm.uiState.value.sympyResult)
        assertEquals("5", vm.uiState.value.exprRaw)
        assertNull(vm.uiState.value.graphableExpr)
        assertNull(vm.uiState.value.graphHandoff)
    }
}

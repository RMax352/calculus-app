package com.ahmed.calculus.ui.screens.tools

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyPythonGateway
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ToolsViewModelTest {

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createBridge(
        scope: TestScope,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        responseJson: String,
        startImmediately: Boolean,
        onCancelAll: () -> Unit = {}
    ): SympyBridge {
        val translator = requireNotNull(Translator.fromAssetFileOrNull())
        val gateway = object : SympyPythonGateway {
            override fun ensureStarted(context: Context?) = Unit
            override fun runLimited(
                kind: String,
                a: String,
                b: String,
                c: String,
                d: String,
                timeoutSeconds: Int
            ): String = responseJson
            override fun runSettings(payloadJson: String) = Unit
            override fun cancelAll() = onCancelAll()
            override fun isStarted(): Boolean = true
        }
        return SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = scope
        ).also {
            if (startImmediately) it.startAsync(null)
        }
    }

    @Test
    fun executePayload_cancelsSupersededJobAndPreventsStaleOverwrite() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val vm = ToolsViewModel()
        vm.selectTool(ToolId.FUNC_ANALYZE)

        val slowBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"title":"Old","result":"STALE_RESULT"}""",
            startImmediately = false
        )
        val fastBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"title":"New","result":"FRESH_RESULT"}""",
            startImmediately = false
        )

        // Start request 1 (suspends awaiting slowBridge readiness)
        vm.computeCurrentTool(slowBridge, "en")
        testScheduler.runCurrent()
        assertTrue(vm.uiState.value.isLoading)

        // Supersede with request 2 (cancels request 1)
        vm.computeCurrentTool(fastBridge, "en")
        testScheduler.runCurrent()
        assertTrue(vm.uiState.value.isLoading)

        // Even if slowBridge becomes ready first, request 1 was cancelled and must not clear isLoading or set STALE_RESULT
        slowBridge.startAsync(null)
        advanceUntilIdle()
        assertTrue("Older job must not clear isLoading while newer job is active", vm.uiState.value.isLoading)
        assertEquals(null, vm.uiState.value.result)

        // Now complete request 2
        fastBridge.startAsync(null)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
        assertEquals("FRESH_RESULT", vm.uiState.value.result?.result)
    }

    @Test
    fun practiceGenerateAndCheck_cancelSupersededJobsSafely() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val vm = ToolsViewModel()
        vm.selectTool(ToolId.PRACTICE)

        val slowGen = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"problem":"Old Problem","expr":"x^2","topic":"diff","practice":true}""",
            startImmediately = false
        )
        val fastGen = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"problem":"New Problem","expr":"x^3","topic":"diff","practice":true}""",
            startImmediately = false
        )

        vm.generatePracticeProblem(slowGen, "en")
        testScheduler.runCurrent()
        vm.generatePracticeProblem(fastGen, "en")
        testScheduler.runCurrent()

        slowGen.startAsync(null)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLoading)
        assertEquals("", vm.uiState.value.practiceProblemExpr)

        fastGen.startAsync(null)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
        assertEquals("x^3", vm.uiState.value.practiceProblemExpr)
        assertEquals("New Problem", vm.uiState.value.practiceProblemText)

        // Enter answer and trigger two overlapping checkPracticeAnswer calls
        vm.openFieldEditor(ActiveEditorField.PracticeAnswer, "3*x^")
        vm.onInsertToken(com.ahmed.calculus.core.expr.MathKeyToken.Digit('2'))

        val slowCheck = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"correct":false,"result":"WRONG_STALE"}""",
            startImmediately = false
        )
        val fastCheck = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"correct":true,"result":"CORRECT_FRESH"}""",
            startImmediately = false
        )

        vm.checkPracticeAnswer(slowCheck, "en")
        testScheduler.runCurrent()
        vm.checkPracticeAnswer(fastCheck, "en")
        testScheduler.runCurrent()

        slowCheck.startAsync(null)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLoading)

        fastCheck.startAsync(null)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.practiceCheckResult?.correct == true)
        assertEquals("CORRECT_FRESH", vm.uiState.value.practiceCheckResult?.result)
    }

    @Test
    fun matrixStatsUnitsAndParseMultiSpec_workAndNoArgConstructorPreserved() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        // Verify public no-arg constructor for Compose viewModel() & R8
        val ctor = ToolsViewModel::class.java.getConstructor()
        assertNotNull(ctor)
        val vm = ctor.newInstance()

        vm.resizeMatrix(1, 1)
        assertEquals(3, vm.uiState.value.matrixRows)
        assertEquals(3, vm.uiState.value.matrixCols)

        vm.appendStatsDigit("4")
        vm.appendStatsDigit("2")
        vm.commitStatsEntry()
        assertTrue(vm.uiState.value.statsValues.contains("42"))

        // Same-unit temperature shortcut executes synchronously
        vm.selectTool(ToolId.UNITS)
        vm.selectUnitCategory(UnitCategory.TEMP)
        vm.setUnitFrom("C")
        vm.setUnitTo("C")
        val dummyBridge = createBridge(this, dispatcher, """{"ok":true}""", startImmediately = true)
        vm.computeCurrentTool(dummyBridge, "en")
        assertEquals("10 C", vm.uiState.value.result?.result)

        val parsed = ToolsViewModel.parseMultiSpec("y:0..x, x:0..1")
        assertEquals(listOf(listOf("y", "0", "x"), listOf("x", "0", "1")), parsed)
    }

    @Test
    fun hoistedToolsViewModel_retainsActiveToolInputsAndCachedResults() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = androidx.lifecycle.ViewModelStore()

        try {
            val provider = androidx.lifecycle.ViewModelProvider(
                store,
                object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                        ToolsViewModel() as T
                }
            )
            val vm = provider[ToolsViewModel::class.java]
            vm.selectTool(ToolId.FUNC_ANALYZE)
            vm.openFieldEditor(ActiveEditorField.AnalyzeExpr, "x^4 - 2*x^")
            vm.onInsertToken(com.ahmed.calculus.core.expr.MathKeyToken.Digit('2'))
            vm.hideKeypad()
            val editedAnalyzeExpr = vm.uiState.value.analyzeExpr
            assertTrue(editedAnalyzeExpr.contains("4") && editedAnalyzeExpr != "x^3 - 3*x")

            val bridge = createBridge(
                scope = this,
                dispatcher = dispatcher,
                responseJson = """{"ok":true,"title":"Analysis","result":"x=0, +-1"}""",
                startImmediately = true
            )
            vm.computeCurrentTool(bridge, "en")
            advanceUntilIdle()

            assertEquals("x=0, +-1", vm.uiState.value.result?.result)

            // Switching to another tool and back (or re-acquiring hoisted ViewModel) preserves inputs & cache
            val reusedVm = provider[ToolsViewModel::class.java]
            assertEquals(vm, reusedVm)
            assertEquals(ToolId.FUNC_ANALYZE, reusedVm.uiState.value.selectedTool)
            assertEquals(editedAnalyzeExpr, reusedVm.uiState.value.analyzeExpr)
            assertEquals("x=0, +-1", reusedVm.uiState.value.result?.result)

            reusedVm.selectTool(ToolId.MATRIX)
            reusedVm.resizeMatrix(1, 0)
            assertEquals(3, reusedVm.uiState.value.matrixRows)

            reusedVm.selectTool(ToolId.FUNC_ANALYZE)
            assertEquals("x=0, +-1", reusedVm.uiState.value.result?.result)
            assertEquals(3, reusedVm.uiState.value.matrixRows)
        } finally {
            store.clear()
        }
    }

    private fun createStoredToolsViewModel(): Pair<ViewModelStore, ToolsViewModel> {
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ToolsViewModel() as T
        }
        val vm = ViewModelProvider(store, factory)[ToolsViewModel::class.java]
        return store to vm
    }

    @Test
    fun onCleared_cancelsActiveSolvesAndSkipsIdleBridge() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        // 1. Active executePayload solve is cancelled on ViewModel clear
        var executeCancelCount = 0
        val (store1, vm1) = createStoredToolsViewModel()
        vm1.selectTool(ToolId.FUNC_ANALYZE)
        val activeExecuteBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"title":"Analyze","result":"x^2"}""",
            startImmediately = false,
            onCancelAll = { executeCancelCount++ }
        )
        vm1.computeCurrentTool(activeExecuteBridge, "en")
        testScheduler.runCurrent()
        assertTrue(vm1.uiState.value.isLoading)

        store1.clear()
        advanceUntilIdle()
        assertEquals(1, executeCancelCount)

        // 2. Active generatePracticeProblem solve is cancelled on ViewModel clear
        var genCancelCount = 0
        val (store2, vm2) = createStoredToolsViewModel()
        vm2.selectTool(ToolId.PRACTICE)
        val activeGenBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"problem":"d/dx x^2","expr":"x^2","topic":"diff","practice":true}""",
            startImmediately = false,
            onCancelAll = { genCancelCount++ }
        )
        vm2.generatePracticeProblem(activeGenBridge, "en")
        testScheduler.runCurrent()
        assertTrue(vm2.uiState.value.isLoading)

        store2.clear()
        advanceUntilIdle()
        assertEquals(1, genCancelCount)

        // 3. Active checkPracticeAnswer solve is cancelled on ViewModel clear
        var checkCancelCount = 0
        val (store3, vm3) = createStoredToolsViewModel()
        vm3.selectTool(ToolId.PRACTICE)
        val readyGenBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"problem":"d/dx x^2","expr":"x^2","topic":"diff","practice":true}""",
            startImmediately = true
        )
        vm3.generatePracticeProblem(readyGenBridge, "en")
        advanceUntilIdle()
        vm3.openFieldEditor(ActiveEditorField.PracticeAnswer, "2*")
        vm3.onInsertToken(com.ahmed.calculus.core.expr.MathKeyToken.Variable("x"))

        val activeCheckBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"correct":true,"result":"OK"}""",
            startImmediately = false,
            onCancelAll = { checkCancelCount++ }
        )
        vm3.checkPracticeAnswer(activeCheckBridge, "en")
        testScheduler.runCurrent()
        assertTrue(vm3.uiState.value.isLoading)

        store3.clear()
        advanceUntilIdle()
        assertEquals(1, checkCancelCount)

        // 4. Completed solve clears activeSympyBridge so later onCleared() does NOT call cancelAll()
        var idleCancelCount = 0
        val (store4, vm4) = createStoredToolsViewModel()
        vm4.selectTool(ToolId.FUNC_ANALYZE)
        val idleBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"title":"Analyze","result":"done"}""",
            startImmediately = true,
            onCancelAll = { idleCancelCount++ }
        )
        vm4.computeCurrentTool(idleBridge, "en")
        advanceUntilIdle()
        assertFalse(vm4.uiState.value.isLoading)
        assertEquals("done", vm4.uiState.value.result?.result)

        store4.clear()
        advanceUntilIdle()
        assertEquals(0, idleCancelCount)
    }

    @Test
    fun matrixValidation_tracksExactInvalidGridAndRhsCells_andClearsOnEditOrReset() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val vm = ToolsViewModel()
        vm.selectTool(ToolId.MATRIX)
        vm.selectMatrixOp("solve")

        val bridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"title":"Solve","result":"x=1, y=2"}""",
            startImmediately = true
        )

        // Clear grid cell (0, 1) and RHS row 1
        vm.openFieldEditor(ActiveEditorField.MatrixCell(0, 1), "2")
        vm.onClearEditor()
        vm.openFieldEditor(ActiveEditorField.MatrixRhsCell(1), "7")
        vm.onClearEditor()

        // Compute fails validation and tracks both exact coordinates
        vm.computeCurrentTool(bridge, "en")
        assertTrue(vm.uiState.value.result?.error == true)
        assertEquals(
            setOf(MatrixCellCoord.Grid(0, 1), MatrixCellCoord.Rhs(1)),
            vm.uiState.value.invalidMatrixCells
        )

        // Filling cell (0, 1) removes only (0, 1) and keeps error banner visible for RHS(1)
        vm.openFieldEditor(ActiveEditorField.MatrixCell(0, 1), "")
        vm.onInsertToken(com.ahmed.calculus.core.expr.MathKeyToken.Digit('9'))
        assertEquals(setOf(MatrixCellCoord.Rhs(1)), vm.uiState.value.invalidMatrixCells)
        assertTrue(vm.uiState.value.result?.error == true)

        // Filling RHS(1) clears the last invalid cell and clears the validation error banner
        vm.openFieldEditor(ActiveEditorField.MatrixRhsCell(1), "")
        vm.onInsertToken(com.ahmed.calculus.core.expr.MathKeyToken.Digit('5'))
        assertTrue(vm.uiState.value.invalidMatrixCells.isEmpty())
        assertEquals(null, vm.uiState.value.result)

        // Blank RHS is ignored when op != "solve"
        vm.openFieldEditor(ActiveEditorField.MatrixRhsCell(0), "5")
        vm.onClearEditor()
        vm.selectMatrixOp("det")
        assertTrue(findInvalidMatrixCells(vm.uiState.value).isEmpty())

        // Clearing a grid cell, failing validation, then resizing clears error state
        vm.openFieldEditor(ActiveEditorField.MatrixCell(1, 0), "3")
        vm.onClearEditor()
        vm.computeCurrentTool(bridge, "pt")
        assertEquals(setOf(MatrixCellCoord.Grid(1, 0)), vm.uiState.value.invalidMatrixCells)
        vm.resizeMatrix(1, 0)
        assertTrue(vm.uiState.value.invalidMatrixCells.isEmpty())
    }

    @Test
    fun practiceHintRevealStepsAndParseError_transitionStateCleanly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

        val vm = ToolsViewModel()
        vm.selectTool(ToolId.PRACTICE)

        // 1. Generate a solve problem
        val genBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"problem":"Solve x^2 - x - 6 = 0","expr":"x**2 - x - 6","topic":"solve","practice":true}""",
            startImmediately = true
        )
        vm.generatePracticeProblem(genBridge, "pt-BR")
        advanceUntilIdle()
        assertEquals("solve", vm.uiState.value.practiceActiveTopic)
        assertEquals("", vm.uiState.value.practiceUserAnswer)

        // 2. Request Feynman hint even while user answer is blank
        val hintBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"title":"Hint","result":"Factor into (x - r1)(x - r2) = 0.","hintText":"Factor into (x - r1)(x - r2) = 0.","hintPt":"Fatore em (x - r1)(x - r2) = 0.","hintEn":"Factor into (x - r1)(x - r2) = 0."}""",
            startImmediately = true
        )
        vm.requestPracticeHint(hintBridge, "pt-BR")
        advanceUntilIdle()
        val hintRes = vm.uiState.value.practiceHintResult
        assertNotNull(hintRes)
        assertEquals("Fatore em (x - r1)(x - r2) = 0.", hintRes?.hintText)
        assertFalse(arabicRegex.containsMatchIn(hintRes?.hintText.orEmpty()))

        // 3. Reveal answer while user answer is still blank
        val revealBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"revealed":true,"correct":false,"expected":"-2, 3","result":"-2, 3"}""",
            startImmediately = true
        )
        vm.revealPracticeAnswer(revealBridge, "pt-BR")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.practiceAnswerRevealed)
        assertEquals("-2, 3", vm.uiState.value.practiceCheckResult?.expected)
        assertFalse(arabicRegex.containsMatchIn(vm.uiState.value.practiceCheckResult?.expected.orEmpty()))

        // 4. Open StepsBottomSheet handoff
        val stepsBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":true,"title":"Solve","result":"x = -2, x = 3","steps":[{"t":"Factor","en":"Factoring"}]}""",
            startImmediately = true
        )
        var openedSteps: com.ahmed.calculus.core.sympy.SympyResult? = null
        vm.openPracticeSteps(stepsBridge, "pt-BR") { openedSteps = it }
        advanceUntilIdle()
        assertNotNull(openedSteps)
        assertEquals(1, openedSteps?.steps?.size)
        assertEquals(openedSteps, vm.uiState.value.practiceStepsResult)

        // 5. Submitting malformed input yields structured parse error (not revealed, not ok)
        vm.openFieldEditor(ActiveEditorField.PracticeAnswer, "2*x")
        vm.onInsertToken(com.ahmed.calculus.core.expr.MathKeyToken.Operator(com.ahmed.calculus.core.expr.OpKind.ADD))
        vm.hideKeypad()
        val parseErrBridge = createBridge(
            scope = this,
            dispatcher = dispatcher,
            responseJson = """{"ok":false,"error":true,"correct":false,"expected":"","result":"Incomplete expression.","errorMessage":"Incomplete expression.","errorPt":"Expressão incompleta.","errorEn":"Incomplete expression."}""",
            startImmediately = true
        )
        vm.checkPracticeAnswer(parseErrBridge, "pt-BR")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.practiceAnswerRevealed)
        val errRes = vm.uiState.value.practiceCheckResult
        assertNotNull(errRes)
        assertFalse(errRes!!.ok)
        assertTrue(errRes.error)
        assertFalse(errRes.correct)
        assertEquals("Expressão incompleta.", errRes.errorMessage)
        assertFalse(arabicRegex.containsMatchIn(errRes.errorMessage + errRes.result))

        // 6. Generating a new problem clears hint, reveal, check result, and cached steps
        vm.generatePracticeProblem(genBridge, "en")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.practiceAnswerRevealed)
        assertEquals(null, vm.uiState.value.practiceHintResult)
        assertEquals(null, vm.uiState.value.practiceCheckResult)
        assertEquals(null, vm.uiState.value.practiceStepsResult)
    }
}

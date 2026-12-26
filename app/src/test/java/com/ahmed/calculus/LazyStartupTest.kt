package com.ahmed.calculus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.handoff.GraphCurvePayload
import com.ahmed.calculus.core.handoff.GraphHandoffMode
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.rust.ControlRequest
import com.ahmed.calculus.core.rust.ControlResult
import com.ahmed.calculus.core.rust.CurveData
import com.ahmed.calculus.core.rust.Eval2dRequest
import com.ahmed.calculus.core.rust.Eval2dResult
import com.ahmed.calculus.core.rust.Eval3dRequest
import com.ahmed.calculus.core.rust.Eval3dResult
import com.ahmed.calculus.core.rust.EvalTableRequest
import com.ahmed.calculus.core.rust.EvalTableResult
import com.ahmed.calculus.core.rust.GraphEvaluator
import com.ahmed.calculus.core.rust.Point2D
import com.ahmed.calculus.core.rust.ScalarEvalResult
import com.ahmed.calculus.core.rust.Trace2dRequest
import com.ahmed.calculus.core.rust.Trace2dResult
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.ui.components.CalcDrawerTab
import com.ahmed.calculus.ui.components.DrawerKeySpec
import com.ahmed.calculus.ui.components.JLatexMathInitializer
import com.ahmed.calculus.ui.components.actionUsesLatexViewOnMount
import com.ahmed.calculus.ui.components.buildCalculusDrawerRows
import com.ahmed.calculus.ui.components.microHintUsesLatexViewOnMount
import com.ahmed.calculus.ui.screens.calculator.CalculatorUiState
import com.ahmed.calculus.ui.screens.graph.GraphMode
import com.ahmed.calculus.ui.screens.graph.GraphViewModel
import com.ahmed.calculus.ui.screens.tools.ToolId
import com.ahmed.calculus.ui.screens.tools.ToolsViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class LazyStartupTest {

    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun lazyTranslatorDeferred_doesNotParseUntilRequested() = runBlocking {
        val parseCount = AtomicInteger(0)
        val translatorDeferred = async(start = CoroutineStart.LAZY) {
            parseCount.incrementAndGet()
            Translator.fromAssetFileOrNull() ?: Translator("{}")
        }

        val bridge = SympyBridge(translatorDeferred)
        assertFalse("SympyBridge should not be ready before startup", bridge.isReady.value)
        assertEquals("Lazy translator should not parse during construction", 0, parseCount.get())

        // Calling setAngle before startup must not trigger translator parsing or Python boot
        bridge.setAngle("deg")
        assertFalse("setAngle before ready must not mark SympyBridge ready", bridge.isReady.value)
        assertEquals("setAngle before ready must not trigger translator load", 0, parseCount.get())

        // Idempotent ensureStarted without Android Context must not crash
        bridge.ensureStarted()
        assertFalse(bridge.isReady.value)

        // Awaiting translatorDeferred parses once on demand
        val translator = translatorDeferred.await()
        assertNotNull(translator)
        assertEquals(1, parseCount.get())

        // Verify zero Arabic leakage on both calculator and ToolsScreen results in pt-BR and en
        val toolPayload = """
        {
          "ok": true,
          "title": "حساب بالوحدات",
          "steps": [
            {"t": "نحوّل كل وحدة لوحدات SI الأساسية (m, kg, s, A, K) ونحسب الأرقام", "ar": "تحويل الوحدات", "en": "Unit conversion"}
          ],
          "result": "15 kJ",
          "check": "فحص الأبعاد: سليم ✓"
        }
        """.trimIndent()
        for (lang in listOf("pt-BR", "en")) {
            val parsed = translator.translateSympyResult(SympyResult.fromJson(toolPayload), lang)
            assertTrue(parsed.ok)
            assertFalse("Arabic leaked in $lang title: ${parsed.title}", arabicRegex.containsMatchIn(parsed.title))
            assertFalse("Arabic leaked in $lang check: ${parsed.check}", arabicRegex.containsMatchIn(parsed.check))
        }
    }

    @Test
    fun jLatexMathInitializer_remainsUnstartedAndNotReadyBeforePrewarm() {
        assertFalse("JLatexMathInitializer should not start before prewarm", JLatexMathInitializer.isInitStarted)
        assertFalse("JLatexMathInitializer should not be ready before prewarm", JLatexMathInitializer.isReady.value)
    }

    @Test
    fun emptyCalculatorUiState_hasBlankExprLatexWhileExprBufferCursorUnchanged() {
        val initialState = CalculatorUiState()
        assertTrue("Initial CalculatorUiState should be empty", initialState.isEmpty)
        assertEquals("Initial CalculatorUiState should keep exprLatex blank", "", initialState.exprLatex)

        val emptyBuffer = ExprBuffer()
        assertTrue(emptyBuffer.isEmpty())
        assertEquals("\\fgcolor{#FFA451}{\\vert}", emptyBuffer.toLatex(true))
    }

    @Test
    fun defaultAlgebraDrawer_requiresZeroLatexViewsAndKeepsJLatexMathUnstarted() {
        val algebraActions = buildCalculusDrawerRows(
            tab = CalcDrawerTab.ALGEBRA,
            invActive = false,
            hypActive = false,
            onToggleInv = {},
            onToggleHyp = {}
        ).flatten().filterIsInstance<DrawerKeySpec.Action>()

        assertTrue(
            "Default ALGEBRA drawer must mount zero primary LatexViews",
            algebraActions.none(::actionUsesLatexViewOnMount)
        )
        assertTrue(
            "Default ALGEBRA drawer must mount zero micro-hint LatexViews",
            algebraActions.none(::microHintUsesLatexViewOnMount)
        )
        assertFalse("JLatexMathInitializer must remain unstarted on default ALGEBRA launch", JLatexMathInitializer.isInitStarted)
        assertFalse("JLatexMathInitializer must remain not ready before idle prewarm", JLatexMathInitializer.isReady.value)
    }

    @Test
    fun mainActivity_defersJLatexMathInitToIdlePrewarmOnly() {
        val candidates = listOf(
            File("src/main/java/com/ahmed/calculus/MainActivity.kt"),
            File("app/src/main/java/com/ahmed/calculus/MainActivity.kt")
        )
        val mainActivityFile = candidates.firstOrNull { it.isFile }
        assertNotNull("Expected MainActivity.kt source file", mainActivityFile)

        val source = mainActivityFile!!.readText()
        val initCalls = Regex("""JLatexMathInitializer\.initAsync\s*\(""").findAll(source).count()
        assertEquals(
            "MainActivity should only invoke JLatexMathInitializer.initAsync inside AppRuntime.prewarm()",
            1,
            initCalls
        )
        assertFalse(
            "MainActivity must not schedule JLaTeXMath init via post-frame-1 withFrameNanos",
            source.contains("withFrameNanos")
        )
        assertTrue(
            "MainActivity must still trigger runtime.prewarm() via IdleHandler",
            source.contains("addIdleHandler") && source.contains("runtime.prewarm()")
        )
    }

    @Test
    fun calculusApp_scopesGraphAndToolsViewModelsLazilyToDestinations() {
        val calculusAppFile = resolveProjectFile("src/main/java/com/ahmed/calculus/CalculusApp.kt")
        assertTrue("Expected CalculusApp.kt at ${calculusAppFile.absolutePath}", calculusAppFile.isFile)
        val source = calculusAppFile.readText()

        val navHostIdx = source.indexOf("NavHost(")
        assertTrue("Expected NavHost in CalculusApp.kt", navHostIdx > 0)
        val beforeNavHost = source.substring(0, navHostIdx)

        assertTrue(
            "CalculusApp must capture LocalViewModelStoreOwner.current before NavHost",
            beforeNavHost.contains("LocalViewModelStoreOwner.current")
        )
        assertFalse(
            "GraphViewModel must not be eagerly constructed before NavHost",
            beforeNavHost.contains("GraphViewModel = viewModel(")
        )
        assertFalse(
            "ToolsViewModel must not be eagerly constructed before NavHost",
            beforeNavHost.contains("ToolsViewModel = viewModel(")
        )

        val graphRouteIdx = source.indexOf("composable(Routes.GRAPH)")
        val toolsRouteIdx = source.indexOf("composable(Routes.TOOLS)")
        val libraryRouteIdx = source.indexOf("composable(Routes.LIBRARY)")
        assertTrue("Expected Routes.GRAPH destination", graphRouteIdx > navHostIdx)
        assertTrue("Expected Routes.TOOLS destination", toolsRouteIdx > graphRouteIdx)
        assertTrue("Expected Routes.LIBRARY destination", libraryRouteIdx > toolsRouteIdx)

        val graphDestination = source.substring(graphRouteIdx, toolsRouteIdx)
        val toolsDestination = source.substring(toolsRouteIdx, libraryRouteIdx)

        assertTrue(
            "Routes.GRAPH destination must resolve GraphViewModel with activityViewModelStoreOwner",
            graphDestination.contains("GraphViewModel = viewModel(") &&
                graphDestination.contains("viewModelStoreOwner = activityViewModelStoreOwner")
        )
        assertTrue(
            "Routes.TOOLS destination must resolve ToolsViewModel with activityViewModelStoreOwner",
            toolsDestination.contains("ToolsViewModel = viewModel(") &&
                toolsDestination.contains("viewModelStoreOwner = activityViewModelStoreOwner")
        )
    }

    @Test
    fun startupProfile_excludesRustCoreRustBridgeGraphAndTools() {
        val startupProfFile = resolveProjectFile("src/release/generated/baselineProfiles/startup-prof.txt")
        assertTrue("Expected startup-prof.txt at ${startupProfFile.absolutePath}", startupProfFile.isFile)

        val classLines = startupProfFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

        val forbiddenTokens = listOf(
            "Lcom/ahmed/calculus/RustCore",
            "Lcom/ahmed/calculus/core/rust/RustBridge",
            "Lcom/ahmed/calculus/ui/screens/graph/",
            "Lcom/ahmed/calculus/ui/screens/tools/"
        )
        for (token in forbiddenTokens) {
            val matches = classLines.filter { it.contains(token) }
            assertTrue(
                "startup-prof.txt must exclude $token, but found: $matches",
                matches.isEmpty()
            )
        }
    }

    @Test
    fun lazyDestinationViewModels_remainUninstantiatedOnCalculatorLaunchAndRetainStateAcrossRoutes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val activityStore = ViewModelStore()
        val activityOwner = object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = activityStore
        }

        var graphCreateCount = 0
        var toolsCreateCount = 0
        var rustEvalCalls = 0

        val fakeEvaluator = object : GraphEvaluator {
            override fun eval2d(request: Eval2dRequest): Eval2dResult {
                rustEvalCalls++
                return Eval2dResult(
                    ok = true,
                    curves = request.exprs.map { spec ->
                        CurveData(
                            id = spec.id,
                            segments = listOf(listOf(Point2D(0.0, 0.0), Point2D(1.0, 1.0)))
                        )
                    }
                )
            }

            override fun trace2d(request: Trace2dRequest) = Trace2dResult(ok = true, x = request.x, y = 0.0)
            override fun evalTable(request: EvalTableRequest) = EvalTableResult(ok = true)
            override fun eval3d(request: Eval3dRequest) = Eval3dResult(ok = true)
            override fun evalControl(request: ControlRequest) = ControlResult(ok = true)
            override fun evalScalarWithParams(
                expr: String,
                params: Map<String, Double>,
                angleMode: AngleMode,
                notation: OutputNotation,
                precision: Int,
                decimalSeparator: DecimalSeparator
            ) = ScalarEvalResult(ok = true, value = 0.0, formatted = "0")
        }

        val trackingFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
                GraphViewModel::class.java -> {
                    graphCreateCount++
                    GraphViewModel(fakeEvaluator, dispatcher) as T
                }
                ToolsViewModel::class.java -> {
                    toolsCreateCount++
                    ToolsViewModel() as T
                }
                else -> error("Unexpected ViewModel class: $modelClass")
            }
        }

        try {
            // 1. Cold launch on Routes.CALCULATOR: neither GraphViewModel nor ToolsViewModel is instantiated
            assertEquals(0, graphCreateCount)
            assertEquals(0, toolsCreateCount)
            assertEquals(0, rustEvalCalls)

            // 2. First visit to Routes.GRAPH (e.g. via onPlotInGraph) creates GraphViewModel once and consumes handoff
            val graphVm1 = ViewModelProvider(activityOwner, trackingFactory)[GraphViewModel::class.java]
            assertEquals(1, graphCreateCount)
            assertEquals(0, toolsCreateCount)

            graphVm1.consumeInitialExpression(
                GraphHandoffPayload(
                    mode = GraphHandoffMode.TWO_D,
                    curves = listOf(GraphCurvePayload("cos(x)"))
                )
            )
            advanceUntilIdle()
            assertEquals("cos(x)", graphVm1.uiState.value.curves.first().exprRaw)
            assertTrue("Expected graph evaluator to run after opening Graph", rustEvalCalls > 0)

            // 3. Visit Routes.TOOLS: creates ToolsViewModel once without recreating GraphViewModel
            val toolsVm1 = ViewModelProvider(activityOwner, trackingFactory)[ToolsViewModel::class.java]
            assertEquals(1, graphCreateCount)
            assertEquals(1, toolsCreateCount)
            toolsVm1.selectTool(ToolId.TAYLOR_FOURIER)
            toolsVm1.setSearchQuery("taylor")

            // 4. Simulate switching across Settings / Calculator / Library and returning to Graph and Tools
            val graphVm2 = ViewModelProvider(activityOwner, trackingFactory)[GraphViewModel::class.java]
            val toolsVm2 = ViewModelProvider(activityOwner, trackingFactory)[ToolsViewModel::class.java]
            assertSame("GraphViewModel must be retained in activity ViewModelStore", graphVm1, graphVm2)
            assertSame("ToolsViewModel must be retained in activity ViewModelStore", toolsVm1, toolsVm2)
            assertEquals(1, graphCreateCount)
            assertEquals(1, toolsCreateCount)
            assertEquals("cos(x)", graphVm2.uiState.value.curves.first().exprRaw)
            assertEquals(ToolId.TAYLOR_FOURIER, toolsVm2.uiState.value.selectedTool)
            assertEquals("taylor", toolsVm2.uiState.value.searchQuery)

            // 5. Repeat handoff on an already-instantiated GraphViewModel still delivers payload
            graphVm2.consumeInitialExpression(
                GraphHandoffPayload(
                    mode = GraphHandoffMode.THREE_D,
                    curves = listOf(GraphCurvePayload("x^2 - y^2"))
                )
            )
            advanceUntilIdle()
            assertEquals(GraphMode.THREE_D, graphVm2.uiState.value.mode)
            assertEquals("x^2 - y^2", graphVm2.uiState.value.curves.first().exprRaw)
        } finally {
            activityStore.clear()
        }
    }

    private fun resolveProjectFile(relativeToApp: String): File {
        val candidates = listOf(
            File(relativeToApp),
            File("app/$relativeToApp")
        )
        return candidates.firstOrNull { it.exists() } ?: candidates.first()
    }
}

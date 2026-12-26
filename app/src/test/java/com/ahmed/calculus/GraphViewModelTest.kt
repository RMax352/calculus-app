package com.ahmed.calculus.ui.screens.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.handoff.GraphCurvePayload
import com.ahmed.calculus.core.handoff.GraphHandoffMode
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.handoff.GraphIntegralBounds
import com.ahmed.calculus.core.rust.BodeData
import com.ahmed.calculus.core.rust.ControlRequest
import com.ahmed.calculus.core.rust.ControlResult
import com.ahmed.calculus.core.rust.CriticalPoint
import com.ahmed.calculus.core.rust.CurveData
import com.ahmed.calculus.core.rust.Eval2dRequest
import com.ahmed.calculus.core.rust.Eval2dResult
import com.ahmed.calculus.core.rust.Eval3dRequest
import com.ahmed.calculus.core.rust.Eval3dResult
import com.ahmed.calculus.core.rust.EvalTableRequest
import com.ahmed.calculus.core.rust.EvalTableResult
import com.ahmed.calculus.core.rust.GraphEvaluator
import com.ahmed.calculus.core.rust.Point2D
import com.ahmed.calculus.core.rust.Point3D
import com.ahmed.calculus.core.rust.ScalarEvalResult
import com.ahmed.calculus.core.rust.Trace2dRequest
import com.ahmed.calculus.core.rust.Trace2dResult
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.ui.screens.graph.resolveGraph3dError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalCoroutinesApi::class)
class GraphViewModelTest {

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeGraphEvaluator : GraphEvaluator {
        val eval2dRequests = mutableListOf<Eval2dRequest>()
        val eval3dRequests = mutableListOf<Eval3dRequest>()
        val controlRequests = mutableListOf<ControlRequest>()
        val traceRequests = mutableListOf<Trace2dRequest>()
        val evalTableRequests = mutableListOf<EvalTableRequest>()

        override fun eval2d(request: Eval2dRequest): Eval2dResult {
            eval2dRequests.add(request)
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

        override fun trace2d(request: Trace2dRequest): Trace2dResult {
            traceRequests.add(request)
            return when (request.mode) {
                "polar" -> {
                    val theta = request.x
                    val r = 2.0 * cos(3.0 * theta)
                    Trace2dResult(
                        ok = true,
                        x = r * cos(theta),
                        y = r * sin(theta),
                        dy = null,
                        param = theta,
                        r = r
                    )
                }
                "param" -> {
                    val t = request.x
                    Trace2dResult(
                        ok = true,
                        x = 2.0 * t,
                        y = t * t,
                        dy = t,
                        param = t
                    )
                }
                else -> Trace2dResult(ok = true, x = request.x, y = request.x * request.x, dy = 2.0 * request.x)
            }
        }

        override fun evalTable(request: EvalTableRequest): EvalTableResult {
            evalTableRequests.add(request)
            val rows = request.values.take(200).map { v ->
                request.exprs.flatMap { spec ->
                    if (spec.mode == "param") {
                        listOf(
                            GraphExprHelper.formatTableValue(v),
                            GraphExprHelper.formatTableValue(v * v)
                        )
                    } else {
                        listOf(GraphExprHelper.formatTableValue(v * v))
                    }
                }
            }
            return EvalTableResult(ok = true, rows = rows)
        }

        override fun eval3d(request: Eval3dRequest): Eval3dResult {
            eval3dRequests.add(request)
            return Eval3dResult(
                ok = true,
                nx = 2,
                ny = 2,
                zMin = 0.0,
                zMax = 1.0,
                points = listOf(listOf(Point3D(0.0, 0.0, 0.0)))
            )
        }

        override fun evalControl(request: ControlRequest): ControlResult {
            controlRequests.add(request)
            return ControlResult(
                ok = true,
                bode = BodeData(freq = listOf(1.0), magDb = listOf(-3.0), phaseDeg = listOf(-45.0))
            )
        }

        override fun evalScalarWithParams(
            expr: String,
            params: Map<String, Double>,
            angleMode: AngleMode,
            notation: OutputNotation,
            precision: Int,
            decimalSeparator: DecimalSeparator
        ): ScalarEvalResult = ScalarEvalResult(ok = true, value = 2.0, formatted = "2")
    }

    private fun createViewModel(
        store: ViewModelStore,
        evaluator: GraphEvaluator,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher
    ): GraphViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                GraphViewModel(evaluator, dispatcher) as T
        }
        return ViewModelProvider(store, factory)[GraphViewModel::class.java]
    }

    @Test
    fun publicNoArgConstructorExistsForComposeAndR8() {
        val ctor = GraphViewModel::class.java.getConstructor()
        assertNotNull(ctor)
    }

    @Test
    fun modeSwitchingAndEvaluation_invokeAppropriateGraphEvaluatorMethods() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            assertTrue(vm.renderState.value.eval2dResult?.ok == true)
            assertFalse(vm.renderState.value.isEvaluating)
            assertTrue(fake.eval2dRequests.isNotEmpty())

            vm.setMode(GraphMode.THREE_D)
            advanceUntilIdle()
            assertTrue(vm.renderState.value.eval3dResult?.ok == true)
            assertEquals(1, fake.eval3dRequests.size)

            vm.setMode(GraphMode.BODE)
            advanceUntilIdle()
            assertTrue(vm.renderState.value.controlResult?.ok == true)
            assertEquals("bode", fake.controlRequests.last().kind)

            vm.setControlSubMode(ControlSubMode.PHASE)
            advanceUntilIdle()
            assertEquals("phase", fake.controlRequests.last().kind)
        } finally {
            store.clear()
        }
    }

    @Test
    fun incomingExpressionParametersTableAndTrace_updateStateCorrectly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            vm.consumeInitialExpression("f(x) = a*x^2")
            advanceUntilIdle()

            assertEquals(GraphMode.TWO_D, vm.uiState.value.mode)
            assertTrue(vm.paramState.value.params.containsKey("a"))

            vm.updateParam("a", 10.0) // clamped to 5.0
            advanceUntilIdle()
            assertEquals(5.0, vm.paramState.value.params["a"]!!, 1e-9)

            // Table of values with 200-row cap
            vm.openTableSheet()
            vm.updateTableRange(start = "0", end = "300", step = "1")
            advanceUntilIdle()
            val table = vm.uiState.value.tableData
            assertNotNull(table)
            assertTrue(table!!.cappedAt200)
            assertEquals(200, table.rows.size)

            // Trace at world X
            vm.toggleTraceMode()
            vm.traceAtWorldX(2.0)
            advanceUntilIdle()
            assertEquals(2.0, vm.renderState.value.traceResult!!.x, 1e-9)
            assertEquals(4.0, vm.renderState.value.traceResult!!.y, 1e-9)
        } finally {
            store.clear()
        }
    }

    @Test
    fun implicitMode_tapInspectionAndTracePassProjectedSeedAndRefine() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()

        val implicitEvaluator = object : GraphEvaluator {
            val traceRequests = mutableListOf<Trace2dRequest>()

            override fun eval2d(request: Eval2dRequest): Eval2dResult {
                return Eval2dResult(
                    ok = true,
                    curves = request.exprs.map { spec ->
                        CurveData(
                            id = spec.id,
                            segments = listOf(
                                // Upper arc segment near (1.8, 2.4) on x^2 + y^2 = 9
                                listOf(Point2D(1.0, 2.8), Point2D(2.6, 2.0)),
                                // Lower arc segment near (1.8, -2.4)
                                listOf(Point2D(1.0, -2.8), Point2D(2.6, -2.0))
                            )
                        )
                    }
                )
            }

            override fun trace2d(request: Trace2dRequest): Trace2dResult {
                traceRequests.add(request)
                val seedY = request.y ?: 0.0
                val refinedY = if (seedY >= 0.0) 2.4 else -2.4
                val dy = if (refinedY != 0.0) -1.8 / refinedY else null
                return Trace2dResult(ok = true, x = 1.8, y = refinedY, dy = dy)
            }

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

        try {
            val vm = createViewModel(store, implicitEvaluator, dispatcher)
            advanceUntilIdle()

            vm.setMode(GraphMode.IMPLICIT)
            advanceUntilIdle()

            val vp = vm.renderState.value.viewport
            val w = 800f
            val h = 600f
            val hitRadius = 48f

            // Tap near upper arc midpoint (1.8, 2.4)
            val upperTapX = GraphHitTest.worldToScreenX(1.8, w, vp)
            val upperTapY = GraphHitTest.worldToScreenY(2.4, h, vp)
            vm.inspectPointAtScreen(upperTapX, upperTapY, w, h, hitRadius)
            advanceUntilIdle()

            val inspected = vm.renderState.value.inspectedPoint
            assertNotNull(inspected)
            assertEquals(1.8, inspected!!.x, 1e-6)
            assertEquals(2.4, inspected.y, 1e-6)
            assertEquals("implicit", implicitEvaluator.traceRequests.last().mode)
            assertNotNull(implicitEvaluator.traceRequests.last().y)
            assertTrue(implicitEvaluator.traceRequests.last().y!! > 0.0)

            // Tap empty space near origin (0, 0) -> dismisses callout
            val emptyX = GraphHitTest.worldToScreenX(0.0, w, vp)
            val emptyY = GraphHitTest.worldToScreenY(0.0, h, vp)
            vm.inspectPointAtScreen(emptyX, emptyY, w, h, hitRadius)
            advanceUntilIdle()
            assertEquals(null, vm.renderState.value.inspectedPoint)

            // Enable Trace Mode and trace lower branch near (1.8, -2.4)
            vm.toggleTraceMode()
            val lowerX = GraphHitTest.worldToScreenX(1.8, w, vp)
            val lowerY = GraphHitTest.worldToScreenY(-2.4, h, vp)
            vm.traceAtScreen(lowerX, lowerY, w, h, hitRadius)
            advanceUntilIdle()

            val traceReq = implicitEvaluator.traceRequests.last()
            assertEquals("implicit", traceReq.mode)
            assertTrue(traceReq.y!! < 0.0)
            val traceRes = vm.renderState.value.traceResult
            assertNotNull(traceRes)
            assertEquals(1.8, traceRes!!.x, 1e-6)
            assertEquals(-2.4, traceRes.y, 1e-6)
            assertEquals(0.75, traceRes.dy!!, 1e-6)
        } finally {
            store.clear()
        }
    }

    @Test
    fun hoistedGraphViewModel_preservesCurvesSlidersAndClosesKeypadWithoutReset() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            // User customizes curve with parameter slider and zooms viewport
            vm.consumeInitialExpression("a*sin(x)")
            advanceUntilIdle()
            vm.updateParam("a", 3.5)
            vm.zoomCenter(0.5)
            advanceUntilIdle()
            val savedViewport = vm.renderState.value.viewport

            // Open keypad to edit curve, then press system Back (closeKeypad)
            val curveId = vm.uiState.value.curves.first().id
            vm.startEditing(curveId, GraphEditField.EXPR_X)
            assertTrue(vm.uiState.value.keypadVisible)

            vm.closeKeypad()
            assertFalse(vm.uiState.value.keypadVisible)
            assertEquals(savedViewport, vm.renderState.value.viewport)
            assertEquals(3.5, vm.paramState.value.params["a"]!!, 1e-9)

            // Reusing the hoisted ViewModel for a new incoming expression keeps prior curve & slider value
            val reusedVm = createViewModel(store, fake, dispatcher)
            assertEquals(vm, reusedVm)
            reusedVm.consumeInitialExpression("x^2 - 1")
            advanceUntilIdle()

            val exprs = reusedVm.uiState.value.curves.map { it.exprRaw }
            assertEquals(listOf("a*sin(x)", "x^2 - 1"), exprs)
            assertEquals(3.5, reusedVm.paramState.value.params["a"]!!, 1e-9)
        } finally {
            store.clear()
        }
    }

    @Test
    fun consumeInitialExpression_routesTypedPayloadsAcross2dMultiCurveImplicitAnd3d() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            // 1. 3D surface handoff (e.g., MULTI_INTEGRAL x*y)
            vm.consumeInitialExpression(
                GraphHandoffPayload(
                    mode = GraphHandoffMode.THREE_D,
                    curves = listOf(GraphCurvePayload("x*y"))
                )
            )
            advanceUntilIdle()
            assertEquals(GraphMode.THREE_D, vm.uiState.value.mode)
            assertEquals(1, vm.uiState.value.curves.size)
            assertEquals("x*y", vm.uiState.value.curves.first().exprRaw)
            assertTrue(vm.paramState.value.params.isEmpty())
            assertEquals("x*y", fake.eval3dRequests.last().expr)

            // 2. Multi-curve 2D handoff with integral bounds (e.g., Taylor / Tangent / Area)
            vm.consumeInitialExpression(
                GraphHandoffPayload(
                    mode = GraphHandoffMode.TWO_D,
                    curves = listOf(
                        GraphCurvePayload("sin(x)", GraphIntegralBounds("0", "pi")),
                        GraphCurvePayload("x - x^3/6 + x^5/120")
                    )
                )
            )
            advanceUntilIdle()
            assertEquals(GraphMode.TWO_D, vm.uiState.value.mode)
            assertEquals(listOf("sin(x)", "x - x^3/6 + x^5/120"), vm.uiState.value.curves.map { it.exprRaw })
            assertTrue(vm.uiState.value.curves[0].integralEnabled)
            assertEquals("0", vm.uiState.value.curves[0].integralA)
            assertEquals("pi", vm.uiState.value.curves[0].integralB)
            assertTrue(vm.paramState.value.params.isEmpty())
            assertEquals(2, fake.eval2dRequests.last().exprs.size)

            // 3. Implicit 2D curve handoff
            vm.consumeInitialExpression(
                GraphHandoffPayload(
                    mode = GraphHandoffMode.IMPLICIT,
                    curves = listOf(GraphCurvePayload("x^2 + y^2 = 16"))
                )
            )
            advanceUntilIdle()
            assertEquals(GraphMode.IMPLICIT, vm.uiState.value.mode)
            assertEquals("x^2 + y^2 = 16", vm.uiState.value.curves.first().exprRaw)
            assertEquals("implicit", fake.eval2dRequests.last().exprs.first().mode)
            assertTrue(vm.paramState.value.params.isEmpty())
        } finally {
            store.clear()
        }
    }

    @Test
    fun highFrequencyPanZoomOrbitAndParamAnimation_doNotEmitToUiState() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            vm.consumeInitialExpression("a*sin(x)")
            advanceUntilIdle()

            // Start param playback before measuring high-frequency frames
            vm.togglePlayParam("a")
            advanceUntilIdle()

            val uiEmissions = mutableListOf<GraphUiState>()
            val renderEmissions = mutableListOf<GraphRenderState>()
            val paramEmissions = mutableListOf<GraphParamState>()

            val uiJob = launch { vm.uiState.drop(1).collect { uiEmissions.add(it) } }
            val renderJob = launch { vm.renderState.drop(1).collect { renderEmissions.add(it) } }
            val paramJob = launch { vm.paramState.drop(1).collect { paramEmissions.add(it) } }
            runCurrent()

            // 1. Pan 2D
            val vpBeforePan = vm.renderState.value.viewport
            vm.panWorld(1.5, -0.75)
            advanceUntilIdle()
            assertNotEquals(vpBeforePan, vm.renderState.value.viewport)

            // 2. Zoom 2D
            val vpBeforeZoom = vm.renderState.value.viewport
            vm.zoomAtWorld(0.5, 0.5, 1.5)
            advanceUntilIdle()
            assertNotEquals(vpBeforeZoom, vm.renderState.value.viewport)

            // 3. Orbit 3D
            val yawBefore = vm.renderState.value.yawRad
            vm.orbit3d(0.25f, 0.12f, 1.1f)
            advanceUntilIdle()
            assertNotEquals(yawBefore, vm.renderState.value.yawRad)

            // 4. Step parameter animation across multiple frames
            val paramBefore = vm.paramState.value.params["a"]!!
            vm.stepParamAnimation(1_000_000_000L)
            vm.stepParamAnimation(1_016_000_000L)
            vm.stepParamAnimation(1_032_000_000L)
            advanceUntilIdle()
            assertNotEquals(paramBefore, vm.paramState.value.params["a"]!!)

            uiJob.cancel()
            renderJob.cancel()
            paramJob.cancel()

            assertEquals("uiState must not emit during pan/zoom/orbit/param animation", 0, uiEmissions.size)
            assertTrue("renderState should emit during gestures and animation", renderEmissions.isNotEmpty())
            assertTrue("paramState should emit during stepParamAnimation", paramEmissions.isNotEmpty())
        } finally {
            store.clear()
        }
    }

    @Test
    fun settledViewport_defersDuringInteractiveGesturesAndUpdatesOnSettleAndDiscreteActions() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            val initialSettled = vm.settledViewport.value

            // Interactive pan updates renderState immediately, but NOT settledViewport until 120ms settleJob finishes
            vm.panWorld(2.0, -1.0)
            advanceTimeBy(60L)
            runCurrent()
            assertEquals(initialSettled, vm.settledViewport.value)
            assertNotEquals(initialSettled, vm.renderState.value.viewport)

            // After settle delay completes, settledViewport catches up
            advanceUntilIdle()
            assertEquals(vm.renderState.value.viewport, vm.settledViewport.value)

            // Discrete actions update settledViewport immediately
            vm.zoomCenter(2.0)
            assertEquals(vm.renderState.value.viewport, vm.settledViewport.value)

            vm.resetViewport()
            assertEquals(GraphViewport.Default, vm.settledViewport.value)

            vm.setMode(GraphMode.BODE)
            assertEquals(GraphViewport.PhaseDefault, vm.settledViewport.value)
        } finally {
            store.clear()
        }
    }

    @Test
    fun buildGraphSummary_preservesPtBrAndEnFormattingWithoutArabicLeakage() {
        val curves = listOf(
            GraphCurveEntry(id = "c1", exprRaw = "sin(x)", latex = "\\sin(x)", colorArgb = 0xFF10B981L)
        )
        val vp = GraphViewport(-8.0, 8.0, -6.0, 6.0)

        val ptSummary = buildGraphSummary(GraphMode.TWO_D, ControlSubMode.BODE, curves, vp, isPortuguese = true)
        val enSummary = buildGraphSummary(GraphMode.TWO_D, ControlSubMode.BODE, curves, vp, isPortuguese = false)

        assertEquals("Gráfico 2D, 1 curva visível, x de -8 até 8, y de -6 até 6", ptSummary)
        assertEquals("2D graph, 1 visible curve, x from -8 to 8, y from -6 to 6", enSummary)
        val arabicRegex = Regex("[\\u0600-\\u06FF]")
        assertFalse(arabicRegex.containsMatchIn(ptSummary))
        assertFalse(arabicRegex.containsMatchIn(enSummary))
    }

    @Test
    fun uiStateErrorFields_updateOnlyWhenErrorsChange() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        var returnError: String? = null

        val togglingEvaluator = object : GraphEvaluator {
            override fun eval2d(request: Eval2dRequest): Eval2dResult = Eval2dResult(
                ok = returnError == null,
                curves = request.exprs.map { spec ->
                    CurveData(id = spec.id, segments = emptyList(), error = returnError)
                }
            )
            override fun trace2d(request: Trace2dRequest) = Trace2dResult(ok = true)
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

        try {
            val vm = createViewModel(store, togglingEvaluator, dispatcher)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.curveErrors.isEmpty())

            val uiEmissions = mutableListOf<GraphUiState>()
            val job = launch { vm.uiState.drop(1).collect { uiEmissions.add(it) } }
            runCurrent()

            // Re-evaluating with same error state (empty) does not emit to uiState
            vm.panWorld(1.0, 0.0)
            advanceUntilIdle()
            assertEquals(0, uiEmissions.size)

            // Transitioning to an error emits once
            returnError = "Syntax error"
            vm.panWorld(1.0, 0.0)
            advanceUntilIdle()
            assertEquals(1, uiEmissions.size)
            assertEquals("Syntax error", vm.uiState.value.curveErrors.values.first())

            // Staying on the same error does not re-emit
            vm.panWorld(1.0, 0.0)
            advanceUntilIdle()
            assertEquals(1, uiEmissions.size)

            // Clearing the error emits once
            returnError = null
            vm.panWorld(1.0, 0.0)
            advanceUntilIdle()
            assertEquals(2, uiEmissions.size)
            assertNull(vm.uiState.value.curveErrors.values.firstOrNull())

            job.cancel()
        } finally {
            store.clear()
        }
    }

    @Test
    fun phasePortraitPanAndZoom_forwardInteractiveFlagAndSettleToFullResolution() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            vm.setMode(GraphMode.BODE)
            advanceUntilIdle()
            vm.setControlSubMode(ControlSubMode.PHASE)
            advanceUntilIdle()

            // Initial settled Phase evaluation must have interactive = false
            assertEquals("phase", fake.controlRequests.last().kind)
            assertFalse(fake.controlRequests.last().interactive)
            fake.controlRequests.clear()

            // Pan gesture dispatches interactive = true immediately
            vm.panWorld(1.0, -0.5)
            runCurrent()
            assertEquals(1, fake.controlRequests.size)
            assertEquals("phase", fake.controlRequests[0].kind)
            assertTrue(fake.controlRequests[0].interactive)

            // Before the 120 ms settle timer expires, zoom dispatches another interactive = true and resets settle
            advanceTimeBy(60L)
            vm.zoomAtWorld(0.0, 0.0, 1.25)
            runCurrent()
            assertEquals(2, fake.controlRequests.size)
            assertTrue(fake.controlRequests[1].interactive)

            // After the 120 ms settle timer elapses, a full-resolution settled evaluation (interactive = false) runs
            advanceTimeBy(120L)
            runCurrent()
            assertEquals(3, fake.controlRequests.size)
            assertEquals("phase", fake.controlRequests[2].kind)
            assertFalse(fake.controlRequests[2].interactive)
        } finally {
            store.clear()
        }
    }

    @Test
    fun mixed2dPlot_selectingExplicitCurveTracesExplicitOnScreenAndWorldX() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            // First visible curve is implicit, second visible curve is explicit
            vm.consumeInitialExpression(
                GraphHandoffPayload(
                    mode = GraphHandoffMode.TWO_D,
                    curves = listOf(
                        GraphCurvePayload("x^2 + y^2 = 9"),
                        GraphCurvePayload("x^2")
                    )
                )
            )
            advanceUntilIdle()

            val implicitCurve = vm.uiState.value.curves[0]
            val explicitCurve = vm.uiState.value.curves[1]
            assertEquals("implicit", GraphExprHelper.toCurveSpec(implicitCurve, GraphMode.TWO_D)?.mode)
            assertEquals("cart", GraphExprHelper.toCurveSpec(explicitCurve, GraphMode.TWO_D)?.mode)

            // Select the explicit curve (starts editing and sets selectedCurveId, then close keypad)
            vm.startEditing(explicitCurve.id, GraphEditField.EXPR_X)
            vm.closeKeypad()
            assertEquals(explicitCurve.id, vm.uiState.value.selectedCurveId)

            vm.toggleTraceMode()
            val vp = vm.renderState.value.viewport
            val sx = GraphHitTest.worldToScreenX(2.0, 800f, vp)
            val sy = GraphHitTest.worldToScreenY(4.0, 600f, vp)
            vm.traceAtScreen(sx, sy, 800f, 600f, 48f)
            advanceUntilIdle()

            assertEquals("cart", fake.traceRequests.last().mode)
            assertEquals(explicitCurve.id, vm.renderState.value.traceCurveId)
            assertNull(fake.traceRequests.last().y)

            vm.traceAtWorldX(1.5)
            advanceUntilIdle()

            assertEquals("cart", fake.traceRequests.last().mode)
            assertEquals(explicitCurve.id, vm.renderState.value.traceCurveId)
            assertEquals(1.5, vm.renderState.value.traceResult!!.x, 1e-9)
        } finally {
            store.clear()
        }
    }

    @Test
    fun jumpTraceToParam_retainsPolarAndParametricParameters() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            // Polar mode: theta = pi/3 -> r = 2*cos(pi) = -2
            vm.setMode(GraphMode.POLAR)
            advanceUntilIdle()
            val theta = PI / 3.0
            vm.jumpTraceToParam(theta)
            advanceUntilIdle()

            val polarTrace = vm.renderState.value.traceResult
            assertNotNull(polarTrace)
            assertTrue(vm.uiState.value.traceMode)
            assertEquals(theta, polarTrace!!.param!!, 1e-9)
            assertEquals(-2.0, polarTrace.r!!, 1e-9)
            assertEquals(vm.uiState.value.curves.first().id, vm.renderState.value.traceCurveId)

            // Parametric mode: t = 2.5 -> x = 5.0, y = 6.25, dy = 2.5
            vm.setMode(GraphMode.PARAM)
            advanceUntilIdle()
            vm.jumpTraceToParam(2.5)
            advanceUntilIdle()

            val paramTrace = vm.renderState.value.traceResult
            assertNotNull(paramTrace)
            assertEquals(2.5, paramTrace!!.param!!, 1e-9)
            assertNull(paramTrace.r)
            assertEquals(5.0, paramTrace.x, 1e-9)
            assertEquals(6.25, paramTrace.y, 1e-9)
            assertEquals(2.5, paramTrace.dy!!, 1e-9)
        } finally {
            store.clear()
        }
    }

    @Test
    fun graphMutations_invalidateActiveAndInFlightTrace() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            vm.consumeInitialExpression("a*x^2")
            advanceUntilIdle()
            val curveId = vm.uiState.value.curves.first().id
            vm.toggleTraceMode()

            // 1. toggleCurveVisible clears trace and cancels in-flight traceJob
            vm.traceAtWorldX(1.0)
            advanceUntilIdle()
            assertNotNull(vm.renderState.value.traceResult)
            assertEquals(curveId, vm.renderState.value.traceCurveId)

            vm.traceAtWorldX(2.0) // in-flight before advanceUntilIdle
            vm.toggleCurveVisible(curveId)
            assertNull(vm.renderState.value.traceResult)
            assertNull(vm.renderState.value.traceCurveId)
            advanceUntilIdle()
            assertNull(vm.renderState.value.traceResult)
            assertNull(vm.renderState.value.traceCurveId)

            // Re-enable curve visibility
            vm.toggleCurveVisible(curveId)
            advanceUntilIdle()

            // 2. updateParam clears trace
            vm.traceAtWorldX(1.0)
            advanceUntilIdle()
            assertNotNull(vm.renderState.value.traceResult)
            vm.updateParam("a", 2.0)
            assertNull(vm.renderState.value.traceResult)
            assertNull(vm.renderState.value.traceCurveId)
            advanceUntilIdle()

            // 3. updateParamConfig clears trace
            vm.traceAtWorldX(1.0)
            advanceUntilIdle()
            assertNotNull(vm.renderState.value.traceResult)
            assertTrue(vm.updateParamConfig("a", min = -10.0, max = 10.0, step = 0.5, value = 2.5))
            assertNull(vm.renderState.value.traceResult)
            assertNull(vm.renderState.value.traceCurveId)
            advanceUntilIdle()

            // 4. applyEditBuffer (EXPR_X) clears trace
            vm.traceAtWorldX(1.0)
            advanceUntilIdle()
            assertNotNull(vm.renderState.value.traceResult)
            vm.startEditing(curveId, GraphEditField.EXPR_X)
            vm.onInsertToken(MathKeyToken.Digit('1'))
            assertNull(vm.renderState.value.traceResult)
            assertNull(vm.renderState.value.traceCurveId)
            vm.closeKeypad()
            advanceUntilIdle()

            // 5. applyEditBuffer (EXPR_Y, DOMAIN_T_MIN, DOMAIN_T_MAX) in PARAM mode clears trace
            vm.setMode(GraphMode.PARAM)
            advanceUntilIdle()
            val paramCurveId = vm.uiState.value.curves.first().id
            vm.toggleTraceMode()

            for (field in listOf(
                GraphEditField.EXPR_Y,
                GraphEditField.DOMAIN_T_MIN,
                GraphEditField.DOMAIN_T_MAX
            )) {
                vm.traceAtWorldX(1.0)
                advanceUntilIdle()
                assertNotNull("Expected trace before editing $field", vm.renderState.value.traceResult)
                vm.startEditing(paramCurveId, field)
                vm.onInsertToken(MathKeyToken.Digit('1'))
                assertNull("Expected traceResult cleared on $field", vm.renderState.value.traceResult)
                assertNull("Expected traceCurveId cleared on $field", vm.renderState.value.traceCurveId)
                vm.closeKeypad()
                advanceUntilIdle()
            }

            // 6. applyImplicitPreset clears trace
            vm.setMode(GraphMode.IMPLICIT)
            advanceUntilIdle()
            vm.toggleTraceMode()
            vm.traceAtWorldX(1.0)
            advanceUntilIdle()
            assertNotNull(vm.renderState.value.traceResult)
            vm.applyImplicitPreset("x^2 - y^2 = 1")
            assertNull(vm.renderState.value.traceResult)
            assertNull(vm.renderState.value.traceCurveId)
            advanceUntilIdle()
        } finally {
            store.clear()
        }
    }

    @Test
    fun graphCanvasTraceGuardAndReadoutFormat_matchModeAndVisibility() {
        val visibleExplicit = GraphCurveEntry(
            id = "c1",
            exprRaw = "x^2",
            latex = "x^2",
            colorArgb = GraphPalette.CurveColors[0],
            visible = true
        )
        val hiddenExplicit = visibleExplicit.copy(visible = false)
        val visibleImplicit = GraphCurveEntry(
            id = "c2",
            exprRaw = "x^2 + y^2 = 9",
            latex = "x^2 + y^2 = 9",
            colorArgb = GraphPalette.CurveColors[1],
            visible = true
        )

        val traceOk = Trace2dResult(ok = true, x = 2.0, y = 4.0, dy = 4.0)

        // Visibility guard: visible curve passes; hidden curve or mismatched ID returns null
        val visibleState = GraphUiState(
            mode = GraphMode.TWO_D,
            curves = listOf(visibleExplicit),
            traceMode = true
        )
        val visibleRender = GraphRenderState(
            traceResult = traceOk,
            traceCurveId = "c1"
        )
        assertEquals(visibleExplicit, activeTraceCurve(visibleState, visibleRender))
        assertNull(activeTraceCurve(visibleState.copy(curves = listOf(hiddenExplicit)), visibleRender))
        assertNull(activeTraceCurve(visibleState, visibleRender.copy(traceCurveId = "missing")))
        assertNull(activeTraceCurve(visibleState, visibleRender.copy(traceCurveId = null)))

        // Polar readout: theta, r, x, y
        val polarText = formatTraceReadout(
            mode = GraphMode.POLAR,
            tracedCurve = visibleExplicit.copy(exprRaw = "2*cos(3*theta)"),
            trace = Trace2dResult(ok = true, x = -1.0, y = -1.732, param = 1.047, r = -2.0),
            isPortuguese = false
        )
        assertEquals("θ=1.047  r=-2  x=-1  y=-1.732", polarText)

        // Parametric readout: t, x, y, dy/dx
        val paramText = formatTraceReadout(
            mode = GraphMode.PARAM,
            tracedCurve = visibleExplicit.copy(exprRaw = "2*t", exprYRaw = "t^2"),
            trace = Trace2dResult(ok = true, x = 6.0, y = 9.0, dy = 3.0, param = 3.0),
            isPortuguese = false
        )
        assertEquals("t=3  x=6  y=9  dy/dx=3", paramText)

        // Implicit readout (both IMPLICIT mode and implicit curve in TWO_D): x, y, dy/dx
        val implicitText = formatTraceReadout(
            mode = GraphMode.IMPLICIT,
            tracedCurve = visibleImplicit,
            trace = Trace2dResult(ok = true, x = 1.8, y = 2.4, dy = -0.75),
            isPortuguese = false
        )
        assertEquals("x=1.8  y=2.4  dy/dx=-0.75", implicitText)

        val mixedImplicitText = formatTraceReadout(
            mode = GraphMode.TWO_D,
            tracedCurve = visibleImplicit,
            trace = Trace2dResult(ok = true, x = 1.8, y = 2.4, dy = -0.75),
            isPortuguese = false
        )
        assertEquals("x=1.8  y=2.4  dy/dx=-0.75", mixedImplicitText)

        // Explicit readout with localized snap tag: [Raiz] x, y, f'
        val explicitText = formatTraceReadout(
            mode = GraphMode.TWO_D,
            tracedCurve = visibleExplicit,
            trace = Trace2dResult(
                ok = true,
                x = 0.0,
                y = 0.0,
                dy = 0.0,
                snapped = CriticalPoint("root", 0.0, 0.0)
            ),
            isPortuguese = true
        )
        assertEquals("[Raiz] x=0  y=0  f'=0", explicitText)
    }

    @Test
    fun manualUpdateParamAndPauseParamAnimation_stopPlaybackWhileStepTicksKeepPlaying() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            vm.consumeInitialExpression("a*sin(x)")
            advanceUntilIdle()

            vm.togglePlayParam("a")
            assertEquals("a", vm.uiState.value.playingParam)

            // Animation ticks advance value without pausing playback
            val beforeAnim = vm.paramState.value.params["a"]!!
            vm.stepParamAnimation(1_000_000_000L)
            vm.stepParamAnimation(1_032_000_000L)
            assertEquals("a", vm.uiState.value.playingParam)
            assertTrue(vm.paramState.value.params["a"]!! > beforeAnim)

            // Manual slider drag immediately pauses playback and applies scrubbed value
            vm.updateParam("a", 2.5)
            assertEquals(null, vm.uiState.value.playingParam)
            assertEquals(2.5, vm.paramState.value.params["a"]!!, 1e-9)

            // Opening bounds dialog pauses active playback
            vm.togglePlayParam("a")
            assertEquals("a", vm.uiState.value.playingParam)
            vm.pauseParamAnimation()
            assertEquals(null, vm.uiState.value.playingParam)
        } finally {
            store.clear()
        }
    }

    @Test
    fun invalid3dDomain_emitsSentinelAndResolvesLocalizedPtBrAndEnErrors() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            vm.setMode(GraphMode.THREE_D)
            advanceUntilIdle()

            // Set xMin = 5 while xMax = 3 (inverted domain)
            vm.startEditing(null, GraphEditField.DOMAIN_3D_X_MIN)
            vm.onClearEditor()
            vm.onInsertToken(MathKeyToken.Digit('5'))
            advanceUntilIdle()

            val res = vm.renderState.value.eval3dResult
            assertNotNull(res)
            assertFalse(res!!.ok)
            assertEquals(GraphViewModel.ERROR_INVALID_3D_DOMAIN, res.error)
            assertEquals(
                AppStrings.PtBr.graph3dInvalidDomainError,
                resolveGraph3dError(res.error, AppStrings.PtBr)
            )
            assertEquals(
                AppStrings.En.graph3dInvalidDomainError,
                resolveGraph3dError(res.error, AppStrings.En)
            )
            assertEquals(
                "Custom Rust error",
                resolveGraph3dError("Custom Rust error", AppStrings.PtBr)
            )
        } finally {
            store.clear()
        }
    }

    @Test
    fun bodeAndNyquist_rejectNonNumericEmptyAndZeroDenominatorWithoutFallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        val fake = FakeGraphEvaluator()

        try {
            val vm = createViewModel(store, fake, dispatcher)
            advanceUntilIdle()

            // Switch to Bode mode -> default valid coefficients ("1" and "1, 1, 1") evaluate once
            vm.setLanguage("en")
            vm.setMode(GraphMode.BODE)
            advanceUntilIdle()
            assertEquals(1, fake.controlRequests.size)
            assertTrue(vm.renderState.value.controlResult?.ok == true)

            // 1. Enter non-numeric polynomial text "s^2 + s + 1" in Den(s)
            vm.startEditing(null, GraphEditField.BODE_DEN)
            vm.onClearEditor()
            vm.onInsertToken(MathKeyToken.Variable("s"))
            vm.onInsertToken(MathKeyToken.Power)
            vm.onInsertToken(MathKeyToken.Digit('2'))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.ADD))
            vm.onInsertToken(MathKeyToken.Variable("s"))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.ADD))
            vm.onInsertToken(MathKeyToken.Digit('1'))
            advanceUntilIdle()

            assertEquals(1, fake.controlRequests.size) // Never invoked with fallback [1.0, 1.0]
            val nonNumericEn = vm.renderState.value.controlResult
            assertNotNull(nonNumericEn)
            assertFalse(nonNumericEn!!.ok)
            assertTrue(nonNumericEn.error!!.contains("Den(s)"))
            assertTrue(nonNumericEn.error!!.contains("Invalid"))

            // Switching language to pt-BR re-localizes the error without invoking evaluator
            vm.setLanguage("pt-BR")
            advanceUntilIdle()
            assertEquals(1, fake.controlRequests.size)
            val nonNumericPt = vm.renderState.value.controlResult
            assertNotNull(nonNumericPt)
            assertFalse(nonNumericPt!!.ok)
            assertTrue(nonNumericPt.error!!.contains("Den(s)"))
            assertTrue(nonNumericPt.error!!.contains("inválido"))

            // 2. Empty numerator in Nyquist mode -> localized error, no fallback [1.0]
            vm.setControlSubMode(ControlSubMode.NYQUIST)
            vm.startEditing(null, GraphEditField.BODE_NUM)
            vm.onClearEditor()
            advanceUntilIdle()

            assertEquals(1, fake.controlRequests.size)
            val emptyNumPt = vm.renderState.value.controlResult
            assertNotNull(emptyNumPt)
            assertFalse(emptyNumPt!!.ok)
            assertTrue(emptyNumPt.error!!.contains("Num(s)"))

            // 3. All-zero denominator -> rejected without calling evaluator
            vm.setLanguage("en")
            vm.startEditing(null, GraphEditField.BODE_NUM)
            vm.onInsertToken(MathKeyToken.Digit('1'))
            vm.startEditing(null, GraphEditField.BODE_DEN)
            vm.onClearEditor()
            vm.onInsertToken(MathKeyToken.Digit('0'))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.COMMA))
            vm.onInsertToken(MathKeyToken.Digit('0'))
            advanceUntilIdle()

            assertEquals(1, fake.controlRequests.size)
            val zeroDenEn = vm.renderState.value.controlResult
            assertNotNull(zeroDenEn)
            assertFalse(zeroDenEn!!.ok)
            assertTrue(zeroDenEn.error!!.contains("zero"))

            // 4. Valid coefficients "1, 2, 1" recover and invoke evaluator with exact coefficients
            vm.startEditing(null, GraphEditField.BODE_DEN)
            vm.onClearEditor()
            vm.onInsertToken(MathKeyToken.Digit('1'))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.COMMA))
            vm.onInsertToken(MathKeyToken.Digit('2'))
            vm.onInsertToken(MathKeyToken.Operator(OpKind.COMMA))
            vm.onInsertToken(MathKeyToken.Digit('1'))
            advanceUntilIdle()

            assertTrue(fake.controlRequests.size >= 2)
            assertTrue(
                fake.controlRequests.drop(1).all {
                    it.kind == "nyquist" &&
                        it.num == listOf(1.0) &&
                        it.den == listOf(1.0, 2.0, 1.0)
                }
            )
            assertTrue(vm.renderState.value.controlResult?.ok == true)
        } finally {
            store.clear()
        }
    }
}

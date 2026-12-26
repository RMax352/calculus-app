package com.ahmed.calculus.ui.screens.graph

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.ahmed.calculus.core.handoff.GraphCurvePayload
import com.ahmed.calculus.core.handoff.GraphHandoffMode
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.handoff.GraphIntegralBounds
import com.ahmed.calculus.core.rust.BodeData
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
            return Trace2dResult(ok = true, x = request.x, y = request.x * request.x, dy = 2.0 * request.x)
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
}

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
import kotlinx.coroutines.test.StandardTestDispatcher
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

            assertTrue(vm.uiState.value.eval2dResult?.ok == true)
            assertFalse(vm.uiState.value.isEvaluating)
            assertTrue(fake.eval2dRequests.isNotEmpty())

            vm.setMode(GraphMode.THREE_D)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.eval3dResult?.ok == true)
            assertEquals(1, fake.eval3dRequests.size)

            vm.setMode(GraphMode.BODE)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.controlResult?.ok == true)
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
            assertTrue(vm.uiState.value.params.containsKey("a"))

            vm.updateParam("a", 10.0) // clamped to 5.0
            advanceUntilIdle()
            assertEquals(5.0, vm.uiState.value.params["a"]!!, 1e-9)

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
            assertEquals(2.0, vm.uiState.value.traceResult!!.x, 1e-9)
            assertEquals(4.0, vm.uiState.value.traceResult!!.y, 1e-9)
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
            assertTrue(vm.uiState.value.params.isEmpty())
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
            assertTrue(vm.uiState.value.params.isEmpty())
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
            assertTrue(vm.uiState.value.params.isEmpty())
        } finally {
            store.clear()
        }
    }
}

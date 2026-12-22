package com.ahmed.calculus.core.handoff

import androidx.compose.runtime.saveable.SaverScope
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.ui.screens.graph.GraphExprHelper
import com.ahmed.calculus.ui.screens.tools.SeriesMode
import com.ahmed.calculus.ui.screens.tools.TangentAreaMode
import com.ahmed.calculus.ui.screens.tools.ToolId
import com.ahmed.calculus.ui.screens.tools.ToolsUiState
import com.ahmed.calculus.ui.screens.tools.resolveCalcCandidate
import com.ahmed.calculus.ui.screens.tools.resolvePlotCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandoffSanitizerTest {

    private val allowAllSaverScope = SaverScope { true }

    @Test
    fun inferCalculatorGraphPayload_stripsSymbolicPrefixesAndConverts1dEquations() {
        val factor = HandoffSanitizer.inferCalculatorGraphPayload("factor x^2-9", null)
        assertNotNull(factor)
        assertEquals(GraphHandoffMode.TWO_D, factor!!.mode)
        assertEquals("x^2-9", factor.primaryExpression)
        assertTrue(GraphExprHelper.extractParameters(listOf(factor.primaryExpression)).isEmpty())

        val expand = HandoffSanitizer.inferCalculatorGraphPayload("expand (x+1)^4", null)
        assertNotNull(expand)
        assertEquals(GraphHandoffMode.TWO_D, expand!!.mode)
        assertEquals("(x+1)^4", expand.primaryExpression)
        assertTrue(GraphExprHelper.extractParameters(listOf(expand.primaryExpression)).isEmpty())

        val eqZero = HandoffSanitizer.inferCalculatorGraphPayload("x^2-5*x+6=0", null)
        assertNotNull(eqZero)
        assertEquals(GraphHandoffMode.TWO_D, eqZero!!.mode)
        assertEquals("x^2-5*x+6", eqZero.primaryExpression)
        assertTrue(GraphExprHelper.extractParameters(listOf(eqZero.primaryExpression)).isEmpty())

        val eqNonZero = HandoffSanitizer.inferCalculatorGraphPayload("x^2 = 4", null)
        assertNotNull(eqNonZero)
        assertEquals(GraphHandoffMode.TWO_D, eqNonZero!!.mode)
        assertEquals("(x^2)-(4)", eqNonZero.primaryExpression)

        val defInt = HandoffSanitizer.inferCalculatorGraphPayload("integral from 0 to pi of sin(x) dx", null)
        assertNotNull(defInt)
        assertEquals(GraphHandoffMode.TWO_D, defInt!!.mode)
        assertEquals("sin(x)", defInt.primaryExpression)
        assertEquals(GraphIntegralBounds("0", "pi"), defInt.curves.first().integralBounds)
    }

    @Test
    fun sanitizeGraphPayload_routesImplicitAnd3dAndRejectsProseSDomainAndC1() {
        val implicit = HandoffSanitizer.sanitizeGraphPayload("x^2 + y^2 = 9")
        assertNotNull(implicit)
        assertEquals(GraphHandoffMode.IMPLICIT, implicit!!.mode)
        assertEquals("x^2 + y^2 = 9", implicit.primaryExpression)

        val surface = HandoffSanitizer.sanitizeGraphPayload("x*y")
        assertNotNull(surface)
        assertEquals(GraphHandoffMode.THREE_D, surface!!.mode)
        assertEquals("x*y", surface.primaryExpression)

        val fourierApprox = HandoffSanitizer.sanitizeGraphPayload("f(x) ≈ 4*sin(x)/pi")
        assertNotNull(fourierApprox)
        assertEquals(GraphHandoffMode.TWO_D, fourierApprox!!.mode)
        assertEquals("4*sin(x)/pi", fourierApprox.primaryExpression)

        assertNull(HandoffSanitizer.sanitizeGraphPayload("1/(s^2 + 4)"))
        assertNull(HandoffSanitizer.sanitizeGraphPayload("y = C1*exp(-2*x) + exp(-x)"))
        assertNull(HandoffSanitizer.sanitizeGraphPayload("⚠ No Laplace transform for this function"))
        assertNull(HandoffSanitizer.sanitizeGraphPayload("R = 14.14 at angle 45°"))
        assertNull(HandoffSanitizer.sanitizeGraphPayload("R_A = 5 ، R_B = 5 ، M_max ≈ 7.5"))
        assertNull(HandoffSanitizer.sanitizeGraphPayload("3 + 4*i"))
        assertNull(HandoffSanitizer.sanitizeGraphPayload("100 C"))
    }

    @Test
    fun sanitizeCalcPayload_validatesAgainstExprBufferLexicalRules() {
        // Clean mathematical expressions & commands pass
        assertEquals("x^2 + 1", HandoffSanitizer.sanitizeCalcPayload("x^2 + 1")?.expression)
        assertEquals("factor x^2-9", HandoffSanitizer.sanitizeCalcPayload("factor x^2-9")?.expression)
        assertEquals("expand (x+1)^4", HandoffSanitizer.sanitizeCalcPayload("expand (x+1)^4")?.expression)
        assertEquals("y' + 2*y = e^(-x)", HandoffSanitizer.sanitizeCalcPayload("y' + 2*y = e^(-x)")?.expression)
        assertEquals("(3 + 4*i)/(1 - 2*i)", HandoffSanitizer.sanitizeCalcPayload("(3 + 4*i)/(1 - 2*i)")?.expression)
        assertEquals("sqrt(14)", HandoffSanitizer.sanitizeCalcPayload("sqrt(14)")?.expression)
        assertEquals("-2", HandoffSanitizer.sanitizeCalcPayload("-2")?.expression)

        // All built-in formulas in Library must pass Calculator handoff validation
        for (formula in HistoryRepository.builtInFormulas) {
            assertNotNull(
                "Expected built-in formula '${formula.expression}' to be valid for Calculator",
                HandoffSanitizer.sanitizeCalcPayload(formula.expression)
            )
        }

        // Prose, unit-annotated values, subscripts, and multi-value assignments are rejected
        assertNull(HandoffSanitizer.sanitizeCalcPayload("100 C"))
        assertNull(HandoffSanitizer.sanitizeCalcPayload("1450.38 psi"))
        assertNull(HandoffSanitizer.sanitizeCalcPayload("10 MPa"))
        assertNull(HandoffSanitizer.sanitizeCalcPayload("R = 14.14 at angle 45°"))
        assertNull(HandoffSanitizer.sanitizeCalcPayload("R_A = 5 ، R_B = 5 ، M_max ≈ 7.5"))
        assertNull(HandoffSanitizer.sanitizeCalcPayload("s = 44.145, v = 29.43"))
        assertNull(HandoffSanitizer.sanitizeCalcPayload("⚠ No Laplace transform"))

        // Sanity check that an accepted expression round-trips cleanly in ExprBuffer
        val accepted = HandoffSanitizer.sanitizeCalcPayload("sin(x) + pi/2")!!
        val buf = ExprBuffer()
        buf.setExpression(accepted.expression)
        assertEquals("sin(x)+((pi)/(2))", buf.toSympyCmd())
    }

    @Test
    fun resolvePlotCandidate_buildsMultiCurveAnd3dPayloadsAndRejectsInvalidOdeOutputs() {
        val okRes = SympyResult(ok = true, result = "x - x^3/6 + x^5/120")
        val taylor = resolvePlotCandidate(
            toolId = ToolId.TAYLOR_FOURIER,
            state = ToolsUiState(seriesMode = SeriesMode.TAYLOR, seriesExpr = "sin(x)"),
            res = okRes
        )
        assertNotNull(taylor)
        assertEquals(GraphHandoffMode.TWO_D, taylor!!.mode)
        assertEquals(listOf("sin(x)", "x - x^3/6 + x^5/120"), taylor.curves.map { it.expression })

        val fourier = resolvePlotCandidate(
            toolId = ToolId.TAYLOR_FOURIER,
            state = ToolsUiState(seriesMode = SeriesMode.FOURIER, seriesExpr = "x"),
            res = SympyResult(ok = true, result = "f(x) ≈ 2*sin(x) - sin(2*x)")
        )
        assertNotNull(fourier)
        assertEquals(GraphHandoffMode.TWO_D, fourier!!.mode)
        assertEquals(listOf("x", "2*sin(x) - sin(2*x)"), fourier.curves.map { it.expression })

        val tangent = resolvePlotCandidate(
            toolId = ToolId.TANGENT_AREA,
            state = ToolsUiState(tanAreaMode = TangentAreaMode.TANGENT, tanAreaF = "x^2 + 1"),
            res = SympyResult(ok = true, result = "y = 4*x - 3")
        )
        assertNotNull(tangent)
        assertEquals(GraphHandoffMode.TWO_D, tangent!!.mode)
        assertEquals(listOf("x^2 + 1", "4*x - 3"), tangent.curves.map { it.expression })

        val horizontalTangent = resolvePlotCandidate(
            toolId = ToolId.TANGENT_AREA,
            state = ToolsUiState(tanAreaMode = TangentAreaMode.TANGENT, tanAreaF = "x^2 + 1"),
            res = SympyResult(ok = true, result = "y = 1")
        )
        assertNotNull(horizontalTangent)
        assertEquals(listOf("x^2 + 1", "1"), horizontalTangent!!.curves.map { it.expression })

        val area = resolvePlotCandidate(
            toolId = ToolId.TANGENT_AREA,
            state = ToolsUiState(
                tanAreaMode = TangentAreaMode.AREA,
                tanAreaF = "x^2",
                tanAreaSecond = "x",
                tanAreaXMin = "0",
                tanAreaXMax = "1",
                tanAreaAutoBounds = false
            ),
            res = SympyResult(ok = true, result = "1/6")
        )
        assertNotNull(area)
        assertEquals(GraphHandoffMode.TWO_D, area!!.mode)
        assertEquals(listOf("x^2", "x"), area.curves.map { it.expression })
        assertEquals(GraphIntegralBounds("0", "1"), area.curves[0].integralBounds)
        assertEquals(GraphIntegralBounds("0", "1"), area.curves[1].integralBounds)

        val multi3d = resolvePlotCandidate(
            toolId = ToolId.MULTI_INTEGRAL,
            state = ToolsUiState(multiIntegrand = "x*y"),
            res = SympyResult(ok = true, result = "1/8")
        )
        assertNotNull(multi3d)
        assertEquals(GraphHandoffMode.THREE_D, multi3d!!.mode)
        assertEquals("x*y", multi3d.primaryExpression)

        val multiTriple = resolvePlotCandidate(
            toolId = ToolId.MULTI_INTEGRAL,
            state = ToolsUiState(multiIntegrand = "x*y*z"),
            res = SympyResult(ok = true, result = "1/8")
        )
        assertNull(multiTriple)

        // ODE_TRANSFORMS: reject prose warnings, s-domain, and unbound C1
        assertNull(
            resolvePlotCandidate(
                toolId = ToolId.ODE_TRANSFORMS,
                state = ToolsUiState(odeOp = "laplace", odeExpr = "tan(t)"),
                res = SympyResult(ok = true, result = "⚠ No Laplace transform for this function")
            )
        )
        assertNull(
            resolvePlotCandidate(
                toolId = ToolId.ODE_TRANSFORMS,
                state = ToolsUiState(odeOp = "laplace", odeExpr = "sin(2*t)"),
                res = SympyResult(ok = true, result = "2/(s^2 + 4)")
            )
        )
        assertNull(
            resolvePlotCandidate(
                toolId = ToolId.ODE_TRANSFORMS,
                state = ToolsUiState(odeOp = "ode", odeExpr = "y' + 2*y = e^(-x)"),
                res = SympyResult(ok = true, result = "y = C1*exp(-2*x) + exp(-x)")
            )
        )
        val particularOde = resolvePlotCandidate(
            toolId = ToolId.ODE_TRANSFORMS,
            state = ToolsUiState(odeOp = "ode", odeExpr = "y' + 2*y = e^(-x); y(0)=0"),
            res = SympyResult(ok = true, result = "y = exp(-x) - exp(-2*x)")
        )
        assertNotNull(particularOde)
        assertEquals(GraphHandoffMode.TWO_D, particularOde!!.mode)
        assertEquals("exp(-x) - exp(-2*x)", particularOde.primaryExpression)
    }

    @Test
    fun resolveCalcCandidate_hidesProseAndUnitToolsWhileAllowingCleanExpressions() {
        val state = ToolsUiState()
        assertNull(
            resolveCalcCandidate(
                ToolId.BEAM,
                state,
                SympyResult(ok = true, result = "R_A = 5 ، R_B = 5 ، M_max ≈ 7.5")
            )
        )
        assertNull(
            resolveCalcCandidate(
                ToolId.FORCES,
                state,
                SympyResult(ok = true, result = "R = 14.14 at angle 45°")
            )
        )
        assertNull(
            resolveCalcCandidate(
                ToolId.UNITS,
                state,
                SympyResult(ok = true, result = "100 C")
            )
        )
        assertNull(
            resolveCalcCandidate(
                ToolId.UNITS,
                state,
                SympyResult(ok = true, result = "1450.38 psi")
            )
        )
        assertNull(
            resolveCalcCandidate(
                ToolId.KINEMATICS,
                state,
                SympyResult(ok = true, result = "s = 44.145, v = 29.43")
            )
        )
        assertNull(
            resolveCalcCandidate(
                ToolId.STATS,
                state,
                SympyResult(ok = true, result = "mean = 20.57, median = 22")
            )
        )

        assertEquals(
            "x^3 - 3*x",
            resolveCalcCandidate(ToolId.FUNC_ANALYZE, state, SympyResult(ok = true, result = "Domain: R"))?.expression
        )
        assertEquals(
            "(3 + 4*i)/(1 - 2*i)",
            resolveCalcCandidate(ToolId.COMPLEX_PHASOR, state, SympyResult(ok = true, result = "-1 + 2*i"))?.expression
        )
        assertEquals(
            "-2",
            resolveCalcCandidate(ToolId.MATRIX, state, SympyResult(ok = true, result = "-2"))?.expression
        )
    }

    @Test
    fun payloadSavers_roundTripTypedPayloadsAndNull() {
        val multi = GraphHandoffPayload(
            mode = GraphHandoffMode.TWO_D,
            curves = listOf(
                GraphCurvePayload("sin(x)", GraphIntegralBounds("0", "pi")),
                GraphCurvePayload("x - x^3/6")
            )
        )
        val savedMulti = with(GraphHandoffPayload.Saver) { allowAllSaverScope.save(multi) }
        assertNotNull(savedMulti)
        assertEquals(multi, GraphHandoffPayload.Saver.restore(savedMulti!!))

        val saved3d = with(GraphHandoffPayload.Saver) {
            allowAllSaverScope.save(
                GraphHandoffPayload(GraphHandoffMode.THREE_D, listOf(GraphCurvePayload("x*y")))
            )
        }
        assertEquals(
            GraphHandoffPayload(GraphHandoffMode.THREE_D, listOf(GraphCurvePayload("x*y"))),
            GraphHandoffPayload.Saver.restore(saved3d!!)
        )

        val savedNull = with(GraphHandoffPayload.Saver) { allowAllSaverScope.save(null) }
        assertNull(savedNull)

        val calc = CalculatorHandoffPayload("x^2 - 9")
        val savedCalc = with(CalculatorHandoffPayload.Saver) { allowAllSaverScope.save(calc) }
        assertEquals(calc, CalculatorHandoffPayload.Saver.restore(savedCalc!!))

        val savedCalcNull = with(CalculatorHandoffPayload.Saver) { allowAllSaverScope.save(null) }
        assertNull(CalculatorHandoffPayload.Saver.restore(savedCalcNull!!))
    }
}

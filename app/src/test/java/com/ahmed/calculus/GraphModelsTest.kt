package com.ahmed.calculus.ui.screens.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphModelsTest {

    @Test
    fun parseBoundScalar_parsesScientificNotationAndConstantsAccurately() {
        assertEquals(1e-5, GraphExprHelper.parseBoundScalar("1e-5")!!, 1e-12)
        assertEquals(2000.0, GraphExprHelper.parseBoundScalar("2e3")!!, 1e-9)
        assertEquals(-350.0, GraphExprHelper.parseBoundScalar("-3.5E+2")!!, 1e-9)
        assertEquals(Math.E, GraphExprHelper.parseBoundScalar("e")!!, 1e-12)
        assertEquals(-Math.E, GraphExprHelper.parseBoundScalar("-e")!!, 1e-12)
        assertEquals(Math.E / 2.0, GraphExprHelper.parseBoundScalar("e/2")!!, 1e-12)
        assertEquals(Math.PI / 2.0, GraphExprHelper.parseBoundScalar("pi/2")!!, 1e-12)
        assertEquals(-Math.PI, GraphExprHelper.parseBoundScalar("-pi")!!, 1e-12)
        assertEquals(-Math.PI / 4.0, GraphExprHelper.parseBoundScalar("−π/4")!!, 1e-12)
        assertEquals(5e-6, GraphExprHelper.parseBoundScalar("1e-5/2")!!, 1e-14)
        assertNull(GraphExprHelper.parseBoundScalar("1/0"))
        assertNull(GraphExprHelper.parseBoundScalar("abc"))
        assertNull(GraphExprHelper.parseBoundScalar(""))
    }

    @Test
    fun normalizeAndImplicitHelpers_handleUnicodeAndAdjacentSymbols() {
        assertEquals("a*x + pi", GraphExprHelper.normalizeForRust("ax + π"))
        assertEquals("sin(theta) - 2*x", GraphExprHelper.normalizeForRust("sin(θ) − 2×x"))
        assertTrue(GraphExprHelper.containsVarY("x^2 + y^2 = 9"))
        assertFalse(GraphExprHelper.containsVarY("sin(x) + 1"))
        assertEquals("(x^2 + y^2)-(9)", GraphExprHelper.normalizeImplicitForRust("x^2 + y^2 = 9"))
        assertNull(GraphExprHelper.normalizeImplicitForRust("   "))
    }

    @Test
    fun toCurveSpec_buildsSpecsAcrossGraphModesWithScientificIntegralBounds() {
        val cartEntry = GraphCurveEntry(
            id = "c1",
            exprRaw = "y = x^2",
            latex = "x^2",
            colorArgb = GraphPalette.CurveColors[0],
            showDeriv = true,
            integralEnabled = true,
            integralA = "1e-5",
            integralB = "2e3"
        )
        val cartSpec = GraphExprHelper.toCurveSpec(cartEntry, GraphMode.TWO_D)
        assertNotNull(cartSpec)
        assertEquals("cart", cartSpec!!.mode)
        assertEquals("x^2", cartSpec.expr)
        assertNotNull(cartSpec.integral)
        assertEquals(1e-5, cartSpec.integral!!.a, 1e-12)
        assertEquals(2000.0, cartSpec.integral!!.b, 1e-9)

        val implicitSpec = GraphExprHelper.toCurveSpec(
            cartEntry.copy(exprRaw = "x^2 + y^2 = 4"),
            GraphMode.TWO_D
        )
        assertEquals("implicit", implicitSpec?.mode)

        val polarSpec = GraphExprHelper.toCurveSpec(
            cartEntry.copy(exprRaw = "r = 2*cos(3*theta)"),
            GraphMode.POLAR
        )
        assertEquals("polar", polarSpec?.mode)
        assertEquals("2*cos(3*theta)", polarSpec?.expr)

        val paramSpec = GraphExprHelper.toCurveSpec(
            cartEntry.copy(exprRaw = "cos(t)", exprYRaw = "sin(t)"),
            GraphMode.PARAM
        )
        assertEquals("param", paramSpec?.mode)
        assertEquals("sin(t)", paramSpec?.exprY)
    }

    @Test
    fun extractParametersParseCoeffListFormatAndViewportWork() {
        val params = GraphExprHelper.extractParameters(listOf("a*sin(b*x) + c", "y + k*t"))
        assertEquals(listOf("a", "b", "c", "k"), params)

        assertEquals(listOf(1.0, -2.5, 3.0), GraphExprHelper.parseCoeffList("1, −2.5; 3"))
        assertEquals("0", GraphExprHelper.formatTableValue(1e-14))
        assertEquals("—", GraphExprHelper.formatTableValue(Double.NaN))
        assertEquals("42", GraphExprHelper.formatTableValue(42.0))
        assertEquals("x^2+1", GraphExprHelper.sanitizeIncomingExpr("f(x) = x^2+1"))

        val vp = GraphViewport.Default.panByWorld(2.0, -1.0)
        assertEquals(-6.0, vp.xMin, 1e-9)
        assertEquals(10.0, vp.xMax, 1e-9)
        assertEquals(-7.0, vp.yMin, 1e-9)
        assertEquals(5.0, vp.yMax, 1e-9)

        val zoomed = GraphViewport.Default.zoomCenter(2.0)
        assertEquals(GraphViewport.Default.width / 2.0, zoomed.width, 1e-9)
        assertEquals(GraphViewport.Default.centerX, zoomed.centerX, 1e-9)
    }
}

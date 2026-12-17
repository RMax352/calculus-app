package com.ahmed.calculus.ui.screens.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI

class GraphModelsTest {

    @Test
    fun parseBoundScalar_handlesPiExpressionsFractionsAndNegatives() {
        assertEquals(0.0, GraphExprHelper.parseBoundScalar("0")!!, 1e-12)
        assertEquals(-5.0, GraphExprHelper.parseBoundScalar("-5")!!, 1e-12)
        assertEquals(0.5, GraphExprHelper.parseBoundScalar("0.5")!!, 1e-12)
        assertEquals(2.0 * PI, GraphExprHelper.parseBoundScalar("2*pi")!!, 1e-12)
        assertEquals(4.0 * PI, GraphExprHelper.parseBoundScalar("4*pi")!!, 1e-12)
        assertEquals(6.0 * PI, GraphExprHelper.parseBoundScalar("6*pi")!!, 1e-12)
        assertEquals(4.0 * PI, GraphExprHelper.parseBoundScalar("4π")!!, 1e-12)
        assertEquals(PI / 6.0, GraphExprHelper.parseBoundScalar("pi/6")!!, 1e-12)
        assertEquals(PI / 6.0, GraphExprHelper.parseBoundScalar("π/6")!!, 1e-12)
        assertEquals(PI / 6.0, GraphExprHelper.parseBoundScalar("((pi)/(6))")!!, 1e-12)
        assertEquals(-1.5 * PI, GraphExprHelper.parseBoundScalar("-3*pi/2")!!, 1e-12)
        assertEquals(1e-2, GraphExprHelper.parseBoundScalar("1e-2")!!, 1e-12)
        assertNull(GraphExprHelper.parseBoundScalar(""))
        assertNull(GraphExprHelper.parseBoundScalar("1/0"))
        assertNull(GraphExprHelper.parseBoundScalar("foo"))
    }

    @Test
    fun resolveDomainBounds_rejectsInvertedOrInvalidRanges() {
        val ok = GraphExprHelper.resolveDomainBounds("0", "4*pi")
        assertNotNull(ok)
        assertEquals(0.0, ok!!.first, 1e-12)
        assertEquals(4.0 * PI, ok.second, 1e-12)

        assertNull(GraphExprHelper.resolveDomainBounds("5", "5"))
        assertNull(GraphExprHelper.resolveDomainBounds("5", "-5"))
        assertNull(GraphExprHelper.resolveDomainBounds("", "3"))
    }

    @Test
    fun toCurveSpec_usesCustomRawDomainForPolarAndParametric() {
        val polar = GraphCurveEntry(
            id = "c1",
            exprRaw = "0.3*theta",
            latex = "0.3\\theta",
            colorArgb = 0xFF10B981L,
            tMinRaw = "0",
            tMaxRaw = "6*pi"
        )
        val polarSpec = GraphExprHelper.toCurveSpec(polar, GraphMode.POLAR)
        assertNotNull(polarSpec)
        assertEquals(0.0, polarSpec!!.tMin!!, 1e-12)
        assertEquals(6.0 * PI, polarSpec.tMax!!, 1e-12)

        val param = GraphCurveEntry(
            id = "c2",
            exprRaw = "cos(t)",
            exprYRaw = "sin(t)",
            latex = "\\cos(t)",
            colorArgb = 0xFF3B82F6L,
            tMinRaw = "-pi",
            tMaxRaw = "4*pi"
        )
        val paramSpec = GraphExprHelper.toCurveSpec(param, GraphMode.PARAM)
        assertNotNull(paramSpec)
        assertEquals(-PI, paramSpec!!.tMin!!, 1e-12)
        assertEquals(4.0 * PI, paramSpec.tMax!!, 1e-12)
    }

    @Test
    fun normalize3dAxis_scalesSymmetricAndAsymmetricDomainsToUnitCube() {
        assertEquals(-1.0f, GraphExprHelper.normalize3dAxis(-3.0, -3.0, 3.0), 1e-6f)
        assertEquals(0.0f, GraphExprHelper.normalize3dAxis(0.0, -3.0, 3.0), 1e-6f)
        assertEquals(1.0f, GraphExprHelper.normalize3dAxis(3.0, -3.0, 3.0), 1e-6f)

        assertEquals(-1.0f, GraphExprHelper.normalize3dAxis(-5.0, -5.0, 5.0), 1e-6f)
        assertEquals(1.0f, GraphExprHelper.normalize3dAxis(5.0, -5.0, 5.0), 1e-6f)

        assertEquals(-1.0f, GraphExprHelper.normalize3dAxis(0.0, 0.0, 10.0), 1e-6f)
        assertEquals(0.0f, GraphExprHelper.normalize3dAxis(5.0, 0.0, 10.0), 1e-6f)
        assertEquals(1.0f, GraphExprHelper.normalize3dAxis(10.0, 0.0, 10.0), 1e-6f)
    }

    @Test
    fun applyInlineNumericKey_editsValuesWithoutSystemKeyboard() {
        var s = "0"
        s = applyInlineNumericKey(s, InlineNumericKey.Digit('4'))
        s = applyInlineNumericKey(s, InlineNumericKey.Pi)
        assertEquals("4π", s)
        assertEquals(4.0 * PI, GraphExprHelper.parseBoundScalar(s)!!, 1e-12)

        s = applyInlineNumericKey(s, InlineNumericKey.Slash)
        s = applyInlineNumericKey(s, InlineNumericKey.Digit('3'))
        assertEquals("4π/3", s)
        assertEquals(4.0 * PI / 3.0, GraphExprHelper.parseBoundScalar(s)!!, 1e-12)

        s = applyInlineNumericKey("2*pi", InlineNumericKey.Backspace)
        assertEquals("2*", s)
    }
}

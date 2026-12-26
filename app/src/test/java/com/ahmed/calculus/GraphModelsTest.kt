package com.ahmed.calculus.ui.screens.graph

import com.ahmed.calculus.core.expr.MathFunctionRegistry
import com.ahmed.calculus.core.handoff.HandoffSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertTrue(GraphExprHelper.containsVarY("xy"))
        assertFalse(GraphExprHelper.containsVarY("sin(x) + 1"))
        assertEquals("(x^2 + y^2)-(9)", GraphExprHelper.normalizeImplicitForRust("x^2 + y^2 = 9"))
        assertNull(GraphExprHelper.normalizeImplicitForRust("   "))
    }

    @Test
    fun normalizeForRust_matchesHandoffUnicodeDashesAndPreservesAllRegistryFunctions() {
        val enDashExpr = "x^2 \u2013 2*x + 1"
        val emDashExpr = "sin(theta) \u2014 cos(x)"
        assertEquals(HandoffSanitizer.normalizeUnicodeMath(enDashExpr), GraphExprHelper.normalizeForRust(enDashExpr))
        assertEquals("x^2 - 2*x + 1", GraphExprHelper.normalizeForRust(enDashExpr))
        assertEquals(HandoffSanitizer.normalizeUnicodeMath(emDashExpr), GraphExprHelper.normalizeForRust(emDashExpr))
        assertEquals("sin(theta) - cos(x)", GraphExprHelper.normalizeForRust(emDashExpr))

        assertEquals(38, MathFunctionRegistry.KNOWN_FUNCS.size)
        for (fn in MathFunctionRegistry.KNOWN_FUNCS) {
            val expr = if (fn in setOf("atan2", "min", "max", "mod")) "$fn(x, 2)" else "$fn(x)"
            assertEquals(expr, GraphExprHelper.normalizeForRust(expr))
        }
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

    @Test
    fun twoDClassificationAndPrefix_matchToCurveSpecForExplicitAndImplicitInputs() {
        // Explicit Cartesian forms
        assertTrue(GraphExprHelper.isExplicitTwoDCurve("sin(x)"))
        assertEquals("sin(x)", GraphExprHelper.extractExplicitTwoDBody("sin(x)"))
        assertEquals("f_1(x) =", GraphExprHelper.twoDCurvePrefixLatex("sin(x)", 0))

        assertTrue(GraphExprHelper.isExplicitTwoDCurve("y = sin(x)"))
        assertEquals("sin(x)", GraphExprHelper.extractExplicitTwoDBody("y = sin(x)"))
        assertEquals("", GraphExprHelper.twoDCurvePrefixLatex("y = sin(x)", 0))

        assertTrue(GraphExprHelper.isExplicitTwoDCurve("f(x) = x^2"))
        assertEquals("x^2", GraphExprHelper.extractExplicitTwoDBody("f(x) = x^2"))
        assertEquals("", GraphExprHelper.twoDCurvePrefixLatex("f(x) = x^2", 1))

        val fxEntry = GraphCurveEntry(
            id = "c1",
            exprRaw = "f(x) = x^2",
            latex = "f(x) = x^2",
            colorArgb = GraphPalette.CurveColors[0]
        )
        assertEquals("cart", GraphExprHelper.toCurveSpec(fxEntry, GraphMode.TWO_D)?.mode)

        // Implicit forms
        assertFalse(GraphExprHelper.isExplicitTwoDCurve("x^2 + y^2 = 9"))
        assertNull(GraphExprHelper.extractExplicitTwoDBody("x^2 + y^2 = 9"))
        assertEquals("", GraphExprHelper.twoDCurvePrefixLatex("x^2 + y^2 = 9", 0))
        assertEquals(
            "implicit",
            GraphExprHelper.toCurveSpec(fxEntry.copy(exprRaw = "x^2 + y^2 = 9"), GraphMode.TWO_D)?.mode
        )

        assertFalse(GraphExprHelper.isExplicitTwoDCurve("y = x + y"))
        assertNull(GraphExprHelper.extractExplicitTwoDBody("y = x + y"))
        assertEquals(
            "implicit",
            GraphExprHelper.toCurveSpec(fxEntry.copy(exprRaw = "y = x + y"), GraphMode.TWO_D)?.mode
        )

        assertFalse(GraphExprHelper.isExplicitTwoDCurve("x^2 + y^2 - 9"))
        assertFalse(GraphExprHelper.isExplicitTwoDCurve("y = "))
        assertFalse(GraphExprHelper.isExplicitTwoDCurve("   "))
    }

    @Test
    fun formatBoundLatex_convertsPiAndUnicodePiWithoutDoubleBackslash() {
        assertEquals("π", GraphExprHelper.formatBoundDisplay("pi", "b"))
        assertEquals("π", GraphExprHelper.formatBoundDisplay("π", "b"))
        assertEquals("2π", GraphExprHelper.formatBoundDisplay("2*pi", "b"))
        assertEquals("-π/2", GraphExprHelper.formatBoundDisplay("-pi/2", "a"))

        val fromUnicodePi = GraphExprHelper.formatBoundLatex("π", "b")
        val fromAsciiPi = GraphExprHelper.formatBoundLatex("pi", "b")
        val fromMultiplePi = GraphExprHelper.formatBoundLatex("2*pi", "b")
        val fromNegFractionPi = GraphExprHelper.formatBoundLatex("-π/2", "a")
        val fromPreEscaped = GraphExprHelper.formatBoundLatex("\\pi", "b")

        assertEquals("\\pi", fromUnicodePi)
        assertEquals("\\pi", fromAsciiPi)
        assertEquals("2\\pi", fromMultiplePi)
        assertEquals("-\\pi/2", fromNegFractionPi)
        assertEquals("\\pi", fromPreEscaped)

        listOf(fromUnicodePi, fromAsciiPi, fromMultiplePi, fromNegFractionPi, fromPreEscaped).forEach { tex ->
            assertFalse("Unexpected double backslash in $tex", tex.contains("\\\\pi"))
        }
    }

    @Test
    fun parseCoeffListStrict_andTransferFunctionLatex_validateStrictly() {
        val valid = GraphExprHelper.parseCoeffListStrict("1, 2, 1", requireNonZero = true)
        assertEquals(CoeffListValidation.Valid(listOf(1.0, 2.0, 1.0)), valid)

        assertEquals(
            CoeffListValidation.Invalid(CoeffListError.EMPTY),
            GraphExprHelper.parseCoeffListStrict("   ")
        )
        assertEquals(
            CoeffListValidation.Invalid(CoeffListError.INVALID_TOKEN, "s^2"),
            GraphExprHelper.parseCoeffListStrict("s^2 + s + 1")
        )
        assertEquals(
            emptyList<Double>(),
            GraphExprHelper.parseCoeffList("s^2 + s + 1")
        )
        assertEquals(
            CoeffListValidation.Invalid(CoeffListError.NON_FINITE, "1e400"),
            GraphExprHelper.parseCoeffListStrict("1, 1e400")
        )
        assertEquals(
            CoeffListValidation.Invalid(CoeffListError.NON_FINITE, "NaN"),
            GraphExprHelper.parseCoeffListStrict("NaN")
        )
        assertEquals(
            CoeffListValidation.Invalid(CoeffListError.ALL_ZERO),
            GraphExprHelper.parseCoeffListStrict("0, 0", requireNonZero = true)
        )
        // Numerator may be zero when requireNonZero = false
        assertEquals(
            CoeffListValidation.Valid(listOf(0.0)),
            GraphExprHelper.parseCoeffListStrict("0", requireNonZero = false)
        )

        assertEquals(
            "H(s) = \\frac{1}{s^{2} + 2s + 1}",
            GraphExprHelper.formatTransferFunctionLatex("1", "1, 2, 1")
        )
        assertEquals(
            "H(s) = \\frac{2s - 3}{s^{2} + 1}",
            GraphExprHelper.formatTransferFunctionLatex("2, -3", "1, 0, 1")
        )
        assertNull(GraphExprHelper.formatTransferFunctionLatex("1", "s^2 + 1"))
        assertNull(GraphExprHelper.formatTransferFunctionLatex("1", "0, 0"))
        assertNull(GraphExprHelper.formatTransferFunctionLatex("", "1, 1"))
    }
}

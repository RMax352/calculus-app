package com.ahmed.calculus.core.expr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExprBufferTest {

    @Test
    fun multiplyTwoByThree_producesAsteriskNeverCot() {
        val buf = ExprBuffer()
        buf.insertDigit('2')
        buf.insertOperator(OpKind.MUL)
        buf.insertDigit('3')

        val rust = buf.toRustExpr()
        assertEquals("2*3", rust)
        assertFalse(rust!!.contains("cot"))
        assertEquals("2*3", buf.toSympyCmd())

        val texNoCursor = buf.toLatex(showCursor = false)
        assertEquals("2\\times 3", texNoCursor)
    }

    @Test
    fun toLatex_usesFgcolorForCursorAndNeverColor() {
        val buf = ExprBuffer()
        buf.insertDigit('2')
        buf.insertOperator(OpKind.ADD)
        buf.insertDigit('3')

        val tex = buf.toLatex(showCursor = true)
        assertTrue("Expected \\fgcolor{#FFA451}{\\vert} in $tex", tex.contains("\\fgcolor{#FFA451}{\\vert}"))
        assertFalse("Must never emit \\color for jlatexmath 0.2.0", tex.contains("\\color"))
    }

    @Test
    fun fractionNavigationAndConverters() {
        val buf = ExprBuffer()
        buf.insertFraction()
        buf.insertDigit('1')
        assertTrue(buf.moveDown())
        buf.insertDigit('2')

        assertEquals("\\frac{1}{2}", buf.toLatex(showCursor = false))
        assertEquals("((1)/(2))", buf.toRustExpr())
        assertEquals("((1)/(2))", buf.toSympyCmd())

        assertTrue(buf.moveUp())
        buf.insertOperator(OpKind.ADD)
        buf.insertDigit('3')
        assertEquals("\\frac{1+3}{2}", buf.toLatex(showCursor = false))
        assertEquals("((1+3)/(2))", buf.toRustExpr())
    }

    @Test
    fun powerAbsorbsPrecedingOperandAndNavigates() {
        val buf = ExprBuffer()
        buf.insertVar("x")
        buf.insertPower()
        buf.insertDigit('2')
        buf.insertOperator(OpKind.ADD)
        buf.insertDigit('1')

        assertEquals("{x}^{2+1}", buf.toLatex(showCursor = false))
        assertEquals("x^(2+1)", buf.toRustExpr())
        assertEquals("x^(2+1)", buf.toSympyCmd())

        assertTrue(buf.moveDown())
        assertTrue(buf.moveLeft())
        buf.insertDigit('3')
        assertEquals("3x^(2+1)", buf.toRustExpr())
    }

    @Test
    fun sqrtAndFuncConverters() {
        val buf = ExprBuffer()
        buf.insertFunction("sin")
        buf.insertVar("x")
        assertTrue(buf.moveRight())
        buf.insertOperator(OpKind.ADD)
        buf.insertSqrt(withIndex = false)
        buf.insertDigit('9')

        assertEquals("\\sin\\left(x\\right)+\\sqrt{9}", buf.toLatex(showCursor = false))
        assertEquals("sin(x)+sqrt(9)", buf.toRustExpr())
        assertEquals("sin(x)+sqrt(9)", buf.toSympyCmd())

        val rootBuf = ExprBuffer()
        rootBuf.insertSqrt(withIndex = true)
        rootBuf.insertDigit('3')
        assertTrue(rootBuf.moveRight())
        rootBuf.insertDigit('8')
        assertEquals("\\sqrt[3]{8}", rootBuf.toLatex(showCursor = false))
        assertEquals("(8^(1/3))", rootBuf.toRustExpr())
        assertEquals("root(8,3)", rootBuf.toSympyCmd())
    }

    @Test
    fun calculusNodes_emitSympyCmdAndNullRustExpr() {
        val deriv = ExprBuffer()
        deriv.insertDeriv("x")
        deriv.insertVar("x")
        deriv.insertPower()
        deriv.insertDigit('3')
        deriv.moveRight()
        deriv.insertOperator(OpKind.MUL)
        deriv.insertFunction("sin")
        deriv.insertVar("x")
        assertNull(deriv.toRustExpr())
        assertEquals("d/dx (x^3*sin(x))", deriv.toSympyCmd())
        assertTrue(deriv.toLatex(showCursor = false).startsWith("\\frac{d}{dx}\\left("))

        val indefInt = ExprBuffer()
        indefInt.insertIntegral(definite = false, variable = "x")
        indefInt.insertVar("x")
        indefInt.insertPower()
        indefInt.insertDigit('2')
        assertNull(indefInt.toRustExpr())
        assertEquals("integral x^2 dx", indefInt.toSympyCmd())
        assertTrue(indefInt.toLatex(showCursor = false).contains("\\int"))

        val defInt = ExprBuffer()
        defInt.insertIntegral(definite = true, variable = "x")
        defInt.insertDigit('0')
        assertTrue(defInt.moveUp())
        defInt.insertConst(ConstKind.PI)
        assertTrue(defInt.moveRight())
        defInt.insertFunction("sin")
        defInt.insertVar("x")
        assertNull(defInt.toRustExpr())
        assertEquals("integral from 0 to pi of sin(x) dx", defInt.toSympyCmd())
        assertTrue(defInt.toLatex(showCursor = false).contains("\\int_{0}^{\\pi }"))

        val lim = ExprBuffer()
        lim.insertLimit("x")
        lim.insertDigit('0')
        assertTrue(lim.moveRight())
        lim.insertFraction()
        lim.insertFunction("sin")
        lim.insertVar("x")
        lim.moveDown()
        lim.insertVar("x")
        assertNull(lim.toRustExpr())
        assertEquals("lim x->0 ((sin(x))/(x))", lim.toSympyCmd())
        assertTrue(lim.toLatex(showCursor = false).contains("\\lim_{x \\to 0}"))

        val sum = ExprBuffer()
        sum.insertSum("n")
        sum.insertDigit('1')
        assertTrue(sum.moveUp())
        sum.insertConst(ConstKind.INF)
        assertTrue(sum.moveRight())
        sum.insertFraction()
        sum.insertDigit('1')
        sum.moveDown()
        sum.insertVar("n")
        sum.insertPower()
        sum.insertDigit('2')
        assertNull(sum.toRustExpr())
        assertEquals("sum n from 1 to oo of ((1)/(n^2))", sum.toSympyCmd())
        assertTrue(sum.toLatex(showCursor = false).contains("\\sum_{n=1}^{\\infty }"))
    }

    @Test
    fun structuralBackspaceAndClear() {
        val buf = ExprBuffer()
        buf.insertFunction("sin")
        buf.insertVar("x")
        // Move to start of arg and backspace: should unwrap Func("sin", [x]) -> x
        assertTrue(buf.moveLeft())
        assertTrue(buf.backspace())
        assertEquals("x", buf.toRustExpr())

        // Backspace empty structural node deletes atomically
        buf.clear()
        assertTrue(buf.isEmpty())
        assertNull(buf.toRustExpr())

        buf.insertFraction()
        assertTrue(buf.moveRight()) // into den
        assertTrue(buf.moveRight()) // exit frac
        assertTrue(buf.backspace()) // empty frac removed atomically
        assertTrue(buf.isEmpty())

        // Unwrap empty exponent Pow
        buf.insertDigit('5')
        buf.insertPower()
        assertTrue(buf.backspace())
        assertEquals("5", buf.toRustExpr())
    }

    @Test
    fun cursorLeftRightWalksNestedStructures() {
        val buf = ExprBuffer()
        buf.insertFunction("cos")
        buf.insertFraction()
        buf.insertVar("x")
        buf.moveDown()
        buf.insertDigit('2')

        // Currently at end of den ("2|"). Move right -> exits Frac -> exits Func -> end of root.
        assertTrue(buf.moveRight())
        assertTrue(buf.moveRight())
        assertFalse(buf.moveRight())

        // Walk back left to root start
        var steps = 0
        while (buf.moveLeft()) {
            steps++
        }
        assertTrue(steps >= 4)
        buf.insertDigit('3')
        assertEquals("3cos(((x)/(2)))", buf.toRustExpr())
    }

    @Test
    fun setExpressionRoundTripsStandardAndCalculusInputs() {
        val buf = ExprBuffer()
        buf.setExpression("2×3+sin(pi*x)")
        assertEquals("2*3+sin(pi*x)", buf.toRustExpr())

        buf.setExpression("d/dx (x^3*sin(x))")
        assertEquals("d/dx (x^3*sin(x))", buf.toSympyCmd())
        assertNull(buf.toRustExpr())

        buf.setExpression("integral from 0 to pi of sin(x) dx")
        assertEquals("integral from 0 to pi of sin(x) dx", buf.toSympyCmd())

        buf.setExpression("lim x->0 sin(x)/x")
        assertEquals("lim x->0 sin(x)/x", buf.toSympyCmd())

        buf.setExpression("sum n from 1 to oo of 1/n^2")
        assertEquals("sum n from 1 to oo of 1/n^2", buf.toSympyCmd())
    }

    @Test
    fun nonScalarNodesReturnNullFromToRustExpr() {
        val eqBuf = ExprBuffer()
        eqBuf.insertVar("x")
        eqBuf.insertOperator(OpKind.EQ)
        eqBuf.insertDigit('2')
        assertNull(eqBuf.toRustExpr())

        val infBuf = ExprBuffer()
        infBuf.insertConst(ConstKind.INF)
        assertNull(infBuf.toRustExpr())

        val incompleteFrac = ExprBuffer()
        incompleteFrac.insertFraction()
        incompleteFrac.insertDigit('1')
        assertNull(incompleteFrac.toRustExpr())

        val pctBuf = ExprBuffer()
        pctBuf.insertDigit('5')
        pctBuf.insertDigit('0')
        pctBuf.insertOperator(OpKind.PERCENT)
        assertNotNull(pctBuf.toRustExpr())
        assertEquals("50%", pctBuf.toRustExpr())
    }

    @Test
    fun odePrimeRoundTripsInSympyAndLatexAndReturnsNullForRust() {
        val buf = ExprBuffer()
        buf.setExpression("y'+y=0")
        assertEquals("y'+y=0", buf.toSympyCmd())
        assertTrue(buf.toLatex(showCursor = false).contains("'"))
        assertNull(buf.toRustExpr())

        val secondOrder = ExprBuffer()
        secondOrder.insertVar("y")
        secondOrder.insertOperator(OpKind.PRIME)
        secondOrder.insertOperator(OpKind.PRIME)
        secondOrder.insertOperator(OpKind.ADD)
        secondOrder.insertDigit('4')
        secondOrder.insertOperator(OpKind.MUL)
        secondOrder.insertVar("y")
        secondOrder.insertOperator(OpKind.EQ)
        secondOrder.insertDigit('0')
        assertEquals("y''+4*y=0", secondOrder.toSympyCmd())
        assertTrue(secondOrder.toLatex(showCursor = false).contains("y''"))
        assertNull(secondOrder.toRustExpr())
    }

    @Test
    fun nestedCalculusNodes_emitEngineCompatibleFunctionCalls() {
        val derivSum = ExprBuffer()
        derivSum.insertVar("x")
        derivSum.insertOperator(OpKind.ADD)
        derivSum.insertDeriv("x")
        derivSum.insertVar("x")
        derivSum.insertPower()
        derivSum.insertDigit('2')
        assertNull(derivSum.toRustExpr())
        assertEquals("x+diff(x^2,x)", derivSum.toSympyCmd())

        val scaledIndefInt = ExprBuffer()
        scaledIndefInt.insertDigit('2')
        scaledIndefInt.insertOperator(OpKind.MUL)
        scaledIndefInt.insertIntegral(definite = false, variable = "x")
        scaledIndefInt.insertVar("x")
        scaledIndefInt.insertPower()
        scaledIndefInt.insertDigit('2')
        assertNull(scaledIndefInt.toRustExpr())
        assertEquals("2*integral(x^2,x)", scaledIndefInt.toSympyCmd())

        val shiftedDefInt = ExprBuffer()
        shiftedDefInt.insertDigit('1')
        shiftedDefInt.insertOperator(OpKind.ADD)
        shiftedDefInt.insertIntegral(definite = true, variable = "x")
        shiftedDefInt.insertDigit('0')
        assertTrue(shiftedDefInt.moveUp())
        shiftedDefInt.insertDigit('1')
        assertTrue(shiftedDefInt.moveRight())
        shiftedDefInt.insertVar("x")
        shiftedDefInt.insertPower()
        shiftedDefInt.insertDigit('2')
        assertNull(shiftedDefInt.toRustExpr())
        assertEquals("1+integral(x^2,(x,0,1))", shiftedDefInt.toSympyCmd())

        val shiftedLim = ExprBuffer()
        shiftedLim.insertDigit('1')
        shiftedLim.insertOperator(OpKind.ADD)
        shiftedLim.insertLimit("x")
        shiftedLim.insertDigit('0')
        assertTrue(shiftedLim.moveRight())
        shiftedLim.insertFraction()
        shiftedLim.insertFunction("sin")
        shiftedLim.insertVar("x")
        shiftedLim.moveDown()
        shiftedLim.insertVar("x")
        assertNull(shiftedLim.toRustExpr())
        assertEquals("1+limit(((sin(x))/(x)),x,0)", shiftedLim.toSympyCmd())

        val shiftedSum = ExprBuffer()
        shiftedSum.insertDigit('1')
        shiftedSum.insertOperator(OpKind.ADD)
        shiftedSum.insertSum("n")
        shiftedSum.insertDigit('1')
        assertTrue(shiftedSum.moveUp())
        shiftedSum.insertConst(ConstKind.INF)
        assertTrue(shiftedSum.moveRight())
        shiftedSum.insertFraction()
        shiftedSum.insertDigit('1')
        shiftedSum.moveDown()
        shiftedSum.insertVar("n")
        shiftedSum.insertPower()
        shiftedSum.insertDigit('2')
        assertNull(shiftedSum.toRustExpr())
        assertEquals("1+sum(((1)/(n^2)),n,1,oo)", shiftedSum.toSympyCmd())
    }
}

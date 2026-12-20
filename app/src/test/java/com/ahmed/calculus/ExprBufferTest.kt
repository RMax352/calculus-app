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
    fun piEAndRhoTokens_stayDeterministicAcrossLatexRustAndSympy() {
        val piBuf = ExprBuffer()
        piBuf.insertToken(MathKeyToken.Constant(ConstKind.PI))
        assertEquals(listOf(MathNode.Const(ConstKind.PI)), piBuf.root.nodes)
        assertEquals("\\pi ", piBuf.toLatex(showCursor = false))
        assertEquals("pi", piBuf.toRustExpr())
        assertEquals("pi", piBuf.toSympyCmd())

        val eBuf = ExprBuffer()
        eBuf.insertToken(MathKeyToken.Constant(ConstKind.E))
        assertEquals(listOf(MathNode.Const(ConstKind.E)), eBuf.root.nodes)
        assertEquals("e", eBuf.toLatex(showCursor = false))
        assertEquals("e", eBuf.toRustExpr())
        assertEquals("e", eBuf.toSympyCmd())

        val rhoBuf = ExprBuffer()
        rhoBuf.insertToken(MathKeyToken.Variable("rho"))
        assertEquals(listOf(MathNode.Var("rho")), rhoBuf.root.nodes)
        assertEquals("\\rho ", rhoBuf.toLatex(showCursor = false))
        assertEquals("rho", rhoBuf.toRustExpr())
        assertEquals("rho", rhoBuf.toSympyCmd())

        val parsedRho = ExprBuffer()
        parsedRho.setExpression("rho^2*sin(phi)")
        assertEquals(listOf(MathNode.Var("rho")), (parsedRho.root.nodes[0] as MathNode.Pow).base.nodes)
        assertEquals("{\\rho }^{2}\\times \\sin\\left(\\phi \\right)", parsedRho.toLatex(showCursor = false))
        assertEquals("rho^2*sin(phi)", parsedRho.toRustExpr())
        assertEquals("rho^2*sin(phi)", parsedRho.toSympyCmd())
    }

    @Test
    fun backspaceUnwrapPreservesNestedSlotsForFuncPowFracAndCommand() {
        // 1. Unwrap Func("sin", [Frac(x, 2)]) at start of arg -> promoted Frac slots stay registered
        val funcBuf = ExprBuffer()
        funcBuf.insertFunction("sin")
        funcBuf.insertFraction()
        funcBuf.insertVar("x")
        funcBuf.moveDown()
        funcBuf.insertDigit('2')
        // Navigate to index 0 of sin's arg slot:
        // end of den -> start of den -> end of num -> start of num -> start of arg
        assertTrue(funcBuf.moveLeft()) // before '2'
        assertTrue(funcBuf.moveLeft()) // after 'x'
        assertTrue(funcBuf.moveLeft()) // before 'x'
        assertTrue(funcBuf.moveLeft()) // index 0 of sin.arg (before Frac)
        assertTrue(funcBuf.backspace()) // unwrap sin, promoting Frac(x, 2)
        assertEquals("((x)/(2))", funcBuf.toRustExpr())
        // Enter promoted Frac's numerator and edit it; must NOT fall back to root
        assertTrue(funcBuf.moveRight())
        funcBuf.insertDigit('3')
        assertEquals("((3x)/(2))", funcBuf.toRustExpr())
        assertEquals("\\frac{3x}{2}", funcBuf.toLatex(showCursor = false))

        // 2. Unwrap Pow(base=[Frac(x, 2)], exp=[]) from inside empty exp -> promoted Frac stays editable
        val powInsideBuf = ExprBuffer()
        powInsideBuf.insertFraction()
        powInsideBuf.insertVar("x")
        powInsideBuf.moveDown()
        powInsideBuf.insertDigit('2')
        assertTrue(powInsideBuf.moveRight()) // exit Frac to root after Frac
        powInsideBuf.insertPower() // absorbs Frac into base, cursor in empty exp
        assertTrue(powInsideBuf.backspace()) // unwrap Pow from inside empty exp
        assertEquals("((x)/(2))", powInsideBuf.toRustExpr())
        // Cursor is right after promoted Frac; moveLeft enters den at end
        assertTrue(powInsideBuf.moveLeft())
        powInsideBuf.insertDigit('5')
        assertEquals("((x)/(25))", powInsideBuf.toRustExpr())

        // 3. Unwrap Pow(base=[Frac(x, 2)], exp=[]) from outside after Pow -> promoted Frac stays editable
        val powOutsideBuf = ExprBuffer()
        powOutsideBuf.insertFraction()
        powOutsideBuf.insertVar("x")
        powOutsideBuf.moveDown()
        powOutsideBuf.insertDigit('2')
        assertTrue(powOutsideBuf.moveRight()) // exit Frac
        powOutsideBuf.insertPower() // cursor in empty exp
        assertTrue(powOutsideBuf.moveRight()) // exit Pow to root after Pow
        assertTrue(powOutsideBuf.backspace()) // unwrap Pow from outside
        assertEquals("((x)/(2))", powOutsideBuf.toRustExpr())
        assertTrue(powOutsideBuf.moveLeft()) // enter promoted Frac's den
        powOutsideBuf.insertDigit('9')
        assertEquals("((x)/(29))", powOutsideBuf.toRustExpr())

        // 4. Unwrap Frac(num=[], den=[Func("sin", [x])]) at index 0 of empty num -> promoted Func stays editable
        val fracBuf = ExprBuffer()
        fracBuf.insertFraction()
        assertTrue(fracBuf.moveDown()) // into den
        fracBuf.insertFunction("sin")
        fracBuf.insertVar("x")
        assertTrue(fracBuf.moveUp()) // move to empty num at index 0
        assertTrue(fracBuf.backspace()) // unwrap Frac, promoting sin(x)
        assertEquals("sin(x)", fracBuf.toRustExpr())
        assertTrue(fracBuf.moveRight()) // enter promoted sin's arg
        fracBuf.insertDigit('2')
        assertEquals("sin(2x)", fracBuf.toRustExpr())

        // 5. Unwrap Command("factor", [Pow(x, 2) - 9]) at index 0 of body -> promoted Pow stays editable
        val cmdBuf = ExprBuffer()
        cmdBuf.setExpression("factor x^2-9")
        while (cmdBuf.moveLeft()) {
            if (cmdBuf.cursor.slotId != cmdBuf.root.id && cmdBuf.cursor.index == 0 &&
                cmdBuf.root.nodes.firstOrNull() is MathNode.Command &&
                cmdBuf.cursor.slotId == (cmdBuf.root.nodes[0] as MathNode.Command).body.id
            ) {
                break
            }
        }
        assertTrue(cmdBuf.backspace()) // unwrap Command("factor")
        assertEquals("x^2-9", cmdBuf.toRustExpr())
        assertTrue(cmdBuf.moveRight()) // enter promoted Pow.base
        cmdBuf.insertDigit('4')
        assertEquals("4x^2-9", cmdBuf.toRustExpr())
        assertEquals("{4x}^{2}-9", cmdBuf.toLatex(showCursor = false))
    }

    @Test
    fun setExpressionRoundTripsBuiltInCommandsAndMatrixBrackets() {
        val buf = ExprBuffer()

        buf.setExpression("factor x^2-9")
        assertEquals("factor x^2-9", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
        assertEquals("\\operatorname{factor}\\,{x}^{2}-9", buf.toLatex(showCursor = false))

        buf.setExpression("expand (x+1)^4")
        assertEquals("expand ((x+1))^4", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
        assertTrue(buf.toLatex(showCursor = false).startsWith("\\operatorname{expand}\\,"))

        buf.setExpression("laplace e^(3*t)")
        assertEquals("laplace e^(3*t)", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
        assertEquals("\\operatorname{laplace}\\,{e}^{3\\times t}", buf.toLatex(showCursor = false))

        buf.setExpression("laplace sin(2*t)")
        assertEquals("laplace sin(2*t)", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
        assertEquals("\\operatorname{laplace}\\,\\sin\\left(2\\times t\\right)", buf.toLatex(showCursor = false))

        buf.setExpression("det [[2,1],[3,4]]")
        assertEquals("det [[2,1],[3,4]]", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
        assertEquals("\\operatorname{det}\\,[[2, 1], [3, 4]]", buf.toLatex(showCursor = false))

        buf.setExpression("[[2,1],[1,2]]")
        assertEquals("[[2,1],[1,2]]", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
        assertEquals("[[2, 1], [1, 2]]", buf.toLatex(showCursor = false))

        // Additional symbolic command prefixes
        buf.setExpression("ilaplace 1/(s-1)")
        assertEquals("ilaplace 1/(s-1)", buf.toSympyCmd())
        assertNull(buf.toRustExpr())

        buf.setExpression("inv [[1,2],[3,4]]")
        assertEquals("inv [[1,2],[3,4]]", buf.toSympyCmd())
        assertNull(buf.toRustExpr())

        buf.setExpression("simplify (x^2-1)/(x-1)")
        assertEquals("simplify (x^2-1)/(x-1)", buf.toSympyCmd())
        assertNull(buf.toRustExpr())

        buf.setExpression("solve x^2-4=0")
        assertEquals("solve x^2-4=0", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
    }

    @Test
    fun negatedParenthesizedAndFunctionExponentsParseIntoSinglePow() {
        val buf = ExprBuffer()

        buf.setExpression("e^-(x+1)")
        assertEquals(1, buf.root.nodes.size)
        assertTrue(buf.root.nodes[0] is MathNode.Pow)
        assertEquals("{e}^{-(x+1)}", buf.toLatex(showCursor = false))
        assertEquals("e^(-(x+1))", buf.toRustExpr())
        assertEquals("e^(-(x+1))", buf.toSympyCmd())

        buf.setExpression("e^-(x+1)+2")
        assertEquals("e^(-(x+1))+2", buf.toRustExpr())
        assertEquals("e^(-(x+1))+2", buf.toSympyCmd())
        assertEquals("{e}^{-(x+1)}+2", buf.toLatex(showCursor = false))

        buf.setExpression("e^-sin(x)")
        assertEquals(1, buf.root.nodes.size)
        assertTrue(buf.root.nodes[0] is MathNode.Pow)
        assertEquals("{e}^{-\\sin\\left(x\\right)}", buf.toLatex(showCursor = false))
        assertEquals("e^(-sin(x))", buf.toRustExpr())
        assertEquals("e^(-sin(x))", buf.toSympyCmd())

        // Unclosed paren after ^-( must consume to end without throwing
        buf.setExpression("e^-(x+1")
        assertEquals(1, buf.root.nodes.size)
        assertTrue(buf.root.nodes[0] is MathNode.Pow)
        assertEquals("e^(-(x+1)", buf.toSympyCmd())
    }

    @Test
    fun extractPrecedingOperandRejectsCommandAndUnmatchedBrackets() {
        val cmdBuf = ExprBuffer()
        cmdBuf.setExpression("factor x^2-9")
        cmdBuf.insertPower()
        // Command must not be absorbed into Pow.base; root has [Command, Pow]
        assertEquals(2, cmdBuf.root.nodes.size)
        assertTrue(cmdBuf.root.nodes[0] is MathNode.Command)
        val cmdPow = cmdBuf.root.nodes[1] as MathNode.Pow
        assertTrue(cmdPow.base.isEmpty())

        val openBracketBuf = ExprBuffer()
        openBracketBuf.setExpression("[")
        openBracketBuf.insertPower()
        assertEquals(2, openBracketBuf.root.nodes.size)
        assertTrue((openBracketBuf.root.nodes[1] as MathNode.Pow).base.isEmpty())

        val unmatchedCloseBuf = ExprBuffer()
        unmatchedCloseBuf.setExpression("1]")
        unmatchedCloseBuf.insertPower()
        assertEquals(3, unmatchedCloseBuf.root.nodes.size)
        assertTrue((unmatchedCloseBuf.root.nodes[2] as MathNode.Pow).base.isEmpty())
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

    @Test
    fun ansConstEmitsAnsInToRustExprWhileInfRemainsNull() {
        val buf = ExprBuffer()
        buf.insertConst(ConstKind.ANS)
        buf.insertOperator(OpKind.ADD)
        buf.insertDigit('5')
        assertEquals("ans+5", buf.toRustExpr())
        assertEquals("Ans+5", buf.toSympyCmd())

        val implicitMul = ExprBuffer()
        implicitMul.insertDigit('2')
        implicitMul.insertConst(ConstKind.ANS)
        assertEquals("2ans", implicitMul.toRustExpr())

        val parsed = ExprBuffer()
        parsed.setExpression("sin(Ans)+1")
        assertEquals("sin(ans)+1", parsed.toRustExpr())

        val infBuf = ExprBuffer()
        infBuf.insertConst(ConstKind.INF)
        assertNull(infBuf.toRustExpr())
    }
}

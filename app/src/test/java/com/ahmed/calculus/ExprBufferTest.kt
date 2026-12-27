package com.ahmed.calculus.core.expr

import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.ui.screens.graph.GraphExprHelper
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
        assertEquals("lim x->0 ((sin(x))/(x))", buf.toSympyCmd())

        buf.setExpression("sum n from 1 to oo of 1/n^2")
        assertEquals("sum n from 1 to oo of ((1)/(n^2))", buf.toSympyCmd())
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
        assertEquals("expand (x+1)^4", buf.toSympyCmd())
        assertNull(buf.toRustExpr())
        assertEquals("\\operatorname{expand}\\,\\left(x+1\\right)^{4}", buf.toLatex(showCursor = false))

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
        assertEquals("ilaplace ((1)/(s-1))", buf.toSympyCmd())
        assertNull(buf.toRustExpr())

        buf.setExpression("inv [[1,2],[3,4]]")
        assertEquals("inv [[1,2],[3,4]]", buf.toSympyCmd())
        assertNull(buf.toRustExpr())

        buf.setExpression("simplify (x^2-1)/(x-1)")
        assertEquals("simplify ((x^2-1)/(x-1))", buf.toSympyCmd())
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

    private fun assertIdempotentRoundTrip(initial: ExprBuffer, label: String) {
        val sympy1 = initial.toSympyCmd()
        val latex1 = initial.toLatex(showCursor = false)
        val rust1 = initial.toRustExpr()

        val reopened = ExprBuffer()
        reopened.setExpression(sympy1)
        assertEquals("$label: toSympyCmd mismatch after reopen", sympy1, reopened.toSympyCmd())
        assertEquals("$label: toLatex mismatch after reopen", latex1, reopened.toLatex(showCursor = false))
        assertEquals("$label: toRustExpr mismatch after reopen", rust1, reopened.toRustExpr())

        val reopenedTwice = ExprBuffer()
        reopenedTwice.setExpression(reopened.toSympyCmd())
        assertEquals("$label: toSympyCmd mismatch on 2nd reopen", sympy1, reopenedTwice.toSympyCmd())
        assertEquals("$label: toLatex mismatch on 2nd reopen", latex1, reopenedTwice.toLatex(showCursor = false))
        assertEquals("$label: toRustExpr mismatch on 2nd reopen", rust1, reopenedTwice.toRustExpr())
    }

    private fun containsOpKind(slot: Slot, kind: OpKind): Boolean {
        for (node in slot.nodes) {
            if (node is MathNode.Op && node.kind == kind) return true
            if (node.childSlots().any { containsOpKind(it, kind) }) return true
        }
        return false
    }

    @Test
    fun nthRootAndNestedCalculusCalls_roundTripIdempotently() {
        val rootBuf = ExprBuffer()
        rootBuf.insertSqrt(withIndex = true)
        rootBuf.insertDigit('3')
        assertTrue(rootBuf.moveRight())
        rootBuf.insertDigit('8')
        assertEquals("root(8,3)", rootBuf.toSympyCmd())
        assertIdempotentRoundTrip(rootBuf, "root(8,3)")

        val parsedRoot = ExprBuffer()
        parsedRoot.setExpression("root(8,3)")
        assertEquals(1, parsedRoot.root.nodes.size)
        val sqrtNode = parsedRoot.root.nodes[0] as MathNode.Sqrt
        assertNotNull(sqrtNode.index)
        assertEquals("\\sqrt[3]{8}", parsedRoot.toLatex(showCursor = false))
        assertEquals("(8^(1/3))", parsedRoot.toRustExpr())
        assertEquals("root(8,3)", parsedRoot.toSympyCmd())

        val derivSum = ExprBuffer()
        derivSum.insertVar("x")
        derivSum.insertOperator(OpKind.ADD)
        derivSum.insertDeriv("x")
        derivSum.insertVar("x")
        derivSum.insertPower()
        derivSum.insertDigit('2')
        assertEquals("x+diff(x^2,x)", derivSum.toSympyCmd())
        assertIdempotentRoundTrip(derivSum, "x+diff(x^2,x)")

        val scaledIndefInt = ExprBuffer()
        scaledIndefInt.insertDigit('2')
        scaledIndefInt.insertOperator(OpKind.MUL)
        scaledIndefInt.insertIntegral(definite = false, variable = "x")
        scaledIndefInt.insertVar("x")
        scaledIndefInt.insertPower()
        scaledIndefInt.insertDigit('2')
        assertEquals("2*integral(x^2,x)", scaledIndefInt.toSympyCmd())
        assertIdempotentRoundTrip(scaledIndefInt, "2*integral(x^2,x)")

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
        assertEquals("1+integral(x^2,(x,0,1))", shiftedDefInt.toSympyCmd())
        assertIdempotentRoundTrip(shiftedDefInt, "1+integral(x^2,(x,0,1))")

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
        assertEquals("1+limit(((sin(x))/(x)),x,0)", shiftedLim.toSympyCmd())
        assertIdempotentRoundTrip(shiftedLim, "1+limit(((sin(x))/(x)),x,0)")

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
        assertEquals("1+sum(((1)/(n^2)),n,1,oo)", shiftedSum.toSympyCmd())
        assertIdempotentRoundTrip(shiftedSum, "1+sum(((1)/(n^2)),n,1,oo)")
    }

    @Test
    fun parenthesizedPowerBases_preventDuplicateParensAcrossRepeatedReopens() {
        val expandBuf = ExprBuffer()
        expandBuf.setExpression("expand (x+1)^4")
        assertEquals("expand (x+1)^4", expandBuf.toSympyCmd())
        assertEquals("\\operatorname{expand}\\,\\left(x+1\\right)^{4}", expandBuf.toLatex(showCursor = false))
        assertFalse(expandBuf.toSympyCmd().contains("(("))
        assertFalse(expandBuf.toLatex(showCursor = false).contains("\\left(("))
        assertIdempotentRoundTrip(expandBuf, "expand (x+1)^4")

        val eulerLim = ExprBuffer()
        eulerLim.setExpression("lim x->oo (1+1/x)^x")
        assertEquals("lim x->oo (1+((1)/(x)))^x", eulerLim.toSympyCmd())
        assertEquals(
            "\\lim_{x \\to \\infty }\\left(\\left(1+\\frac{1}{x}\\right)^{x}\\right)",
            eulerLim.toLatex(showCursor = false)
        )
        assertFalse(eulerLim.toLatex(showCursor = false).contains("\\left(("))
        assertIdempotentRoundTrip(eulerLim, "lim x->oo (1+1/x)^x")

        // Manually typed outer parens inside Pow.base must also never double-wrap
        val manualBuf = ExprBuffer()
        manualBuf.insertPower(absorbLeft = false)
        manualBuf.insertParen(true)
        manualBuf.insertVar("x")
        manualBuf.insertOperator(OpKind.ADD)
        manualBuf.insertDigit('1')
        manualBuf.insertParen(false)
        assertTrue(manualBuf.moveUp())
        manualBuf.insertDigit('4')
        assertEquals("(x+1)^4", manualBuf.toSympyCmd())
        assertEquals("{(x+1)}^{4}", manualBuf.toLatex(showCursor = false))
    }

    @Test
    fun chainedPowers_nestRightAssociativelyWithValidLatexAndZeroRawPowOps() {
        val buf = ExprBuffer()
        buf.setExpression("e^x^2")
        assertEquals(1, buf.root.nodes.size)
        val outer = buf.root.nodes[0] as MathNode.Pow
        assertEquals(listOf(MathNode.Const(ConstKind.E)), outer.base.nodes)
        assertEquals(1, outer.exp.nodes.size)
        val inner = outer.exp.nodes[0] as MathNode.Pow
        assertEquals(listOf(MathNode.Var("x")), inner.base.nodes)
        assertEquals(listOf(MathNode.Digit('2')), inner.exp.nodes)
        assertFalse(containsOpKind(buf.root, OpKind.POW))
        assertEquals("{e}^{{x}^{2}}", buf.toLatex(showCursor = false))
        assertEquals("e^(x^2)", buf.toSympyCmd())
        assertEquals("e^(x^2)", buf.toRustExpr())
        assertIdempotentRoundTrip(buf, "e^x^2")

        val triple = ExprBuffer()
        triple.setExpression("2^3^4")
        assertFalse(containsOpKind(triple.root, OpKind.POW))
        assertEquals("{2}^{{3}^{4}}", triple.toLatex(showCursor = false))
        assertEquals("2^(3^4)", triple.toSympyCmd())
        assertIdempotentRoundTrip(triple, "2^3^4")

        val negChain = ExprBuffer()
        negChain.setExpression("e^-x^2")
        assertFalse(containsOpKind(negChain.root, OpKind.POW))
        assertEquals("{e}^{-{x}^{2}}", negChain.toLatex(showCursor = false))
        assertEquals("e^(-x^2)", negChain.toSympyCmd())
        assertIdempotentRoundTrip(negChain, "e^-x^2")

        val leftGrouped = ExprBuffer()
        leftGrouped.setExpression("(e^x)^2")
        assertFalse(containsOpKind(leftGrouped.root, OpKind.POW))
        assertEquals("\\left({e}^{x}\\right)^{2}", leftGrouped.toLatex(showCursor = false))
        assertEquals("(e^x)^2", leftGrouped.toSympyCmd())
        assertIdempotentRoundTrip(leftGrouped, "(e^x)^2")
    }

    @Test
    fun fractionsReconstructAsFracNodesWithVerticalCursorNavigation() {
        val cases = listOf(
            "((x^2+1)/(x-1))" to "\\frac{{x}^{2}+1}{x-1}",
            "sin(x)/x" to "\\frac{\\sin\\left(x\\right)}{x}",
            "1/n^2" to "\\frac{1}{{n}^{2}}",
            "((((1)/(2)))/(3))" to "\\frac{\\frac{1}{2}}{3}"
        )
        for ((expr, expectedLatex) in cases) {
            val buf = ExprBuffer()
            buf.setExpression(expr)
            assertEquals("Expected single Frac node for $expr", 1, buf.root.nodes.size)
            assertTrue("Expected MathNode.Frac for $expr", buf.root.nodes[0] is MathNode.Frac)
            assertEquals("LaTeX mismatch for $expr", expectedLatex, buf.toLatex(showCursor = false))
            assertIdempotentRoundTrip(buf, expr)

            // Verify vertical cursor navigation between denominator and numerator
            assertTrue("moveLeft should enter den for $expr", buf.moveLeft())
            val denSlotId = buf.cursor.slotId
            assertTrue("moveUp should move from den to num for $expr", buf.moveUp())
            val numSlotId = buf.cursor.slotId
            assertTrue("num and den slots must differ for $expr", numSlotId != denSlotId)
            assertTrue("moveDown should return to den for $expr", buf.moveDown())
            assertEquals(denSlotId, buf.cursor.slotId)
        }
    }

    @Test
    fun builtInLibraryFormulas_openCleanlyAndRoundTripIdempotently() {
        for (formula in HistoryRepository.builtInFormulas) {
            val buf = ExprBuffer()
            buf.setExpression(formula.expression)
            val latex = buf.toLatex(showCursor = false)
            assertTrue("Empty LaTeX for ${formula.id}", latex.isNotBlank())
            assertFalse("Double parens in LaTeX for ${formula.id}: $latex", latex.contains("\\left(("))
            assertFalse("Raw OpKind.POW in ${formula.id}", containsOpKind(buf.root, OpKind.POW))
            if (formula.expression.contains("/") && !formula.expression.startsWith("d/dx")) {
                assertTrue("Expected \\frac in LaTeX for ${formula.id}: $latex", latex.contains("\\frac"))
            }
            if (formula.id == "calc_quot_rule") {
                assertTrue("Expected \\frac for quotient rule: $latex", latex.contains("\\frac{{x}^{2}+1}{x-1}"))
            }
            assertIdempotentRoundTrip(buf, formula.id)
        }
    }

    @Test
    fun all14GraphFunctions_parseAsFuncNodesAndRenderInGraphExprHelper() {
        val graphFunctions = listOf(
            "log10" to "log10(x)",
            "log2" to "log2(x)",
            "floor" to "floor(x)",
            "ceil" to "ceil(x)",
            "round" to "round(x)",
            "sign" to "sign(x)",
            "sgn" to "sgn(x)",
            "atan2" to "atan2(y,x)",
            "arcsinh" to "arcsinh(x)",
            "arccosh" to "arccosh(x)",
            "arctanh" to "arctanh(x)",
            "min" to "min(x,2)",
            "max" to "max(x,0)",
            "mod" to "mod(x,2)"
        )

        for ((name, expr) in graphFunctions) {
            val buf = ExprBuffer()
            buf.setExpression(expr)
            assertEquals("Expected single MathNode.Func for $expr", 1, buf.root.nodes.size)
            val fn = buf.root.nodes[0] as? MathNode.Func
            assertNotNull("Expected MathNode.Func for $expr but got ${buf.root.nodes[0]}", fn)
            assertEquals(name, fn!!.name)
            assertEquals(expr, buf.toSympyCmd())
            assertIdempotentRoundTrip(buf, expr)

            val graphLatex = GraphExprHelper.toLatexDisplay(expr)
            val expectedPrefix = when (name) {
                "log10" -> "\\log_{10}\\left("
                "log2" -> "\\log_{2}\\left("
                else -> "\\operatorname{$name}\\left("
            }
            assertTrue(
                "Expected $expectedPrefix in GraphExprHelper.toLatexDisplay($expr), got: $graphLatex",
                graphLatex.contains(expectedPrefix)
            )
        }
    }

    @Test
    fun toLatexDisplayAndToDisplayLatexAndSpoken_handleBlankValidAndGraphParity() {
        assertEquals("\\square", ExprBuffer.toLatexDisplay(""))
        assertEquals("\\square", ExprBuffer.toLatexDisplay("   "))
        assertEquals("\\square", GraphExprHelper.toLatexDisplay("   "))

        val (blankTexPt, blankSpokenPt) = ExprBuffer.toDisplayLatexAndSpoken("   ", isPortuguese = true)
        assertEquals("\\square", blankTexPt)
        assertTrue("Blank spoken PT must not be blank", blankSpokenPt.isNotBlank())

        val (blankTexEn, blankSpokenEn) = ExprBuffer.toDisplayLatexAndSpoken("", isPortuguese = false)
        assertEquals("\\square", blankTexEn)
        assertTrue("Blank spoken EN must not be blank", blankSpokenEn.isNotBlank())

        val samples = listOf("x^2 + 1", "sin(x)/x", " 2*x^3 - 3*x ", "1/2")
        for (raw in samples) {
            val expectedBuf = ExprBuffer().apply { setExpression(raw.trim()) }
            val expectedLatex = expectedBuf.toLatex(showCursor = false)
            val expectedSpokenPt = expectedBuf.toSpokenText(isPortuguese = true)
            val expectedSpokenEn = expectedBuf.toSpokenText(isPortuguese = false)

            assertEquals(expectedLatex, ExprBuffer.toLatexDisplay(raw))
            assertEquals(expectedLatex, GraphExprHelper.toLatexDisplay(raw))
            assertEquals(expectedLatex to expectedSpokenPt, ExprBuffer.toDisplayLatexAndSpoken(raw, isPortuguese = true))
            assertEquals(expectedLatex to expectedSpokenEn, ExprBuffer.toDisplayLatexAndSpoken(raw, isPortuguese = false))
        }
    }

    @Test
    fun powerWithExponent_absorbsOperandOrFocusesEmptyBaseSlotDeterministically() {
        // 1. After operand: x -> PowerWithExponent("2") produces x^2 with cursor after Pow
        val sqAfterX = ExprBuffer()
        sqAfterX.insertToken(MathKeyToken.Variable("x"))
        sqAfterX.insertToken(MathKeyToken.PowerWithExponent("2"))
        assertEquals("{x}^{2}", sqAfterX.toLatex(showCursor = false))
        assertEquals("x^2", sqAfterX.toRustExpr())
        assertEquals("x^2", sqAfterX.toSympyCmd())
        assertEquals(sqAfterX.root.id, sqAfterX.cursor.slotId)
        assertEquals(1, sqAfterX.cursor.index)
        sqAfterX.insertToken(MathKeyToken.Operator(OpKind.ADD))
        sqAfterX.insertToken(MathKeyToken.Digit('1'))
        assertEquals("x^2+1", sqAfterX.toRustExpr())
        assertEquals("x^2+1", sqAfterX.toSympyCmd())

        // 2. After operand: x -> PowerWithExponent("3") produces x^3 with cursor after Pow
        val cubeAfterX = ExprBuffer()
        cubeAfterX.insertToken(MathKeyToken.Variable("x"))
        cubeAfterX.insertToken(MathKeyToken.PowerWithExponent("3"))
        assertEquals("{x}^{3}", cubeAfterX.toLatex(showCursor = false))
        assertEquals("x^3", cubeAfterX.toRustExpr())
        assertEquals("x^3", cubeAfterX.toSympyCmd())
        assertEquals(cubeAfterX.root.id, cubeAfterX.cursor.slotId)
        assertEquals(1, cubeAfterX.cursor.index)

        // 3. Empty buffer: PowerWithExponent("2") puts 2 in expSlot and cursor in empty baseSlot
        val emptySq = ExprBuffer()
        emptySq.insertToken(MathKeyToken.PowerWithExponent("2"))
        val emptyPow = emptySq.root.nodes.single() as MathNode.Pow
        assertTrue(emptyPow.base.isEmpty())
        assertEquals(listOf(MathNode.Digit('2')), emptyPow.exp.nodes)
        assertEquals(emptyPow.base.id, emptySq.cursor.slotId)
        assertEquals(0, emptySq.cursor.index)
        assertEquals("{\\square}^{2}", emptySq.toLatex(showCursor = false))
        assertNull(emptySq.toRustExpr())
        assertEquals("()^2", emptySq.toSympyCmd())
        emptySq.insertToken(MathKeyToken.Variable("x"))
        assertEquals("{x}^{2}", emptySq.toLatex(showCursor = false))
        assertEquals("x^2", emptySq.toRustExpr())
        assertEquals("x^2", emptySq.toSympyCmd())

        // 4. After '+': 3 + PowerWithExponent("3") focuses empty baseSlot with 3 locked in expSlot
        val afterPlus = ExprBuffer()
        afterPlus.insertToken(MathKeyToken.Digit('3'))
        afterPlus.insertToken(MathKeyToken.Operator(OpKind.ADD))
        afterPlus.insertToken(MathKeyToken.PowerWithExponent("3"))
        val plusPow = afterPlus.root.nodes[2] as MathNode.Pow
        assertTrue(plusPow.base.isEmpty())
        assertEquals(listOf(MathNode.Digit('3')), plusPow.exp.nodes)
        assertEquals(plusPow.base.id, afterPlus.cursor.slotId)
        afterPlus.insertToken(MathKeyToken.Variable("x"))
        assertEquals("3+{x}^{3}", afterPlus.toLatex(showCursor = false))
        assertEquals("3+x^3", afterPlus.toRustExpr())
        assertEquals("3+x^3", afterPlus.toSympyCmd())

        // 5. After another MathNode.Pow: x^2 followed by PowerWithExponent("3") creates new Pow with empty baseSlot
        val afterPow = ExprBuffer()
        afterPow.insertToken(MathKeyToken.Variable("x"))
        afterPow.insertToken(MathKeyToken.PowerWithExponent("2"))
        afterPow.insertToken(MathKeyToken.PowerWithExponent("3"))
        assertEquals(2, afterPow.root.nodes.size)
        val secondPow = afterPow.root.nodes[1] as MathNode.Pow
        assertTrue(secondPow.base.isEmpty())
        assertEquals(listOf(MathNode.Digit('3')), secondPow.exp.nodes)
        assertEquals(secondPow.base.id, afterPow.cursor.slotId)
        afterPow.insertToken(MathKeyToken.Variable("y"))
        assertEquals("{x}^{2}{y}^{3}", afterPow.toLatex(showCursor = false))
        assertEquals("x^2y^3", afterPow.toRustExpr())
        assertEquals("x^2y^3", afterPow.toSympyCmd())
    }

    @Test
    fun cursorProgress_returnsZeroAtStartIntermediateInsideNestedSlotsAndOneAtEnd() {
        val emptyBuf = ExprBuffer()
        assertEquals(0f, emptyBuf.cursorProgress(), 1e-5f)

        val buf = ExprBuffer()
        buf.insertFunction("sin")
        buf.insertFraction()
        buf.insertVar("x")
        buf.moveDown()
        buf.insertDigit('2')
        buf.moveRight() // exit Frac -> end of Func.arg
        buf.moveRight() // exit Func -> end of root

        assertEquals(1f, buf.cursorProgress(), 1e-5f)

        // Walk all the way left to root start and verify monotonic decrease to 0f
        val progressSteps = mutableListOf(buf.cursorProgress())
        while (buf.moveLeft()) {
            progressSteps.add(buf.cursorProgress())
        }
        assertEquals(0f, progressSteps.last(), 1e-5f)
        for (i in 1 until progressSteps.size) {
            assertTrue(
                "Expected cursorProgress to decrease strictly moving left: $progressSteps",
                progressSteps[i] < progressSteps[i - 1]
            )
        }
        // Intermediate stops inside nested slots are strictly between 0f and 1f
        val interior = progressSteps.subList(1, progressSteps.lastIndex)
        assertTrue(interior.isNotEmpty())
        assertTrue(interior.all { it > 0f && it < 1f })
    }

    @Test
    fun logBase_insertsTwoSlots_serializesToRustAndSympy_andRoundTrips() {
        val buf = ExprBuffer()
        buf.insertToken(MathKeyToken.LogBase)
        assertEquals("\\log_{\\square}\\left(\\square\\right)", buf.toLatex(showCursor = false))
        assertEquals(null, buf.toRustExpr())

        buf.insertDigit('2')
        assertEquals(null, buf.toRustExpr())
        buf.moveRight()
        buf.insertDigit('8')

        assertEquals("\\log_{2}\\left(8\\right)", buf.toLatex(showCursor = false))
        assertEquals("log(8,2)", buf.toRustExpr())
        assertEquals("log(8,2)", buf.toSympyCmd())
        assertIdempotentRoundTrip(buf, "log(8,2)")

        // Variable base and argument
        val varBuf = ExprBuffer()
        varBuf.setExpression("log(y, x)")
        assertEquals(1, varBuf.root.nodes.size)
        assertTrue(varBuf.root.nodes[0] is MathNode.LogBase)
        assertEquals("\\log_{x}\\left(y\\right)", varBuf.toLatex(showCursor = false))
        assertEquals("log(y,x)", varBuf.toRustExpr())
        assertEquals("log(y,x)", varBuf.toSympyCmd())
        assertIdempotentRoundTrip(varBuf, "log(y,x)")

        // Vertical navigation between base and argument
        val navBuf = ExprBuffer()
        navBuf.insertToken(MathKeyToken.LogBase)
        navBuf.insertVar("x")
        navBuf.moveUp()
        navBuf.insertVar("y")
        assertEquals("log(y,x)", navBuf.toSympyCmd())
        navBuf.moveDown()
        navBuf.insertDigit('1')
        assertEquals("log(y,x1)", navBuf.toSympyCmd())

        // log2 and log10 render with clean subscripts
        val log2Buf = ExprBuffer()
        log2Buf.setExpression("log2(x)")
        assertEquals("\\log_{2}\\left(x\\right)", log2Buf.toLatex(showCursor = false))
        val log10Buf = ExprBuffer()
        log10Buf.setExpression("log10(x)")
        assertEquals("\\log_{10}\\left(x\\right)", log10Buf.toLatex(showCursor = false))
    }
}

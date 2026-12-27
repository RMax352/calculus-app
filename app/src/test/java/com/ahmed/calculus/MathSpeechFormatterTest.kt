package com.ahmed.calculus.core.i18n

import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.OpKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MathSpeechFormatterTest {

    private fun assertNoTeXOrArabicLeakage(spoken: String) {
        assertFalse("Unexpected \\fgcolor leakage in: $spoken", spoken.contains("\\fgcolor"))
        assertFalse("Unexpected \\color leakage in: $spoken", spoken.contains("\\color"))
        assertFalse("Unexpected \\vert leakage in: $spoken", spoken.contains("\\vert"))
        assertFalse("Unexpected \\square leakage in: $spoken", spoken.contains("\\square"))
        assertFalse("Unexpected backslash command in: $spoken", spoken.contains("\\"))
        assertFalse(
            "Unexpected Arabic character in: $spoken",
            spoken.any { it in '\u0600'..'\u06FF' }
        )
    }

    @Test
    fun fromLatex_stripsCursorMarkupAndNeverLeaksFgcolorOrVert() {
        val tex = "2\\times 3+\\fgcolor{#FFA451}{\\vert}"
        val pt = MathSpeechFormatter.fromLatex(tex, isPortuguese = true)
        val en = MathSpeechFormatter.fromLatex(tex, isPortuguese = false)

        assertNoTeXOrArabicLeakage(pt)
        assertNoTeXOrArabicLeakage(en)
        assertEquals("2 vezes 3 mais", pt)
        assertEquals("2 times 3 plus", en)

        val cursorOnlyPt = MathSpeechFormatter.fromLatex("\\fgcolor{#FFA451}{\\vert}", isPortuguese = true)
        val cursorOnlyEn = MathSpeechFormatter.fromLatex("\\fgcolor{#FFA451}{\\vert}", isPortuguese = false)
        assertNoTeXOrArabicLeakage(cursorOnlyPt)
        assertNoTeXOrArabicLeakage(cursorOnlyEn)
        assertEquals("expressão vazia", cursorOnlyPt)
        assertEquals("empty expression", cursorOnlyEn)
    }

    @Test
    fun fromLatex_convertsSquarePlaceholderToLocalizedEmptyField() {
        val pt = MathSpeechFormatter.fromLatex("\\frac{1}{\\square}", isPortuguese = true)
        val en = MathSpeechFormatter.fromLatex("\\frac{1}{\\square}", isPortuguese = false)

        assertNoTeXOrArabicLeakage(pt)
        assertNoTeXOrArabicLeakage(en)
        assertEquals("1 sobre campo vazio", pt)
        assertEquals("1 over empty field", en)
    }

    @Test
    fun fromLatex_formatsCalculusExpressionsInPtAndEn() {
        val integralTex = "\\int_{0}^{\\pi } \\sin\\left(x\\right)\\,dx"
        val ptInt = MathSpeechFormatter.fromLatex(integralTex, isPortuguese = true)
        val enInt = MathSpeechFormatter.fromLatex(integralTex, isPortuguese = false)
        assertNoTeXOrArabicLeakage(ptInt)
        assertNoTeXOrArabicLeakage(enInt)
        assertTrue(ptInt.contains("integral de 0 até pi"))
        assertTrue(ptInt.contains("seno de x"))
        assertTrue(enInt.contains("integral from 0 to pi"))
        assertTrue(enInt.contains("sine of x"))

        val derivTex = "\\frac{d}{dx}\\left({x}^{2}+1\\right)"
        val ptDeriv = MathSpeechFormatter.fromLatex(derivTex, isPortuguese = true)
        val enDeriv = MathSpeechFormatter.fromLatex(derivTex, isPortuguese = false)
        assertNoTeXOrArabicLeakage(ptDeriv)
        assertNoTeXOrArabicLeakage(enDeriv)
        assertEquals("derivada em relação a x de x ao quadrado mais 1", ptDeriv)
        assertEquals("derivative with respect to x of x squared plus 1", enDeriv)

        val limTex = "\\lim_{x \\to 0}\\left(\\frac{\\sin\\left(x\\right)}{x}\\right)"
        val ptLim = MathSpeechFormatter.fromLatex(limTex, isPortuguese = true)
        val enLim = MathSpeechFormatter.fromLatex(limTex, isPortuguese = false)
        assertNoTeXOrArabicLeakage(ptLim)
        assertNoTeXOrArabicLeakage(enLim)
        assertTrue(ptLim.contains("limite quando x tende a 0"))
        assertTrue(enLim.contains("limit as x approaches 0"))

        val rootTex = "\\sqrt[3]{8}+\\sqrt{9}"
        val ptRoot = MathSpeechFormatter.fromLatex(rootTex, isPortuguese = true)
        val enRoot = MathSpeechFormatter.fromLatex(rootTex, isPortuguese = false)
        assertNoTeXOrArabicLeakage(ptRoot)
        assertNoTeXOrArabicLeakage(enRoot)
        assertEquals("raiz cúbica de 8 mais raiz quadrada de 9", ptRoot)
        assertEquals("cube root of 8 plus square root of 9", enRoot)
    }

    @Test
    fun exprBufferToSpokenText_formatsAstNodesDeterministicallyInPtAndEn() {
        val buf = ExprBuffer()
        buf.insertIntegral(definite = true, variable = "x")
        buf.insertDigit('0')
        buf.moveUp()
        buf.insertConst(ConstKind.PI)
        buf.moveRight()
        buf.insertFunction("sin")
        buf.insertVar("x")

        val pt = buf.toSpokenText(isPortuguese = true)
        val en = buf.toSpokenText(isPortuguese = false)
        assertNoTeXOrArabicLeakage(pt)
        assertNoTeXOrArabicLeakage(en)
        assertEquals("integral de 0 até pi de seno de x em d x", pt)
        assertEquals("integral from 0 to pi of sine of x d x", en)

        // Ensure ExprBuffer deterministic converters remain unchanged
        assertEquals("integral from 0 to pi of sin(x) dx", buf.toSympyCmd())
        assertTrue(buf.toLatex(showCursor = false).contains("\\int_{0}^{\\pi }"))
    }

    @Test
    fun exprBufferToSpokenText_handlesEmptySlotAndPowersAndFractions() {
        val fracBuf = ExprBuffer()
        fracBuf.insertFraction()
        fracBuf.insertVar("x")
        fracBuf.insertPower()
        fracBuf.insertDigit('2')
        // Denominator intentionally left empty

        val pt = fracBuf.toSpokenText(isPortuguese = true)
        val en = fracBuf.toSpokenText(isPortuguese = false)
        assertNoTeXOrArabicLeakage(pt)
        assertNoTeXOrArabicLeakage(en)
        assertEquals("x ao quadrado sobre campo vazio", pt)
        assertEquals("x squared over empty field", en)

        val arithBuf = ExprBuffer()
        arithBuf.insertDigit('3')
        arithBuf.insertDigit('.')
        arithBuf.insertDigit('5')
        arithBuf.insertOperator(OpKind.MUL)
        arithBuf.insertConst(ConstKind.PI)
        assertEquals("3,5 vezes pi", arithBuf.toSpokenText(isPortuguese = true))
        assertEquals("3.5 times pi", arithBuf.toSpokenText(isPortuguese = false))
    }

    @Test
    fun exprBufferToSpokenText_handlesCommandsAndBrackets() {
        val cmdBuf = ExprBuffer()
        cmdBuf.setExpression("solve x^2 - 4 = 0")
        assertEquals("resolver x ao quadrado menos 4 igual a 0", cmdBuf.toSpokenText(isPortuguese = true))
        assertEquals("solve x squared minus 4 equals 0", cmdBuf.toSpokenText(isPortuguese = false))

        val bracketBuf = ExprBuffer()
        bracketBuf.setExpression("[1, 2]")
        assertEquals("abre colchetes 1, 2 fecha colchetes", bracketBuf.toSpokenText(isPortuguese = true))
        assertEquals("open bracket 1, 2 close bracket", bracketBuf.toSpokenText(isPortuguese = false))
    }

    @Test
    fun logBase_formatsNaturallyInPtAndEnFromBothAstAndLatex() {
        val buf = ExprBuffer()
        buf.setExpression("log(8, 2)")
        val ptAst = buf.toSpokenText(isPortuguese = true)
        val enAst = buf.toSpokenText(isPortuguese = false)
        assertNoTeXOrArabicLeakage(ptAst)
        assertNoTeXOrArabicLeakage(enAst)
        assertEquals("logaritmo na base 2 de 8", ptAst)
        assertEquals("log base 2 of 8", enAst)

        val tex = "\\log_{2}\\left(8\\right)"
        val ptTex = MathSpeechFormatter.fromLatex(tex, isPortuguese = true)
        val enTex = MathSpeechFormatter.fromLatex(tex, isPortuguese = false)
        assertNoTeXOrArabicLeakage(ptTex)
        assertNoTeXOrArabicLeakage(enTex)
        assertEquals("logaritmo na base 2 de 8", ptTex)
        assertEquals("log base 2 of 8", enTex)
    }

    @Test
    fun uiStringsAccessibilityKeys_areBilingualAndComplete() {
        val pt = AppStrings.PtBr
        val en = AppStrings.En

        assertTrue(pt.openNavigationDrawer.isNotBlank())
        assertTrue(en.openNavigationDrawer.isNotBlank())
        assertFalse(pt.backspace.equals("Backspace", ignoreCase = true))
        assertEquals("Backspace", en.backspace)
        assertEquals("Aproximar gráfico", pt.zoomIn)
        assertEquals("Zoom in", en.zoomIn)
        assertEquals("Seno", pt.keyLabelSpoken("sin"))
        assertEquals("Sine", en.keyLabelSpoken("sin"))
        assertEquals("Integral definida", pt.keyLabelSpoken("∫ₐᵇ"))
        assertEquals("Definite integral", en.keyLabelSpoken("∫ₐᵇ"))
        assertEquals("Derivada em x", pt.keyLabelSpoken("d/dx"))
        assertEquals("Derivative with respect to x", en.keyLabelSpoken("d/dx"))

        listOf(
            pt.openNavigationDrawer, pt.navigateBack, pt.zoomIn, pt.zoomOut, pt.resetViewport,
            pt.showCurve, pt.hideCurve, pt.deleteCurve, pt.playParameter("a"), pt.pauseParameter("a"),
            pt.removeItem, pt.clearField, pt.swapUnits, pt.decreaseValue("Linhas"), pt.increaseValue("Linhas"),
            pt.expandedState, pt.collapsedState, pt.backspace, pt.keypadCursorLeftDesc, pt.keypadCursorRightDesc,
            pt.keypadCollapseDrawerDesc, pt.keypadExpandDrawerDesc
        ).forEach { s ->
            assertTrue("Expected non-blank pt-BR accessibility string", s.isNotBlank())
            assertFalse("Unexpected Arabic in $s", s.any { it in '\u0600'..'\u06FF' })
        }
    }
}

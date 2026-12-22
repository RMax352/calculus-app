package com.ahmed.calculus

import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.ui.components.JLatexMathInitializer
import com.ahmed.calculus.ui.screens.calculator.CalculatorUiState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class LazyStartupTest {

    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    @Test
    fun lazyTranslatorDeferred_doesNotParseUntilRequested() = runBlocking {
        val parseCount = AtomicInteger(0)
        val translatorDeferred = async(start = CoroutineStart.LAZY) {
            parseCount.incrementAndGet()
            Translator.fromAssetFileOrNull() ?: Translator("{}")
        }

        val bridge = SympyBridge(translatorDeferred)
        assertFalse("SympyBridge should not be ready before startup", bridge.isReady.value)
        assertEquals("Lazy translator should not parse during construction", 0, parseCount.get())

        // Calling setAngle before startup must not trigger translator parsing or Python boot
        bridge.setAngle("deg")
        assertFalse("setAngle before ready must not mark SympyBridge ready", bridge.isReady.value)
        assertEquals("setAngle before ready must not trigger translator load", 0, parseCount.get())

        // Idempotent ensureStarted without Android Context must not crash
        bridge.ensureStarted()
        assertFalse(bridge.isReady.value)

        // Awaiting translatorDeferred parses once on demand
        val translator = translatorDeferred.await()
        assertNotNull(translator)
        assertEquals(1, parseCount.get())

        // Verify zero Arabic leakage on both calculator and ToolsScreen results in pt-BR and en
        val toolPayload = """
        {
          "ok": true,
          "title": "حساب بالوحدات",
          "steps": [
            {"t": "نحوّل كل وحدة لوحدات SI الأساسية (m, kg, s, A, K) ونحسب الأرقام", "ar": "تحويل الوحدات", "en": "Unit conversion"}
          ],
          "result": "15 kJ",
          "check": "فحص الأبعاد: سليم ✓"
        }
        """.trimIndent()
        for (lang in listOf("pt-BR", "en")) {
            val parsed = translator.translateSympyResult(SympyResult.fromJson(toolPayload), lang)
            assertTrue(parsed.ok)
            assertFalse("Arabic leaked in $lang title: ${parsed.title}", arabicRegex.containsMatchIn(parsed.title))
            assertFalse("Arabic leaked in $lang check: ${parsed.check}", arabicRegex.containsMatchIn(parsed.check))
        }
    }

    @Test
    fun jLatexMathInitializer_remainsUnstartedAndNotReadyBeforePrewarm() {
        assertFalse("JLatexMathInitializer should not start before prewarm", JLatexMathInitializer.isInitStarted)
        assertFalse("JLatexMathInitializer should not be ready before prewarm", JLatexMathInitializer.isReady.value)
    }

    @Test
    fun emptyCalculatorUiState_hasBlankExprLatexWhileExprBufferCursorUnchanged() {
        val initialState = CalculatorUiState()
        assertTrue("Initial CalculatorUiState should be empty", initialState.isEmpty)
        assertEquals("Initial CalculatorUiState should keep exprLatex blank", "", initialState.exprLatex)

        val emptyBuffer = ExprBuffer()
        assertTrue(emptyBuffer.isEmpty())
        assertEquals("\\fgcolor{#FFA451}{\\vert}", emptyBuffer.toLatex(true))
    }
}

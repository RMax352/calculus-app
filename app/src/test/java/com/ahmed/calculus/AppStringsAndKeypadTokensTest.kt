package com.ahmed.calculus

import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.ui.screens.tools.ToolId
import com.ahmed.calculus.ui.screens.tools.toolsQuickTokensFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStringsAndKeypadTokensTest {

    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    @Test
    fun englishKeypadDrawerTabsHaveZeroPortugueseLabels() {
        val en = AppStrings.forLanguage("en")
        assertEquals("Algebra", en.keypadTabAlgebra)
        assertEquals("Trig", en.keypadTabTrig)
        assertEquals("Calculus", en.keypadTabCalculus)
        assertEquals("Functions", en.keypadTabFunctions)
        assertEquals("Trig & Const", en.keypadTabTrigConst)

        val pt = AppStrings.forLanguage("pt-BR")
        assertEquals("Álgebra", pt.keypadTabAlgebra)
        assertEquals("Trig", pt.keypadTabTrig)
        assertEquals("Cálculo", pt.keypadTabCalculus)
        assertEquals("Funções", pt.keypadTabFunctions)
        assertEquals("Trig & Const", pt.keypadTabTrigConst)
    }

    @Test
    fun toolsQuickTokensEmitTypedConstantsAndRhoVariable() {
        val complexTokens = toolsQuickTokensFor(ToolId.COMPLEX_PHASOR)
        assertTrue(complexTokens.any { it.label == "π" && it.token == MathKeyToken.Constant(ConstKind.PI) })
        assertTrue(complexTokens.any { it.label == "e" && it.token == MathKeyToken.Constant(ConstKind.E) })
        assertTrue(complexTokens.any { it.label == "i" && it.token == MathKeyToken.Variable("i") })

        val multiIntegralTokens = toolsQuickTokensFor(ToolId.MULTI_INTEGRAL)
        assertTrue(multiIntegralTokens.any { it.label == "ρ" && it.token == MathKeyToken.Variable("rho") })

        val practiceTokens = toolsQuickTokensFor(ToolId.PRACTICE)
        assertTrue(practiceTokens.any { it.label == "x" && it.token == MathKeyToken.Variable("x") })
        assertTrue(practiceTokens.any { it.label == "y" && it.token == MathKeyToken.Variable("y") })
        assertTrue(practiceTokens.any { it.label == "t" && it.token == MathKeyToken.Variable("t") })
        assertTrue(practiceTokens.any { it.label == "," && it.token == MathKeyToken.Operator(OpKind.COMMA) })
    }

    @Test
    fun practiceStringsAreLocalizedInPtBrAndEnWithZeroArabic() {
        for (lang in listOf("pt-BR", "en")) {
            val s = AppStrings.forLanguage(lang)
            val labels = listOf(
                s.practiceNewProblem,
                s.practiceCheckAnswer,
                s.practiceCorrect,
                s.practiceIncorrect,
                s.practiceHint,
                s.practiceShowAnswer,
                s.practiceViewSteps,
                s.practiceExpectedAnswer,
                s.practiceSyntaxError,
                s.practiceSyntaxErrorDetail,
                s.practiceCommaHint
            )
            labels.forEach { label ->
                assertTrue("Blank practice string in $lang", label.isNotBlank())
                assertFalse("Arabic leaked in $lang: $label", arabicRegex.containsMatchIn(label))
            }
        }
    }

    @Test
    fun buildConfigVersionNameMatchesGradleVersion() {
        assertEquals("2.5.1-compose-m3e", BuildConfig.VERSION_NAME)
    }

    @Test
    fun logBaseAndLog2VariantsHaveLocalizedSpokenDescriptionsInPtAndEn() {
        val pt = AppStrings.forLanguage("pt-BR")
        val en = AppStrings.forLanguage("en")

        assertEquals("Logaritmo na base variável", pt.keyLabelSpoken("log_□"))
        assertEquals("Logarithm with custom base", en.keyLabelSpoken("log_□"))
        assertEquals("Logaritmo na base 2", pt.keyLabelSpoken("log₂"))
        assertEquals("Base-2 logarithm", en.keyLabelSpoken("log₂"))
    }

    @Test
    fun nthRootKeyHasLocalizedSpokenDescriptionsInPtAndEn() {
        val pt = AppStrings.forLanguage("pt-BR")
        val en = AppStrings.forLanguage("en")

        assertEquals("Raiz enésima", pt.keyLabelSpoken("ⁿ√"))
        assertEquals("Nth root", en.keyLabelSpoken("ⁿ√"))
    }
}

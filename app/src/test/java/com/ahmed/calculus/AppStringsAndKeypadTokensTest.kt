package com.ahmed.calculus

import com.ahmed.calculus.core.expr.ConstKind
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.ui.screens.tools.ToolId
import com.ahmed.calculus.ui.screens.tools.toolsQuickTokensFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStringsAndKeypadTokensTest {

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
    }

    @Test
    fun buildConfigVersionNameMatchesGradleVersion() {
        assertEquals("2.3.0-compose-m3e", BuildConfig.VERSION_NAME)
    }

    @Test
    fun nthRootKeyHasLocalizedSpokenDescriptionsInPtAndEn() {
        val pt = AppStrings.forLanguage("pt-BR")
        val en = AppStrings.forLanguage("en")

        assertEquals("Raiz enésima", pt.keyLabelSpoken("ⁿ√"))
        assertEquals("Nth root", en.keyLabelSpoken("ⁿ√"))
    }
}

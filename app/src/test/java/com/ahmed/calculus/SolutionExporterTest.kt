package com.ahmed.calculus.core.export

import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympySection
import com.ahmed.calculus.core.sympy.SympyStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SolutionExporterTest {

    // -------------------------------------------------------------------------
    // Inline LaTeX splitting & fallback stripping
    // -------------------------------------------------------------------------

    @Test
    fun splitInlineLatex_plainTextWithoutDelimiters() {
        val parts = splitInlineLatex("Derivada simples sem formulas.")
        assertEquals(listOf("Derivada simples sem formulas." to false), parts)
    }

    @Test
    fun splitInlineLatex_singleAndMultipleInlineSpans() {
        val parts = splitInlineLatex("Substitua \$u = x^2\$ para obter \$\\int u\\,du\$.")
        assertEquals(
            listOf(
                "Substitua " to false,
                "u = x^2" to true,
                " para obter " to false,
                "\\int u\\,du" to true,
                "." to false
            ),
            parts
        )
    }

    @Test
    fun splitInlineLatex_emptyInputAndEmptyMathSpans() {
        assertTrue(splitInlineLatex("").isEmpty())
        val parts = splitInlineLatex("Antes \$   \$ depois \$\$ fim")
        assertEquals(
            listOf(
                "Antes " to false,
                " depois " to false,
                " fim" to false
            ),
            parts
        )
    }

    @Test
    fun splitInlineLatex_unmatchedDelimiterFallsBackToPlainText() {
        val parts = splitInlineLatex("Custo \$50 e \$x + 1\$ com sobra \$incompleto")
        assertEquals(
            listOf(
                "Custo " to false,
                "50 e" to true,
                "x + 1" to false,
                "com sobra" to true,
                "incompleto" to false
            ),
            parts
        )

        val singleTrailing = splitInlineLatex("Valor aproximado \$42")
        assertEquals(
            listOf(
                "Valor aproximado " to false,
                "\$42" to false
            ),
            singleTrailing
        )
    }

    @Test
    fun stripInlineLatexFallback_cleansMalformedTokens() {
        val cleaned = stripInlineLatexFallback("\\fgcolor{#003320}{2 \\cdot \\pi} + \\left(x\\right) \\to \\infty")
        assertEquals("2 · π + (x) → ∞", cleaned)
    }

    // -------------------------------------------------------------------------
    // Localized PDF & PNG filenames
    // -------------------------------------------------------------------------

    @Test
    fun buildPdfFilename_usesLocalizedPrefix() {
        val ts = 1700000000000L
        assertEquals("resolucao_1700000000000.pdf", buildPdfFilename(isPt = true, timestampMs = ts))
        assertEquals("solution_1700000000000.pdf", buildPdfFilename(isPt = false, timestampMs = ts))
    }

    @Test
    fun buildPngFilename_defaultsFromLocaleAndRespectsCustomPrefix() {
        val ts = 1700000000123L
        assertEquals("grafico", defaultPngFilenamePrefix(isPt = true))
        assertEquals("graph", defaultPngFilenamePrefix(isPt = false))

        assertEquals("grafico_1700000000123.png", buildPngFilename(null, isPt = true, timestampMs = ts))
        assertEquals("graph_1700000000123.png", buildPngFilename(null, isPt = false, timestampMs = ts))
        assertEquals("graph_1700000000123.png", buildPngFilename("   ", isPt = false, timestampMs = ts))
        assertEquals("custom_plot_1700000000123.png", buildPngFilename("custom_plot", isPt = false, timestampMs = ts))
    }

    // -------------------------------------------------------------------------
    // Section, verification, and micro-step extraction
    // -------------------------------------------------------------------------

    @Test
    fun resolveStepMicroSteps_selectsLocaleAndFiltersBlanks() {
        val step = SympyStep(
            t = "x^2",
            how = listOf("  Multiplique pelo expoente \$2\$  ", "", "   ", "Subtraia 1 do expoente"),
            howEn = listOf("Multiply by exponent \$2\$", " ", "Subtract 1 from exponent")
        )

        assertEquals(
            listOf("Multiplique pelo expoente \$2\$", "Subtraia 1 do expoente"),
            resolveStepMicroSteps(step, isPt = true)
        )
        assertEquals(
            listOf("Multiply by exponent \$2\$", "Subtract 1 from exponent"),
            resolveStepMicroSteps(step, isPt = false)
        )

        val ptOnlyStep = SympyStep(t = "x", how = listOf("Passo unico"), howEn = emptyList())
        assertEquals(listOf("Passo unico"), resolveStepMicroSteps(ptOnlyStep, isPt = false))
    }

    @Test
    fun resolveRenderableSections_filtersEmptySectionsAndPreservesContent() {
        val result = SympyResult(
            ok = true,
            sections = listOf(
                SympySection(title = "Domínio", value = "Todos os reais \$\\mathbb{R}\$"),
                SympySection(title = "   ", value = "", latex = ""),
                SympySection(title = "Forma Fatorada", latex = "(x - 1)(x + 1)")
            )
        )

        val renderable = resolveRenderableSections(result)
        assertEquals(2, renderable.size)
        assertEquals("Domínio", renderable[0].title)
        assertEquals("Forma Fatorada", renderable[1].title)
        assertEquals("(x - 1)(x + 1)", renderable[1].latex)
    }

    @Test
    fun resolveVerificationText_prioritizesLocalizedFieldsAndSanitizesCheck() {
        val explicit = SympyResult(
            ok = true,
            verificationText = "Diferenciando \$F(x)\$ obtemos \$f(x)\$",
            verificationPt = "Ignorado",
            verificationEn = "Ignored",
            check = "✓"
        )
        assertEquals("Diferenciando \$F(x)\$ obtemos \$f(x)\$", resolveVerificationText(explicit, isPt = true))

        val byLocale = SympyResult(
            ok = true,
            verificationPt = "Verificado em PT",
            verificationEn = "Verified in EN"
        )
        assertEquals("Verificado em PT", resolveVerificationText(byLocale, isPt = true))
        assertEquals("Verified in EN", resolveVerificationText(byLocale, isPt = false))

        val checkOnly = SympyResult(ok = true, check = "✓")
        assertEquals("Resultado verificado simbolicamente", resolveVerificationText(checkOnly, isPt = true))
        assertEquals("Symbolically verified result", resolveVerificationText(checkOnly, isPt = false))
    }

    @Test
    fun resolveStepRuleTitleAndLaymanText_handleFallbacks() {
        assertEquals("Etapa 1", resolveStepRuleTitle("Passo", 0, isPt = true))
        assertEquals("Step 2", resolveStepRuleTitle("step", 1, isPt = false))
        assertEquals("Regra da Cadeia", resolveStepRuleTitle("  Regra da Cadeia  ", 0, isPt = true))

        val step = SympyStep(
            t = "",
            why = "Explicacao PT",
            whyEn = "Explanation EN"
        )
        assertEquals("Explicacao PT", resolveStepLaymanText(step, isPt = true))
        assertEquals("Explanation EN", resolveStepLaymanText(step, isPt = false))
    }

    // -------------------------------------------------------------------------
    // Single-page box-fit decisions (A4: 842pt height, 36pt margin -> 770pt usable)
    // -------------------------------------------------------------------------

    @Test
    fun decideBoxFit_fitsCurrentPage() {
        val decision = decideBoxFit(
            currentY = 120f,
            blockHeight = 140f,
            pageHeight = 842f,
            margin = 36f
        )
        assertEquals(BoxFitDecision.FITS_CURRENT_PAGE, decision)
    }

    @Test
    fun decideBoxFit_exactBottomBoundaryStillFitsCurrentPage() {
        val decision = decideBoxFit(
            currentY = 606f,
            blockHeight = 200f,
            pageHeight = 842f,
            margin = 36f
        )
        assertEquals(BoxFitDecision.FITS_CURRENT_PAGE, decision)
    }

    @Test
    fun decideBoxFit_needsNewPageWhenRemainingSpaceIsInsufficient() {
        val decision = decideBoxFit(
            currentY = 700f,
            blockHeight = 150f,
            pageHeight = 842f,
            margin = 36f
        )
        assertEquals(BoxFitDecision.NEEDS_NEW_PAGE, decision)
    }

    @Test
    fun decideBoxFit_omitsBoxWhenTallerThanSingleUsablePage() {
        val usableA4 = 842f - 36f * 2f // 770f
        assertEquals(
            BoxFitDecision.NEEDS_NEW_PAGE,
            decideBoxFit(currentY = 100f, blockHeight = usableA4, pageHeight = 842f, margin = 36f)
        )
        assertEquals(
            BoxFitDecision.OMIT_BOX_TOO_TALL,
            decideBoxFit(currentY = 36f, blockHeight = usableA4 + 1f, pageHeight = 842f, margin = 36f)
        )
    }
}

package com.ahmed.calculus.core.export

import com.ahmed.calculus.core.sympy.StepSegment
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympySection
import com.ahmed.calculus.core.sympy.SympyStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SolutionExporterTest {

    // -------------------------------------------------------------------------
    // Inline LaTeX splitting & fallback stripping
    // -------------------------------------------------------------------------

    @Test
    fun splitInlineLatex_plainTextWithoutDelimiters() {
        val parts = splitInlineLatex("Derivada simples sem formulas.")
        assertEquals(listOf(InlineLatexSegment.Text("Derivada simples sem formulas.")), parts)
    }

    @Test
    fun splitInlineLatex_singleAndMultipleInlineSpans() {
        val parts = splitInlineLatex("Substitua \$u = x^2\$ para obter \$\\int u\\,du\$.")
        assertEquals(
            listOf(
                InlineLatexSegment.Text("Substitua "),
                InlineLatexSegment.InlineMath("u = x^2"),
                InlineLatexSegment.Text(" para obter "),
                InlineLatexSegment.InlineMath("\\int u\\,du"),
                InlineLatexSegment.Text(".")
            ),
            parts
        )
    }

    @Test
    fun splitInlineLatex_displayMathBlocksAndMixedInline() {
        val input = "Considere \$x > 0\$ e a integral \$\$\\int_0^1 x^2\\,dx = \\frac{1}{3}\$\$ como exemplo."
        val parts = splitInlineLatex(input)
        assertEquals(
            listOf(
                InlineLatexSegment.Text("Considere "),
                InlineLatexSegment.InlineMath("x > 0"),
                InlineLatexSegment.Text(" e a integral "),
                InlineLatexSegment.DisplayMath("\\int_0^1 x^2\\,dx = \\frac{1}{3}"),
                InlineLatexSegment.Text(" como exemplo.")
            ),
            parts
        )
    }

    @Test
    fun splitInlineLatex_emptyInputAndEmptyMathSpans() {
        assertTrue(splitInlineLatex("").isEmpty())
        val parts = splitInlineLatex("Antes \$   \$ depois \$\$   \$\$ fim")
        assertEquals(
            listOf(InlineLatexSegment.Text("Antes  depois  fim")),
            parts
        )
    }

    @Test
    fun splitInlineLatex_unmatchedDelimiterFallsBackToPlainText() {
        val singleTrailing = splitInlineLatex("Valor aproximado \$42")
        assertEquals(
            listOf(InlineLatexSegment.Text("Valor aproximado \$42")),
            singleTrailing
        )

        val unmatchedDisplay = splitInlineLatex("Antes \$\$ sem fechar e \$x + 1\$ fim")
        assertEquals(
            listOf(
                InlineLatexSegment.Text("Antes \$\$ sem fechar e "),
                InlineLatexSegment.InlineMath("x + 1"),
                InlineLatexSegment.Text(" fim")
            ),
            unmatchedDisplay
        )

        val trailingDisplay = splitInlineLatex("Expressao \$\$")
        assertEquals(
            listOf(InlineLatexSegment.Text("Expressao \$\$")),
            trailingDisplay
        )
    }

    @Test
    fun splitInlineLatex_preservesAdjacentPunctuationInFeynmanSteps() {
        val powerRule = "The derivative of \$x^{n}\$ is \$n x^{n-1}\$: bring the exponent down and lower it by one."
        assertEquals(
            listOf(
                InlineLatexSegment.Text("The derivative of "),
                InlineLatexSegment.InlineMath("x^{n}"),
                InlineLatexSegment.Text(" is "),
                InlineLatexSegment.InlineMath("n x^{n-1}"),
                InlineLatexSegment.Text(": bring the exponent down and lower it by one.")
            ),
            splitInlineLatex(powerRule)
        )

        val quotientRule = "For a quotient: \$\\left(\\frac{f}{g}\\right)' = \\frac{f'g - fg'}{g^{2}}\$."
        assertEquals(
            listOf(
                InlineLatexSegment.Text("For a quotient: "),
                InlineLatexSegment.InlineMath("\\left(\\frac{f}{g}\\right)' = \\frac{f'g - fg'}{g^{2}}"),
                InlineLatexSegment.Text(".")
            ),
            splitInlineLatex(quotientRule)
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

    // -------------------------------------------------------------------------
    // PdfLayoutPlanner & PDF resource lifecycle (from main)
    // -------------------------------------------------------------------------

    @Test
    fun planAnswerBox_staysOnCurrentPageWhenSpaceIsSufficient() {
        val metrics = AnswerBoxMetrics(
            topPadding = 10f,
            labelHeight = 20f,
            answerHeight = 40f,
            verificationHeight = 16f,
            bottomPadding = 4f
        )
        assertEquals(90f, metrics.totalHeight, 1e-4f)

        val placement = PdfLayoutPlanner.planAnswerBox(
            currentPage = 1,
            currentY = 120f,
            metrics = metrics
        )
        assertFalse(placement.needsPageBreak)
        assertEquals(1, placement.pageNumber)
        assertEquals(120f, placement.top, 1e-4f)
        assertEquals(210f, placement.bottom, 1e-4f)
        assertTrue(placement.bottom >= placement.top)
    }

    @Test
    fun planAnswerBox_breaksToNextPageNearBottomAndNeverInvertsBounds() {
        // Page height is 842, margin is 36 => bottom printable edge is 806.
        // At y = 740, a 120pt box would overflow (740 + 120 = 860 > 806).
        val metrics = AnswerBoxMetrics(
            topPadding = 10f,
            labelHeight = 22f,
            answerHeight = 64f,
            verificationHeight = 20f,
            bottomPadding = 4f
        )
        val placement = PdfLayoutPlanner.planAnswerBox(
            currentPage = 1,
            currentY = 740f,
            metrics = metrics
        )
        assertTrue(placement.needsPageBreak)
        assertEquals(2, placement.pageNumber)
        assertEquals(PdfLayoutPlanner.MARGIN, placement.top, 1e-4f)
        assertEquals(PdfLayoutPlanner.MARGIN + 120f, placement.bottom, 1e-4f)
        assertTrue("RectF top must be <= bottom", placement.top <= placement.bottom)
    }

    @Test
    fun clampBoxBounds_neverInvertsWhenStartAndEndPagesDiffer() {
        val (top, bottom) = PdfLayoutPlanner.clampBoxBounds(
            startPage = 1,
            startY = 740f,
            endPage = 2,
            endY = 92f
        )
        assertEquals(PdfLayoutPlanner.MARGIN, top, 1e-4f)
        assertEquals(92f, bottom, 1e-4f)
        assertTrue(bottom >= top)
    }

    @Test
    fun usePdfResource_alwaysClosesOnSuccessAndOnException() {
        var closedCount = 0
        val okResult = SolutionExporter.usePdfResource(
            resource = "fake-pdf-doc",
            close = { closedCount++ },
            block = { doc -> "$doc-written" }
        )
        assertEquals("fake-pdf-doc-written", okResult)
        assertEquals(1, closedCount)

        var threw = false
        try {
            SolutionExporter.usePdfResource(
                resource = "fake-pdf-doc-2",
                close = { closedCount++ },
                block = { throw IOException("Disk full") }
            )
        } catch (_: IOException) {
            threw = true
        }
        assertTrue(threw)
        assertEquals(2, closedCount)
    }

    @Test
    fun resolveStepHeaderTitle_stripsDuplicateRawAsciiWhenProblemLatexExists() {
        assertEquals("Derivada", resolveStepHeaderTitle("derivada exp(x)", "\\frac{d}{dx}\\left(e^{x}\\right)"))
        assertEquals("Derivative", resolveStepHeaderTitle("derivative sin(x^2)", "\\frac{d}{dx}\\sin(x^2)"))
        assertEquals("Integral", resolveStepHeaderTitle("integral x*e^x", "\\int x e^x\\,dx"))
        assertEquals("Limite", resolveStepHeaderTitle("limite sin(x)/x", "\\lim_{x\\to 0}\\frac{\\sin x}{x}"))
        assertEquals("derivada exp(x)", resolveStepHeaderTitle("derivada exp(x)", ""))
        assertEquals("Equação Quadrática", resolveStepHeaderTitle("Equação Quadrática", "x^2-4=0"))
    }

    @Test
    fun resolveAnswerLatex_prioritizesRootsTexThenLatexThenResult() {
        val multiRoot = SympyResult(
            ok = true,
            rootsTex = "x_1 = -2 \\\\ x_2 = 2",
            latex = "\\{-2, 2\\}",
            result = "[-2, 2]"
        )
        assertEquals("x_1 = -2 \\\\ x_2 = 2", resolveAnswerLatex(multiRoot))

        val latexOnly = SympyResult(
            ok = true,
            rootsTex = "   ",
            latex = "  \\frac{x^2}{2}  ",
            result = "x**2/2"
        )
        assertEquals("\\frac{x^2}{2}", resolveAnswerLatex(latexOnly))

        val resultOnly = SympyResult(
            ok = true,
            rootsTex = "",
            latex = "   ",
            result = "42"
        )
        assertEquals("42", resolveAnswerLatex(resultOnly))

        val allBlank = SympyResult(ok = true, rootsTex = " ", latex = "", result = "  ")
        assertEquals("", resolveAnswerLatex(allBlank))
    }

    @Test
    fun resolveStepFallbackMixedText_serializesSegsAndStripsOuterDollars() {
        val step = SympyStep(
            t = "Texto em portugues ignorado quando segs existe",
            ar = "نص عربي لا يظهر",
            en = "English fallback ignored when segs exists",
            segs = listOf(
                StepSegment(k = "t", v = "  Substitua "),
                StepSegment(k = "m", v = " \$u = x^2\$ "),
                StepSegment(k = "t", v = "na integral"),
                StepSegment(k = "m", v = "\$\$\\int u\\,du\$\$"),
                StepSegment(k = "m", v = " \$\$  \$\$ "),
                StepSegment(k = "t", v = "   ")
            )
        )

        val serialized = resolveStepFallbackMixedText(step, isPt = false)
        assertEquals("Substitua \$u = x^2\$ na integral \$\\int u\\,du\$", serialized)
        assertEquals(
            listOf(
                InlineLatexSegment.Text("Substitua "),
                InlineLatexSegment.InlineMath("u = x^2"),
                InlineLatexSegment.Text(" na integral "),
                InlineLatexSegment.InlineMath("\\int u\\,du")
            ),
            splitInlineLatex(serialized)
        )
    }

    @Test
    fun resolveStepFallbackMixedText_usesLocalizedFallbackWithoutArabicOrPortugueseLeakage() {
        val bilingualStep = SympyStep(
            t = "  Fatore o polinômio \$x^2 - 4\$  ",
            ar = "حلل كثير الحدود",
            en = "  Factor the polynomial \$x^2 - 4\$  "
        )
        assertEquals("Fatore o polinômio \$x^2 - 4\$", resolveStepFallbackMixedText(bilingualStep, isPt = true))
        val enOutput = resolveStepFallbackMixedText(bilingualStep, isPt = false)
        assertEquals("Factor the polynomial \$x^2 - 4\$", enOutput)
        assertFalse(enOutput.contains("Fatore"))
        assertFalse(enOutput.any { it in '\u0600'..'\u06FF' })

        val ptOnlyStep = SympyStep(
            t = "Simplifique a expressão",
            ar = "بسّط التعبير",
            en = "   "
        )
        assertEquals("Simplifique a expressão", resolveStepFallbackMixedText(ptOnlyStep, isPt = false))

        val blankSegsStep = SympyStep(
            t = "Passo PT",
            ar = "خطوة",
            en = "Step EN",
            segs = listOf(StepSegment(k = "m", v = " \$\$ "), StepSegment(k = "t", v = "  "))
        )
        assertEquals("Step EN", resolveStepFallbackMixedText(blankSegsStep, isPt = false))
        assertEquals("Passo PT", resolveStepFallbackMixedText(blankSegsStep, isPt = true))
    }
}

package com.ahmed.calculus.core.i18n

import com.ahmed.calculus.core.sympy.SympyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TranslatorTest {

    private lateinit var translator: Translator
    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    @Before
    fun setUp() {
        val loaded = Translator.fromAssetFileOrNull()
        assertNotNull("Could not locate i18n_pt_en.json from JVM test working dir", loaded)
        translator = loaded!!
    }

    private fun assertZeroArabic(label: String, text: String) {
        assertFalse(
            "Arabic characters leaked in [$label]: $text",
            arabicRegex.containsMatchIn(text)
        )
    }

    private fun assertAllFieldsTranslated(rawJson: String, opName: String) {
        for (lang in listOf("pt-BR", "en")) {
            val parsed = translator.translateSympyResult(SympyResult.fromJson(rawJson), lang)
            assertZeroArabic("$opName/$lang title", parsed.title)
            assertZeroArabic("$opName/$lang result", parsed.result)
            assertZeroArabic("$opName/$lang check", parsed.check)
            assertZeroArabic("$opName/$lang latex", parsed.latex)
            assertZeroArabic("$opName/$lang rootsTex", parsed.rootsTex)
            assertZeroArabic("$opName/$lang errRaw", parsed.errRaw)
            assertZeroArabic("$opName/$lang errorMessage", parsed.errorMessage)
            assertZeroArabic("$opName/$lang problem", parsed.problem)
            assertZeroArabic("$opName/$lang expected", parsed.expected)
            assertZeroArabic("$opName/$lang problemLatex", parsed.problemLatex)
            assertZeroArabic("$opName/$lang verificationLatex", parsed.verificationLatex)
            assertZeroArabic("$opName/$lang verificationText", parsed.verificationText)
            assertZeroArabic("$opName/$lang verificationPt", parsed.verificationPt)
            assertZeroArabic("$opName/$lang verificationEn", parsed.verificationEn)
            parsed.steps.forEachIndexed { idx, s ->
                assertZeroArabic("$opName/$lang step[$idx].t", s.t)
                assertZeroArabic("$opName/$lang step[$idx].ar", s.ar)
                assertZeroArabic("$opName/$lang step[$idx].en", s.en)
                assertZeroArabic("$opName/$lang step[$idx].rule", s.rule)
                assertZeroArabic("$opName/$lang step[$idx].why", s.why)
                assertZeroArabic("$opName/$lang step[$idx].whyEn", s.whyEn)
                assertZeroArabic("$opName/$lang step[$idx].formulaLatex", s.formulaLatex)
                assertZeroArabic("$opName/$lang step[$idx].substitutionLatex", s.substitutionLatex)
                assertZeroArabic("$opName/$lang step[$idx].stepLatex", s.stepLatex)
                assertZeroArabic("$opName/$lang step[$idx].laymanText", s.laymanText)
                assertZeroArabic("$opName/$lang step[$idx].laymanPt", s.laymanPt)
                assertZeroArabic("$opName/$lang step[$idx].laymanEn", s.laymanEn)
                s.how.forEach { assertZeroArabic("$opName/$lang step[$idx].how", it) }
                s.howEn.forEach { assertZeroArabic("$opName/$lang step[$idx].howEn", it) }
                s.segs.forEach { assertZeroArabic("$opName/$lang step[$idx].seg", it.v) }
            }
            parsed.sections.forEachIndexed { idx, sec ->
                assertZeroArabic("$opName/$lang section[$idx].title", sec.title)
                assertZeroArabic("$opName/$lang section[$idx].value", sec.value)
                assertZeroArabic("$opName/$lang section[$idx].latex", sec.latex)
            }
            parsed.textbook?.let { tb ->
                assertZeroArabic("$opName/$lang textbook.given", tb.given)
                assertZeroArabic("$opName/$lang textbook.required", tb.required)
                assertZeroArabic("$opName/$lang textbook.answer", tb.answer)
                tb.solution.forEach { assertZeroArabic("$opName/$lang textbook.solution", it) }
            }
            parsed.suggest.forEach { sg ->
                assertZeroArabic("$opName/$lang suggest.l", sg.l)
            }
        }
    }

    @Test
    fun normArabic_stripsDiacriticsAndNormalizesLetters() {
        assertEquals("المشتقه الاولي", Translator.normArabic("المُشْتَقَّةُ الأُولَى"))
        assertEquals("الداله", Translator.normArabic("الدالة"))
        assertEquals("باي", Translator.normArabic("بـاي"))
    }

    @Test
    fun arabicIndicDigitsAndPunctuationNormalized() {
        val out = translator.translateText("القيمة = ١٢٫٥، هل هذا صحيح؟", "pt-BR")
        assertZeroArabic("digits", out)
        assertTrue("Expected 12.5 in $out", out.contains("12.5"))
        assertTrue("Expected ? in $out", out.contains("?"))
    }

    @Test
    fun rulesAndWhyTranslatedToPortugueseAndEnglish() {
        val ptRule = translator.translateRule("Product rule", "قاعدة الضرب", "pt-BR")
        assertEquals("Regra do produto", ptRule)
        val enRule = translator.translateRule("Product rule", "قاعدة الضرب", "en")
        assertEquals("Product rule", enRule)

        val ptWhy = translator.translateWhy(
            whyEn = "The derivative of \$x^{n}\$ is \$n x^{n-1}\$: bring the exponent down and lower it by one.",
            whyAr = "لأن مشتقة \$x^{n}\$ هي \$n x^{n-1}\$",
            lang = "pt-BR"
        )
        assertZeroArabic("whyPt", ptWhy)
        assertTrue("Expected Portuguese why explanation, got: $ptWhy", ptWhy.contains("derivada"))
    }

    @Test
    fun diffPayload_translatedCompletelyInPtAndEn() {
        val diffJson = """
        {
          "ok": true,
          "title": "مشتقة x^3·sin(x)",
          "steps": [
            {
              "t": "قاعدة الضرب: (u·v)' = u'v + u v'  حيث u = x^3 ، v = sin(x)",
              "ar": "قاعدة الضرب",
              "en": "Product rule",
              "segs": [
                {"k": "t", "v": "قاعدة الضرب: (u·v)' = u'v + u v' حيث"},
                {"k": "m", "v": "u = x^{3}"},
                {"k": "t", "v": "،"},
                {"k": "m", "v": "v = \\sin{\\left(x \\right)}"}
              ],
              "why": "لما يكون حاصل ضرب دالتين، مش بنشتق كل واحدة لوحدها: $(fg)' = f'g + fg'$.",
              "whyEn": "For a product of two functions: $(fg)' = f'g + fg'$. Each factor is differentiated in turn."
            }
          ],
          "result": "3·x^2·sin(x) + x^3·cos(x)",
          "check": "تم التحقق من النتيجة ✓",
          "textbook": {
            "given": "f(x) = x^3*sin(x)",
            "required": "المشتقة f'(x)",
            "solution": ["قاعدة الضرب: (u·v)' = u'v + u v'"],
            "answer": "3·x^2·sin(x) + x^3·cos(x)"
          }
        }
        """.trimIndent()
        assertAllFieldsTranslated(diffJson, "diff")

        val ptRes = translator.translateSympyResult(SympyResult.fromJson(diffJson), "pt-BR")
        val step0 = ptRes.steps[0]
        assertEquals("Regra do produto", step0.rule)
        assertTrue(step0.why.contains("produto"))
        assertEquals("u = x^{3}", step0.segs[1].v)
    }

    @Test
    fun integralPayload_withHowAndBounds_translatedCompletely() {
        val intJson = """
        {
          "ok": true,
          "title": "تكامل",
          "steps": [
            {
              "t": "المطلوب: ∫ x·exp(x) dx",
              "ar": "خطوة",
              "en": "Step",
              "segs": [{"k": "m", "v": "\\int x e^{x}\\, dx"}]
            },
            {
              "t": "بالتجزيء ∫u dv = u·v − ∫v du ، نختار u = x (نشتقها) و dv = exp(x) dx (نكاملها)",
              "ar": "التكامل بالأجزاء",
              "en": "Integration by parts",
              "segs": [
                {"k": "t", "v": "بالتجزيء ∫u dv = u·v − ∫v du ، نختار"},
                {"k": "m", "v": "u = x"},
                {"k": "t", "v": "(نشتقها) و"},
                {"k": "m", "v": "dv = e^{x} dx"},
                {"k": "t", "v": "(نكاملها)"}
              ],
              "why": "لما يكون حاصل ضرب: $\\int u\\,dv = uv - \\int v\\,du$",
              "whyEn": "For a product: $\\int u\\,dv = uv - \\int v\\,du$. Pick ${'$'}u$ so it gets simpler when differentiated.",
              "how": [
                "نشتق ${'$'}u$: $\\frac{d}{dx}(x) = 1$ يعني ${'$'}du = 1\\,dx$",
                "نكامل ${'$'}dv$: $\\int e^{x}\\,dx = e^{x}$ يعني ${'$'}v = e^{x}$"
              ],
              "howEn": [
                "Differentiate ${'$'}u$: $\\frac{d}{dx}(x) = 1$, so ${'$'}du = 1\\,dx$",
                "Integrate ${'$'}dv$: $\\int e^{x}\\,dx = e^{x}$, so ${'$'}v = e^{x}$"
              ]
            }
          ],
          "result": "(x - 1)·e^x + C",
          "check": "تم التحقق من النتيجة ✓",
          "textbook": {
            "given": "f(x) = x*e^x",
            "required": "∫ f(x) dx",
            "solution": ["الدالة الأصلية: (x - 1)·e^x + C"],
            "answer": "(x - 1)·e^x + C"
          }
        }
        """.trimIndent()
        assertAllFieldsTranslated(intJson, "int")

        val enRes = translator.translateSympyResult(SympyResult.fromJson(intJson), "en")
        val howEn0 = enRes.steps[1].how[0]
        assertTrue(howEn0.startsWith("Differentiate"))
    }

    @Test
    fun limitSolveMatrixOdeUnitsPayloads_translatedCompletely() {
        val limitJson = """
        {
          "ok": true,
          "title": "نهاية",
          "steps": [
            {
              "t": "نهاية sin(x)/x لما x تقرب من 0",
              "ar": "خطوة",
              "en": "Step",
              "segs": [{"k": "t", "v": "نهاية"}, {"k": "m", "v": "\\frac{\\sin(x)}{x}"}, {"k": "t", "v": "لما"}, {"k": "m", "v": "x"}, {"k": "t", "v": "تقرب من 0"}]
            },
            {
              "t": "نهاية أساسية معروفة عند 0: sin(v)/v = 1",
              "ar": "نهاية أساسية معروفة",
              "en": "Standard limit",
              "segs": [{"k": "t", "v": "نهاية أساسية معروفة عند 0: sin(v)/v = 1"}],
              "why": "نهاية معروفة",
              "whyEn": "A known standard limit (like $\\frac{\\sin x}{x} = 1$) is used as is."
            }
          ],
          "result": "1",
          "check": "✓"
        }
        """.trimIndent()
        assertAllFieldsTranslated(limitJson, "limit")

        val solveJson = """
        {
          "ok": true,
          "title": "حل معادلة",
          "steps": [
            {
              "t": "ننقل كل الحدود لطرف واحد: x^2 - 5·x + 6 = 0",
              "ar": "نقل الحدود",
              "en": "Move terms",
              "segs": [{"k": "t", "v": "ننقل كل الحدود لطرف واحد:"}, {"k": "m", "v": "x^2 - 5x + 6 = 0"}],
              "why": "ننقل كل الحدود",
              "whyEn": "Move all terms to one side so the equation is $=0$."
            }
          ],
          "result": "x = 2 ، x = 3",
          "check": "تم التحقق بالتعويض في المعادلة ✓",
          "textbook": {"given": "x^2-5*x+6=0", "required": "قيم المجهول", "solution": ["الحلول: x = 2 ، x = 3"], "answer": "x = 2 ، x = 3"}
        }
        """.trimIndent()
        assertAllFieldsTranslated(solveJson, "solve")

        val matrixJson = """
        {
          "ok": true,
          "title": "det(A)",
          "steps": [
            {"t": "المصفوفة", "ar": "المصفوفة", "en": "المصفوفة", "segs": [{"k": "m", "v": "\\begin{matrix}1&2\\\\3&4\\end{matrix}"}]},
            {"t": "قاعدة المحدد 2×2", "ar": "قاعدة المحدد 2×2", "en": "قاعدة المحدد 2×2", "segs": [{"k": "t", "v": "المحدد = حاصل ضرب القطر الرئيسي − حاصل ضرب القطر الثانوي"}]}
          ],
          "result": "-2",
          "check": ""
        }
        """.trimIndent()
        assertAllFieldsTranslated(matrixJson, "matrix")

        val matrixEigErrJson = """
        {"ok": false, "title": "", "steps": [], "result": "⚠ الأرقام بس هنا", "check": "", "error": true, "err_raw": "⚠ الأرقام بس هنا "}
        """.trimIndent()
        assertAllFieldsTranslated(matrixEigErrJson, "matrix_eig_err")
        val ptEig = translator.translateSympyResult(SympyResult.fromJson(matrixEigErrJson), "pt-BR")
        assertTrue(ptEig.result.contains("Apenas"))

        val odeJson = """
        {
          "ok": true,
          "title": "معادلة تفاضلية",
          "steps": [
            {"t": "المعادلة المميزة", "ar": "المعادلة المميزة", "en": "المعادلة المميزة", "segs": [{"k": "m", "v": "r+2=0"}, {"k": "t", "v": "نفرض أن الحل دالة أسية"}]}
          ],
          "result": "y = C1·e^(-2·x)",
          "check": "تم التحقق بالتعويض في المعادلة ✓"
        }
        """.trimIndent()
        assertAllFieldsTranslated(odeJson, "ode")

        val unitsJson = """
        {
          "ok": true,
          "title": "حساب بالوحدات",
          "steps": [
            {"t": "نحوّل كل وحدة لوحدات SI الأساسية (m, kg, s, A, K) ونحسب الأرقام", "ar": "تحويل الوحدات", "en": "Unit conversion", "segs": [{"k": "t", "v": "نحوّل كل وحدة لوحدات"}]}
          ],
          "result": "27.7778 m/s",
          "check": ""
        }
        """.trimIndent()
        assertAllFieldsTranslated(unitsJson, "units")
    }

    @Test
    fun practiceCheckOverviewAndErrorPayloads_translatedCompletely() {
        val practiceJson = """
        {
          "ok": true,
          "title": "تدريب",
          "steps": [],
          "result": "",
          "problem": "اشتق: x^3·sin(x)",
          "expr": "x^3*sin(1*x)",
          "topic": "diff",
          "level": 2,
          "practice": true,
          "textbook": {"given": "diff:2", "required": "تدريب", "solution": [], "answer": ""},
          "check": ""
        }
        """.trimIndent()
        assertAllFieldsTranslated(practiceJson, "practice")
        val ptPractice = translator.translateSympyResult(SympyResult.fromJson(practiceJson), "pt-BR")
        assertTrue(ptPractice.problem.contains("Derive"))

        val checkWrongJson = """
        {"ok": true, "correct": false, "expected": "2·x", "title": "نتيجة التدريب", "steps": [], "result": "إجابة غير صحيحة، الصح: 2·x", "check": ""}
        """.trimIndent()
        assertAllFieldsTranslated(checkWrongJson, "check_wrong")

        val overviewJson = """
        {
          "ok": true,
          "title": "نظرة شاملة على: sin(x)",
          "steps": [],
          "result": "sin(x)",
          "check": "",
          "sections": [
            {"title": "الصورة المبسطة", "value": "sin(x)"},
            {"title": "النهاية عند ∞", "value": "مش موجودة (الدالة مش معرّفة عند ∞)"}
          ],
          "suggest": [
            {"l": "اشتق", "k": "diff", "a": "sin(x)"},
            {"l": "كامل", "k": "int", "a": "sin(x)"},
            {"l": "بسّط", "k": "simplify", "a": "sin(x)"},
            {"l": "حلل", "k": "factor", "a": "sin(x)"},
            {"l": "ارسم", "k": "plot", "a": "sin(x)", "b": "-10", "c": "10"},
            {"l": "تايلور", "k": "taylor", "a": "sin(x)", "b": "0", "c": "5"},
            {"l": "جذور f=0", "k": "solve", "a": "sin(x)=0"},
            {"l": "عظمى/صغرى", "k": "crit", "a": "sin(x)"}
          ]
        }
        """.trimIndent()
        assertAllFieldsTranslated(overviewJson, "overview")

        val errorsJson = """
        {
          "ok": false,
          "title": "مقدرتش أحل المسألة دي",
          "steps": [],
          "result": "مفيش ناتج للعملية دي",
          "check": "",
          "error": true,
          "err_raw": "المسألة أخدت وقت طويل"
        }
        """.trimIndent()
        assertAllFieldsTranslated(errorsJson, "errors")
    }

    @Test
    fun appStringsContainZeroArabic() {
        for (ui in listOf(AppStrings.PtBr, AppStrings.En)) {
            assertZeroArabic("appName", ui.appName)
            assertZeroArabic("navCalculator", ui.navCalculator)
            assertZeroArabic("navGraph", ui.navGraph)
            assertZeroArabic("navTools", ui.navTools)
            assertZeroArabic("navLibrary", ui.navLibrary)
            assertZeroArabic("navSettings", ui.navSettings)
            assertZeroArabic("showStepsCount", ui.showStepsCount(5))
            assertZeroArabic("settingsAboutOffline", ui.settingsAboutOffline)
        }
    }

    @Test
    fun pedagogyFields_preservedAndLocalizedInPtAndEn() {
        val rawJson = """
        {
          "ok": true,
          "title": "مشتقة exp(x)",
          "result": "exp(x)",
          "latex": "e^{x}",
          "check": "✓",
          "problemLatex": "\\frac{d}{dx}\\left(e^{x}\\right)",
          "verificationLatex": "\\frac{d}{dx}\\left(e^{x}\\right) = e^{x}",
          "verificationPt": "Verificação: a derivada obtida passo a passo coincide com a diferenciação simbólica.",
          "verificationEn": "Verification: the step-by-step derivative matches symbolic differentiation.",
          "steps": [
            {
              "t": "(e^u)' = e^u·u' ، هنا u = x",
              "ar": "مشتقة الأسية",
              "en": "Exponential rule",
              "formulaLatex": "\\frac{d}{dx}\\left(e^{u}\\right) = e^{u}\\cdot u'",
              "substitutionLatex": "u = x",
              "stepLatex": "\\frac{d}{dx}\\left(e^{u}\\right) = e^{u}\\cdot u' \\quad \\left(u = x\\right)",
              "laymanPt": "A função exponencial repete a si mesma ao ser derivada, multiplicada pela derivada do expoente.",
              "laymanEn": "The exponential function repeats itself when differentiated, multiplied by the derivative of its exponent.",
              "segs": [{"k": "m", "v": "\\frac{d}{dx}\\left(e^{u}\\right) = e^{u}\\cdot u'"}]
            },
            {
              "t": "مشتقة x = 1",
              "ar": "خطوة",
              "en": "Inner derivative",
              "formulaLatex": "\\frac{d}{dx}\\left(x\\right) = 1",
              "stepLatex": "\\frac{d}{dx}\\left(x\\right) = 1",
              "laymanPt": "Calculamos a derivada da expressão interna em relação à variável independente.",
              "laymanEn": "Compute the derivative of the inner expression with respect to the independent variable.",
              "segs": [{"k": "m", "v": "\\frac{d}{dx}\\left(x\\right) = 1"}]
            },
            {
              "t": "إذن: (exp(x))' = exp(x)",
              "ar": "النتيجة",
              "en": "Final conclusion",
              "stepLatex": "\\frac{d}{dx}\\left(e^{x}\\right) = e^{x}",
              "laymanPt": "Reunimos os cálculos das etapas anteriores para escrever a conclusão final.",
              "laymanEn": "Bring together the results of the previous steps to state the final conclusion.",
              "segs": [{"k": "t", "v": "إذن:"}, {"k": "m", "v": "\\frac{d}{dx}\\left(e^{x}\\right) = e^{x}"}]
            }
          ]
        }
        """.trimIndent()

        assertAllFieldsTranslated(rawJson, "pedagogy_exp")

        val ptRes = translator.translateSympyResult(SympyResult.fromJson(rawJson), "pt-BR")
        assertEquals("\\frac{d}{dx}\\left(e^{x}\\right)", ptRes.problemLatex)
        assertEquals("\\frac{d}{dx}\\left(e^{x}\\right) = e^{x}", ptRes.verificationLatex)
        assertTrue(ptRes.verificationText.startsWith("Verificação:"))
        assertEquals("Derivada interna", ptRes.steps[1].rule)
        assertEquals("\\frac{d}{dx}\\left(x\\right) = 1", ptRes.steps[1].stepLatex)
        assertTrue(ptRes.steps[1].laymanText.contains("derivada"))
        assertEquals("Conclusão final", ptRes.steps[2].rule)
        assertEquals("\\frac{d}{dx}\\left(e^{x}\\right) = e^{x}", ptRes.steps[2].stepLatex)

        val enRes = translator.translateSympyResult(SympyResult.fromJson(rawJson), "en")
        assertEquals("\\frac{d}{dx}\\left(e^{x}\\right)", enRes.problemLatex)
        assertTrue(enRes.verificationText.startsWith("Verification:"))
        assertEquals("Inner derivative", enRes.steps[1].rule)
        assertTrue(enRes.steps[1].laymanText.contains("Compute the derivative"))
        assertEquals("Final conclusion", enRes.steps[2].rule)
    }

    @Test
    fun latexFields_stripInjectedArabicWhilePreservingValidAsciiLatex() {
        val arabicLatexJson = """
        {
          "ok": true,
          "title": "نظرة شاملة",
          "result": "x^2 - 1",
          "latex": "x^{2} - 1 \\text{ المشتقة}",
          "rootsTex": "x = -1, \\; x = 1 \\text{ الجذور}",
          "problemLatex": "\\frac{d}{dx}\\left(x^{2}\\right) \\text{ مسألة}",
          "verificationLatex": "2x = 2x \\text{ تحقق}",
          "sections": [
            {"title": "الصورة المبسطة", "value": "x^2 - 1", "latex": "x^{2} - 1 \\text{ مبسط}"},
            {"title": "المشتقة الأولى", "value": "2x", "latex": "\\frac{d}{dx}  \\left(x^{2} - 1\\right) = 2x"}
          ]
        }
        """.trimIndent()

        assertAllFieldsTranslated(arabicLatexJson, "arabic_latex")

        for (lang in listOf("pt-BR", "en")) {
            val res = translator.translateSympyResult(SympyResult.fromJson(arabicLatexJson), lang)
            assertTrue("Expected x^{2} - 1 in latex: ${res.latex}", res.latex.contains("x^{2} - 1"))
            assertTrue("Expected x = -1 in rootsTex: ${res.rootsTex}", res.rootsTex.contains("x = -1"))
            assertTrue("Expected \\frac{d}{dx} in problemLatex: ${res.problemLatex}", res.problemLatex.contains("\\frac{d}{dx}"))
            assertTrue("Expected 2x = 2x in verificationLatex: ${res.verificationLatex}", res.verificationLatex.contains("2x = 2x"))
            assertTrue("Expected x^{2} - 1 in section[0].latex: ${res.sections[0].latex}", res.sections[0].latex.contains("x^{2} - 1"))
            // Pure ASCII LaTeX spacing must remain untouched when no Arabic is present.
            assertEquals("\\frac{d}{dx}  \\left(x^{2} - 1\\right) = 2x", res.sections[1].latex)
        }

        val pureLatexJson = """
        {
          "ok": true,
          "title": "Derivative",
          "result": "2x",
          "latex": "2x  +  0",
          "rootsTex": "x = 0  ,\\;  x = 1",
          "problemLatex": "\\frac{d}{dx}  \\left(x^{2}\\right)",
          "verificationLatex": "\\frac{d}{dx}  \\left(x^{2}\\right) = 2x",
          "sections": [
            {"title": "Simplified", "value": "2x", "latex": "2x  +  0"}
          ]
        }
        """.trimIndent()

        val pureRes = translator.translateSympyResult(SympyResult.fromJson(pureLatexJson), "pt-BR")
        assertEquals("2x  +  0", pureRes.latex)
        assertEquals("x = 0  ,\\;  x = 1", pureRes.rootsTex)
        assertEquals("\\frac{d}{dx}  \\left(x^{2}\\right)", pureRes.problemLatex)
        assertEquals("\\frac{d}{dx}  \\left(x^{2}\\right) = 2x", pureRes.verificationLatex)
        assertEquals("2x  +  0", pureRes.sections[0].latex)
    }

    @Test
    fun semanticRuleTitles_neverFallBackToPasso() {
        val rules = listOf(
            "Problem statement" to "Enunciado do problema",
            "Inner derivative" to "Derivada interna",
            "Substitute into formula" to "Substituir na fórmula",
            "Antiderivative" to "Primitiva",
            "Quadratic setup" to "Equação quadrática",
            "Factor equation" to "Fatoração da equação",
            "Solution set" to "Conjunto solução",
            "Final conclusion" to "Conclusão final",
            "Intermediate result" to "Resultado intermediário"
        )
        for ((enTitle, expectedPt) in rules) {
            val got = translator.translateRule(enTitle, "", "pt-BR")
            assertEquals("Rule translation mismatch for $enTitle", expectedPt, got)
            assertFalse("Rule should not be vague Passo: $enTitle", got == "Passo")
        }
    }

    @Test
    fun verificationAndLayman_fallbackWhenOptionalFieldsAbsent() {
        val legacyJson = """
        {
          "ok": true,
          "title": "مشتقة x^2",
          "result": "2·x",
          "check": "تم التحقق من النتيجة ✓",
          "steps": [
            {
              "t": "قاعدة القوة",
              "ar": "قاعدة القوة",
              "en": "Power rule",
              "why": "لأن مشتقة x^n هي n x^(n-1)",
              "whyEn": "The derivative of ${'$'}x^{n}${'$'} is ${'$'}n x^{n-1}${'$'}: bring the exponent down and lower it by one."
            }
          ]
        }
        """.trimIndent()

        val ptRes = translator.translateSympyResult(SympyResult.fromJson(legacyJson), "pt-BR")
        assertTrue("Expected verificationText fallback to translated check", ptRes.verificationText.contains("verificado"))
        assertTrue("Expected laymanText fallback to translated why", ptRes.steps[0].laymanText.contains("derivada"))
    }

    @Test
    fun asciiAndLatexFastPaths_returnOriginalInstanceUntouched() {
        val asciiText = "Differentiate  x^2 + 3*x  with respect to x"
        val latex = "\\frac{d}{dx}  \\left(x^{2} + 1\\right) = 2x"
        val alreadyNormArabic = "المشتقه الاولي"

        assertSame(asciiText, translator.translateText(asciiText, "pt-BR"))
        assertSame(asciiText, translator.translateText(asciiText, "en"))
        assertSame(asciiText, Translator.normalizeDigitsAndPunct(asciiText))
        assertSame(latex, Translator.sanitizeLatex(latex))
        assertSame(alreadyNormArabic, Translator.normArabic(alreadyNormArabic))
    }

    @Test
    fun wordTrie_prefersLongestMatchAndFallsBackWhenLongerBranchDiverges() {
        val custom = Translator(
            """
            {
              "phrases": {
                "قاعده": ["regra", "rule"],
                "قاعده الضرب": ["regra do produto", "product rule"],
                "قاعده الضرب الثلاثيه": ["regra do produto triplo", "triple product rule"],
                "البسيطه": ["simples", "simple"]
              }
            }
            """.trimIndent()
        )

        assertEquals(
            "regra do produto triplo",
            custom.translateText("قاعدة الضرب الثلاثية", "pt-BR")
        )
        assertEquals(
            "triple product rule",
            custom.translateText("قاعدة الضرب الثلاثية", "en")
        )
        // Diverges after 2 words: should match 2-word phrase + 1-word phrase.
        assertEquals(
            "regra do produto simples",
            custom.translateText("قاعدة الضرب البسيطة", "pt-BR")
        )
        assertEquals(
            "product rule simple",
            custom.translateText("قاعدة الضرب البسيطة", "en")
        )
    }

    @Test
    fun overrides_takePrecedenceOverPhrasesOnCollisions() {
        val custom = Translator(
            """
            {
              "phrases": {
                "داله": ["função antiga", "old function"],
                "قاعده السلسله": ["regra antiga", "old chain rule"]
              },
              "overrides": {
                "داله": ["função nova", "new function"],
                "قاعده السلسله": ["regra da cadeia", "chain rule"]
              }
            }
            """.trimIndent()
        )

        assertEquals("função nova", custom.translateText("دالة", "pt-BR"))
        assertEquals("new function", custom.translateText("دالة", "en"))
        assertEquals("regra da cadeia", custom.translateText("قاعدة السلسلة", "pt-BR"))
        assertEquals("chain rule", custom.translateText("قاعدة السلسلة", "en"))
    }

    @Test
    fun unnormalizedCustomJsonKeys_normalizeAndMatchAtLookup() {
        val custom = Translator(
            """
            {
              "phrases": {
                "  المُشْتَقَّةُ الأُولَى  ": ["primeira derivada", "first derivative"],
                "بـاي": ["pi", "pi"],
                " إِحْدَى  الدَّالَّةِ ": ["uma função", "one function"]
              }
            }
            """.trimIndent()
        )

        assertEquals("primeira derivada", custom.translateText("المشتقة الأولى", "pt-BR"))
        assertEquals("first derivative", custom.translateText("المشتقه الاولي", "en"))
        assertEquals("pi", custom.translateText("باي", "pt-BR"))
        assertEquals("uma função", custom.translateText("احدي الداله", "pt-BR"))
    }

    @Test
    fun digitsPunctuationAndBidiWithoutArabicLetters_stillNormalized() {
        val arabicIndic = "x = ١٢٫٥، y = ٣٤؛ z = ٠؟"
        val extendedIndic = "v = ۵۶٫۷۸"
        val bidiOnly = "\u200E2x  +  1\u200F"

        val out1 = translator.translateText(arabicIndic, "pt-BR")
        assertZeroArabic("arabicIndicOnly", out1)
        assertEquals("x = 12.5, y = 34; z = 0?", out1)

        val out2 = translator.translateText(extendedIndic, "en")
        assertZeroArabic("extendedIndicOnly", out2)
        assertEquals("v = 56.78", out2)

        val out3 = translator.translateText(bidiOnly, "pt-BR")
        assertZeroArabic("bidiOnly", out3)
        assertEquals("2x  +  1", out3)
    }

    @Test
    fun prefixAndDefiniteArticleFallback_translatedWithZeroArabicLeakage() {
        val custom = Translator(
            """
            {
              "phrases": {
                "داله": ["função", "function"],
                "نهايه": ["limite", "limit"],
                "مشتقه": ["derivada", "derivative"]
              }
            }
            """.trimIndent()
        )

        val ptConj = custom.translateText("ودالة فنهاية بمشتقة لدالة", "pt-BR")
        assertZeroArabic("prefixPt", ptConj)
        assertEquals("e função então limite com derivada para função", ptConj)

        val enConj = custom.translateText("ودالة فنهاية بمشتقة لدالة", "en")
        assertZeroArabic("prefixEn", enConj)
        assertEquals("and function so limit by derivative to function", enConj)

        val ptAl = custom.translateText("الدالة النهاية كلمةغيرمعروفة", "pt-BR")
        assertZeroArabic("alFallbackPt", ptAl)
        assertEquals("função limite", ptAl)

        val enAl = custom.translateText("الدالة النهاية كلمةغيرمعروفة", "en")
        assertZeroArabic("alFallbackEn", enAl)
        assertEquals("function limit", enAl)
    }
}

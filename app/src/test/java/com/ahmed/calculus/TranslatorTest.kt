package com.ahmed.calculus.core.i18n

import com.ahmed.calculus.core.sympy.SympyResult
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
            val outJson = translator.translateSympyJson(rawJson, lang)
            assertZeroArabic("$opName/$lang JSON", outJson)

            val parsed = translator.translateSympyResult(SympyResult.fromJson(rawJson), lang)
            assertZeroArabic("$opName/$lang title", parsed.title)
            assertZeroArabic("$opName/$lang result", parsed.result)
            assertZeroArabic("$opName/$lang check", parsed.check)
            assertZeroArabic("$opName/$lang errRaw", parsed.errRaw)
            assertZeroArabic("$opName/$lang errorMessage", parsed.errorMessage)
            assertZeroArabic("$opName/$lang problem", parsed.problem)
            assertZeroArabic("$opName/$lang expected", parsed.expected)
            parsed.steps.forEachIndexed { idx, s ->
                assertZeroArabic("$opName/$lang step[$idx].t", s.t)
                assertZeroArabic("$opName/$lang step[$idx].ar", s.ar)
                assertZeroArabic("$opName/$lang step[$idx].en", s.en)
                assertZeroArabic("$opName/$lang step[$idx].rule", s.rule)
                assertZeroArabic("$opName/$lang step[$idx].why", s.why)
                assertZeroArabic("$opName/$lang step[$idx].whyEn", s.whyEn)
                s.how.forEach { assertZeroArabic("$opName/$lang step[$idx].how", it) }
                s.howEn.forEach { assertZeroArabic("$opName/$lang step[$idx].howEn", it) }
                s.segs.forEach { assertZeroArabic("$opName/$lang step[$idx].seg", it.v) }
            }
            parsed.sections.forEach { sec ->
                assertZeroArabic("$opName/$lang section.title", sec.title)
                assertZeroArabic("$opName/$lang section.value", sec.value)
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

        val ptObj = JSONObject(translator.translateSympyJson(diffJson, "pt-BR"))
        val step0 = ptObj.getJSONArray("steps").getJSONObject(0)
        assertEquals("Regra do produto", step0.getString("rule"))
        assertTrue(step0.getString("why").contains("produto"))
        assertEquals("u = x^{3}", step0.getJSONArray("segs").getJSONObject(1).getString("v"))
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

        val enObj = JSONObject(translator.translateSympyJson(intJson, "en"))
        val howEn0 = enObj.getJSONArray("steps").getJSONObject(1).getJSONArray("how").getString(0)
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
        val ptEig = JSONObject(translator.translateSympyJson(matrixEigErrJson, "pt-BR"))
        assertTrue(ptEig.getString("result").contains("Apenas"))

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
        val ptPractice = JSONObject(translator.translateSympyJson(practiceJson, "pt-BR"))
        assertTrue(ptPractice.getString("problem").contains("Derive"))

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

        val ptJson = JSONObject(translator.translateSympyJson(rawJson, "pt-BR"))
        assertEquals("\\frac{d}{dx}\\left(e^{x}\\right)", ptJson.getString("problemLatex"))
        assertTrue(ptJson.getString("verificationText").startsWith("Verificação:"))
        val ptStep1 = ptJson.getJSONArray("steps").getJSONObject(1)
        assertEquals("Derivada interna", ptStep1.getString("rule"))
        assertEquals("\\frac{d}{dx}\\left(x\\right) = 1", ptStep1.getString("stepLatex"))
        assertTrue(ptStep1.getString("laymanText").contains("derivada"))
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
}

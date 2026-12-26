package com.ahmed.calculus.ui.screens.tools

import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ToolsTranslationOptimizationTest {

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

    @Test
    fun resolveLocalizedSympyResult_matchingLanguage_returnsOriginalInstanceWithoutRetranslating() {
        val pretranslated = SympyResult(
            ok = true,
            title = "Derivada de x^2",
            result = "2*x",
            check = "Verificado"
        )

        val resolved = resolveLocalizedSympyResult(
            result = pretranslated,
            resultLang = "pt-BR",
            targetLang = "pt-BR",
            translator = translator
        )

        assertSame(
            "Matching language must return the existing SympyResult instance without re-translating",
            pretranslated,
            resolved
        )
    }

    @Test
    fun resolveLocalizedSympyResult_languageSwitch_preservesZeroArabicInPtAndEn() {
        val rawJson = """
        {
          "ok": true,
          "title": "مشتقة exp(x)",
          "result": "exp(x)",
          "check": "تم التحقق من النتيجة ✓",
          "verificationPt": "Verificação: derivada confirmada.",
          "verificationEn": "Verification: derivative confirmed.",
          "steps": [
            {
              "t": "(e^u)' = e^u·u'",
              "ar": "مشتقة الأسية",
              "en": "Exponential rule",
              "laymanPt": "A exponencial mantém sua forma ao derivar.",
              "laymanEn": "The exponential keeps its form when differentiated."
            }
          ]
        }
        """.trimIndent()

        val ptResult = translator.translateSympyResult(SympyResult.fromJson(rawJson), "pt-BR")
        val switchedToEn = resolveLocalizedSympyResult(
            result = ptResult,
            resultLang = "pt-BR",
            targetLang = "en",
            translator = translator
        )

        assertZeroArabic("switchedToEn.title", switchedToEn.title)
        assertZeroArabic("switchedToEn.result", switchedToEn.result)
        assertZeroArabic("switchedToEn.verificationText", switchedToEn.verificationText)
        assertTrue(switchedToEn.verificationText.startsWith("Verification:"))
        assertEquals("Exponential rule", switchedToEn.steps[0].rule)
        assertTrue(switchedToEn.steps[0].laymanText.contains("exponential"))

        val switchedBackToPt = resolveLocalizedSympyResult(
            result = switchedToEn,
            resultLang = "en",
            targetLang = "pt-BR",
            translator = translator
        )

        assertZeroArabic("switchedBackToPt.title", switchedBackToPt.title)
        assertZeroArabic("switchedBackToPt.verificationText", switchedBackToPt.verificationText)
        assertTrue(switchedBackToPt.verificationText.startsWith("Verificação:"))
        assertTrue(switchedBackToPt.steps[0].laymanText.contains("exponencial"))
    }

    @Test
    fun resolveLocalizedPracticePrompt_matchingLanguage_skipsTranslation() {
        val prompt = "Derive: x^3*sin(x)"
        val resolved = resolveLocalizedPracticePrompt(
            problemText = prompt,
            problemLang = "pt-BR",
            targetLang = "pt-BR",
            translator = translator
        )
        assertSame("Matching language must return original prompt string", prompt, resolved)
    }

    @Test
    fun resolveLocalizedPracticePrompt_differentOrNullLanguage_translatesWithZeroArabic() {
        val rawArabicPrompt = "اشتق: x^3·sin(x)"

        val ptPrompt = resolveLocalizedPracticePrompt(
            problemText = rawArabicPrompt,
            problemLang = null,
            targetLang = "pt-BR",
            translator = translator
        )
        assertZeroArabic("ptPrompt", ptPrompt)
        assertTrue("Expected Portuguese prompt, got: $ptPrompt", ptPrompt.contains("Derive"))

        val enPrompt = resolveLocalizedPracticePrompt(
            problemText = rawArabicPrompt,
            problemLang = "pt-BR",
            targetLang = "en",
            translator = translator
        )
        assertZeroArabic("enPrompt", enPrompt)
        assertTrue("Expected English prompt, got: $enPrompt", enPrompt.isNotBlank())
    }

    @Test
    fun toolsViewModel_cachesAndRestoresResultLangAcrossToolSwitches() {
        val vm = ToolsViewModel()
        val bridge = SympyBridge(translator)

        vm.selectTool(ToolId.UNITS)
        vm.selectUnitCategory(UnitCategory.TEMP)
        vm.setUnitFrom("C")
        vm.setUnitTo("C")
        vm.computeCurrentTool(bridge, "pt-BR")

        val ptState = vm.uiState.value
        assertNotNull(ptState.result)
        assertEquals("pt-BR", ptState.resultLang)
        assertEquals("Conversão de temperatura", ptState.result?.title)

        // Switching to another tool clears active result and resultLang
        vm.selectTool(ToolId.FUNC_ANALYZE)
        assertNull(vm.uiState.value.result)
        assertNull(vm.uiState.value.resultLang)

        // Switching back restores both cached result and its language
        vm.selectTool(ToolId.UNITS)
        assertEquals(ptState.result, vm.uiState.value.result)
        assertEquals("pt-BR", vm.uiState.value.resultLang)

        // Recomputing in English updates cached resultLang
        vm.computeCurrentTool(bridge, "en")
        assertEquals("en", vm.uiState.value.resultLang)
        assertEquals("Temperature conversion", vm.uiState.value.result?.title)
    }

    @Test
    fun resolveLocalizedHelpers_nullTranslator_fallsBackSafelyWithZeroArabic() {
        val result = SympyResult(
            ok = true,
            title = "Derivada de x^2",
            result = "2*x",
            check = "Verificado"
        )
        val fallbackResult = resolveLocalizedSympyResult(
            result = result,
            resultLang = "pt-BR",
            targetLang = "en",
            translator = null
        )
        assertSame(
            "Null translator should return original SympyResult until deferred translator loads",
            result,
            fallbackResult
        )

        val fallbackPrompt = resolveLocalizedPracticePrompt(
            problemText = "اشتق: x^2",
            problemLang = null,
            targetLang = "pt-BR",
            translator = null
        )
        assertZeroArabic("fallbackPrompt", fallbackPrompt)
    }

    @Test
    fun sympySection_parsesBilingualFieldsAndResolvesPtAndEnWithZeroArabic() {
        val rawJson = """
        {
          "ok": true,
          "title": "تحليل الدالة",
          "result": "x^2",
          "sections": [
            {
              "title": "المجال (Domain)",
              "titlePt": "Domínio",
              "titleEn": "Domain",
              "value": "Reals",
              "valuePt": "Reals",
              "valueEn": "Reals",
              "latex": "\\mathbb{R}"
            },
            {
              "title": "النهاية عند ∞",
              "titlePt": "Limite em ∞",
              "titleEn": "Limit at ∞",
              "value": "Does not exist (undefined at ∞)",
              "valuePt": "Não existe (função indefinida em ∞)",
              "valueEn": "Does not exist (undefined at ∞)",
              "latex": "\\mathrm{DNE}"
            },
            {
              "title": "المدى (Range)",
              "titlePt": "Imagem",
              "titleEn": "Range",
              "value": "Timed out",
              "valuePt": "Tempo limite excedido",
              "valueEn": "Timed out",
              "latex": "\\mathrm{timeout}"
            },
            {
              "title": "عدد أولي",
              "titlePt": "Número primo",
              "titleEn": "Prime number",
              "value": "✓",
              "valuePt": "Sim",
              "valueEn": "Yes",
              "latex": "p \\in \\mathbb{P}"
            },
            {
              "title": "؟",
              "titlePt": "Equilíbrio não classificado",
              "titleEn": "Unclassified equilibrium",
              "value": "0",
              "valuePt": "0",
              "valueEn": "0",
              "latex": "0"
            }
          ]
        }
        """.trimIndent()

        val parsed = SympyResult.fromJson(rawJson)
        assertEquals(5, parsed.sections.size)
        assertEquals("Domínio", parsed.sections[0].titlePt)
        assertEquals("Domain", parsed.sections[0].titleEn)
        assertEquals("Não existe (função indefinida em ∞)", parsed.sections[1].valuePt)
        assertEquals("Does not exist (undefined at ∞)", parsed.sections[1].valueEn)

        val ptResult = translator.translateSympyResult(parsed, "pt-BR")
        assertEquals("Domínio", ptResult.sections[0].title)
        assertEquals("Limite em ∞", ptResult.sections[1].title)
        assertEquals("Não existe (função indefinida em ∞)", ptResult.sections[1].value)
        assertEquals("Imagem", ptResult.sections[2].title)
        assertEquals("Tempo limite excedido", ptResult.sections[2].value)
        assertEquals("Número primo", ptResult.sections[3].title)
        assertEquals("Sim", ptResult.sections[3].value)
        assertEquals("Equilíbrio não classificado", ptResult.sections[4].title)

        ptResult.sections.forEachIndexed { idx, sec ->
            assertZeroArabic("pt section[$idx].title", sec.title)
            assertZeroArabic("pt section[$idx].value", sec.value)
            assertZeroArabic("pt section[$idx].titlePt", sec.titlePt)
            assertZeroArabic("pt section[$idx].titleEn", sec.titleEn)
            assertZeroArabic("pt section[$idx].valuePt", sec.valuePt)
            assertZeroArabic("pt section[$idx].valueEn", sec.valueEn)
        }

        // Switch pt-BR -> en via resolveLocalizedSympyResult (as ToolsScreen / StepsBottomSheet does)
        val enResult = resolveLocalizedSympyResult(
            result = ptResult,
            resultLang = "pt-BR",
            targetLang = "en",
            translator = translator
        )
        assertEquals("Domain", enResult.sections[0].title)
        assertEquals("Limit at ∞", enResult.sections[1].title)
        assertEquals("Does not exist (undefined at ∞)", enResult.sections[1].value)
        assertEquals("Range", enResult.sections[2].title)
        assertEquals("Timed out", enResult.sections[2].value)
        assertEquals("Prime number", enResult.sections[3].title)
        assertEquals("Yes", enResult.sections[3].value)
        assertEquals("Unclassified equilibrium", enResult.sections[4].title)

        // Switch back en -> pt-BR and confirm bilingual fields are still preserved
        val ptAgain = resolveLocalizedSympyResult(
            result = enResult,
            resultLang = "en",
            targetLang = "pt-BR",
            translator = translator
        )
        assertEquals("Domínio", ptAgain.sections[0].title)
        assertEquals("Não existe (função indefinida em ∞)", ptAgain.sections[1].value)
        assertEquals("Tempo limite excedido", ptAgain.sections[2].value)
        assertEquals("Sim", ptAgain.sections[3].value)
        assertEquals("Equilíbrio não classificado", ptAgain.sections[4].title)
    }

    @Test
    fun sympySection_missingBilingualFields_fallsBackToTranslateTextWithZeroArabic() {
        val rawJson = """
        {
          "ok": true,
          "sections": [
            {
              "title": "المشتقة",
              "value": "القيمة = ١٢٫٥",
              "latex": "2x"
            },
            {
              "title": "المدى",
              "titlePt": "Imagem مرحبا",
              "titleEn": "Range مرحبا",
              "value": "لا يوجد",
              "valuePt": "Nenhum مرحبا",
              "valueEn": "None مرحبا"
            }
          ]
        }
        """.trimIndent()

        val parsed = SympyResult.fromJson(rawJson)
        for (lang in listOf("pt-BR", "en")) {
            val translated = translator.translateSympyResult(parsed, lang)
            translated.sections.forEachIndexed { idx, sec ->
                assertZeroArabic("fallback $lang section[$idx].title", sec.title)
                assertZeroArabic("fallback $lang section[$idx].value", sec.value)
                assertZeroArabic("fallback $lang section[$idx].titlePt", sec.titlePt)
                assertZeroArabic("fallback $lang section[$idx].titleEn", sec.titleEn)
                assertZeroArabic("fallback $lang section[$idx].valuePt", sec.valuePt)
                assertZeroArabic("fallback $lang section[$idx].valueEn", sec.valueEn)
            }
            assertTrue("Expected non-blank translated title for $lang", translated.sections[0].title.isNotBlank())
            assertTrue("Expected normalized digits in value for $lang", translated.sections[0].value.contains("12.5"))
        }
        val pt = translator.translateSympyResult(parsed, "pt-BR")
        assertEquals("Imagem", pt.sections[1].title)
        assertEquals("Nenhum", pt.sections[1].value)
        val en = translator.translateSympyResult(parsed, "en")
        assertEquals("Range", en.sections[1].title)
        assertEquals("None", en.sections[1].value)
    }
}

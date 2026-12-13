package com.ahmed.calculus.core.i18n

import com.ahmed.calculus.core.sympy.StepSegment
import com.ahmed.calculus.core.sympy.SuggestItem
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympySection
import com.ahmed.calculus.core.sympy.SympyStep
import com.ahmed.calculus.core.sympy.TextbookData
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets

class Translator(jsonString: String) {

    constructor(inputStream: InputStream) : this(
        inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    )

    private data class Entry(val ptBr: String, val en: String)

    private val dictionary: Map<String, Entry>
    private val rulesPt: Map<String, String>
    private val rulesPtLower: Map<String, String>
    private val whyPt: Map<String, String>
    private val whyPtLower: Map<String, String>
    private val maxNGramWords: Int

    init {
        val root = JSONObject(jsonString)
        val merged = HashMap<String, Entry>(1500)
        var maxWords = 1

        fun ingestMap(obj: JSONObject?) {
            if (obj == null) return
            val keys = obj.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val arr = obj.optJSONArray(rawKey) ?: continue
                val pt = arr.optString(0, "")
                val en = arr.optString(1, "")
                val normKey = normArabic(rawKey).trim()
                if (normKey.isNotEmpty()) {
                    merged[normKey] = Entry(pt, en)
                    val wc = normKey.split(WHITESPACE_REGEX).size
                    if (wc > maxWords) maxWords = wc
                }
            }
        }

        // Phrases first, then overrides win on collisions.
        ingestMap(root.optJSONObject("phrases"))
        ingestMap(root.optJSONObject("overrides"))

        val rulesMap = HashMap<String, String>(256)
        val rulesLowerMap = HashMap<String, String>(256)
        for ((enKey, ptVal) in BUILTIN_RULES_PT) {
            rulesMap[enKey] = ptVal
            rulesLowerMap[enKey.trim().lowercase()] = ptVal
        }
        root.optJSONObject("rules")?.let { rObj ->
            val keys = rObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = rObj.optString(k, "")
                if (v.isNotEmpty()) {
                    rulesMap[k] = v
                    rulesLowerMap[k.trim().lowercase()] = v
                }
            }
        }

        val whyMap = HashMap<String, String>(64)
        val whyLowerMap = HashMap<String, String>(64)
        root.optJSONObject("why")?.let { wObj ->
            val keys = wObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = wObj.optString(k, "")
                if (v.isNotEmpty()) {
                    whyMap[k] = v
                    whyLowerMap[k.trim().lowercase()] = v
                }
            }
        }

        dictionary = merged
        rulesPt = rulesMap
        rulesPtLower = rulesLowerMap
        whyPt = whyMap
        whyPtLower = whyLowerMap
        maxNGramWords = maxWords
    }

    fun isPortuguese(lang: String): Boolean {
        val norm = lang.trim().lowercase()
        return norm.startsWith("pt")
    }

    fun translateText(text: String, lang: String = "pt-BR"): String {
        if (text.isEmpty()) return ""
        val pt = isPortuguese(lang)
        val normalizedPunct = normalizeDigitsAndPunct(text)
        if (!ARABIC_CHAR_REGEX.containsMatchIn(normalizedPunct)) {
            return normalizedPunct
        }

        val replaced = ARABIC_RUN_REGEX.replace(normalizedPunct) { match ->
            translateArabicRun(match.value, pt)
        }
        return sanitizeZeroArabic(replaced)
    }

    private fun translateArabicRun(run: String, pt: Boolean): String {
        val words = run.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val normWords = words.map { normArabic(it) }
        val out = mutableListOf<String>()
        var i = 0
        while (i < normWords.size) {
            var matched = false
            val maxLen = minOf(maxNGramWords, normWords.size - i)
            for (len in maxLen downTo 1) {
                val candidate = normWords.subList(i, i + len).joinToString(" ")
                val entry = dictionary[candidate]
                if (entry != null) {
                    val chosen = pickLang(entry, pt)
                    if (chosen.isNotEmpty()) {
                        out.add(chosen)
                    }
                    i += len
                    matched = true
                    break
                }
            }
            if (!matched) {
                val single = normWords[i]
                val prefixed = matchWithPrefixOrSuffix(single, pt)
                if (prefixed != null) {
                    out.add(prefixed)
                }
                i++
            }
        }
        return out.joinToString(" ").trim()
    }

    private fun matchWithPrefixOrSuffix(word: String, pt: Boolean): String? {
        if (word.length < 2) return null
        val prefixMap = if (pt) {
            mapOf('و' to "e", 'ف' to "então", 'ب' to "com", 'ل' to "para")
        } else {
            mapOf('و' to "and", 'ف' to "so", 'ب' to "by", 'ل' to "to")
        }
        val first = word[0]
        val rest = word.substring(1)
        val prefixWord = prefixMap[first]
        if (prefixWord != null) {
            dictionary[rest]?.let { entry ->
                val chosen = pickLang(entry, pt)
                if (chosen.isNotEmpty()) return "$prefixWord $chosen"
            }
        }
        if (word.startsWith("ال") && word.length > 3) {
            dictionary[word.substring(2)]?.let { entry ->
                val chosen = pickLang(entry, pt)
                if (chosen.isNotEmpty()) return chosen
            }
        }
        return null
    }

    private fun pickLang(entry: Entry, pt: Boolean): String {
        return if (pt) {
            entry.ptBr.ifBlank { entry.en }
        } else {
            entry.en.ifBlank { entry.ptBr }
        }
    }

    fun translateRule(enRule: String, arRule: String = "", lang: String = "pt-BR"): String {
        val pt = isPortuguese(lang)
        val cleanEn = sanitizeZeroArabic(enRule)
        if (!pt) {
            return cleanEn.ifBlank { translateText(arRule, "en") }
        }
        if (cleanEn.isNotBlank()) {
            rulesPt[cleanEn]?.let { return sanitizeZeroArabic(it) }
            rulesPtLower[cleanEn.lowercase()]?.let { return sanitizeZeroArabic(it) }
        }
        if (arRule.isNotBlank()) {
            val translated = translateText(arRule, "pt-BR")
            if (translated.isNotBlank()) return translated
        }
        return cleanEn.ifBlank { "Passo" }
    }

    fun translateWhy(whyEn: String, whyAr: String = "", lang: String = "pt-BR"): String {
        val pt = isPortuguese(lang)
        val cleanEn = sanitizeZeroArabic(whyEn)
        if (!pt) {
            return cleanEn.ifBlank { translateText(whyAr, "en") }
        }
        if (cleanEn.isNotBlank()) {
            whyPt[cleanEn]?.let { return sanitizeZeroArabic(it) }
            whyPtLower[cleanEn.lowercase()]?.let { return sanitizeZeroArabic(it) }
        }
        if (whyAr.isNotBlank()) {
            val translated = translateText(whyAr, "pt-BR")
            if (translated.isNotBlank()) return translated
        }
        return cleanEn
    }

    fun translateSympyResponse(rawJson: String, lang: String = "pt-BR"): String =
        translateSympyJson(rawJson, lang)

    fun translateSympyJson(rawJson: String, lang: String = "pt-BR"): String {
        val obj = JSONObject(rawJson)
        val pt = isPortuguese(lang)

        fun trField(key: String) {
            if (obj.has(key) && !obj.isNull(key)) {
                val raw = obj.opt(key)
                if (raw is String) {
                    obj.put(key, translateText(raw, lang))
                }
            }
        }

        trField("title")
        trField("result")
        trField("check")
        trField("err_raw")
        trField("problem")
        trField("expected")
        if (obj.opt("error") is String) {
            trField("error")
        }

        // Preserve pure LaTeX fields without word n-gram replacement (strip Arabic only if present).
        if (obj.has("problemLatex") && !obj.isNull("problemLatex")) {
            obj.put("problemLatex", sanitizeLatex(obj.optString("problemLatex", "")))
        }
        if (obj.has("verificationLatex") && !obj.isNull("verificationLatex")) {
            obj.put("verificationLatex", sanitizeLatex(obj.optString("verificationLatex", "")))
        }

        val verPt = sanitizeZeroArabic(obj.optString("verificationPt", ""))
        val verEn = sanitizeZeroArabic(obj.optString("verificationEn", ""))
        if (obj.has("verificationPt")) obj.put("verificationPt", verPt)
        if (obj.has("verificationEn")) obj.put("verificationEn", verEn)

        val chosenVer = if (pt) verPt.ifBlank { verEn } else verEn.ifBlank { verPt }
        val existingVerText = translateText(obj.optString("verificationText", ""), lang)
        val trCheckNow = obj.optString("check", "")
        val finalVerText = chosenVer.ifBlank { existingVerText.ifBlank { trCheckNow } }
        if (finalVerText.isNotEmpty() || obj.has("verificationText")) {
            obj.put("verificationText", finalVerText)
        }

        obj.optJSONArray("steps")?.let { stepsArr ->
            for (i in 0 until stepsArr.length()) {
                val item = stepsArr.opt(i)
                if (item is JSONObject) {
                    val rawT = item.optString("t", "")
                    val rawAr = item.optString("ar", "")
                    val rawEn = item.optString("en", "")
                    val rawRule = item.optString("rule", "")
                    val rawWhy = item.optString("why", "")
                    val rawWhyEn = item.optString("whyEn", "")

                    val trEn = translateText(rawEn, "en")
                    val trWhyEn = translateText(rawWhyEn, "en")
                    val trRule = translateRule(
                        enRule = trEn.ifBlank { rawRule },
                        arRule = rawAr.ifBlank { rawRule },
                        lang = lang
                    )
                    val trWhy = translateWhy(
                        whyEn = trWhyEn,
                        whyAr = rawWhy,
                        lang = lang
                    )

                    val rawFormulaLatex = item.optString("formulaLatex", "")
                    val rawSubLatex = item.optString("substitutionLatex", "")
                    val rawStepLatex = item.optString("stepLatex", "")
                    val rawLaymanPt = item.optString("laymanPt", "")
                    val rawLaymanEn = item.optString("laymanEn", "")
                    val rawLaymanText = item.optString("laymanText", "")

                    val cleanLaymanPt = sanitizeZeroArabic(rawLaymanPt)
                    val cleanLaymanEn = sanitizeZeroArabic(rawLaymanEn)
                    val chosenLayman = if (pt) cleanLaymanPt.ifBlank { cleanLaymanEn } else cleanLaymanEn.ifBlank { cleanLaymanPt }
                    val finalLaymanText = chosenLayman.ifBlank {
                        translateText(rawLaymanText, lang).ifBlank { trWhy }
                    }
                    val finalWhy = trWhy.ifBlank { finalLaymanText }

                    item.put("t", translateText(rawT, lang))
                    item.put("ar", translateText(rawAr, lang))
                    item.put("en", trEn.ifBlank { translateText(rawAr, "en") })
                    item.put("rule", trRule)
                    item.put("why", finalWhy)
                    item.put("whyEn", trWhyEn.ifBlank { cleanLaymanEn })
                    if (item.has("formulaLatex")) item.put("formulaLatex", sanitizeLatex(rawFormulaLatex))
                    if (item.has("substitutionLatex")) item.put("substitutionLatex", sanitizeLatex(rawSubLatex))
                    if (item.has("stepLatex")) item.put("stepLatex", sanitizeLatex(rawStepLatex))
                    if (item.has("laymanPt")) item.put("laymanPt", cleanLaymanPt)
                    if (item.has("laymanEn")) item.put("laymanEn", cleanLaymanEn)
                    if (finalLaymanText.isNotEmpty() || item.has("laymanText")) {
                        item.put("laymanText", finalLaymanText)
                    }

                    val howArr = item.optJSONArray("how")
                    val howEnArr = item.optJSONArray("howEn")
                    if (!pt && howEnArr != null && howEnArr.length() > 0) {
                        val cleanEnHow = JSONArray()
                        for (j in 0 until howEnArr.length()) {
                            cleanEnHow.put(sanitizeZeroArabic(howEnArr.optString(j, "")))
                        }
                        item.put("how", cleanEnHow)
                        item.put("howEn", cleanEnHow)
                    } else {
                        if (howArr != null) {
                            val trHow = JSONArray()
                            for (j in 0 until howArr.length()) {
                                trHow.put(translateText(howArr.optString(j, ""), lang))
                            }
                            item.put("how", trHow)
                        }
                        if (howEnArr != null) {
                            val cleanHowEn = JSONArray()
                            for (j in 0 until howEnArr.length()) {
                                cleanHowEn.put(sanitizeZeroArabic(howEnArr.optString(j, "")))
                            }
                            item.put("howEn", cleanHowEn)
                        }
                    }

                    item.optJSONArray("segs")?.let { segsArr ->
                        for (j in 0 until segsArr.length()) {
                            val seg = segsArr.optJSONObject(j) ?: continue
                            val k = seg.optString("k", "t")
                            val v = seg.optString("v", "")
                            if (k != "m") {
                                seg.put("v", translateText(v, lang))
                            } else if (ARABIC_CHAR_REGEX.containsMatchIn(v)) {
                                seg.put("v", sanitizeZeroArabic(v))
                            }
                        }
                    }
                } else if (item is String) {
                    stepsArr.put(i, translateText(item, lang))
                }
            }
        }

        obj.optJSONArray("sections")?.let { secsArr ->
            for (i in 0 until secsArr.length()) {
                val sec = secsArr.optJSONObject(i) ?: continue
                sec.put("title", translateText(sec.optString("title", ""), lang))
                sec.put("value", translateText(sec.optString("value", ""), lang))
            }
        }

        obj.optJSONObject("textbook")?.let { tb ->
            tb.put("given", translateText(tb.optString("given", ""), lang))
            tb.put("required", translateText(tb.optString("required", ""), lang))
            tb.put("answer", translateText(tb.optString("answer", ""), lang))
            tb.optJSONArray("solution")?.let { solArr ->
                for (i in 0 until solArr.length()) {
                    solArr.put(i, translateText(solArr.optString(i, ""), lang))
                }
            }
        }

        obj.optJSONArray("suggest")?.let { sugArr ->
            for (i in 0 until sugArr.length()) {
                val sg = sugArr.optJSONObject(i) ?: continue
                sg.put("l", translateText(sg.optString("l", ""), lang))
            }
        }

        return obj.toString()
    }

    fun translateSympyResult(res: SympyResult, lang: String = "pt-BR"): SympyResult {
        val pt = isPortuguese(lang)
        val translatedSteps = res.steps.map { step ->
            val cleanEn = translateText(step.en, "en")
            val cleanWhyEn = translateText(step.whyEn, "en")
            val trRule = translateRule(
                enRule = cleanEn.ifBlank { step.rule },
                arRule = step.ar.ifBlank { step.rule },
                lang = lang
            )
            val trWhy = translateWhy(
                whyEn = cleanWhyEn,
                whyAr = step.why,
                lang = lang
            )
            val trHowEn = step.howEn.map { sanitizeZeroArabic(it) }
            val trHow = if (!pt && trHowEn.isNotEmpty()) {
                trHowEn
            } else {
                step.how.map { translateText(it, lang) }
            }
            val trSegs = step.segs.map { seg ->
                if (seg.k != "m") {
                    StepSegment(seg.k, translateText(seg.v, lang))
                } else {
                    StepSegment(seg.k, if (ARABIC_CHAR_REGEX.containsMatchIn(seg.v)) sanitizeZeroArabic(seg.v) else seg.v)
                }
            }
            val cleanLaymanPt = sanitizeZeroArabic(step.laymanPt)
            val cleanLaymanEn = sanitizeZeroArabic(step.laymanEn)
            val chosenLayman = if (pt) cleanLaymanPt.ifBlank { cleanLaymanEn } else cleanLaymanEn.ifBlank { cleanLaymanPt }
            val finalLaymanText = chosenLayman.ifBlank {
                translateText(step.laymanText, lang).ifBlank { trWhy }
            }
            val finalWhy = trWhy.ifBlank { finalLaymanText }
            SympyStep(
                t = translateText(step.t, lang),
                ar = translateText(step.ar, lang),
                en = cleanEn.ifBlank { translateText(step.ar, "en") },
                rule = trRule,
                why = finalWhy,
                whyEn = cleanWhyEn.ifBlank { cleanLaymanEn },
                how = trHow,
                howEn = trHowEn,
                segs = trSegs,
                formulaLatex = sanitizeLatex(step.formulaLatex),
                substitutionLatex = sanitizeLatex(step.substitutionLatex),
                stepLatex = sanitizeLatex(step.stepLatex),
                laymanText = finalLaymanText,
                laymanPt = cleanLaymanPt,
                laymanEn = cleanLaymanEn
            )
        }

        val translatedSections = res.sections.map { sec ->
            SympySection(
                title = translateText(sec.title, lang),
                value = translateText(sec.value, lang),
                latex = sanitizeZeroArabic(sec.latex)
            )
        }

        val translatedTextbook = res.textbook?.let { tb ->
            TextbookData(
                given = translateText(tb.given, lang),
                required = translateText(tb.required, lang),
                solution = tb.solution.map { translateText(it, lang) },
                answer = translateText(tb.answer, lang)
            )
        }

        val translatedSuggest = res.suggest.map { sg ->
            SuggestItem(
                l = translateText(sg.l, lang),
                k = sg.k,
                a = sg.a,
                b = sg.b,
                c = sg.c
            )
        }

        val trCheck = translateText(res.check, lang)
        val cleanVerPt = sanitizeZeroArabic(res.verificationPt)
        val cleanVerEn = sanitizeZeroArabic(res.verificationEn)
        val chosenVer = if (pt) cleanVerPt.ifBlank { cleanVerEn } else cleanVerEn.ifBlank { cleanVerPt }
        val finalVerText = chosenVer.ifBlank {
            translateText(res.verificationText, lang).ifBlank { trCheck }
        }

        return res.copy(
            title = translateText(res.title, lang),
            result = translateText(res.result, lang),
            check = trCheck,
            errRaw = translateText(res.errRaw, lang),
            errorMessage = translateText(res.errorMessage, lang),
            problem = translateText(res.problem, lang),
            expected = translateText(res.expected, lang),
            steps = translatedSteps,
            sections = translatedSections,
            textbook = translatedTextbook,
            suggest = translatedSuggest,
            problemLatex = sanitizeLatex(res.problemLatex),
            verificationLatex = sanitizeLatex(res.verificationLatex),
            verificationText = finalVerText,
            verificationPt = cleanVerPt,
            verificationEn = cleanVerEn
        )
    }

    companion object {
        val ARABIC_CHAR_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")
        private val ARABIC_STRIP_REGEX = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+")
        private val ARABIC_RUN_REGEX = Regex(
            "[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+(?:\\s+[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]+)*"
        )
        private val DIACRITICS_REGEX = Regex("[\\u064B-\\u0652\\u0640]")
        private val ALEF_REGEX = Regex("[\\u0623\\u0625\\u0622\\u0671]")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val MULTI_SPACE_REGEX = Regex("[ \\t]{2,}")

        fun normArabic(text: String): String {
            var s = DIACRITICS_REGEX.replace(text, "")
            s = ALEF_REGEX.replace(s, "\u0627")
            s = s.replace('\u0649', '\u064A')
            s = s.replace('\u0629', '\u0647')
            return s
        }

        fun normalizeDigitsAndPunct(text: String): String {
            val sb = StringBuilder(text.length)
            for (ch in text) {
                when (ch) {
                    in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                    in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                    '٫' -> sb.append('.')
                    '،' -> sb.append(',')
                    '؟' -> sb.append('?')
                    '؛' -> sb.append(';')
                    '\u200F', '\u200E' -> Unit
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun sanitizeZeroArabic(text: String): String {
            if (text.isEmpty()) return ""
            var s = normalizeDigitsAndPunct(text)
            s = ARABIC_STRIP_REGEX.replace(s, "")
            s = MULTI_SPACE_REGEX.replace(s, " ")
            s = s.replace(" :", ":").replace(" ,", ",").replace(" .", ".")
            return s.trim()
        }

        fun sanitizeLatex(tex: String): String {
            if (tex.isEmpty()) return ""
            return if (ARABIC_CHAR_REGEX.containsMatchIn(tex)) {
                sanitizeZeroArabic(tex)
            } else {
                tex
            }
        }

        private val BUILTIN_RULES_PT: Map<String, String> = mapOf(
            "Problem statement" to "Enunciado do problema",
            "Inner derivative" to "Derivada interna",
            "Logarithmic differentiation" to "Derivação logarítmica",
            "Direct differentiation" to "Derivação direta",
            "Higher-order derivative" to "Derivada de ordem superior",
            "Constant integration rule" to "Integral de constante",
            "Power integration rule" to "Regra da potência (integral)",
            "Exponential integration rule" to "Integral exponencial",
            "Logarithmic integration rule" to "Integral logarítmica",
            "Standard integral formula" to "Fórmula padrão de integral",
            "Compute parts differentials" to "Cálculo de du e v",
            "Cyclic integration by parts" to "Integração por partes cíclica",
            "Trigonometric substitution" to "Substituição trigonométrica",
            "Algebraic rewrite" to "Reescrita algébrica",
            "Antiderivative" to "Primitiva",
            "Indeterminate form check" to "Verificação de indeterminação",
            "One-sided limits" to "Limites laterais",
            "Sum or difference of cubes" to "Soma ou diferença de cubos",
            "Substitute limit value" to "Substituir valor do limite",
            "Linear setup" to "Equação linear",
            "Isolate variable" to "Isolar a variável",
            "Quadratic setup" to "Equação quadrática",
            "Factor equation" to "Fatoração da equação",
            "Critical points" to "Pontos críticos",
            "Sign test on interval" to "Teste de sinal no intervalo",
            "Solution set" to "Conjunto solução",
            "System setup" to "Montagem do sistema",
            "Augmented matrix" to "Matriz aumentada",
            "Factored form" to "Forma fatorada",
            "Substitute into formula" to "Substituir na fórmula",
            "Combine and simplify" to "Agrupar e simplificar",
            "Taylor expansion formula" to "Fórmula da série de Taylor",
            "Evaluate derivative at center" to "Avaliar derivada no centro",
            "Geometric sum formula" to "Soma de progressão geométrica",
            "Matrix setup" to "Matriz inicial",
            "Elementary row operation" to "Operação elementar de linha",
            "First-order linear form" to "Forma linear de 1ª ordem",
            "Integrate both sides" to "Integrar ambos os lados",
            "Characteristic roots" to "Raízes características",
            "Homogeneous solution" to "Solução homogênea",
            "Particular solution" to "Solução particular",
            "General solution" to "Solução geral",
            "Solve for constants" to "Determinar as constantes",
            "Equilibrium solutions" to "Soluções de equilíbrio",
            "Exactness test" to "Teste de exatidão",
            "Potential function" to "Função potencial",
            "Homogeneous ODE" to "EDO homogênea",
            "Bernoulli substitution" to "Substituição de Bernoulli",
            "Cauchy-Euler equation" to "Equação de Cauchy-Euler",
            "Back-substitution" to "Retornar à variável original",
            "Transform definition" to "Definição da transformada",
            "Transform table rule" to "Regra da tabela",
            "First shifting theorem" to "Primeiro teorema do deslocamento",
            "Time shifting theorem" to "Teorema do deslocamento no tempo",
            "Frequency differentiation" to "Derivação na frequência",
            "Frequency integration" to "Integração na frequência",
            "Term transform" to "Transformada do termo",
            "Partial fractions" to "Frações parciais",
            "Polynomial long division" to "Divisão polinomial",
            "Factor denominator" to "Fatorar denominador",
            "Partial fraction template" to "Modelo de frações parciais",
            "Clear denominators" to "Eliminar denominadores",
            "Equate coefficients" to "Igualar coeficientes",
            "Solve for coefficients" to "Resolver coeficientes",
            "Common denominator" to "Denominador comum",
            "Combine numerators" to "Combinar numeradores",
            "Initial value theorem" to "Teorema do valor inicial",
            "Final value theorem" to "Teorema do valor final",
            "Laplace derivative rule" to "Regra da derivada de Laplace",
            "Transform both sides" to "Transformar ambos os lados",
            "Solve algebraically" to "Resolver algebricamente",
            "Inverse transform" to "Transformada inversa",
            "Convolution theorem" to "Teorema da convolução",
            "Periodic function formula" to "Fórmula de função periódica",
            "Partial derivative" to "Derivada parcial",
            "Second partial derivative" to "Segunda derivada parcial",
            "Clairaut's theorem" to "Teorema de Clairaut",
            "Numerical integration" to "Integração numérica",
            "Table of values" to "Tabela de valores",
            "Trapezoid rule" to "Regra dos trapézios",
            "Simpson's rule" to "Regra de Simpson",
            "Exact value" to "Valor exato",
            "Decimal approximation" to "Aproximação decimal",
            "Intermediate result" to "Resultado intermediário",
            "Final conclusion" to "Conclusão final",
            "Domain" to "Domínio",
            "Range" to "Imagem",
            "x-intercepts" to "Raízes (eixo x)",
            "y-intercept" to "Intercepto no eixo y",
            "First derivative" to "Primeira derivada",
            "Second derivative" to "Segunda derivada",
            "Critical point" to "Ponto crítico",
            "Inflection points" to "Pontos de inflexão",
            "Concave up" to "Concavidade para cima",
            "Concave down" to "Concavidade para baixo",
            "Asymptotes" to "Assíntotas",
            "Algebraic transformation" to "Transformação algébrica"
        )

        /**
         * Convenience loader for JVM tests regardless of whether Gradle's CWD is repo root or `app/`.
         */
        fun fromAssetFileOrNull(relativePath: String = "app/src/main/assets/i18n_pt_en.json"): Translator? {
            val candidates = listOf(
                File(relativePath),
                File("src/main/assets/i18n_pt_en.json"),
                File("app/src/main/assets/i18n_pt_en.json")
            )
            val file = candidates.firstOrNull { it.isFile } ?: return null
            return Translator(file.readText(StandardCharsets.UTF_8))
        }
    }
}

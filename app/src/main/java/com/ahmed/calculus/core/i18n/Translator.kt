package com.ahmed.calculus.core.i18n

import com.ahmed.calculus.core.sympy.StepSegment
import com.ahmed.calculus.core.sympy.SuggestItem
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympySection
import com.ahmed.calculus.core.sympy.SympyStep
import com.ahmed.calculus.core.sympy.TextbookData
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets

class Translator(jsonString: String) {

    constructor(inputStream: InputStream) : this(
        inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    )

    private data class Entry(val ptBr: String, val en: String)

    private class TrieNode {
        var entry: Entry? = null
        var children: HashMap<String, TrieNode>? = null
    }

    private val rootTrie: TrieNode
    private val rulesPt: Map<String, String>
    private val rulesPtLower: Map<String, String>
    private val whyPt: Map<String, String>
    private val whyPtLower: Map<String, String>

    init {
        val root = JSONObject(jsonString)
        val trieRoot = TrieNode().apply {
            children = HashMap(1024)
        }

        fun ingestMap(obj: JSONObject?) {
            if (obj == null) return
            val keys = obj.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val arr = obj.optJSONArray(rawKey) ?: continue
                val pt = arr.optString(0, "")
                val en = arr.optString(1, "")
                val normKey = normalizeKey(rawKey)
                if (normKey.isEmpty()) continue

                var node = trieRoot
                var pos = 0
                val len = normKey.length
                var insertedToken = false
                while (pos < len) {
                    while (pos < len && normKey[pos].isWhitespace()) pos++
                    if (pos >= len) break
                    val start = pos
                    while (pos < len && !normKey[pos].isWhitespace()) pos++
                    val token = if (start == 0 && pos == len) normKey else normKey.substring(start, pos)
                    val children = node.children ?: HashMap<String, TrieNode>(2).also { node.children = it }
                    node = children.getOrPut(token) { TrieNode() }
                    insertedToken = true
                }
                if (insertedToken) {
                    node.entry = Entry(pt, en)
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

        rootTrie = trieRoot
        rulesPt = rulesMap
        rulesPtLower = rulesLowerMap
        whyPt = whyMap
        whyPtLower = whyLowerMap
    }

    fun isPortuguese(lang: String): Boolean {
        val norm = lang.trim().lowercase()
        return norm.startsWith("pt")
    }

    fun translateText(text: String, lang: String = "pt-BR"): String {
        if (text.isEmpty() || !containsArabicOrBidi(text)) return text
        val normalizedPunct = normalizeDigitsAndPunct(text)
        if (!containsArabicChar(normalizedPunct)) {
            return normalizedPunct
        }

        val pt = isPortuguese(lang)
        val replaced = ARABIC_RUN_REGEX.replace(normalizedPunct) { match ->
            translateArabicRun(match.value, pt)
        }
        return sanitizeAlreadyNormalized(replaced)
    }

    private fun translateArabicRun(run: String, pt: Boolean): String {
        val normWords = ArrayList<String>()
        var pos = 0
        val runLen = run.length
        while (pos < runLen) {
            while (pos < runLen && run[pos].isWhitespace()) pos++
            if (pos >= runLen) break
            val start = pos
            while (pos < runLen && !run[pos].isWhitespace()) pos++
            val rawWord = if (start == 0 && pos == runLen) run else run.substring(start, pos)
            normWords.add(normArabic(rawWord))
        }
        if (normWords.isEmpty()) return ""

        val out = StringBuilder()
        var i = 0
        while (i < normWords.size) {
            var node: TrieNode? = rootTrie
            var bestEntry: Entry? = null
            var bestLen = 0
            var j = i
            while (j < normWords.size) {
                val next = node?.children?.get(normWords[j]) ?: break
                node = next
                j++
                if (next.entry != null) {
                    bestEntry = next.entry
                    bestLen = j - i
                }
            }
            if (bestEntry != null) {
                val chosen = pickLang(bestEntry, pt)
                if (chosen.isNotEmpty()) {
                    if (out.isNotEmpty()) out.append(' ')
                    out.append(chosen)
                }
                i += bestLen
            } else {
                val prefixed = matchWithPrefixOrSuffix(normWords[i], pt)
                if (prefixed != null) {
                    if (out.isNotEmpty()) out.append(' ')
                    out.append(prefixed)
                }
                i++
            }
        }
        return out.toString().trim()
    }

    private fun matchWithPrefixOrSuffix(word: String, pt: Boolean): String? {
        if (word.length < 2) return null
        val rootChildren = rootTrie.children ?: return null
        val prefixMap = if (pt) PREFIX_MAP_PT else PREFIX_MAP_EN
        val prefixWord = prefixMap[word[0]]
        if (prefixWord != null) {
            rootChildren[word.substring(1)]?.entry?.let { entry ->
                val chosen = pickLang(entry, pt)
                if (chosen.isNotEmpty()) return "$prefixWord $chosen"
            }
        }
        if (word.startsWith("ال") && word.length > 3) {
            rootChildren[word.substring(2)]?.entry?.let { entry ->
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
                    StepSegment(seg.k, if (containsArabicChar(seg.v)) sanitizeZeroArabic(seg.v) else seg.v)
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
            val cleanTitlePt = sanitizeZeroArabic(sec.titlePt)
            val cleanTitleEn = sanitizeZeroArabic(sec.titleEn)
            val finalTitle = if (pt) {
                cleanTitlePt.ifBlank { translateText(sec.title, lang) }.ifBlank { cleanTitleEn }
            } else {
                cleanTitleEn.ifBlank { translateText(sec.title, lang) }.ifBlank { cleanTitlePt }
            }

            val cleanValuePt = sanitizeZeroArabic(sec.valuePt)
            val cleanValueEn = sanitizeZeroArabic(sec.valueEn)
            val finalValue = if (pt) {
                cleanValuePt.ifBlank { translateText(sec.value, lang) }.ifBlank { cleanValueEn }
            } else {
                cleanValueEn.ifBlank { translateText(sec.value, lang) }.ifBlank { cleanValuePt }
            }

            SympySection(
                title = finalTitle,
                value = finalValue,
                latex = sanitizeLatex(sec.latex),
                titlePt = cleanTitlePt,
                titleEn = cleanTitleEn,
                valuePt = cleanValuePt,
                valueEn = cleanValueEn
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

        val cleanErrPt = sanitizeZeroArabic(res.errorPt)
        val cleanErrEn = sanitizeZeroArabic(res.errorEn)
        val chosenErr = if (pt) cleanErrPt.ifBlank { cleanErrEn } else cleanErrEn.ifBlank { cleanErrPt }
        val finalErrMsg = chosenErr.ifBlank { translateText(res.errorMessage, lang) }

        val cleanHintPt = sanitizeZeroArabic(res.hintPt)
        val cleanHintEn = sanitizeZeroArabic(res.hintEn)
        val chosenHint = if (pt) cleanHintPt.ifBlank { cleanHintEn } else cleanHintEn.ifBlank { cleanHintPt }
        val finalHintText = chosenHint.ifBlank { translateText(res.hintText, lang) }

        return res.copy(
            title = translateText(res.title, lang),
            result = if (chosenErr.isNotBlank() && (!res.ok || res.error)) chosenErr else translateText(res.result, lang),
            check = trCheck,
            latex = sanitizeLatex(res.latex),
            rootsTex = sanitizeLatex(res.rootsTex),
            errRaw = translateText(res.errRaw, lang),
            errorMessage = finalErrMsg,
            errorPt = cleanErrPt,
            errorEn = cleanErrEn,
            hintText = finalHintText,
            hintPt = cleanHintPt,
            hintEn = cleanHintEn,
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
        private val MULTI_SPACE_REGEX = Regex("[ \\t]{2,}")

        private val PREFIX_MAP_PT: Map<Char, String> = mapOf(
            'و' to "e",
            'ف' to "então",
            'ب' to "com",
            'ل' to "para"
        )
        private val PREFIX_MAP_EN: Map<Char, String> = mapOf(
            'و' to "and",
            'ف' to "so",
            'ب' to "by",
            'ل' to "to"
        )

        private fun isArabicChar(ch: Char): Boolean {
            return ch in '\u0600'..'\u06FF' ||
                ch in '\u0750'..'\u077F' ||
                ch in '\u08A0'..'\u08FF'
        }

        private fun containsArabicChar(text: String): Boolean {
            for (i in 0 until text.length) {
                if (isArabicChar(text[i])) return true
            }
            return false
        }

        private fun containsArabicOrBidi(text: String): Boolean {
            for (i in 0 until text.length) {
                val ch = text[i]
                if (isArabicChar(ch) || ch == '\u200F' || ch == '\u200E') {
                    return true
                }
            }
            return false
        }

        private fun isDigitsOrPunctNormChar(ch: Char): Boolean {
            return ch in '\u0660'..'\u0669' ||
                ch in '\u06F0'..'\u06F9' ||
                ch == '٫' ||
                ch == '،' ||
                ch == '؟' ||
                ch == '؛' ||
                ch == '\u200F' ||
                ch == '\u200E'
        }

        private fun needsArabicNorm(text: String): Boolean {
            for (i in 0 until text.length) {
                val ch = text[i]
                if (ch in '\u064B'..'\u0652' ||
                    ch == '\u0640' ||
                    ch == '\u0623' ||
                    ch == '\u0625' ||
                    ch == '\u0622' ||
                    ch == '\u0671' ||
                    ch == '\u0649' ||
                    ch == '\u0629'
                ) {
                    return true
                }
            }
            return false
        }

        private fun normalizeKey(rawKey: String): String {
            if (rawKey.isEmpty()) return ""
            val hasEdgeWhitespace = rawKey[0].isWhitespace() || rawKey[rawKey.length - 1].isWhitespace()
            val normalized = if (needsArabicNorm(rawKey)) normArabic(rawKey) else rawKey
            if (!hasEdgeWhitespace && normalized === rawKey) return rawKey
            return normalized.trim()
        }

        fun normArabic(text: String): String {
            if (!needsArabicNorm(text)) return text
            val sb = StringBuilder(text.length)
            for (i in 0 until text.length) {
                val ch = text[i]
                when {
                    ch in '\u064B'..'\u0652' || ch == '\u0640' -> Unit
                    ch == '\u0623' || ch == '\u0625' || ch == '\u0622' || ch == '\u0671' -> sb.append('\u0627')
                    ch == '\u0649' -> sb.append('\u064A')
                    ch == '\u0629' -> sb.append('\u0647')
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun normalizeDigitsAndPunct(text: String): String {
            var firstIdx = -1
            for (i in 0 until text.length) {
                if (isDigitsOrPunctNormChar(text[i])) {
                    firstIdx = i
                    break
                }
            }
            if (firstIdx < 0) return text
            val sb = StringBuilder(text.length)
            sb.append(text, 0, firstIdx)
            for (i in firstIdx until text.length) {
                val ch = text[i]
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

        private fun sanitizeAlreadyNormalized(text: String): String {
            if (text.isEmpty()) return ""
            var s = if (containsArabicChar(text)) ARABIC_STRIP_REGEX.replace(text, "") else text
            s = MULTI_SPACE_REGEX.replace(s, " ")
            s = s.replace(" :", ":").replace(" ,", ",").replace(" .", ".")
            return s.trim()
        }

        fun sanitizeZeroArabic(text: String): String {
            if (text.isEmpty()) return ""
            return sanitizeAlreadyNormalized(normalizeDigitsAndPunct(text))
        }

        fun sanitizeLatex(tex: String): String {
            if (tex.isEmpty()) return ""
            return if (containsArabicChar(tex)) {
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

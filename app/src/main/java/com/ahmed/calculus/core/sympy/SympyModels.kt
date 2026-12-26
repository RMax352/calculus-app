package com.ahmed.calculus.core.sympy

import org.json.JSONArray
import org.json.JSONObject

data class StepSegment(
    val k: String,
    val v: String
)

data class SympyStep(
    val t: String,
    val ar: String = "",
    val en: String = "",
    val rule: String = "",
    val why: String = "",
    val whyEn: String = "",
    val how: List<String> = emptyList(),
    val howEn: List<String> = emptyList(),
    val segs: List<StepSegment> = emptyList(),
    val formulaLatex: String = "",
    val substitutionLatex: String = "",
    val stepLatex: String = "",
    val laymanText: String = "",
    val laymanPt: String = "",
    val laymanEn: String = ""
)

data class SympySection(
    val title: String,
    val value: String = "",
    val latex: String = "",
    val titlePt: String = "",
    val titleEn: String = "",
    val valuePt: String = "",
    val valueEn: String = ""
)

data class TextbookData(
    val given: String = "",
    val required: String = "",
    val solution: List<String> = emptyList(),
    val answer: String = ""
)

data class SuggestItem(
    val l: String,
    val k: String,
    val a: String,
    val b: String = "",
    val c: String = ""
)

data class SympyResult(
    val ok: Boolean,
    val title: String = "",
    val result: String = "",
    val check: String = "",
    val latex: String = "",
    val decimal: String = "",
    val rootsTex: String = "",
    val kind: String = "",
    val input: String = "",
    val errRaw: String = "",
    val error: Boolean = false,
    val errorMessage: String = "",
    val errorPt: String = "",
    val errorEn: String = "",
    val hintText: String = "",
    val hintPt: String = "",
    val hintEn: String = "",
    val steps: List<SympyStep> = emptyList(),
    val sections: List<SympySection> = emptyList(),
    val pendingOv: Boolean = false,
    val ovArg: String = "",
    val ovN: Int = 0,
    val textbook: TextbookData? = null,
    val suggest: List<SuggestItem> = emptyList(),
    val problem: String = "",
    val expr: String = "",
    val topic: String = "",
    val level: Int = 0,
    val practice: Boolean = false,
    val correct: Boolean = false,
    val expected: String = "",
    val problemLatex: String = "",
    val verificationLatex: String = "",
    val verificationText: String = "",
    val verificationPt: String = "",
    val verificationEn: String = ""
) {
    companion object {
        fun fromJson(json: String): SympyResult {
            val obj = JSONObject(json)
            return fromJsonObject(obj)
        }

        private fun JSONObject.optStringSafe(key: String, fallback: String = ""): String =
            if (isNull(key)) fallback else optString(key, fallback)

        private fun JSONArray.optStringSafe(index: Int, fallback: String = ""): String =
            if (isNull(index)) fallback else optString(index, fallback)

        fun fromJsonObject(obj: JSONObject): SympyResult {
            val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
            val steps = buildList {
                for (i in 0 until stepsArr.length()) {
                    val item = stepsArr.opt(i)
                    if (item is JSONObject) {
                        val segsArr = item.optJSONArray("segs") ?: JSONArray()
                        val segs = buildList {
                            for (j in 0 until segsArr.length()) {
                                val sg = segsArr.optJSONObject(j) ?: continue
                                add(
                                    StepSegment(
                                        k = sg.optStringSafe("k", "t"),
                                        v = sg.optStringSafe("v", "")
                                    )
                                )
                            }
                        }
                        val howArr = item.optJSONArray("how") ?: JSONArray()
                        val how = buildList {
                            for (j in 0 until howArr.length()) add(howArr.optStringSafe(j, ""))
                        }
                        val howEnArr = item.optJSONArray("howEn") ?: JSONArray()
                        val howEn = buildList {
                            for (j in 0 until howEnArr.length()) add(howEnArr.optStringSafe(j, ""))
                        }
                        add(
                            SympyStep(
                                t = item.optStringSafe("t", ""),
                                ar = item.optStringSafe("ar", ""),
                                en = item.optStringSafe("en", ""),
                                rule = item.optStringSafe("rule", ""),
                                why = item.optStringSafe("why", ""),
                                whyEn = item.optStringSafe("whyEn", ""),
                                how = how,
                                howEn = howEn,
                                segs = segs,
                                formulaLatex = item.optStringSafe("formulaLatex", ""),
                                substitutionLatex = item.optStringSafe("substitutionLatex", ""),
                                stepLatex = item.optStringSafe("stepLatex", ""),
                                laymanText = item.optStringSafe("laymanText", ""),
                                laymanPt = item.optStringSafe("laymanPt", ""),
                                laymanEn = item.optStringSafe("laymanEn", "")
                            )
                        )
                    } else if (item != null && item != JSONObject.NULL) {
                        add(SympyStep(t = item.toString()))
                    }
                }
            }

            val secsArr = obj.optJSONArray("sections") ?: JSONArray()
            val sections = buildList {
                for (i in 0 until secsArr.length()) {
                    val sec = secsArr.optJSONObject(i) ?: continue
                    add(
                        SympySection(
                            title = sec.optStringSafe("title", ""),
                            value = sec.optStringSafe("value", ""),
                            latex = sec.optStringSafe("latex", ""),
                            titlePt = sec.optStringSafe("titlePt", ""),
                            titleEn = sec.optStringSafe("titleEn", ""),
                            valuePt = sec.optStringSafe("valuePt", ""),
                            valueEn = sec.optStringSafe("valueEn", "")
                        )
                    )
                }
            }

            val tbObj = obj.optJSONObject("textbook")
            val textbook = tbObj?.let { tb ->
                val solArr = tb.optJSONArray("solution") ?: JSONArray()
                val sol = buildList {
                    for (i in 0 until solArr.length()) add(solArr.optStringSafe(i, ""))
                }
                TextbookData(
                    given = tb.optStringSafe("given", ""),
                    required = tb.optStringSafe("required", ""),
                    solution = sol,
                    answer = tb.optStringSafe("answer", "")
                )
            }

            val sugArr = obj.optJSONArray("suggest") ?: JSONArray()
            val suggest = buildList {
                for (i in 0 until sugArr.length()) {
                    val sg = sugArr.optJSONObject(i) ?: continue
                    add(
                        SuggestItem(
                            l = sg.optStringSafe("l", ""),
                            k = sg.optStringSafe("k", ""),
                            a = sg.optStringSafe("a", ""),
                            b = sg.optStringSafe("b", ""),
                            c = sg.optStringSafe("c", "")
                        )
                    )
                }
            }

            val errVal = obj.opt("error")
            val isErr = when (errVal) {
                is Boolean -> errVal
                is String -> errVal.isNotEmpty()
                else -> false
            }
            val errMsg = if (errVal is String) errVal else obj.optStringSafe("errorMessage", "")

            return SympyResult(
                ok = obj.optBoolean("ok", false),
                title = obj.optStringSafe("title", ""),
                result = obj.optStringSafe("result", ""),
                check = obj.optStringSafe("check", ""),
                latex = obj.optStringSafe("latex", ""),
                decimal = obj.optStringSafe("decimal", ""),
                rootsTex = obj.optStringSafe("rootsTex", ""),
                kind = obj.optStringSafe("kind", ""),
                input = obj.optStringSafe("input", ""),
                errRaw = obj.optStringSafe("err_raw", ""),
                error = isErr,
                errorMessage = errMsg,
                errorPt = obj.optStringSafe("errorPt", ""),
                errorEn = obj.optStringSafe("errorEn", ""),
                hintText = obj.optStringSafe("hintText", ""),
                hintPt = obj.optStringSafe("hintPt", ""),
                hintEn = obj.optStringSafe("hintEn", ""),
                steps = steps,
                sections = sections,
                pendingOv = obj.optBoolean("pending_ov", false),
                ovArg = obj.optString("ov_arg", ""),
                ovN = obj.optInt("ov_n", 0),
                textbook = textbook,
                suggest = suggest,
                problem = obj.optStringSafe("problem", ""),
                expr = obj.optStringSafe("expr", ""),
                topic = obj.optStringSafe("topic", ""),
                level = obj.optInt("level", 0),
                practice = obj.optBoolean("practice", false),
                correct = obj.optBoolean("correct", false),
                expected = obj.optStringSafe("expected", ""),
                problemLatex = obj.optStringSafe("problemLatex", ""),
                verificationLatex = obj.optStringSafe("verificationLatex", ""),
                verificationText = obj.optStringSafe("verificationText", ""),
                verificationPt = obj.optStringSafe("verificationPt", ""),
                verificationEn = obj.optStringSafe("verificationEn", "")
            )
        }
    }
}

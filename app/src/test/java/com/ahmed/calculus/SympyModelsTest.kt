package com.ahmed.calculus.core.sympy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SympyModelsTest {

    @Test
    fun fromJson_convertsJsonNullStringFieldsToEmptyStringsAcrossAllModels() {
        val json = """
        {
          "ok": true,
          "title": null,
          "result": null,
          "check": null,
          "latex": null,
          "decimal": null,
          "rootsTex": null,
          "kind": null,
          "input": null,
          "err_raw": null,
          "error": null,
          "problem": null,
          "expr": null,
          "topic": null,
          "expected": null,
          "problemLatex": null,
          "verificationLatex": null,
          "verificationText": null,
          "verificationPt": null,
          "verificationEn": null,
          "steps": [
            {
              "t": null,
              "ar": null,
              "en": null,
              "rule": null,
              "why": null,
              "whyEn": null,
              "how": [null, "valid how"],
              "howEn": [null],
              "segs": [{"k": null, "v": null}],
              "formulaLatex": null,
              "substitutionLatex": null,
              "stepLatex": null,
              "laymanText": null,
              "laymanPt": null,
              "laymanEn": null
            },
            null
          ],
          "sections": [
            {
              "title": null,
              "value": null,
              "latex": null,
              "titlePt": null,
              "titleEn": null,
              "valuePt": null,
              "valueEn": null
            }
          ],
          "textbook": {
            "given": null,
            "required": null,
            "solution": [null, "step 1"],
            "answer": null
          },
          "suggest": [
            {"l": null, "k": null, "a": null, "b": null, "c": null}
          ]
        }
        """.trimIndent()

        val res = SympyResult.fromJson(json)
        assertTrue(res.ok)
        assertFalse(res.error)
        assertEquals("", res.errorMessage)
        assertEquals("", res.title)
        assertEquals("", res.result)
        assertEquals("", res.check)
        assertEquals("", res.latex)
        assertEquals("", res.decimal)
        assertEquals("", res.rootsTex)
        assertEquals("", res.kind)
        assertEquals("", res.input)
        assertEquals("", res.errRaw)
        assertEquals("", res.problem)
        assertEquals("", res.expr)
        assertEquals("", res.topic)
        assertEquals("", res.expected)
        assertEquals("", res.problemLatex)
        assertEquals("", res.verificationLatex)
        assertEquals("", res.verificationText)
        assertEquals("", res.verificationPt)
        assertEquals("", res.verificationEn)

        // Null array element in steps is skipped; object step has empty strings (never "null")
        assertEquals(1, res.steps.size)
        val step = res.steps.first()
        assertEquals("", step.t)
        assertEquals("", step.ar)
        assertEquals("", step.en)
        assertEquals("", step.rule)
        assertEquals("", step.why)
        assertEquals("", step.whyEn)
        assertEquals(listOf("", "valid how"), step.how)
        assertEquals(listOf(""), step.howEn)
        assertEquals(1, step.segs.size)
        assertEquals("t", step.segs.first().k)
        assertEquals("", step.segs.first().v)
        assertEquals("", step.formulaLatex)
        assertEquals("", step.substitutionLatex)
        assertEquals("", step.stepLatex)
        assertEquals("", step.laymanText)
        assertEquals("", step.laymanPt)
        assertEquals("", step.laymanEn)

        assertEquals(1, res.sections.size)
        assertEquals("", res.sections.first().title)
        assertEquals("", res.sections.first().value)
        assertEquals("", res.sections.first().latex)
        assertEquals("", res.sections.first().titlePt)
        assertEquals("", res.sections.first().titleEn)
        assertEquals("", res.sections.first().valuePt)
        assertEquals("", res.sections.first().valueEn)

        assertNotNull(res.textbook)
        val tb = res.textbook!!
        assertEquals("", tb.given)
        assertEquals("", tb.required)
        assertEquals(listOf("", "step 1"), tb.solution)
        assertEquals("", tb.answer)

        assertEquals(1, res.suggest.size)
        val sug = res.suggest.first()
        assertEquals("", sug.l)
        assertEquals("", sug.k)
        assertEquals("", sug.a)
        assertEquals("", sug.b)
        assertEquals("", sug.c)
    }

    @Test
    fun fromJson_parsesStringErrorAndBooleanErrorFields() {
        val strErr = SympyResult.fromJson("""{"ok":false,"error":"Syntax error"}""")
        assertFalse(strErr.ok)
        assertTrue(strErr.error)
        assertEquals("Syntax error", strErr.errorMessage)

        val boolErr = SympyResult.fromJson("""{"ok":false,"error":true,"result":"Failed"}""")
        assertTrue(boolErr.error)
        assertEquals("", boolErr.errorMessage)
        assertEquals("Failed", boolErr.result)
    }
}

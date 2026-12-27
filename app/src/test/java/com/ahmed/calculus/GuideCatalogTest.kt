package com.ahmed.calculus.ui.screens.guide

import com.ahmed.calculus.core.settings.AppLanguage
import com.ahmed.calculus.ui.components.CalcDrawerTab
import com.ahmed.calculus.ui.components.DrawerKeySpec
import com.ahmed.calculus.ui.components.buildCalculusDrawerRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideCatalogTest {

    private val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")

    @Test
    fun guideEntries_haveUniqueIds_coverAllCalculatorDrawerKeys_andAvoidArabicLeakage() {
        val ids = GuideCatalog.entries.map { it.id }
        assertEquals("Guide entry IDs must be unique", ids.size, ids.toSet().size)

        val documentedKeys = GuideCatalog.entries.map { it.keyLabel }.toSet()
        for (tab in CalcDrawerTab.entries) {
            val specs = buildCalculusDrawerRows(
                tab = tab,
                invActive = false,
                hypActive = false,
                onToggleInv = {},
                onToggleHyp = {}
            ).flatten()
            for (spec in specs) {
                val label = when (spec) {
                    is DrawerKeySpec.Action -> spec.label
                    is DrawerKeySpec.Toggle -> spec.label
                }
                assertTrue(
                    "Calculator key '$label' in $tab must be documented in GuideCatalog",
                    label in documentedKeys
                )
            }
        }

        for (entry in GuideCatalog.entries) {
            for (lang in listOf(AppLanguage.PT_BR, AppLanguage.EN)) {
                val title = entry.title(lang)
                val summary = entry.summary(lang)
                assertTrue(title.isNotBlank())
                assertTrue(summary.isNotBlank())
                assertFalse("Arabic leaked in ${entry.id} title ($lang)", arabicRegex.containsMatchIn(title))
                assertFalse("Arabic leaked in ${entry.id} summary ($lang)", arabicRegex.containsMatchIn(summary))
            }
            entry.keyLatex?.let { latex ->
                assertFalse("Escaped prime in keyLatex for ${entry.id}: $latex", latex.contains("\\'"))
            }
        }
    }

    @Test
    fun allGuideExamples_passCalculatorHandoffSanitizer() {
        var exampleCount = 0
        for (entry in GuideCatalog.entries) {
            for (example in entry.examples) {
                exampleCount++
                val payload = GuideCatalog.toHandoffPayload(example)
                assertNotNull(
                    "Guide example '${example.expression}' in '${entry.id}' must pass HandoffSanitizer",
                    payload
                )
                assertFalse("Escaped prime in example LaTeX: ${example.latex}", example.latex.contains("\\'"))
                for (lang in listOf(AppLanguage.PT_BR, AppLanguage.EN)) {
                    assertFalse(arabicRegex.containsMatchIn(example.title(lang)))
                    example.note(lang)?.let { note ->
                        assertFalse(arabicRegex.containsMatchIn(note))
                    }
                }
            }
        }
        assertTrue("Expected at least 12 runnable guide examples, got $exampleCount", exampleCount >= 12)
    }

    @Test
    fun filter_supportsCategoryAndAccentFoldedSearch() {
        val calcEntries = GuideCatalog.filter(GuideCategory.CALCULUS, "", AppLanguage.PT_BR)
        assertEquals(10, calcEntries.size)

        val primeMatches = GuideCatalog.filter(null, "edo", AppLanguage.PT_BR)
        assertTrue(primeMatches.any { it.id == "calc_prime" })

        val fracMatches = GuideCatalog.filter(null, "fracao", AppLanguage.PT_BR)
        assertTrue(fracMatches.any { it.id == "alg_frac" })

        val rootMatches = GuideCatalog.filter(GuideCategory.ALGEBRA, "cubica", AppLanguage.PT_BR)
        assertTrue(rootMatches.any { it.id == "alg_sqrt" })

        val logMatches = GuideCatalog.filter(GuideCategory.TRIG, "personalizada", AppLanguage.PT_BR)
        assertTrue(logMatches.any { it.id == "trig_log" })

        val empty = GuideCatalog.filter(null, "xyzzynonexistent", AppLanguage.EN)
        assertTrue(empty.isEmpty())
    }
}

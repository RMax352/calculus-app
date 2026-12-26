package com.ahmed.calculus.ui.screens.library

import com.ahmed.calculus.core.handoff.HandoffSanitizer
import com.ahmed.calculus.core.history.FormulaCategory
import com.ahmed.calculus.core.history.FormulaItem
import com.ahmed.calculus.core.history.HistoryItem
import com.ahmed.calculus.core.history.HistoryRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryHandoffGatingTest {

    @Test
    fun historyCardHandoffs_omitsUseResultForNonSanitizableSymbolicOutputs() {
        val incompatibleResults = listOf(
            "C1*e^(-2*x) + e^(-x)",
            "Piecewise((x, x > 0), (0, True))",
            "x = ±2",
            "∅",
            "x = -2, x = 2"
        )

        for (res in incompatibleResults) {
            val item = HistoryItem(
                expression = "x^2 - 4 = 0",
                result = res,
                graphableExpr = "x^2 - 4"
            )
            val handoffs = resolveHistoryCardHandoffs(item)
            assertNotNull("Expected valid expression handoff for $res", handoffs.openInCalculator)
            assertNull("Expected useResult omitted for incompatible result: $res", handoffs.useResult)
            assertNotNull("Expected valid graph handoff for $res", handoffs.openInGraph)
        }
    }

    @Test
    fun historyCardHandoffs_enablesAllValidPayloadsAndOmitsInvalidExpression() {
        val validItem = HistoryItem(
            expression = "d/dx (x^3)",
            result = "3*x^2",
            graphableExpr = "x^3"
        )
        val validHandoffs = resolveHistoryCardHandoffs(validItem)
        assertEquals(HandoffSanitizer.sanitizeCalcPayload("d/dx (x^3)"), validHandoffs.openInCalculator)
        assertEquals(HandoffSanitizer.sanitizeCalcPayload("3*x^2"), validHandoffs.useResult)
        assertNotNull(validHandoffs.openInGraph)

        val invalidExprItem = HistoryItem(
            expression = "R_A = 5, R_B = 5",
            result = "5"
        )
        val invalidExprHandoffs = resolveHistoryCardHandoffs(invalidExprItem)
        assertNull(invalidExprHandoffs.openInCalculator)
        assertNotNull(invalidExprHandoffs.useResult)
        assertNull(invalidExprHandoffs.openInGraph)
    }

    @Test
    fun formulaCardHandoffs_matchesSanitizerForAllBuiltInFormulas() {
        for (formula in HistoryRepository.builtInFormulas) {
            val handoffs = resolveFormulaCardHandoffs(formula)
            assertEquals(
                "Mismatch for formula ${formula.id}",
                HandoffSanitizer.sanitizeCalcPayload(formula.expression),
                handoffs.openInCalculator
            )
            assertEquals(
                "Graph mismatch for formula ${formula.id}",
                formula.graphableExpr?.let(HandoffSanitizer::sanitizeGraphPayload),
                handoffs.openInGraph
            )
        }

        val incompatibleFormula = FormulaItem(
            id = "test_piecewise",
            category = FormulaCategory.CALCULUS,
            titlePt = "Função por Partes",
            titleEn = "Piecewise Function",
            expression = "Piecewise((x, x > 0), (0, True))",
            latex = "|x|"
        )
        assertNull(resolveFormulaCardHandoffs(incompatibleFormula).openInCalculator)
    }
}

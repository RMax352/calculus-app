package com.ahmed.calculus.core.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SolutionExporterTest {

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
}

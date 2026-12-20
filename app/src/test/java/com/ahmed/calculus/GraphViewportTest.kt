package com.ahmed.calculus.ui.screens.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GraphViewportTest {

    private fun assertUnitAspectRatio(vp: GraphViewport, widthPx: Int, heightPx: Int, tolFraction: Double = 1e-3) {
        val pxPerUnitX = widthPx / vp.width
        val pxPerUnitY = heightPx / vp.height
        val relDiff = abs(pxPerUnitX - pxPerUnitY) / maxOf(pxPerUnitX, pxPerUnitY)
        assertTrue(
            "Expected 1:1 pixel scale within ${tolFraction * 100}%, got pxPerUnitX=$pxPerUnitX, pxPerUnitY=$pxPerUnitY",
            relDiff < tolFraction
        )
    }

    @Test
    fun fitAspect_portrait360x540_producesExactSquareScale() {
        val fitted = GraphViewport.Default.fitAspect(360, 540)
        assertEquals(-8.0, fitted.xMin, 1e-9)
        assertEquals(8.0, fitted.xMax, 1e-9)
        assertEquals(-12.0, fitted.yMin, 1e-9)
        assertEquals(12.0, fitted.yMax, 1e-9)
        assertUnitAspectRatio(fitted, 360, 540, 1e-9)
    }

    @Test
    fun fitAspect_landscape540x360_producesExactSquareScale() {
        val fitted = GraphViewport.Default.fitAspect(540, 360)
        assertEquals(-8.0, fitted.xMin, 1e-9)
        assertEquals(8.0, fitted.xMax, 1e-9)
        assertEquals(-16.0 / 3.0, fitted.yMin, 1e-9)
        assertEquals(16.0 / 3.0, fitted.yMax, 1e-9)
        assertUnitAspectRatio(fitted, 540, 360, 1e-9)
    }

    @Test
    fun fitAspect_preservesNonZeroCenterAndWidthAcrossResizes() {
        val panned = GraphViewport.Default.panByWorld(3.5, -2.25)
        val collapsed = panned.fitAspect(360, 540)
        assertEquals(panned.centerX, collapsed.centerX, 1e-9)
        assertEquals(panned.centerY, collapsed.centerY, 1e-9)
        assertEquals(panned.width, collapsed.width, 1e-9)
        assertUnitAspectRatio(collapsed, 360, 540, 1e-9)

        val expanded = collapsed.fitAspect(360, 320)
        assertEquals(panned.centerX, expanded.centerX, 1e-9)
        assertEquals(panned.centerY, expanded.centerY, 1e-9)
        assertEquals(panned.width, expanded.width, 1e-9)
        assertUnitAspectRatio(expanded, 360, 320, 1e-9)

        val restored = expanded.fitAspect(360, 540)
        assertEquals(collapsed.xMin, restored.xMin, 1e-9)
        assertEquals(collapsed.xMax, restored.xMax, 1e-9)
        assertEquals(collapsed.yMin, restored.yMin, 1e-9)
        assertEquals(collapsed.yMax, restored.yMax, 1e-9)
    }

    @Test
    fun fitAspect_ignoresZeroNegativeAndNonFiniteDimensions() {
        val orig = GraphViewport.Default
        assertEquals(orig, orig.fitAspect(0, 540))
        assertEquals(orig, orig.fitAspect(360, 0))
        assertEquals(orig, orig.fitAspect(-360, 540))
        assertEquals(orig, orig.fitAspect(360, -540))
        assertEquals(orig, orig.fitAspect(Float.NaN, 540f))
        assertEquals(orig, orig.fitAspect(360f, Float.POSITIVE_INFINITY))
    }

    @Test
    fun zoomAt_preservesAspectRatioAtMinAndMaxBounds_portrait() {
        var vp = GraphViewport.Default.fitAspect(360, 540)
        val expectedRatio = 540.0 / 360.0

        // Repeatedly zoom in past the 1e-4 limit
        repeat(30) {
            vp = vp.zoomAt(1.5, -2.0, 4.0)
            assertEquals(expectedRatio, vp.height / vp.width, 1e-6)
            assertTrue("width >= 1e-4, was ${vp.width}", vp.width >= GraphViewport.MIN_SPAN - 1e-12)
            assertTrue("height >= 1e-4, was ${vp.height}", vp.height >= GraphViewport.MIN_SPAN - 1e-12)
        }
        assertEquals(GraphViewport.MIN_SPAN, vp.width, 1e-12)
        assertEquals(GraphViewport.MIN_SPAN * expectedRatio, vp.height, 1e-12)

        // Repeatedly zoom out past the 1e6 limit
        repeat(40) {
            vp = vp.zoomAt(1.5, -2.0, 0.25)
            assertEquals(expectedRatio, vp.height / vp.width, 1e-6)
            assertTrue("width <= 1e6, was ${vp.width}", vp.width <= GraphViewport.MAX_SPAN + 1e-6)
            assertTrue("height <= 1e6, was ${vp.height}", vp.height <= GraphViewport.MAX_SPAN + 1e-6)
        }
        assertEquals(GraphViewport.MAX_SPAN, vp.height, 1e-6)
        assertEquals(GraphViewport.MAX_SPAN / expectedRatio, vp.width, 1e-6)
    }

    @Test
    fun zoomAt_preservesAspectRatioAtMinAndMaxBounds_landscape() {
        var vp = GraphViewport.PhaseDefault.fitAspect(540, 360)
        val expectedRatio = 360.0 / 540.0

        repeat(30) {
            vp = vp.zoomCenter(4.0)
            assertEquals(expectedRatio, vp.height / vp.width, 1e-6)
            assertTrue(vp.width >= GraphViewport.MIN_SPAN - 1e-12)
            assertTrue(vp.height >= GraphViewport.MIN_SPAN - 1e-12)
        }
        assertEquals(GraphViewport.MIN_SPAN, vp.height, 1e-12)

        repeat(40) {
            vp = vp.zoomCenter(0.25)
            assertEquals(expectedRatio, vp.height / vp.width, 1e-6)
            assertTrue(vp.width <= GraphViewport.MAX_SPAN + 1e-6)
            assertTrue(vp.height <= GraphViewport.MAX_SPAN + 1e-6)
        }
        assertEquals(GraphViewport.MAX_SPAN, vp.width, 1e-6)
    }

    @Test
    fun zoomAt_preservesAnchorPointAndIgnoresNonFiniteZoom() {
        val vp = GraphViewport.Default.fitAspect(360, 540)
        val anchorX = 2.0
        val anchorY = -3.0
        val rxBefore = (anchorX - vp.xMin) / vp.width
        val ryBefore = (anchorY - vp.yMin) / vp.height

        val zoomed = vp.zoomAt(anchorX, anchorY, 2.0)
        val rxAfter = (anchorX - zoomed.xMin) / zoomed.width
        val ryAfter = (anchorY - zoomed.yMin) / zoomed.height

        assertEquals(rxBefore, rxAfter, 1e-9)
        assertEquals(ryBefore, ryAfter, 1e-9)
        assertEquals(vp, vp.zoomAt(anchorX, anchorY, Double.NaN))
    }

    @Test
    fun computeGridSteps_sharesCommonStepWhenPixelScalesMatch() {
        val portraitVp = GraphViewport.Default.fitAspect(360, 540)
        val (px, py) = computeGridSteps(portraitVp, 360f, 540f)
        assertEquals(px, py, 1e-12)
        assertEquals(2.0, px, 1e-12)

        val landscapeVp = GraphViewport.Default.fitAspect(540, 360)
        val (lx, ly) = computeGridSteps(landscapeVp, 540f, 360f)
        assertEquals(lx, ly, 1e-12)
    }

    @Test
    fun fitNyquistViewport_maintainsUnitAspectAndContainsBounds() {
        val maxCoord = 2.5
        val portraitVp = fitNyquistViewport(maxCoord, 360f, 540f)
        assertUnitAspectRatio(portraitVp, 360, 540, 1e-9)
        assertTrue(portraitVp.xMin <= -maxCoord + 1e-9 && portraitVp.xMax >= maxCoord - 1e-9)
        assertTrue(portraitVp.yMin <= -maxCoord + 1e-9 && portraitVp.yMax >= maxCoord - 1e-9)

        val landscapeVp = fitNyquistViewport(maxCoord, 540f, 360f)
        assertUnitAspectRatio(landscapeVp, 540, 360, 1e-9)
        assertTrue(landscapeVp.xMin <= -maxCoord + 1e-9 && landscapeVp.xMax >= maxCoord - 1e-9)
        assertTrue(landscapeVp.yMin <= -maxCoord + 1e-9 && landscapeVp.yMax >= maxCoord - 1e-9)
    }
}

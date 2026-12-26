package com.ahmed.calculus.ui.screens.graph

import com.ahmed.calculus.core.rust.CriticalPoint
import com.ahmed.calculus.core.rust.CurveData
import com.ahmed.calculus.core.rust.Eval2dResult
import com.ahmed.calculus.core.rust.IntersectionPoint
import com.ahmed.calculus.core.rust.Point2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphHitTestTest {

    private val viewport = GraphViewport(xMin = -10.0, xMax = 10.0, yMin = -10.0, yMax = 10.0)
    private val canvasW = 1000f
    private val canvasH = 1000f
    // 1 world unit = 50 px in this 1000x1000 canvas over [-10, 10] x [-10, 10]
    private val hitRadiusPx = 72f // e.g., 24dp at 3.0 density

    private fun curveEntry(id: String, colorArgb: Long, visible: Boolean = true) = GraphCurveEntry(
        id = id,
        exprRaw = "x",
        latex = "x",
        colorArgb = colorArgb,
        visible = visible
    )

    @Test
    fun findNearestPoint2d_selectsRootMaxMinInflectionAndIntersectionWithinHitRadius() {
        val curves = listOf(
            curveEntry("c1", GraphPalette.CurveColors[0]),
            curveEntry("c2", GraphPalette.CurveColors[1])
        )
        val eval = Eval2dResult(
            ok = true,
            curves = listOf(
                CurveData(
                    id = "c1",
                    segments = emptyList(),
                    criticalPoints = listOf(
                        CriticalPoint(kind = "root", x = -4.0, y = 0.0),
                        CriticalPoint(kind = "max", x = 0.0, y = 4.0),
                        CriticalPoint(kind = "min", x = 4.0, y = -4.0),
                        CriticalPoint(kind = "inflection", x = 2.0, y = 1.0)
                    )
                )
            ),
            intersections = listOf(
                IntersectionPoint(x = -2.0, y = 2.0, a = "c1", b = "c2")
            )
        )

        // Tap 20 px away from inflection (2, 1) -> screen (600, 450)
        val inflectionHit = GraphHitTest.findNearestPoint2d(
            tapX = 612f,
            tapY = 466f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(inflectionHit)
        assertEquals("inflection", inflectionHit!!.kind)
        assertEquals(2.0, inflectionHit.x, 1e-9)
        assertEquals(1.0, inflectionHit.y, 1e-9)
        assertEquals(GraphPalette.CurveColors[0], inflectionHit.colorArgb)
        assertEquals(listOf("c1"), inflectionHit.curveIds)

        // Tap near intersection (-2, 2) -> screen (400, 400)
        val interHit = GraphHitTest.findNearestPoint2d(
            tapX = 410f,
            tapY = 390f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(interHit)
        assertEquals("intersection", interHit!!.kind)
        assertEquals(-2.0, interHit.x, 1e-9)
        assertEquals(2.0, interHit.y, 1e-9)
        assertEquals(listOf("c1", "c2"), interHit.curveIds)

        // Tap near root (-4, 0) -> screen (300, 500)
        val rootHit = GraphHitTest.findNearestPoint2d(
            tapX = 300f,
            tapY = 500f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertEquals("root", rootHit?.kind)

        // Tap near max (0, 4) -> screen (500, 300)
        val maxHit = GraphHitTest.findNearestPoint2d(
            tapX = 500f,
            tapY = 300f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertEquals("max", maxHit?.kind)

        // Tap near min (4, -4) -> screen (700, 700)
        val minHit = GraphHitTest.findNearestPoint2d(
            tapX = 700f,
            tapY = 700f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertEquals("min", minHit?.kind)
    }

    @Test
    fun findNearestPoint2d_multiCurveSameX_selectsClosestIn2dScreenSpace() {
        val curves = listOf(
            curveEntry("c1", GraphPalette.CurveColors[0]),
            curveEntry("c2", GraphPalette.CurveColors[1])
        )
        // Both curves have critical points at x = 0, separated vertically in y
        // c1 max at (0, 3) -> screen (500, 350)
        // c2 min at (0, 1) -> screen (500, 450)
        val eval = Eval2dResult(
            ok = true,
            curves = listOf(
                CurveData(
                    id = "c1",
                    segments = emptyList(),
                    criticalPoints = listOf(CriticalPoint(kind = "max", x = 0.0, y = 3.0))
                ),
                CurveData(
                    id = "c2",
                    segments = emptyList(),
                    criticalPoints = listOf(CriticalPoint(kind = "min", x = 0.0, y = 1.0))
                )
            )
        )

        // Tap closer to upper curve's max (500, 350): tap at (505, 365) -> dist ~15.8px vs ~85.1px
        val upperHit = GraphHitTest.findNearestPoint2d(
            tapX = 505f,
            tapY = 365f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(upperHit)
        assertEquals("max", upperHit!!.kind)
        assertEquals(listOf("c1"), upperHit.curveIds)
        assertEquals(3.0, upperHit.y, 1e-9)

        // Tap closer to lower curve's min (500, 450): tap at (495, 435) -> dist ~15.8px vs ~85.1px
        val lowerHit = GraphHitTest.findNearestPoint2d(
            tapX = 495f,
            tapY = 435f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(lowerHit)
        assertEquals("min", lowerHit!!.kind)
        assertEquals(listOf("c2"), lowerHit.curveIds)
        assertEquals(1.0, lowerHit.y, 1e-9)
    }

    @Test
    fun findNearestPoint2d_missOutsideHitRadius_returnsNull() {
        val curves = listOf(curveEntry("c1", GraphPalette.CurveColors[0]))
        val eval = Eval2dResult(
            ok = true,
            curves = listOf(
                CurveData(
                    id = "c1",
                    segments = emptyList(),
                    criticalPoints = listOf(CriticalPoint(kind = "root", x = 0.0, y = 0.0)) // screen (500, 500)
                )
            )
        )

        // Tap 80 px away (> 72 px hit radius)
        val miss = GraphHitTest.findNearestPoint2d(
            tapX = 580f,
            tapY = 500f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNull(miss)
    }

    @Test
    fun findNearestPoint2d_ignoresHiddenCurvesAndPrefersIntersectionOnExactTie() {
        val curves = listOf(
            curveEntry("c1", GraphPalette.CurveColors[0], visible = true),
            curveEntry("c2", GraphPalette.CurveColors[1], visible = true),
            curveEntry("c3", GraphPalette.CurveColors[2], visible = false)
        )
        val eval = Eval2dResult(
            ok = true,
            curves = listOf(
                CurveData(
                    id = "c1",
                    segments = emptyList(),
                    criticalPoints = listOf(CriticalPoint(kind = "root", x = 0.0, y = 0.0))
                ),
                CurveData(
                    id = "c3",
                    segments = emptyList(),
                    criticalPoints = listOf(CriticalPoint(kind = "max", x = 5.0, y = 5.0))
                )
            ),
            intersections = listOf(
                IntersectionPoint(x = 0.0, y = 0.0, a = "c1", b = "c2")
            )
        )

        // Exact overlap at (0, 0) prefers intersection (drawn on top)
        val tieHit = GraphHitTest.findNearestPoint2d(
            tapX = 500f,
            tapY = 500f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(tieHit)
        assertEquals("intersection", tieHit!!.kind)

        // Hidden curve c3's point at (5, 5) -> screen (750, 250) must be ignored
        val hiddenHit = GraphHitTest.findNearestPoint2d(
            tapX = 750f,
            tapY = 250f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNull(hiddenHit)
    }

    @Test
    fun formatKindLabel_mapsAllFiveKindsInPtBrAndEnWithoutArabicLeakage() {
        val expectedPt = mapOf(
            "root" to "Raiz",
            "max" to "Máx",
            "min" to "Mín",
            "inflection" to "Inflexão",
            "intersection" to "Interseção"
        )
        val expectedEn = mapOf(
            "root" to "Root",
            "max" to "Max",
            "min" to "Min",
            "inflection" to "Inflection",
            "intersection" to "Intersection"
        )

        val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F]")
        for ((kind, label) in expectedPt) {
            val actual = GraphHitTest.formatKindLabel(kind, isPortuguese = true)
            assertEquals(label, actual)
            assertFalse("Arabic leakage in pt-BR label for $kind", arabicRegex.containsMatchIn(actual!!))
        }
        for ((kind, label) in expectedEn) {
            val actual = GraphHitTest.formatKindLabel(kind, isPortuguese = false)
            assertEquals(label, actual)
            assertFalse("Arabic leakage in en label for $kind", arabicRegex.containsMatchIn(actual!!))
        }
        assertNull(GraphHitTest.formatKindLabel("unknown", isPortuguese = true))
        assertNull(GraphHitTest.formatKindLabel(null, isPortuguese = false))
    }

    @Test
    fun computeClampedCalloutPosition_clampsInsideBoundsAndAvoidsFabZone() {
        // Near top-left corner: flips below anchor and clamps x >= margin
        val topLeft = GraphHitTest.computeClampedCalloutPosition(
            anchorX = 10f,
            anchorY = 10f,
            calloutWidthPx = 180f,
            calloutHeightPx = 60f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 800f,
            marginPx = 12f,
            anchorGapPx = 16f,
            fabZoneWidthPx = 72f,
            fabZoneHeightPx = 232f
        )
        assertTrue(topLeft.xPx >= 12f)
        assertTrue(topLeft.yPx >= 12f)
        assertEquals(26f, topLeft.yPx, 1e-3f) // flipped below: 10 + 16

        // Near bottom-right FAB column: stays left of fabZoneWidthPx
        val bottomRight = GraphHitTest.computeClampedCalloutPosition(
            anchorX = 980f,
            anchorY = 760f,
            calloutWidthPx = 180f,
            calloutHeightPx = 60f,
            canvasWidthPx = 1000f,
            canvasHeightPx = 800f,
            marginPx = 12f,
            anchorGapPx = 16f,
            fabZoneWidthPx = 72f,
            fabZoneHeightPx = 232f
        )
        // Callout right edge must not intrude into [1000 - 72 - 12] = 916
        assertTrue(bottomRight.xPx + 180f <= 1000f - 72f - 12f + 1e-3f)
        assertTrue(bottomRight.yPx + 60f <= 800f - 12f + 1e-3f)
    }

    @Test
    fun collectVisibleSnapPointsAndResolveTraceCurve_handlesMultiCurve() {
        val curves = listOf(
            curveEntry("c1", GraphPalette.CurveColors[0], visible = true),
            curveEntry("c2", GraphPalette.CurveColors[1], visible = true),
            curveEntry("c3", GraphPalette.CurveColors[2], visible = false)
        )
        val eval = Eval2dResult(
            ok = true,
            curves = listOf(
                CurveData(id = "c1", segments = emptyList(), criticalPoints = listOf(CriticalPoint("root", 0.0, 0.0))),
                CurveData(id = "c2", segments = emptyList(), criticalPoints = listOf(CriticalPoint("inflection", 1.0, 2.0))),
                CurveData(id = "c3", segments = emptyList(), criticalPoints = listOf(CriticalPoint("max", 3.0, 4.0)))
            ),
            intersections = listOf(
                IntersectionPoint(x = 0.5, y = 0.5, a = "c1", b = "c2"),
                IntersectionPoint(x = 2.0, y = 2.0, a = "c1", b = "c3")
            )
        )

        val snapPoints = GraphHitTest.collectVisibleSnapPoints(curves, eval)
        // Includes c1's root, c2's inflection, and (c1, c2) intersection; excludes c3 and (c1, c3)
        assertEquals(3, snapPoints.size)
        assertTrue(snapPoints.any { it.kind == "root" })
        assertTrue(snapPoints.any { it.kind == "inflection" })
        assertTrue(snapPoints.any { it.kind == "intersection" && it.x == 0.5 })

        val hitC2 = InspectedGraphPoint("inflection", 1.0, 2.0, GraphPalette.CurveColors[1], listOf("c2"))
        val resolved = GraphHitTest.resolveTraceCurve(hitC2, curves, selectedCurveId = "c1")
        assertEquals("c2", resolved?.id)
    }

    @Test
    fun findNearestCurvePoint2d_projectsOntoNearestBranchWithinHitRadius() {
        val curves = listOf(
            curveEntry("imp1", GraphPalette.CurveColors[0], visible = true),
            curveEntry("impHidden", GraphPalette.CurveColors[1], visible = false)
        )
        // Upper branch y = 3 from x = -2 to x = 2; lower branch y = -3 from x = -2 to x = 2
        val eval = Eval2dResult(
            ok = true,
            curves = listOf(
                CurveData(
                    id = "imp1",
                    segments = listOf(
                        listOf(Point2D(-2.0, 3.0), Point2D(2.0, 3.0)),
                        listOf(Point2D(-2.0, -3.0), Point2D(2.0, -3.0))
                    )
                ),
                CurveData(
                    id = "impHidden",
                    segments = listOf(
                        listOf(Point2D(-2.0, 0.0), Point2D(2.0, 0.0))
                    )
                )
            )
        )

        // Tap near midpoint of upper branch (0, 3) -> screen (500, 350); tap at (500, 370) -> 20px away
        val upperHit = GraphHitTest.findNearestCurvePoint2d(
            tapX = 500f,
            tapY = 370f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(upperHit)
        assertEquals("curve", upperHit!!.kind)
        assertEquals(0.0, upperHit.x, 1e-6)
        assertEquals(3.0, upperHit.y, 1e-6)
        assertEquals(listOf("imp1"), upperHit.curveIds)

        // Tap near lower branch (1, -3) -> screen (550, 650); tap at (550, 635) -> 15px away
        val lowerHit = GraphHitTest.findNearestCurvePoint2d(
            tapX = 550f,
            tapY = 635f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(lowerHit)
        assertEquals(1.0, lowerHit!!.x, 1e-6)
        assertEquals(-3.0, lowerHit.y, 1e-6)

        // Tap on hidden curve at (0, 0) -> screen (500, 500) is 150px from visible branches (> 72px hitRadiusPx)
        val miss = GraphHitTest.findNearestCurvePoint2d(
            tapX = 500f,
            tapY = 500f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNull(miss)
    }

    @Test
    fun findNearestCurvePoint2d_supportsPackedFloatArraySegments() {
        val curves = listOf(curveEntry("imp1", GraphPalette.CurveColors[0], visible = true))
        val eval = Eval2dResult(
            ok = true,
            curves = listOf(
                CurveData(
                    id = "imp1",
                    packedSegments = listOf(
                        floatArrayOf(-2.0f, 3.0f, 2.0f, 3.0f),
                        floatArrayOf(-2.0f, -3.0f, 2.0f, -3.0f)
                    )
                )
            )
        )

        val upperHit = GraphHitTest.findNearestCurvePoint2d(
            tapX = 500f,
            tapY = 370f,
            canvasWidthPx = canvasW,
            canvasHeightPx = canvasH,
            viewport = viewport,
            curves = curves,
            eval2dResult = eval,
            hitRadiusPx = hitRadiusPx
        )
        assertNotNull(upperHit)
        assertEquals("curve", upperHit!!.kind)
        assertEquals(0.0, upperHit.x, 1e-4)
        assertEquals(3.0, upperHit.y, 1e-4)
        assertEquals(listOf("imp1"), upperHit.curveIds)
    }
}

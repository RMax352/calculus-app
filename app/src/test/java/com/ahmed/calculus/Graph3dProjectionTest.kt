package com.ahmed.calculus.ui.screens.graph

import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.rust.BodeData
import com.ahmed.calculus.core.rust.ControlResult
import com.ahmed.calculus.core.rust.Eval3dResult
import com.ahmed.calculus.core.rust.NyquistData
import com.ahmed.calculus.core.rust.PhaseData
import com.ahmed.calculus.core.rust.Point2D
import com.ahmed.calculus.core.rust.Point3D
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class Graph3dProjectionTest {

    private fun buildGrid3d(
        nx: Int,
        ny: Int,
        zFn: (x: Double, y: Double, i: Int, j: Int) -> Double
    ): Eval3dResult {
        var zMin = Double.POSITIVE_INFINITY
        var zMax = Double.NEGATIVE_INFINITY
        val rows = List(ny) { j ->
            val y = -3.0 + 6.0 * j / (ny - 1).coerceAtLeast(1)
            List(nx) { i ->
                val x = -3.0 + 6.0 * i / (nx - 1).coerceAtLeast(1)
                val z = zFn(x, y, i, j)
                if (z.isFinite()) {
                    if (z < zMin) zMin = z
                    if (z > zMax) zMax = z
                }
                Point3D(x, y, z)
            }
        }
        if (!zMin.isFinite()) zMin = 0.0
        if (!zMax.isFinite()) zMax = 0.0
        return Eval3dResult(
            ok = true,
            nx = nx,
            ny = ny,
            zMin = zMin,
            zMax = zMax,
            points = rows
        )
    }

    @Test
    fun project3dGrid32x32_matchesReferenceMathAndReusesBuffers() {
        val res = buildGrid3d(nx = 32, ny = 32) { x, y, _, _ ->
            sin(x) * cos(y)
        }
        val buffers = Graph3dScratchBuffers()
        val cx = 540f
        val cy = 420f
        val scale = 280f
        val yaw = 0.65f
        val pitch = 0.45f

        val quadCount = project3dGridIntoBuffers(res, cx, cy, scale, yaw, pitch, buffers)
        assertEquals(31 * 31, quadCount)
        assertEquals(quadCount, buffers.quadCount)

        // Verify every vertex is valid and matches the reference projection formula.
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosP = cos(pitch)
        val sinP = sin(pitch)
        val zSpan = res.zMax - res.zMin
        val zMid = 0.5 * (res.zMax + res.zMin)

        for (j in 0 until 32) {
            for (i in 0 until 32) {
                val idx = j * 32 + i
                assertTrue("Vertex ($i, $j) should be valid", buffers.valid[idx])
                val pt = res.points[j][i]
                val px = (pt.x / 3.0).toFloat()
                val py = (pt.y / 3.0).toFloat()
                val pz = (((pt.z - zMid) / (0.5 * zSpan)).coerceIn(-1.4, 1.4)).toFloat()
                val rx = px * cosY - py * sinY
                val ry = px * sinY + py * cosY
                val y2 = pz * cosP + ry * sinP
                val z2 = pz * sinP - ry * cosP
                val persp = 3.2f / (3.2f - z2 * 0.65f)
                assertEquals(cx + rx * scale * persp, buffers.projX[idx], 1e-4f)
                assertEquals(cy - y2 * scale * persp, buffers.projY[idx], 1e-4f)
                assertEquals(z2, buffers.projDepth[idx], 1e-5f)
            }
        }

        // Verify sorted quads are in non-decreasing depth order.
        for (k in 1 until quadCount) {
            val prev = buffers.quadOrder[k - 1]
            val curr = buffers.quadOrder[k]
            assertTrue(
                "Expected non-decreasing depth at $k: ${buffers.quadDepth[prev]} <= ${buffers.quadDepth[curr]}",
                buffers.quadDepth[prev] <= buffers.quadDepth[curr]
            )
        }

        // Capture array references and re-run with a different orbit angle: arrays must be reused.
        val projXRef = buffers.projX
        val projYRef = buffers.projY
        val projDepthRef = buffers.projDepth
        val validRef = buffers.valid
        val quadTopLeftRef = buffers.quadTopLeft
        val quadDepthRef = buffers.quadDepth
        val quadZNormRef = buffers.quadZNorm
        val quadOrderRef = buffers.quadOrder

        val quadCount2 = project3dGridIntoBuffers(res, cx, cy, scale, yaw + 0.3f, pitch - 0.1f, buffers)
        assertEquals(31 * 31, quadCount2)
        assertSame(projXRef, buffers.projX)
        assertSame(projYRef, buffers.projY)
        assertSame(projDepthRef, buffers.projDepth)
        assertSame(validRef, buffers.valid)
        assertSame(quadTopLeftRef, buffers.quadTopLeft)
        assertSame(quadDepthRef, buffers.quadDepth)
        assertSame(quadZNormRef, buffers.quadZNorm)
        assertSame(quadOrderRef, buffers.quadOrder)
    }

    @Test
    fun project3dGrid_skipsQuadsTouchingNonFiniteZ() {
        val res = buildGrid3d(nx = 32, ny = 32) { x, y, i, j ->
            when {
                i == 10 && j == 10 -> Double.NaN
                i == 0 && j == 0 -> Double.POSITIVE_INFINITY
                i == 31 && j == 31 -> Double.NEGATIVE_INFINITY
                else -> x * x - y * y
            }
        }
        val buffers = Graph3dScratchBuffers()
        val quadCount = project3dGridIntoBuffers(res, 400f, 300f, 200f, 0.5f, 0.5f, buffers)

        // Interior (10,10) touches 4 quads; corners (0,0) and (31,31) touch 1 quad each => 6 skipped.
        assertFalse(buffers.valid[10 * 32 + 10])
        assertFalse(buffers.valid[0])
        assertFalse(buffers.valid[31 * 32 + 31])
        assertEquals(31 * 31 - 6, quadCount)

        // Ensure no emitted quad references an invalid vertex.
        for (k in 0 until quadCount) {
            val q = buffers.quadOrder[k]
            val tl = buffers.quadTopLeft[q]
            assertTrue(buffers.valid[tl])
            assertTrue(buffers.valid[tl + 1])
            assertTrue(buffers.valid[tl + 32])
            assertTrue(buffers.valid[tl + 33])
        }
    }

    @Test
    fun project3dGrid_handlesRaggedRowsSafely() {
        // Row 0 has 4 vertices, Row 1 is ragged with only 2 vertices, Row 2 has 4 vertices.
        val points = listOf(
            listOf(Point3D(-3.0, -3.0, 0.0), Point3D(-1.0, -3.0, 1.0), Point3D(1.0, -3.0, 2.0), Point3D(3.0, -3.0, 3.0)),
            listOf(Point3D(-3.0, 0.0, 1.0), Point3D(-1.0, 0.0, 2.0)),
            listOf(Point3D(-3.0, 3.0, 2.0), Point3D(-1.0, 3.0, 3.0), Point3D(1.0, 3.0, 4.0), Point3D(3.0, 3.0, 5.0))
        )
        val res = Eval3dResult(ok = true, nx = 4, ny = 3, zMin = 0.0, zMax = 5.0, points = points)
        val buffers = Graph3dScratchBuffers()

        val quadCount = project3dGridIntoBuffers(res, 300f, 300f, 150f, 0.4f, 0.6f, buffers)

        // Missing entries in row 1 (indices 1*4+2 and 1*4+3) must be invalid.
        assertFalse(buffers.valid[1 * 4 + 2])
        assertFalse(buffers.valid[1 * 4 + 3])
        // Only the leftmost column of quads (j=0,i=0 and j=1,i=0) has all 4 corners valid.
        assertEquals(2, quadCount)
    }

    @Test
    fun sortQuadOrderByDepth_sortsAscendingWithStableTieBreaking() {
        val depths = floatArrayOf(3.0f, -1.5f, 2.0f, -1.5f, 0.0f, 2.0f, -4.0f)
        val order = IntArray(depths.size) { it }

        sortQuadOrderByDepth(order, depths, depths.size)

        // Expected order by depth ascending, breaking ties by original index ascending:
        // 6 (-4.0), 1 (-1.5), 3 (-1.5), 4 (0.0), 2 (2.0), 5 (2.0), 0 (3.0)
        assertArrayEquals(intArrayOf(6, 1, 3, 4, 2, 5, 0), order)
    }

    @Test
    fun sortQuadOrderByDepth_handlesEmptySingleAndEqualDepths() {
        val emptyOrder = IntArray(0)
        sortQuadOrderByDepth(emptyOrder, FloatArray(0), 0)

        val singleOrder = intArrayOf(0)
        sortQuadOrderByDepth(singleOrder, floatArrayOf(1.23f), 1)
        assertArrayEquals(intArrayOf(0), singleOrder)

        val equalDepths = FloatArray(100) { 1.0f }
        val equalOrder = IntArray(100) { it }
        sortQuadOrderByDepth(equalOrder, equalDepths, equalOrder.size)
        assertArrayEquals(IntArray(100) { it }, equalOrder)
    }

    @Test
    fun project3dGrid_cachesBoundsPerResultAndInvalidatesOnNewResult() {
        val res1 = Eval3dResult(
            ok = true,
            nx = 2,
            ny = 2,
            zMin = 0.0,
            zMax = 1.0,
            points = listOf(
                listOf(Point3D(-5.0, -2.0, 0.0), Point3D(5.0, -2.0, 0.5)),
                listOf(Point3D(-5.0, 4.0, 0.5), Point3D(5.0, 4.0, 1.0))
            )
        )
        val buffers = Graph3dScratchBuffers()

        project3dGridIntoBuffers(res1, 400f, 300f, 200f, 0.5f, 0.4f, buffers)
        assertSame(res1, buffers.cachedBoundsResult)
        assertEquals(-5.0, buffers.cachedXMin, 1e-12)
        assertEquals(5.0, buffers.cachedXMax, 1e-12)
        assertEquals(-2.0, buffers.cachedYMin, 1e-12)
        assertEquals(4.0, buffers.cachedYMax, 1e-12)

        // Mutating cached bounds directly proves a second call with the same Eval3dResult reference skips rescanning.
        buffers.cachedXMin = -9.0
        buffers.cachedXMax = 9.0
        project3dGridIntoBuffers(res1, 400f, 300f, 200f, 0.8f, 0.3f, buffers)
        assertSame(res1, buffers.cachedBoundsResult)
        assertEquals(-9.0, buffers.cachedXMin, 1e-12)
        assertEquals(9.0, buffers.cachedXMax, 1e-12)

        // Passing a new Eval3dResult instance invalidates the cache and recomputes bounds.
        val res2 = Eval3dResult(
            ok = true,
            nx = 2,
            ny = 2,
            zMin = 0.0,
            zMax = 2.0,
            points = listOf(
                listOf(Point3D(-1.0, 10.0, 0.0), Point3D(7.0, 10.0, 1.0)),
                listOf(Point3D(-1.0, 20.0, 1.0), Point3D(7.0, 20.0, 2.0))
            )
        )
        project3dGridIntoBuffers(res2, 400f, 300f, 200f, 0.8f, 0.3f, buffers)
        assertSame(res2, buffers.cachedBoundsResult)
        assertEquals(-1.0, buffers.cachedXMin, 1e-12)
        assertEquals(7.0, buffers.cachedXMax, 1e-12)
        assertEquals(10.0, buffers.cachedYMin, 1e-12)
        assertEquals(20.0, buffers.cachedYMax, 1e-12)
    }

    @Test
    fun project3dGrid_fallsBackToDefaultBoundsWhenCoordinatesNonFiniteOrDegenerate() {
        val degenerate = Eval3dResult(
            ok = true,
            nx = 2,
            ny = 2,
            zMin = 0.0,
            zMax = 1.0,
            points = listOf(
                listOf(Point3D(Double.NaN, 2.0, 0.0), Point3D(Double.POSITIVE_INFINITY, 2.0, 0.5)),
                listOf(Point3D(Double.NEGATIVE_INFINITY, 2.0, 0.5), Point3D(Double.NaN, 2.0, 1.0))
            )
        )
        val buffers = Graph3dScratchBuffers()
        project3dGridIntoBuffers(degenerate, 400f, 300f, 200f, 0.5f, 0.4f, buffers)
        assertSame(degenerate, buffers.cachedBoundsResult)
        assertEquals(-3.0, buffers.cachedXMin, 1e-12)
        assertEquals(3.0, buffers.cachedXMax, 1e-12)
        assertEquals(-3.0, buffers.cachedYMin, 1e-12)
        assertEquals(3.0, buffers.cachedYMax, 1e-12)
    }

    @Test
    fun project3dPoint_orientsPositiveZUpwardAtDefaultPitchAndMatchesGrid() {
        val cx = 540f
        val cy = 420f
        val scale = 280f
        val defaultRender = GraphRenderState()
        val yaw = defaultRender.yawRad
        val pitch = defaultRender.pitchRad
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosP = cos(pitch)
        val sinP = sin(pitch)

        var posZScreenY = Float.NaN
        var negZScreenY = Float.NaN
        assertTrue(
            project3dPoint(0f, 0f, 1.0f, cosY, sinY, cosP, sinP, cx, cy, scale) { _, sy, _ ->
                posZScreenY = sy
            }
        )
        assertTrue(
            project3dPoint(0f, 0f, -1.0f, cosY, sinY, cosP, sinP, cx, cy, scale) { _, sy, _ ->
                negZScreenY = sy
            }
        )
        assertTrue("Positive Z must project above screen center (sy < cy), got $posZScreenY vs $cy", posZScreenY < cy)
        assertTrue("Negative Z must project below screen center (sy > cy), got $negZScreenY vs $cy", negZScreenY > cy)

        // Verify shared math stays aligned with grid vertices across pitch bounds -1.45f..1.45f.
        val res = buildGrid3d(nx = 3, ny = 3) { x, y, _, _ -> x + y }
        val buffers = Graph3dScratchBuffers()
        for (testPitch in listOf(-1.45f, -0.48f, 0f, 0.48f, 1.45f)) {
            val cP = cos(testPitch)
            val sP = sin(testPitch)
            project3dGridIntoBuffers(res, cx, cy, scale, yaw, testPitch, buffers)
            // Center vertex (i=1, j=1) has x=0, y=0, z=0 => normalized (0, 0, 0)
            val centerIdx = 1 * 3 + 1
            var expectedX = Float.NaN
            var expectedY = Float.NaN
            assertTrue(
                project3dPoint(0f, 0f, 0f, cosY, sinY, cP, sP, cx, cy, scale) { sx, sy, _ ->
                    expectedX = sx
                    expectedY = sy
                }
            )
            assertEquals(expectedX, buffers.projX[centerIdx], 1e-4f)
            assertEquals(expectedY, buffers.projY[centerIdx], 1e-4f)

            // Top corner (i=2, j=2) has x=3, y=3, z=6 => normalized (1, 1, 1)
            val maxIdx = 2 * 3 + 2
            assertTrue(
                project3dPoint(1f, 1f, 1f, cosY, sinY, cP, sP, cx, cy, scale) { sx, sy, _ ->
                    expectedX = sx
                    expectedY = sy
                }
            )
            assertEquals(expectedX, buffers.projX[maxIdx], 1e-4f)
            assertEquals(expectedY, buffers.projY[maxIdx], 1e-4f)
        }
    }

    @Test
    fun buildGraphContentDescription_2dModes_enAndPtBr() {
        val state = GraphUiState(
            mode = GraphMode.TWO_D,
            curves = listOf(
                GraphCurveEntry(id = "c1", latex = "\\sin(x)", exprRaw = "sin(x)", colorArgb = 0xFF10B981L, visible = true),
                GraphCurveEntry(id = "c2", latex = "x^2", exprRaw = "x^2", colorArgb = 0xFF3B82F6L, visible = false)
            )
        )
        val vp = GraphViewport(xMin = -10.0, xMax = 10.0, yMin = -5.0, yMax = 5.0)
        val en = buildGraphContentDescription(state, AppStrings.En, viewport = vp)
        val pt = buildGraphContentDescription(state, AppStrings.PtBr, viewport = vp)

        assertTrue(en.contains("2D graph"))
        assertTrue(en.contains("1 visible curve"))
        assertTrue(en.contains("x from -10 to 10"))
        assertTrue(en.contains("y from -5 to 5"))

        assertTrue(pt.contains("Gráfico 2D"))
        assertTrue(pt.contains("1 curva visível"))
        assertTrue(pt.contains("x de -10 até 10"))
        assertTrue(pt.contains("y de -5 até 5"))
    }

    @Test
    fun buildGraphContentDescription_3dValidFlatAndError_enAndPtBr() {
        val validState = GraphUiState(
            mode = GraphMode.THREE_D,
            domain3dXMin = "-4",
            domain3dXMax = "4",
            domain3dYMin = "-2",
            domain3dYMax = "2"
        )
        val validEval = Eval3dResult(ok = true, nx = 2, ny = 2, zMin = -1.5, zMax = 3.25)
        val validEn = buildGraphContentDescription(validState, AppStrings.En, eval3dResult = validEval)
        val validPt = buildGraphContentDescription(validState, AppStrings.PtBr, eval3dResult = validEval)
        assertTrue(validEn.contains("3D surface graph"))
        assertTrue(validEn.contains("x from -4 to 4"))
        assertTrue(validEn.contains("y from -2 to 2"))
        assertTrue(validEn.contains("z from -1.5 to 3.25"))
        assertTrue(validPt.contains("Gráfico de superfície 3D"))
        assertTrue(validPt.contains("x de -4 até 4"))
        assertTrue(validPt.contains("y de -2 até 2"))
        assertTrue(validPt.contains("z de -1.5 até 3.25"))

        val flatEval = Eval3dResult(ok = true, nx = 2, ny = 2, zMin = 2.0, zMax = 2.0)
        assertTrue(buildGraphContentDescription(validState, AppStrings.En, eval3dResult = flatEval).contains("constant z equal to 2"))
        assertTrue(buildGraphContentDescription(validState, AppStrings.PtBr, eval3dResult = flatEval).contains("z constante igual a 2"))

        val errorEval = Eval3dResult(ok = false, error = "parse error")
        assertTrue(buildGraphContentDescription(validState, AppStrings.En, eval3dResult = errorEval).contains(AppStrings.En.graph3dErrorBadge))
        assertTrue(buildGraphContentDescription(validState, AppStrings.PtBr, eval3dResult = errorEval).contains(AppStrings.PtBr.graph3dErrorBadge))
    }

    @Test
    fun buildGraphContentDescription_controlModes_bodeNyquistPhase_enAndPtBr() {
        val bodeState = GraphUiState(
            mode = GraphMode.BODE,
            controlSubMode = ControlSubMode.BODE,
            bodeNum = "1",
            bodeDen = "1, 2, 1"
        )
        val bodeCtrl = ControlResult(
            ok = true,
            bode = BodeData(
                freq = listOf(0.01, 1.0, 100.0),
                magDb = listOf(0.0, -6.0, -80.0),
                phaseDeg = listOf(0.0, -90.0, -180.0)
            )
        )
        val bodeEn = buildGraphContentDescription(bodeState, AppStrings.En, controlResult = bodeCtrl)
        val bodePt = buildGraphContentDescription(bodeState, AppStrings.PtBr, controlResult = bodeCtrl)
        assertTrue(bodeEn.contains("Bode plot"))
        assertTrue(bodeEn.contains("numerator 1, denominator 1, 2, 1"))
        assertTrue(bodeEn.contains("frequency from 0.01 to 100 rad/s"))
        assertTrue(bodePt.contains("Diagrama de Bode"))
        assertTrue(bodePt.contains("numerador 1, denominador 1, 2, 1"))
        assertTrue(bodePt.contains("frequência de 0.01 até 100 rad/s"))

        val nyquistState = GraphUiState(
            mode = GraphMode.BODE,
            controlSubMode = ControlSubMode.NYQUIST,
            bodeNum = "1",
            bodeDen = "1, 1"
        )
        val nyquistCtrl = ControlResult(
            ok = true,
            nyquist = NyquistData(
                freq = listOf(0.1, 1.0, 10.0),
                re = listOf(0.99, 0.5, 0.01),
                im = listOf(-0.1, -0.5, -0.1),
                points = listOf(Point2D(0.99, -0.1), Point2D(0.5, -0.5), Point2D(0.01, -0.1))
            )
        )
        val nyquistEn = buildGraphContentDescription(nyquistState, AppStrings.En, controlResult = nyquistCtrl)
        val nyquistPt = buildGraphContentDescription(nyquistState, AppStrings.PtBr, controlResult = nyquistCtrl)
        assertTrue(nyquistEn.contains("Nyquist plot"))
        assertTrue(nyquistEn.contains("3 points"))
        assertTrue(nyquistPt.contains("Diagrama de Nyquist"))
        assertTrue(nyquistPt.contains("3 pontos"))

        val phaseState = GraphUiState(
            mode = GraphMode.BODE,
            controlSubMode = ControlSubMode.PHASE,
            phaseDx = "y",
            phaseDy = "-x - 0.3*y"
        )
        val phaseVp = GraphViewport(xMin = -4.0, xMax = 4.0, yMin = -4.0, yMax = 4.0)
        val phaseCtrl = ControlResult(
            ok = true,
            phase = PhaseData(trajectories = emptyList(), vectors = emptyList())
        )
        val phaseEn = buildGraphContentDescription(phaseState, AppStrings.En, viewport = phaseVp, controlResult = phaseCtrl)
        val phasePt = buildGraphContentDescription(phaseState, AppStrings.PtBr, viewport = phaseVp, controlResult = phaseCtrl)
        assertTrue(phaseEn.contains("Phase Portrait"))
        assertTrue(phaseEn.contains("dx/dt equals y"))
        assertTrue(phaseEn.contains("dy/dt equals -x - 0.3*y"))
        assertTrue(phaseEn.contains("x from -4 to 4"))
        assertTrue(phasePt.contains("Retrato de Fase"))
        assertTrue(phasePt.contains("dx/dt igual a y"))
        assertTrue(phasePt.contains("dy/dt igual a -x - 0.3*y"))
        assertTrue(phasePt.contains("x de -4 até 4"))

        // Verify zero Arabic characters across all generated summaries
        val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")
        for (summary in listOf(bodeEn, bodePt, nyquistEn, nyquistPt, phaseEn, phasePt)) {
            assertFalse("Unexpected Arabic text in summary: $summary", arabicRegex.containsMatchIn(summary))
        }
    }

    @Test
    fun project3dGridPackedZGrid_matchesPoint3dProjectionAndSkipsNaN() {
        val nx = 16
        val ny = 16
        val zArr = FloatArray(nx * ny)
        var zMin = Double.POSITIVE_INFINITY
        var zMax = Double.NEGATIVE_INFINITY
        for (j in 0 until ny) {
            val y = -3.0 + 6.0 * j / (ny - 1)
            for (i in 0 until nx) {
                val x = -3.0 + 6.0 * i / (nx - 1)
                val z = if (i == 5 && j == 5) Double.NaN else sin(x) * cos(y)
                if (z.isFinite()) {
                    if (z < zMin) zMin = z
                    if (z > zMax) zMax = z
                }
                zArr[j * nx + i] = z.toFloat()
            }
        }
        val packedRes = Eval3dResult(
            ok = true,
            nx = nx,
            ny = ny,
            zMin = zMin,
            zMax = zMax,
            xMin = -3.0,
            xMax = 3.0,
            yMin = -3.0,
            yMax = 3.0,
            zGrid = zArr
        )
        val legacyRes = buildGrid3d(nx, ny) { x, y, i, j ->
            if (i == 5 && j == 5) Double.NaN else sin(x) * cos(y)
        }

        val packedBuf = Graph3dScratchBuffers()
        val legacyBuf = Graph3dScratchBuffers()
        val packedCount = project3dGridIntoBuffers(packedRes, 500f, 400f, 260f, 0.65f, 0.45f, packedBuf)
        val legacyCount = project3dGridIntoBuffers(legacyRes, 500f, 400f, 260f, 0.65f, 0.45f, legacyBuf)

        assertEquals(15 * 15 - 4, packedCount)
        assertEquals(legacyCount, packedCount)
        assertFalse(packedBuf.valid[5 * nx + 5])
        for (idx in 0 until nx * ny) {
            assertEquals(legacyBuf.valid[idx], packedBuf.valid[idx])
            if (packedBuf.valid[idx]) {
                assertEquals(legacyBuf.projX[idx], packedBuf.projX[idx], 1e-3f)
                assertEquals(legacyBuf.projY[idx], packedBuf.projY[idx], 1e-3f)
                assertEquals(legacyBuf.projDepth[idx], packedBuf.projDepth[idx], 1e-4f)
            }
        }
    }
}

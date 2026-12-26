package com.ahmed.calculus.core.rust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class RustBinaryProtocolTest {

    private class LeWriter {
        private val out = ByteArrayOutputStream()
        private val scratch4 = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        private val scratch8 = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)

        fun writeHeader(status: Int) {
            out.write('C'.code)
            out.write('G'.code)
            out.write('B'.code)
            out.write('N'.code)
            out.write(1)
            out.write(status)
        }

        fun writeU8(v: Int) {
            out.write(v and 0xFF)
        }

        fun writeU32(v: Int) {
            scratch4.clear()
            scratch4.putInt(v)
            out.write(scratch4.array())
        }

        fun writeF32(v: Float) {
            scratch4.clear()
            scratch4.putFloat(v)
            out.write(scratch4.array())
        }

        fun writeF64(v: Double) {
            scratch8.clear()
            scratch8.putDouble(v)
            out.write(scratch8.array())
        }

        fun writeStr(s: String) {
            val b = s.toByteArray(StandardCharsets.UTF_8)
            writeU32(b.size)
            out.write(b)
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private fun buildErrorEnvelope(msg: String): ByteArray = LeWriter().apply {
        writeHeader(1)
        writeStr(msg)
    }.toByteArray()

    private fun buildSampleEval2d(): ByteArray = LeWriter().apply {
        writeHeader(0)
        writeU8(1) // OP_EVAL2D
        writeU32(2) // 2 curves

        // Curve 0: normal curve with segments, deriv, integral, critical points (f64)
        writeStr("f1")
        writeU8(0) // no error
        writeU32(1) // 1 segment
        writeU32(3) // 3 points
        writeF32(-1.0f); writeF32(0.0f)
        writeF32(0.0f); writeF32(Float.NaN)
        writeF32(1.0f); writeF32(0.0f)
        writeU32(1) // 1 deriv segment
        writeU32(2)
        writeF32(-1.0f); writeF32(-2.0f)
        writeF32(1.0f); writeF32(2.0f)
        writeU8(1) // has integral poly
        writeU32(3)
        writeF32(0.0f); writeF32(0.0f)
        writeF32(0.5f); writeF32(-0.75f)
        writeF32(1.0f); writeF32(0.0f)
        writeU32(1) // 1 critical point
        writeStr("root")
        writeF64(1.000000123456789)
        writeF64(0.0)

        // Curve 1: empty curve with error message
        writeStr("bad")
        writeU8(1)
        writeStr("Unexpected token")
        writeU32(0) // 0 segments
        writeU32(0) // 0 deriv segments
        writeU8(0) // no integral poly
        writeU32(0) // 0 critical points

        // Intersections (f64)
        writeU32(1)
        writeF64(0.123456789012345)
        writeF64(-0.987654321098765)
        writeStr("f1")
        writeStr("f2")
    }.toByteArray()

    private fun buildSampleEval3d(): ByteArray = LeWriter().apply {
        writeHeader(0)
        writeU8(2) // OP_EVAL3D
        writeU32(2) // nx
        writeU32(2) // ny
        writeF64(-3.0); writeF64(3.0)
        writeF64(-2.0); writeF64(2.0)
        writeF64(0.0); writeF64(4.0)
        writeF32(0.0f); writeF32(1.5f)
        writeF32(Float.NaN); writeF32(4.0f)
    }.toByteArray()

    private fun buildSampleBode(): ByteArray = LeWriter().apply {
        writeHeader(0)
        writeU8(3) // OP_EVAL_CONTROL
        writeU8(1) // CONTROL_MODE_BODE
        writeU32(2)
        writeF32(0.1f); writeF32(1.0f)
        writeF32(0.0f); writeF32(-3.0f)
        writeF32(Float.NaN); writeF32(-45.0f)
    }.toByteArray()

    private fun buildSampleNyquist(): ByteArray = LeWriter().apply {
        writeHeader(0)
        writeU8(3) // OP_EVAL_CONTROL
        writeU8(2) // CONTROL_MODE_NYQUIST
        writeU32(2)
        writeF32(0.5f); writeF32(1.0f)
        writeF32(1.33f); writeF32(0.0f)
        writeF32(Float.NaN); writeF32(Float.NaN)
    }.toByteArray()

    private fun buildSamplePhaseGrid(): ByteArray = LeWriter().apply {
        writeHeader(0)
        writeU8(3) // OP_EVAL_CONTROL
        writeU8(3) // CONTROL_MODE_PHASE
        writeU32(1) // 1 trajectory
        writeU32(2) // 2 points
        writeF32(1.0f); writeF32(0.0f)
        writeF32(0.9f); writeF32(0.1f)
        writeU8(1) // PHASE_VEC_MODE_GRID
        writeU32(2) // 2x2 grid
        writeF32(-2.0f); writeF32(2.0f)
        writeF32(-2.0f); writeF32(2.0f)
        // 4 cells (vx, vy)
        writeF32(1.0f); writeF32(0.0f)
        writeF32(0.0f); writeF32(1.0f)
        writeF32(Float.NaN); writeF32(Float.NaN)
        writeF32(-1.0f); writeF32(0.0f)
    }.toByteArray()

    @Test
    fun decodeEval2dBinary_roundTripsPackedBuffersAndPreservesF64CriticalPoints() {
        val bytes = buildSampleEval2d()
        val res = RustBridge.decodeEval2dBinary(bytes)
        assertTrue(res.ok)
        assertNull(res.error)
        assertEquals(2, res.curves.size)

        val c0 = res.curves[0]
        assertEquals("f1", c0.id)
        assertNull(c0.error)
        // Zero legacy Point2D allocations
        assertTrue(c0.segments.isEmpty())
        assertTrue(c0.derivSegments.isEmpty())
        assertNull(c0.integralPoly)

        assertEquals(1, c0.packedSegments.size)
        assertEquals(6, c0.packedSegments[0].size)
        assertEquals(-1.0f, c0.packedSegments[0][0], 1e-6f)
        assertTrue(c0.packedSegments[0][3].isNaN())
        assertEquals(1, c0.packedDerivSegments.size)
        assertEquals(4, c0.packedDerivSegments[0].size)
        assertNotNull(c0.packedIntegralPoly)
        assertEquals(6, c0.packedIntegralPoly!!.size)
        assertEquals(1, c0.criticalPoints.size)
        assertEquals("root", c0.criticalPoints[0].kind)
        assertEquals(1.000000123456789, c0.criticalPoints[0].x, 1e-14)

        val c1 = res.curves[1]
        assertEquals("bad", c1.id)
        assertEquals("Unexpected token", c1.error)
        assertTrue(c1.packedSegments.isEmpty())
        assertNull(c1.packedIntegralPoly)

        assertEquals(1, res.intersections.size)
        assertEquals(0.123456789012345, res.intersections[0].x, 1e-14)
        assertEquals(-0.987654321098765, res.intersections[0].y, 1e-14)
        assertEquals("f1", res.intersections[0].a)
        assertEquals("f2", res.intersections[0].b)
    }

    @Test
    fun decodeEval3dBinary_roundTripsUniformGridAndNaN() {
        val bytes = buildSampleEval3d()
        val res = RustBridge.decodeEval3dBinary(bytes)
        assertTrue(res.ok)
        assertEquals(2, res.nx)
        assertEquals(2, res.ny)
        assertEquals(-3.0, res.xMin, 1e-12)
        assertEquals(3.0, res.xMax, 1e-12)
        assertEquals(-2.0, res.yMin, 1e-12)
        assertEquals(2.0, res.yMax, 1e-12)
        assertEquals(0.0, res.zMin, 1e-12)
        assertEquals(4.0, res.zMax, 1e-12)
        assertTrue(res.points.isEmpty())
        assertNotNull(res.zGrid)
        assertEquals(4, res.zGrid!!.size)
        assertEquals(0.0f, res.zGrid!![0], 1e-6f)
        assertEquals(1.5f, res.zGrid!![1], 1e-6f)
        assertTrue(res.zGrid!![2].isNaN())
        assertEquals(4.0f, res.zGrid!![3], 1e-6f)
    }

    @Test
    fun decodeControlBinary_roundTripsBodeNyquistAndPhaseGridWithNaN() {
        val bodeRes = RustBridge.decodeControlBinary(buildSampleBode())
        assertTrue(bodeRes.ok)
        val bode = bodeRes.bode!!
        assertTrue(bode.freq.isEmpty())
        assertEquals(2, bode.freqArr!!.size)
        assertEquals(-3.0f, bode.magDbArr!![1], 1e-6f)
        assertTrue(bode.phaseDegArr!![0].isNaN())
        assertEquals(-45.0f, bode.phaseDegArr!![1], 1e-6f)

        val nyqRes = RustBridge.decodeControlBinary(buildSampleNyquist())
        assertTrue(nyqRes.ok)
        val nyq = nyqRes.nyquist!!
        assertTrue(nyq.re.isEmpty())
        assertTrue(nyq.im.isEmpty())
        assertTrue(nyq.points.isEmpty())
        assertEquals(2, nyq.freqArr!!.size)
        assertEquals(4, nyq.pointsArr!!.size)
        assertEquals(1.33f, nyq.pointsArr!![0], 1e-5f)
        assertEquals(0.0f, nyq.pointsArr!![1], 1e-6f)
        assertTrue(nyq.pointsArr!![2].isNaN())
        assertTrue(nyq.pointsArr!![3].isNaN())

        val phaseRes = RustBridge.decodeControlBinary(buildSamplePhaseGrid())
        assertTrue(phaseRes.ok)
        val phase = phaseRes.phase!!
        assertTrue(phase.trajectories.isEmpty())
        assertTrue(phase.vectors.isEmpty())
        assertEquals(1, phase.packedTrajectories.size)
        assertEquals(4, phase.packedTrajectories[0].size)
        assertEquals(16, phase.vectorsArr!!.size) // 2x2 grid * 4 floats
        // Cell (0,0) center at (-1, -1) with vector (1, 0)
        assertEquals(-1.0f, phase.vectorsArr!![0], 1e-5f)
        assertEquals(-1.0f, phase.vectorsArr!![1], 1e-5f)
        assertEquals(1.0f, phase.vectorsArr!![2], 1e-5f)
        assertEquals(0.0f, phase.vectorsArr!![3], 1e-5f)
        // Cell (0,1) has NaN vector
        assertTrue(phase.vectorsArr!![10].isNaN())
        assertTrue(phase.vectorsArr!![11].isNaN())
    }

    @Test
    fun decoders_handleErrorEnvelopesBadHeadersAndAllTruncatedPrefixes() {
        val errBytes = buildErrorEnvelope("Rust panic in RustCore.evalBinary")
        val err2d = RustBridge.decodeEval2dBinary(errBytes)
        assertFalse(err2d.ok)
        assertEquals("Rust panic in RustCore.evalBinary", err2d.error)

        val err3d = RustBridge.decodeEval3dBinary(errBytes)
        assertFalse(err3d.ok)
        assertEquals("Rust panic in RustCore.evalBinary", err3d.error)

        val errCtrl = RustBridge.decodeControlBinary(errBytes)
        assertFalse(errCtrl.ok)
        assertEquals("Rust panic in RustCore.evalBinary", errCtrl.error)

        // Bad magic
        val badMagic = byteArrayOf(0, 0, 0, 0, 1, 0, 1)
        assertFalse(RustBridge.decodeEval2dBinary(badMagic).ok)

        // Unsupported version
        val badVer = byteArrayOf('C'.code.toByte(), 'G'.code.toByte(), 'B'.code.toByte(), 'N'.code.toByte(), 99, 0, 1)
        assertFalse(RustBridge.decodeEval2dBinary(badVer).ok)

        // Mismatched op tag (eval3d bytes passed to eval2d decoder)
        assertFalse(RustBridge.decodeEval2dBinary(buildSampleEval3d()).ok)

        // Every strict prefix of every valid payload must cleanly return ok=false without throwing
        val eval2d = buildSampleEval2d()
        for (len in 0 until eval2d.size) {
            assertFalse("eval2d prefix $len should fail", RustBridge.decodeEval2dBinary(eval2d.copyOf(len)).ok)
        }
        val eval3d = buildSampleEval3d()
        for (len in 0 until eval3d.size) {
            assertFalse("eval3d prefix $len should fail", RustBridge.decodeEval3dBinary(eval3d.copyOf(len)).ok)
        }
        for (ctrlPayload in listOf(buildSampleBode(), buildSampleNyquist(), buildSamplePhaseGrid())) {
            for (len in 0 until ctrlPayload.size) {
                assertFalse("control prefix $len should fail", RustBridge.decodeControlBinary(ctrlPayload.copyOf(len)).ok)
            }
        }
    }
}

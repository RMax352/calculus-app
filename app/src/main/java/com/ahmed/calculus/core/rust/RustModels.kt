package com.ahmed.calculus.core.rust

import com.ahmed.calculus.RustCore
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class Point2D(val x: Double, val y: Double)

data class Point3D(val x: Double, val y: Double, val z: Double)

data class ScalarEvalResult(
    val ok: Boolean,
    val value: Double? = null,
    val formatted: String = "",
    val error: String? = null
)

data class IntegralRange(val a: Double, val b: Double)

data class CurveSpec(
    val id: String,
    val expr: String,
    val mode: String = "cart",
    val exprY: String = "",
    val showDeriv: Boolean = false,
    val integral: IntegralRange? = null,
    val tMin: Double? = null,
    val tMax: Double? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("expr", expr)
        put("mode", mode)
        put("exprY", exprY)
        put("showDeriv", showDeriv)
        if (integral != null) {
            put("integral", JSONObject().apply {
                put("a", integral.a)
                put("b", integral.b)
            })
        } else {
            put("integral", JSONObject.NULL)
        }
        if (tMin != null) put("tMin", tMin)
        if (tMax != null) put("tMax", tMax)
    }
}

data class Eval2dRequest(
    val exprs: List<CurveSpec>,
    val params: Map<String, Double> = emptyMap(),
    val xMin: Double,
    val xMax: Double,
    val yMin: Double,
    val yMax: Double,
    val samples: Int = 400,
    val interactive: Boolean = false
) {
    fun toJsonString(): String = JSONObject().apply {
        val arr = JSONArray()
        exprs.forEach { arr.put(it.toJson()) }
        put("exprs", arr)
        put("params", JSONObject().apply { params.forEach { (k, v) -> put(k, v) } })
        put("xMin", xMin)
        put("xMax", xMax)
        put("yMin", yMin)
        put("yMax", yMax)
        put("samples", samples)
        put("interactive", interactive)
    }.toString()
}

data class CriticalPoint(
    val kind: String,
    val x: Double,
    val y: Double
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("kind", kind)
        put("x", x)
        put("y", y)
    }
}

data class IntersectionPoint(
    val x: Double,
    val y: Double,
    val a: String,
    val b: String
)

data class CurveData(
    val id: String,
    val segments: List<List<Point2D>> = emptyList(),
    val derivSegments: List<List<Point2D>> = emptyList(),
    val integralPoly: List<Point2D>? = null,
    val criticalPoints: List<CriticalPoint> = emptyList(),
    val error: String? = null,
    val packedSegments: List<FloatArray> = emptyList(),
    val packedDerivSegments: List<FloatArray> = emptyList(),
    val packedIntegralPoly: FloatArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CurveData) return false
        if (id != other.id) return false
        if (segments != other.segments) return false
        if (derivSegments != other.derivSegments) return false
        if (integralPoly != other.integralPoly) return false
        if (criticalPoints != other.criticalPoints) return false
        if (error != other.error) return false
        if (packedSegments.size != other.packedSegments.size) return false
        for (i in packedSegments.indices) {
            if (!packedSegments[i].contentEquals(other.packedSegments[i])) return false
        }
        if (packedDerivSegments.size != other.packedDerivSegments.size) return false
        for (i in packedDerivSegments.indices) {
            if (!packedDerivSegments[i].contentEquals(other.packedDerivSegments[i])) return false
        }
        if (packedIntegralPoly != null) {
            if (other.packedIntegralPoly == null) return false
            if (!packedIntegralPoly.contentEquals(other.packedIntegralPoly)) return false
        } else if (other.packedIntegralPoly != null) return false
        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + segments.hashCode()
        result = 31 * result + derivSegments.hashCode()
        result = 31 * result + (integralPoly?.hashCode() ?: 0)
        result = 31 * result + criticalPoints.hashCode()
        result = 31 * result + (error?.hashCode() ?: 0)
        result = 31 * result + packedSegments.fold(1) { acc, arr -> 31 * acc + arr.contentHashCode() }
        result = 31 * result + packedDerivSegments.fold(1) { acc, arr -> 31 * acc + arr.contentHashCode() }
        result = 31 * result + (packedIntegralPoly?.contentHashCode() ?: 0)
        return result
    }
}

data class Eval2dResult(
    val ok: Boolean,
    val curves: List<CurveData> = emptyList(),
    val intersections: List<IntersectionPoint> = emptyList(),
    val error: String? = null
)

data class Trace2dRequest(
    val expr: String,
    val mode: String = "cart",
    val exprY: String = "",
    val params: Map<String, Double> = emptyMap(),
    val x: Double,
    val xMin: Double,
    val xMax: Double,
    val snapPoints: List<CriticalPoint> = emptyList(),
    val snapRadius: Double = 0.25,
    val y: Double? = null
) {
    fun toJsonString(): String = JSONObject().apply {
        put("expr", expr)
        put("mode", mode)
        put("exprY", exprY)
        put("params", JSONObject().apply { params.forEach { (k, v) -> put(k, v) } })
        put("x", x)
        if (y != null && y.isFinite()) {
            put("y", y)
        }
        put("xMin", xMin)
        put("xMax", xMax)
        val snapArr = JSONArray()
        snapPoints.forEach { snapArr.put(it.toJson()) }
        put("snapPoints", snapArr)
        put("snapRadius", snapRadius)
    }.toString()
}

data class Trace2dResult(
    val ok: Boolean,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val dy: Double? = null,
    val snapped: CriticalPoint? = null,
    val param: Double? = null,
    val r: Double? = null,
    val error: String? = null
)

data class EvalTableRequest(
    val exprs: List<CurveSpec>,
    val params: Map<String, Double> = emptyMap(),
    val values: List<Double>
) {
    fun toJsonString(): String = JSONObject().apply {
        val arr = JSONArray()
        exprs.forEach { arr.put(it.toJson()) }
        put("exprs", arr)
        put("params", JSONObject().apply { params.forEach { (k, v) -> put(k, v) } })
        val vals = JSONArray()
        values.forEach { vals.put(it) }
        put("values", vals)
    }.toString()
}

data class EvalTableResult(
    val ok: Boolean,
    val rows: List<List<String>> = emptyList(),
    val error: String? = null
)

data class Eval3dRequest(
    val expr: String,
    val params: Map<String, Double> = emptyMap(),
    val xMin: Double = -3.0,
    val xMax: Double = 3.0,
    val yMin: Double = -3.0,
    val yMax: Double = 3.0,
    val grid: Int = 36
) {
    fun toJsonString(): String = JSONObject().apply {
        put("expr", expr)
        put("params", JSONObject().apply { params.forEach { (k, v) -> put(k, v) } })
        put("xMin", xMin)
        put("xMax", xMax)
        put("yMin", yMin)
        put("yMax", yMax)
        put("grid", grid)
    }.toString()
}

data class Eval3dResult(
    val ok: Boolean,
    val nx: Int = 0,
    val ny: Int = 0,
    val zMin: Double = 0.0,
    val zMax: Double = 0.0,
    val points: List<List<Point3D>> = emptyList(),
    val error: String? = null,
    val xMin: Double = Double.NaN,
    val xMax: Double = Double.NaN,
    val yMin: Double = Double.NaN,
    val yMax: Double = Double.NaN,
    val zGrid: FloatArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Eval3dResult) return false
        if (ok != other.ok || nx != other.nx || ny != other.ny) return false
        if (zMin != other.zMin || zMax != other.zMax) return false
        if (points != other.points || error != other.error) return false
        if (xMin.toBits() != other.xMin.toBits() || xMax.toBits() != other.xMax.toBits()) return false
        if (yMin.toBits() != other.yMin.toBits() || yMax.toBits() != other.yMax.toBits()) return false
        if (zGrid != null) {
            if (other.zGrid == null || !zGrid.contentEquals(other.zGrid)) return false
        } else if (other.zGrid != null) return false
        return true
    }

    override fun hashCode(): Int {
        var result = ok.hashCode()
        result = 31 * result + nx
        result = 31 * result + ny
        result = 31 * result + zMin.hashCode()
        result = 31 * result + zMax.hashCode()
        result = 31 * result + points.hashCode()
        result = 31 * result + (error?.hashCode() ?: 0)
        result = 31 * result + xMin.hashCode()
        result = 31 * result + xMax.hashCode()
        result = 31 * result + yMin.hashCode()
        result = 31 * result + yMax.hashCode()
        result = 31 * result + (zGrid?.contentHashCode() ?: 0)
        return result
    }
}

data class ControlRequest(
    val kind: String,
    val num: List<Double> = emptyList(),
    val den: List<Double> = emptyList(),
    val dx: String = "",
    val dy: String = "",
    val xMin: Double = -5.0,
    val xMax: Double = 5.0,
    val yMin: Double = -5.0,
    val yMax: Double = 5.0,
    val params: Map<String, Double> = emptyMap(),
    val interactive: Boolean = false
) {
    fun toJsonString(): String = JSONObject().apply {
        put("kind", kind)
        put("num", JSONArray(num))
        put("den", JSONArray(den))
        put("dx", dx)
        put("dy", dy)
        put("xMin", xMin)
        put("xMax", xMax)
        put("yMin", yMin)
        put("yMax", yMax)
        put("params", JSONObject().apply { params.forEach { (k, v) -> put(k, v) } })
        put("interactive", interactive)
    }.toString()
}

data class BodeData(
    val freq: List<Double> = emptyList(),
    val magDb: List<Double> = emptyList(),
    val phaseDeg: List<Double> = emptyList(),
    val freqArr: FloatArray? = null,
    val magDbArr: FloatArray? = null,
    val phaseDegArr: FloatArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BodeData) return false
        if (freq != other.freq || magDb != other.magDb || phaseDeg != other.phaseDeg) return false
        if (!nullableFloatArrayEquals(freqArr, other.freqArr)) return false
        if (!nullableFloatArrayEquals(magDbArr, other.magDbArr)) return false
        if (!nullableFloatArrayEquals(phaseDegArr, other.phaseDegArr)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = freq.hashCode()
        result = 31 * result + magDb.hashCode()
        result = 31 * result + phaseDeg.hashCode()
        result = 31 * result + (freqArr?.contentHashCode() ?: 0)
        result = 31 * result + (magDbArr?.contentHashCode() ?: 0)
        result = 31 * result + (phaseDegArr?.contentHashCode() ?: 0)
        return result
    }
}

data class NyquistData(
    val freq: List<Double> = emptyList(),
    val re: List<Double> = emptyList(),
    val im: List<Double> = emptyList(),
    val points: List<Point2D> = emptyList(),
    val freqArr: FloatArray? = null,
    val pointsArr: FloatArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NyquistData) return false
        if (freq != other.freq || re != other.re || im != other.im || points != other.points) return false
        if (!nullableFloatArrayEquals(freqArr, other.freqArr)) return false
        if (!nullableFloatArrayEquals(pointsArr, other.pointsArr)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = freq.hashCode()
        result = 31 * result + re.hashCode()
        result = 31 * result + im.hashCode()
        result = 31 * result + points.hashCode()
        result = 31 * result + (freqArr?.contentHashCode() ?: 0)
        result = 31 * result + (pointsArr?.contentHashCode() ?: 0)
        return result
    }
}

data class PhaseVector(
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double
)

data class PhaseData(
    val trajectories: List<List<Point2D>> = emptyList(),
    val vectors: List<PhaseVector> = emptyList(),
    val packedTrajectories: List<FloatArray> = emptyList(),
    val vectorsArr: FloatArray? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PhaseData) return false
        if (trajectories != other.trajectories || vectors != other.vectors) return false
        if (packedTrajectories.size != other.packedTrajectories.size) return false
        for (i in packedTrajectories.indices) {
            if (!packedTrajectories[i].contentEquals(other.packedTrajectories[i])) return false
        }
        if (!nullableFloatArrayEquals(vectorsArr, other.vectorsArr)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = trajectories.hashCode()
        result = 31 * result + vectors.hashCode()
        result = 31 * result + packedTrajectories.fold(1) { acc, arr -> 31 * acc + arr.contentHashCode() }
        result = 31 * result + (vectorsArr?.contentHashCode() ?: 0)
        return result
    }
}

private fun nullableFloatArrayEquals(a: FloatArray?, b: FloatArray?): Boolean = when {
    a === b -> true
    a == null || b == null -> false
    else -> a.contentEquals(b)
}

data class ControlResult(
    val ok: Boolean,
    val bode: BodeData? = null,
    val nyquist: NyquistData? = null,
    val phase: PhaseData? = null,
    val error: String? = null
)

object RustBridge {

    fun formatDecimalSeparator(formatted: String, separator: DecimalSeparator): String {
        if (separator == DecimalSeparator.DOT || formatted.isEmpty()) return formatted
        return formatted.replace('.', ',')
    }

    fun evalScalar(
        expr: String,
        angleMode: AngleMode = AngleMode.RAD,
        notation: OutputNotation = OutputNotation.NORMAL,
        precision: Int = 10,
        decimalSeparator: DecimalSeparator = DecimalSeparator.DOT
    ): ScalarEvalResult {
        if (expr.isBlank()) return ScalarEvalResult(ok = false, error = "Empty expression")
        val clampedPrec = precision.coerceIn(2, 15)
        return runCatching {
            val raw = RustCore.evalScalar(expr, angleMode.wireValue, notation.wireValue, clampedPrec)
            parseScalarOutput(raw, decimalSeparator)
        }.getOrElse { t ->
            ScalarEvalResult(ok = false, error = t.message ?: "Rust evalScalar error")
        }
    }

    fun evalScalarWithParams(
        expr: String,
        params: Map<String, Double> = emptyMap(),
        angleMode: AngleMode = AngleMode.RAD,
        notation: OutputNotation = OutputNotation.NORMAL,
        precision: Int = 10,
        decimalSeparator: DecimalSeparator = DecimalSeparator.DOT
    ): ScalarEvalResult {
        if (expr.isBlank()) return ScalarEvalResult(ok = false, error = "Empty expression")
        val payload = JSONObject().apply {
            put("expr", expr)
            put("angleMode", angleMode.wireValue)
            put("notation", notation.wireValue)
            put("precision", precision.coerceIn(2, 15))
            put("params", JSONObject().apply { params.forEach { (k, v) -> put(k, v) } })
        }.toString()
        return runCatching {
            val raw = RustCore.eval("evalScalar", payload)
            parseScalarOutput(raw, decimalSeparator)
        }.getOrElse { t ->
            ScalarEvalResult(ok = false, error = t.message ?: "Rust evalScalar error")
        }
    }

    fun eval2d(request: Eval2dRequest): Eval2dResult = runCatching {
        val raw = RustCore.evalBinary("eval2d", request.toJsonString())
        decodeEval2dBinary(raw)
    }.getOrElse { t ->
        Eval2dResult(ok = false, error = t.message ?: "Rust eval2d error")
    }

    fun trace2d(request: Trace2dRequest): Trace2dResult = runCatching {
        val raw = RustCore.eval("trace2d", request.toJsonString())
        parseTrace2dOutput(raw)
    }.getOrElse { t ->
        Trace2dResult(ok = false, error = t.message ?: "Rust trace2d error")
    }

    fun evalTable(request: EvalTableRequest): EvalTableResult = runCatching {
        val raw = RustCore.eval("evalTable", request.toJsonString())
        parseEvalTableOutput(raw)
    }.getOrElse { t ->
        EvalTableResult(ok = false, error = t.message ?: "Rust evalTable error")
    }

    fun eval3d(request: Eval3dRequest): Eval3dResult = runCatching {
        val raw = RustCore.evalBinary("eval3d", request.toJsonString())
        decodeEval3dBinary(raw)
    }.getOrElse { t ->
        Eval3dResult(ok = false, error = t.message ?: "Rust eval3d error")
    }

    fun evalControl(request: ControlRequest): ControlResult = runCatching {
        val raw = RustCore.evalBinary("evalControl", request.toJsonString())
        decodeControlBinary(raw)
    }.getOrElse { t ->
        ControlResult(ok = false, error = t.message ?: "Rust evalControl error")
    }

    private const val BINARY_MAGIC_0: Byte = 'C'.code.toByte()
    private const val BINARY_MAGIC_1: Byte = 'G'.code.toByte()
    private const val BINARY_MAGIC_2: Byte = 'B'.code.toByte()
    private const val BINARY_MAGIC_3: Byte = 'N'.code.toByte()
    private const val BINARY_VERSION: Int = 1
    private const val BINARY_STATUS_OK: Int = 0
    private const val BINARY_STATUS_ERROR: Int = 1
    private const val BINARY_OP_EVAL2D: Int = 1
    private const val BINARY_OP_EVAL3D: Int = 2
    private const val BINARY_OP_EVAL_CONTROL: Int = 3
    private const val CONTROL_MODE_BODE: Int = 1
    private const val CONTROL_MODE_NYQUIST: Int = 2
    private const val CONTROL_MODE_PHASE: Int = 3
    private const val PHASE_VEC_MODE_EXPLICIT: Int = 0
    private const val PHASE_VEC_MODE_GRID: Int = 1

    private class BinaryDecodeException(message: String) : IllegalArgumentException(message)

    private fun openBinaryEnvelope(bytes: ByteArray, expectedOp: Int): Pair<ByteBuffer?, String?> {
        if (bytes.size < 6) {
            return null to "Truncated binary envelope"
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (
            buf.get() != BINARY_MAGIC_0 ||
            buf.get() != BINARY_MAGIC_1 ||
            buf.get() != BINARY_MAGIC_2 ||
            buf.get() != BINARY_MAGIC_3
        ) {
            return null to "Invalid binary envelope magic"
        }
        val version = buf.get().toInt() and 0xFF
        if (version != BINARY_VERSION) {
            return null to "Unsupported binary format version: $version"
        }
        val status = buf.get().toInt() and 0xFF
        if (status == BINARY_STATUS_ERROR) {
            val errMsg = try {
                readUtf8String(buf)
            } catch (e: BinaryDecodeException) {
                e.message ?: "Truncated binary error envelope"
            }
            return null to errMsg
        }
        if (status != BINARY_STATUS_OK) {
            return null to "Invalid binary envelope status: $status"
        }
        if (buf.remaining() < 1) {
            return null to "Truncated binary op tag"
        }
        val opTag = buf.get().toInt() and 0xFF
        if (opTag != expectedOp) {
            return null to "Unexpected binary op tag: $opTag (expected $expectedOp)"
        }
        return buf to null
    }

    private fun readNonNegInt(buf: ByteBuffer): Int {
        if (buf.remaining() < 4) throw BinaryDecodeException("Truncated u32")
        val v = buf.getInt()
        if (v < 0) throw BinaryDecodeException("Invalid negative length: $v")
        return v
    }

    private fun readByteFlag(buf: ByteBuffer): Int {
        if (buf.remaining() < 1) throw BinaryDecodeException("Truncated flag byte")
        return buf.get().toInt() and 0xFF
    }

    private fun readDoubleChecked(buf: ByteBuffer): Double {
        if (buf.remaining() < 8) throw BinaryDecodeException("Truncated f64")
        return buf.getDouble()
    }

    private fun readFloatChecked(buf: ByteBuffer): Float {
        if (buf.remaining() < 4) throw BinaryDecodeException("Truncated f32")
        return buf.getFloat()
    }

    private fun readUtf8String(buf: ByteBuffer): String {
        val len = readNonNegInt(buf)
        if (len > buf.remaining()) throw BinaryDecodeException("Truncated UTF-8 string")
        if (len == 0) return ""
        val start = buf.position()
        buf.position(start + len)
        return String(buf.array(), buf.arrayOffset() + start, len, StandardCharsets.UTF_8)
    }

    private fun readFloatArray(buf: ByteBuffer, count: Int): FloatArray {
        val byteCount = count.toLong() * 4L
        if (byteCount > buf.remaining().toLong()) {
            throw BinaryDecodeException("Truncated float array")
        }
        val out = FloatArray(count)
        for (i in 0 until count) {
            out[i] = buf.getFloat()
        }
        return out
    }

    private fun readPackedSegments(buf: ByteBuffer): List<FloatArray> {
        val segCount = readNonNegInt(buf)
        if (segCount == 0) return emptyList()
        if (segCount.toLong() * 4L > buf.remaining().toLong()) {
            throw BinaryDecodeException("Truncated segment table")
        }
        val segs = ArrayList<FloatArray>(segCount)
        for (s in 0 until segCount) {
            val ptCount = readNonNegInt(buf)
            val floatCountLong = ptCount.toLong() * 2L
            if (floatCountLong > Int.MAX_VALUE.toLong() || floatCountLong * 4L > buf.remaining().toLong()) {
                throw BinaryDecodeException("Truncated segment coordinates")
            }
            segs.add(readFloatArray(buf, floatCountLong.toInt()))
        }
        return segs
    }

    fun decodeEval2dBinary(bytes: ByteArray): Eval2dResult {
        val (buf, err) = openBinaryEnvelope(bytes, BINARY_OP_EVAL2D)
        if (buf == null) {
            return Eval2dResult(ok = false, error = err ?: "eval2d binary decode failed")
        }
        return try {
            val curveCount = readNonNegInt(buf)
            val curves = ArrayList<CurveData>(curveCount.coerceAtMost(256))
            for (c in 0 until curveCount) {
                val id = readUtf8String(buf)
                val curveError = when (readByteFlag(buf)) {
                    0 -> null
                    1 -> readUtf8String(buf)
                    else -> throw BinaryDecodeException("Invalid curve error flag")
                }
                val packedSegments = readPackedSegments(buf)
                val packedDerivSegments = readPackedSegments(buf)
                val packedIntegralPoly = when (readByteFlag(buf)) {
                    0 -> null
                    1 -> {
                        val ptCount = readNonNegInt(buf)
                        val floatCountLong = ptCount.toLong() * 2L
                        if (floatCountLong > Int.MAX_VALUE.toLong() || floatCountLong * 4L > buf.remaining().toLong()) {
                            throw BinaryDecodeException("Truncated integral polygon")
                        }
                        readFloatArray(buf, floatCountLong.toInt())
                    }
                    else -> throw BinaryDecodeException("Invalid integral polygon flag")
                }
                val cpCount = readNonNegInt(buf)
                val criticalPoints = if (cpCount == 0) {
                    emptyList()
                } else {
                    if (cpCount.toLong() * 20L > buf.remaining().toLong()) {
                        throw BinaryDecodeException("Truncated critical points")
                    }
                    ArrayList<CriticalPoint>(cpCount).apply {
                        for (k in 0 until cpCount) {
                            val kind = readUtf8String(buf)
                            val x = readDoubleChecked(buf)
                            val y = readDoubleChecked(buf)
                            add(CriticalPoint(kind = kind, x = x, y = y))
                        }
                    }
                }
                curves.add(
                    CurveData(
                        id = id,
                        criticalPoints = criticalPoints,
                        error = curveError,
                        packedSegments = packedSegments,
                        packedDerivSegments = packedDerivSegments,
                        packedIntegralPoly = packedIntegralPoly
                    )
                )
            }
            val intCount = readNonNegInt(buf)
            val intersections = if (intCount == 0) {
                emptyList()
            } else {
                if (intCount.toLong() * 24L > buf.remaining().toLong()) {
                    throw BinaryDecodeException("Truncated intersections")
                }
                ArrayList<IntersectionPoint>(intCount).apply {
                    for (k in 0 until intCount) {
                        val x = readDoubleChecked(buf)
                        val y = readDoubleChecked(buf)
                        val a = readUtf8String(buf)
                        val b = readUtf8String(buf)
                        add(IntersectionPoint(x = x, y = y, a = a, b = b))
                    }
                }
            }
            Eval2dResult(ok = true, curves = curves, intersections = intersections)
        } catch (e: BinaryDecodeException) {
            Eval2dResult(ok = false, error = e.message ?: "Truncated eval2d binary payload")
        }
    }

    fun decodeEval3dBinary(bytes: ByteArray): Eval3dResult {
        val (buf, err) = openBinaryEnvelope(bytes, BINARY_OP_EVAL3D)
        if (buf == null) {
            return Eval3dResult(ok = false, error = err ?: "eval3d binary decode failed")
        }
        return try {
            val nx = readNonNegInt(buf)
            val ny = readNonNegInt(buf)
            val xMin = readDoubleChecked(buf)
            val xMax = readDoubleChecked(buf)
            val yMin = readDoubleChecked(buf)
            val yMax = readDoubleChecked(buf)
            val zMin = readDoubleChecked(buf)
            val zMax = readDoubleChecked(buf)
            val totalPoints = nx.toLong() * ny.toLong()
            if (totalPoints > Int.MAX_VALUE.toLong() || totalPoints * 4L > buf.remaining().toLong()) {
                throw BinaryDecodeException("Truncated 3D height grid")
            }
            val zGrid = readFloatArray(buf, totalPoints.toInt())
            Eval3dResult(
                ok = true,
                nx = nx,
                ny = ny,
                zMin = zMin,
                zMax = zMax,
                xMin = xMin,
                xMax = xMax,
                yMin = yMin,
                yMax = yMax,
                zGrid = zGrid
            )
        } catch (e: BinaryDecodeException) {
            Eval3dResult(ok = false, error = e.message ?: "Truncated eval3d binary payload")
        }
    }

    fun decodeControlBinary(bytes: ByteArray): ControlResult {
        val (buf, err) = openBinaryEnvelope(bytes, BINARY_OP_EVAL_CONTROL)
        if (buf == null) {
            return ControlResult(ok = false, error = err ?: "evalControl binary decode failed")
        }
        return try {
            when (val modeTag = readByteFlag(buf)) {
                CONTROL_MODE_BODE -> {
                    val count = readNonNegInt(buf)
                    if (count.toLong() * 12L > buf.remaining().toLong()) {
                        throw BinaryDecodeException("Truncated Bode payload")
                    }
                    val freqArr = readFloatArray(buf, count)
                    val magDbArr = readFloatArray(buf, count)
                    val phaseDegArr = readFloatArray(buf, count)
                    ControlResult(
                        ok = true,
                        bode = BodeData(
                            freqArr = freqArr,
                            magDbArr = magDbArr,
                            phaseDegArr = phaseDegArr
                        )
                    )
                }
                CONTROL_MODE_NYQUIST -> {
                    val count = readNonNegInt(buf)
                    if (count.toLong() * 12L > buf.remaining().toLong()) {
                        throw BinaryDecodeException("Truncated Nyquist payload")
                    }
                    val freqArr = readFloatArray(buf, count)
                    val pointsArr = readFloatArray(buf, count * 2)
                    ControlResult(
                        ok = true,
                        nyquist = NyquistData(
                            freqArr = freqArr,
                            pointsArr = pointsArr
                        )
                    )
                }
                CONTROL_MODE_PHASE -> {
                    val packedTrajectories = readPackedSegments(buf)
                    val vectorsArr = when (val vecMode = readByteFlag(buf)) {
                        PHASE_VEC_MODE_EXPLICIT -> {
                            val count = readNonNegInt(buf)
                            val floatCountLong = count.toLong() * 4L
                            if (floatCountLong > Int.MAX_VALUE.toLong() || floatCountLong * 4L > buf.remaining().toLong()) {
                                throw BinaryDecodeException("Truncated explicit phase vectors")
                            }
                            readFloatArray(buf, floatCountLong.toInt())
                        }
                        PHASE_VEC_MODE_GRID -> {
                            val vGrid = readNonNegInt(buf)
                            val xMin = readFloatChecked(buf)
                            val xMax = readFloatChecked(buf)
                            val yMin = readFloatChecked(buf)
                            val yMax = readFloatChecked(buf)
                            val cellCountLong = vGrid.toLong() * vGrid.toLong()
                            if (cellCountLong > (Int.MAX_VALUE / 4).toLong() || cellCountLong * 8L > buf.remaining().toLong()) {
                                throw BinaryDecodeException("Truncated grid phase vectors")
                            }
                            val cellCount = cellCountLong.toInt()
                            val out = FloatArray(cellCount * 4)
                            val xSpan = xMax - xMin
                            val ySpan = yMax - yMin
                            val invGrid = if (vGrid > 0) 1f / vGrid.toFloat() else 0f
                            var idx = 0
                            for (j in 0 until vGrid) {
                                val y = yMin + (j + 0.5f) * invGrid * ySpan
                                for (i in 0 until vGrid) {
                                    val x = xMin + (i + 0.5f) * invGrid * xSpan
                                    val vx = buf.getFloat()
                                    val vy = buf.getFloat()
                                    out[idx] = x
                                    out[idx + 1] = y
                                    out[idx + 2] = vx
                                    out[idx + 3] = vy
                                    idx += 4
                                }
                            }
                            out
                        }
                        else -> throw BinaryDecodeException("Invalid phase vector mode: $vecMode")
                    }
                    ControlResult(
                        ok = true,
                        phase = PhaseData(
                            packedTrajectories = packedTrajectories,
                            vectorsArr = vectorsArr
                        )
                    )
                }
                else -> ControlResult(ok = false, error = "Unknown control mode tag: $modeTag")
            }
        } catch (e: BinaryDecodeException) {
            ControlResult(ok = false, error = e.message ?: "Truncated evalControl binary payload")
        }
    }

    fun parseScalarOutput(
        json: String,
        decimalSeparator: DecimalSeparator = DecimalSeparator.DOT
    ): ScalarEvalResult {
        val obj = JSONObject(json)
        val ok = obj.optBoolean("ok", false)
        val value = if (obj.has("value") && !obj.isNull("value")) obj.optDouble("value") else null
        val rawFormatted = obj.optString("formatted", "")
        val formatted = formatDecimalSeparator(rawFormatted, decimalSeparator)
        val error = if (obj.has("error") && !obj.isNull("error")) obj.optString("error") else null
        return ScalarEvalResult(
            ok = ok,
            value = value?.takeIf { !it.isNaN() },
            formatted = formatted,
            error = error
        )
    }

    fun parseEval2dOutput(json: String): Eval2dResult {
        val obj = JSONObject(json)
        val ok = obj.optBoolean("ok", false)
        if (!ok) {
            return Eval2dResult(ok = false, error = obj.optString("error", "eval2d failed"))
        }
        val curvesArr = obj.optJSONArray("curves") ?: JSONArray()
        val curves = buildList {
            for (i in 0 until curvesArr.length()) {
                val c = curvesArr.optJSONObject(i) ?: continue
                val cpArr = c.optJSONArray("criticalPoints") ?: JSONArray()
                val cps = buildList {
                    for (j in 0 until cpArr.length()) {
                        val cp = cpArr.optJSONObject(j) ?: continue
                        add(
                            CriticalPoint(
                                kind = cp.optString("kind", ""),
                                x = cp.optDouble("x", 0.0),
                                y = cp.optDouble("y", 0.0)
                            )
                        )
                    }
                }
                add(
                    CurveData(
                        id = c.optString("id", ""),
                        segments = parseSegments(c.optJSONArray("segments")),
                        derivSegments = parseSegments(c.optJSONArray("derivSegments")),
                        integralPoly = parsePointListNullable(c.optJSONArray("integralPoly")),
                        criticalPoints = cps,
                        error = if (c.has("error") && !c.isNull("error")) c.optString("error") else null
                    )
                )
            }
        }
        val intArr = obj.optJSONArray("intersections") ?: JSONArray()
        val intersections = buildList {
            for (i in 0 until intArr.length()) {
                val item = intArr.optJSONObject(i) ?: continue
                add(
                    IntersectionPoint(
                        x = item.optDouble("x", 0.0),
                        y = item.optDouble("y", 0.0),
                        a = item.optString("a", ""),
                        b = item.optString("b", "")
                    )
                )
            }
        }
        return Eval2dResult(ok = true, curves = curves, intersections = intersections)
    }

    fun parseTrace2dOutput(json: String): Trace2dResult {
        val obj = JSONObject(json)
        val ok = obj.optBoolean("ok", false)
        if (!ok) {
            return Trace2dResult(ok = false, error = obj.optString("error", "trace2d failed"))
        }
        val dy = if (obj.has("dy") && !obj.isNull("dy")) obj.optDouble("dy") else null
        val param = if (obj.has("param") && !obj.isNull("param")) obj.optDouble("param") else null
        val r = if (obj.has("r") && !obj.isNull("r")) obj.optDouble("r") else null
        val snapObj = obj.optJSONObject("snapped")
        val snapped = snapObj?.let {
            CriticalPoint(
                kind = it.optString("kind", ""),
                x = it.optDouble("x", 0.0),
                y = it.optDouble("y", 0.0)
            )
        }
        return Trace2dResult(
            ok = true,
            x = obj.optDouble("x", 0.0),
            y = obj.optDouble("y", 0.0),
            dy = dy?.takeIf { it.isFinite() },
            snapped = snapped,
            param = param?.takeIf { it.isFinite() },
            r = r?.takeIf { it.isFinite() }
        )
    }

    fun parseEvalTableOutput(json: String): EvalTableResult {
        val obj = JSONObject(json)
        val ok = obj.optBoolean("ok", false)
        if (!ok) {
            return EvalTableResult(ok = false, error = obj.optString("error", "evalTable failed"))
        }
        val rowsArr = obj.optJSONArray("rows") ?: JSONArray()
        val rows = buildList {
            for (r in 0 until rowsArr.length()) {
                val rowArr = rowsArr.optJSONArray(r) ?: continue
                val cells = buildList {
                    for (c in 0 until rowArr.length()) {
                        add(rowArr.optString(c, "\u2014"))
                    }
                }
                add(cells)
            }
        }
        return EvalTableResult(ok = true, rows = rows)
    }

    fun parseEval3dOutput(json: String): Eval3dResult {
        val obj = JSONObject(json)
        val ok = obj.optBoolean("ok", false)
        if (!ok) {
            return Eval3dResult(ok = false, error = obj.optString("error", "eval3d failed"))
        }
        val ptsArr = obj.optJSONArray("points") ?: JSONArray()
        val rows = buildList {
            for (j in 0 until ptsArr.length()) {
                val rowArr = ptsArr.optJSONArray(j) ?: continue
                val row = buildList {
                    for (i in 0 until rowArr.length()) {
                        val pt = rowArr.optJSONArray(i) ?: continue
                        add(
                            Point3D(
                                x = pt.optDouble(0, 0.0),
                                y = pt.optDouble(1, 0.0),
                                z = pt.optDouble(2, Double.NaN)
                            )
                        )
                    }
                }
                add(row)
            }
        }
        return Eval3dResult(
            ok = true,
            nx = obj.optInt("nx", 0),
            ny = obj.optInt("ny", 0),
            zMin = obj.optDouble("zMin", 0.0),
            zMax = obj.optDouble("zMax", 0.0),
            points = rows
        )
    }

    fun parseControlOutput(json: String): ControlResult {
        val obj = JSONObject(json)
        val ok = obj.optBoolean("ok", false)
        if (!ok) {
            return ControlResult(ok = false, error = obj.optString("error", "evalControl failed"))
        }
        val bodeObj = obj.optJSONObject("bode")
        val bode = bodeObj?.let {
            BodeData(
                freq = parseDoubleList(it.optJSONArray("freq")),
                magDb = parseDoubleList(it.optJSONArray("magDb")),
                phaseDeg = parseDoubleList(it.optJSONArray("phaseDeg"))
            )
        }
        val nyqObj = obj.optJSONObject("nyquist")
        val nyquist = nyqObj?.let {
            NyquistData(
                freq = parseDoubleList(it.optJSONArray("freq")),
                re = parseDoubleList(it.optJSONArray("re")),
                im = parseDoubleList(it.optJSONArray("im")),
                points = parsePointListNullable(it.optJSONArray("points")).orEmpty()
            )
        }
        val phaseObj = obj.optJSONObject("phase")
        val phase = phaseObj?.let {
            val vecArr = it.optJSONArray("vectors") ?: JSONArray()
            val vectors = buildList {
                for (i in 0 until vecArr.length()) {
                    val v = vecArr.optJSONArray(i) ?: continue
                    add(
                        PhaseVector(
                            x = v.optDouble(0, 0.0),
                            y = v.optDouble(1, 0.0),
                            vx = v.optDouble(2, 0.0),
                            vy = v.optDouble(3, 0.0)
                        )
                    )
                }
            }
            PhaseData(
                trajectories = parseSegments(it.optJSONArray("trajectories")),
                vectors = vectors
            )
        }
        return ControlResult(ok = true, bode = bode, nyquist = nyquist, phase = phase)
    }

    private fun parseSegments(arr: JSONArray?): List<List<Point2D>> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val segArr = arr.optJSONArray(i) ?: continue
                add(parsePointListNullable(segArr).orEmpty())
            }
        }
    }

    private fun parsePointListNullable(arr: JSONArray?): List<Point2D>? {
        if (arr == null) return null
        return buildList {
            for (i in 0 until arr.length()) {
                val pt = arr.optJSONArray(i) ?: continue
                add(Point2D(x = pt.optDouble(0, Double.NaN), y = pt.optDouble(1, Double.NaN)))
            }
        }
    }

    private fun parseDoubleList(arr: JSONArray?): List<Double> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                add(arr.optDouble(i, Double.NaN))
            }
        }
    }
}

fun interface ScalarEvaluator {
    fun evalScalar(
        expr: String,
        angleMode: AngleMode,
        notation: OutputNotation,
        precision: Int,
        decimalSeparator: DecimalSeparator
    ): ScalarEvalResult
}

interface GraphEvaluator {
    fun eval2d(request: Eval2dRequest): Eval2dResult
    fun trace2d(request: Trace2dRequest): Trace2dResult
    fun evalTable(request: EvalTableRequest): EvalTableResult
    fun eval3d(request: Eval3dRequest): Eval3dResult
    fun evalControl(request: ControlRequest): ControlResult
    fun evalScalarWithParams(
        expr: String,
        params: Map<String, Double> = emptyMap(),
        angleMode: AngleMode = AngleMode.RAD,
        notation: OutputNotation = OutputNotation.NORMAL,
        precision: Int = 10,
        decimalSeparator: DecimalSeparator = DecimalSeparator.DOT
    ): ScalarEvalResult
}

object RustGraphEvaluator : GraphEvaluator {
    override fun eval2d(request: Eval2dRequest): Eval2dResult = RustBridge.eval2d(request)
    override fun trace2d(request: Trace2dRequest): Trace2dResult = RustBridge.trace2d(request)
    override fun evalTable(request: EvalTableRequest): EvalTableResult = RustBridge.evalTable(request)
    override fun eval3d(request: Eval3dRequest): Eval3dResult = RustBridge.eval3d(request)
    override fun evalControl(request: ControlRequest): ControlResult = RustBridge.evalControl(request)
    override fun evalScalarWithParams(
        expr: String,
        params: Map<String, Double>,
        angleMode: AngleMode,
        notation: OutputNotation,
        precision: Int,
        decimalSeparator: DecimalSeparator
    ): ScalarEvalResult = RustBridge.evalScalarWithParams(
        expr = expr,
        params = params,
        angleMode = angleMode,
        notation = notation,
        precision = precision,
        decimalSeparator = decimalSeparator
    )
}

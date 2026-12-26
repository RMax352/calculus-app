package com.ahmed.calculus.core.rust

import com.ahmed.calculus.RustCore
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.OutputNotation
import org.json.JSONArray
import org.json.JSONObject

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
    val segments: List<List<Point2D>>,
    val derivSegments: List<List<Point2D>> = emptyList(),
    val integralPoly: List<Point2D>? = null,
    val criticalPoints: List<CriticalPoint> = emptyList(),
    val error: String? = null
)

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
    val error: String? = null
)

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
    val freq: List<Double>,
    val magDb: List<Double>,
    val phaseDeg: List<Double>
)

data class NyquistData(
    val freq: List<Double>,
    val re: List<Double>,
    val im: List<Double>,
    val points: List<Point2D>
)

data class PhaseVector(
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double
)

data class PhaseData(
    val trajectories: List<List<Point2D>>,
    val vectors: List<PhaseVector>
)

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
        val raw = RustCore.eval("eval2d", request.toJsonString())
        parseEval2dOutput(raw)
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
        val raw = RustCore.eval("eval3d", request.toJsonString())
        parseEval3dOutput(raw)
    }.getOrElse { t ->
        Eval3dResult(ok = false, error = t.message ?: "Rust eval3d error")
    }

    fun evalControl(request: ControlRequest): ControlResult = runCatching {
        val raw = RustCore.eval("evalControl", request.toJsonString())
        parseControlOutput(raw)
    }.getOrElse { t ->
        ControlResult(ok = false, error = t.message ?: "Rust evalControl error")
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

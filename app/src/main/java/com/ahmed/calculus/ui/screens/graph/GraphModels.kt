package com.ahmed.calculus.ui.screens.graph

import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathFunctionRegistry
import com.ahmed.calculus.core.rust.ControlResult
import com.ahmed.calculus.core.rust.CurveSpec
import com.ahmed.calculus.core.rust.Eval2dResult
import com.ahmed.calculus.core.rust.Eval3dResult
import com.ahmed.calculus.core.rust.IntegralRange
import com.ahmed.calculus.core.rust.Trace2dResult
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.round

enum class GraphMode {
    TWO_D,
    IMPLICIT,
    POLAR,
    PARAM,
    THREE_D,
    BODE
}

data class GraphTableColumn(
    val curveId: String,
    val header: String,
    val colorArgb: Long
)

data class GraphTableRow(
    val paramValue: Double,
    val paramFormatted: String,
    val cells: List<String>
)

data class GraphTableData(
    val paramHeader: String = "x",
    val columns: List<GraphTableColumn> = emptyList(),
    val rows: List<GraphTableRow> = emptyList(),
    val cappedAt200: Boolean = false
)

enum class ControlSubMode(val wireKind: String) {
    BODE("bode"),
    NYQUIST("nyquist"),
    PHASE("phase")
}

enum class GraphEditField {
    EXPR_X,
    EXPR_Y,
    INTEGRAL_A,
    INTEGRAL_B,
    DOMAIN_T_MIN,
    DOMAIN_T_MAX,
    DOMAIN_3D_X_MIN,
    DOMAIN_3D_X_MAX,
    DOMAIN_3D_Y_MIN,
    DOMAIN_3D_Y_MAX,
    BODE_NUM,
    BODE_DEN,
    PHASE_DX,
    PHASE_DY
}

data class GraphViewport(
    val xMin: Double = -8.0,
    val xMax: Double = 8.0,
    val yMin: Double = -6.0,
    val yMax: Double = 6.0
) {
    val width: Double get() = (xMax - xMin).coerceAtLeast(1e-6)
    val height: Double get() = (yMax - yMin).coerceAtLeast(1e-6)
    val centerX: Double get() = 0.5 * (xMin + xMax)
    val centerY: Double get() = 0.5 * (yMin + yMax)

    fun panByWorld(dx: Double, dy: Double): GraphViewport = copy(
        xMin = xMin + dx,
        xMax = xMax + dx,
        yMin = yMin + dy,
        yMax = yMax + dy
    )

    fun fitAspect(canvasWidthPx: Int, canvasHeightPx: Int): GraphViewport =
        fitAspect(canvasWidthPx.toDouble(), canvasHeightPx.toDouble())

    fun fitAspect(canvasWidthPx: Float, canvasHeightPx: Float): GraphViewport =
        fitAspect(canvasWidthPx.toDouble(), canvasHeightPx.toDouble())

    fun fitAspect(canvasWidthPx: Double, canvasHeightPx: Double): GraphViewport {
        if (!canvasWidthPx.isFinite() || !canvasHeightPx.isFinite() ||
            canvasWidthPx <= 0.0 || canvasHeightPx <= 0.0
        ) {
            return this
        }
        val targetH = width * (canvasHeightPx / canvasWidthPx)
        if (!targetH.isFinite() || targetH <= 0.0) return this
        val cy = centerY
        val halfH = targetH * 0.5
        return copy(
            yMin = cy - halfH,
            yMax = cy + halfH
        )
    }

    fun zoomAt(worldX: Double, worldY: Double, zoomFactor: Double): GraphViewport {
        if (!zoomFactor.isFinite()) return this
        val safeZoom = zoomFactor.coerceIn(0.25, 4.0)
        val curW = width
        val curH = height
        val minScale = MIN_SPAN / minOf(curW, curH)
        val maxScale = MAX_SPAN / maxOf(curW, curH)
        val scale = if (minScale <= maxScale) {
            (1.0 / safeZoom).coerceIn(minScale, maxScale)
        } else {
            1.0
        }
        val newW = curW * scale
        val newH = curH * scale
        val rx = (worldX - xMin) / curW
        val ry = (worldY - yMin) / curH
        val nxMin = worldX - rx * newW
        val nyMin = worldY - ry * newH
        return GraphViewport(
            xMin = nxMin,
            xMax = nxMin + newW,
            yMin = nyMin,
            yMax = nyMin + newH
        )
    }

    fun zoomCenter(zoomFactor: Double): GraphViewport = zoomAt(centerX, centerY, zoomFactor)

    companion object {
        const val MIN_SPAN = 1e-4
        const val MAX_SPAN = 1e6
        val Default = GraphViewport(-8.0, 8.0, -6.0, 6.0)
        val PhaseDefault = GraphViewport(-5.0, 5.0, -5.0, 5.0)
    }
}

data class GraphCurveEntry(
    val id: String,
    val exprRaw: String,
    val exprYRaw: String = "",
    val latex: String,
    val colorArgb: Long,
    val visible: Boolean = true,
    val showDeriv: Boolean = false,
    val integralEnabled: Boolean = false,
    val integralA: String = "0",
    val integralB: String = "2",
    val tMin: Double = 0.0,
    val tMax: Double = 2.0 * PI,
    val tMinRaw: String = "0",
    val tMaxRaw: String = "2*pi"
)

enum class ParamBoundsError {
    INVALID_NUMBER,
    MIN_GE_MAX,
    NEGATIVE_STEP
}

enum class CoeffListError {
    EMPTY,
    INVALID_TOKEN,
    NON_FINITE,
    ALL_ZERO
}

sealed interface CoeffListValidation {
    data class Valid(val coeffs: List<Double>) : CoeffListValidation
    data class Invalid(val reason: CoeffListError, val token: String? = null) : CoeffListValidation
}

sealed interface ParamBoundsValidation {
    data class Valid(val config: ParamConfig) : ParamBoundsValidation
    data class Invalid(val error: ParamBoundsError) : ParamBoundsValidation
}

data class ParamConfig(
    val value: Double = DEFAULT_VALUE,
    val min: Double = DEFAULT_MIN,
    val max: Double = DEFAULT_MAX,
    val step: Double = DEFAULT_STEP
) {
    val span: Double get() = (max - min).coerceAtLeast(MIN_SPAN)

    fun clamp(raw: Double): Double {
        if (!raw.isFinite()) return value.coerceIn(min, max)
        return raw.coerceIn(min, max)
    }

    fun snapAndClamp(raw: Double): Double {
        val clamped = clamp(raw)
        if (step <= 0.0 || !step.isFinite()) {
            return if (abs(clamped) < 1e-12) 0.0 else clamped
        }
        val stepsFromMin = round((clamped - min) / step)
        val snapped = if (stepsFromMin.isFinite() && abs(stepsFromMin) < 1e15) {
            runCatching {
                BigDecimal.valueOf(min)
                    .add(BigDecimal.valueOf(step).multiply(BigDecimal.valueOf(stepsFromMin.toLong())))
                    .toDouble()
            }.getOrElse { min + stepsFromMin * step }
        } else {
            min + stepsFromMin * step
        }
        val bounded = snapped.coerceIn(min, max)
        return if (abs(bounded) < 1e-12) 0.0 else bounded
    }

    fun stepBounce(direction: Double, dtSec: Double): Pair<Double, Double> {
        val safeDt = dtSec.coerceIn(0.0, 0.05)
        var dir = if (direction < 0.0) -1.0 else 1.0
        val speed = BOUNCE_SPAN_FRACTION_PER_SEC * span
        var nextVal = clamp(value) + dir * speed * safeDt
        if (nextVal >= max) {
            nextVal = max
            dir = -1.0
        } else if (nextVal <= min) {
            nextVal = min
            dir = 1.0
        }
        return nextVal to dir
    }

    companion object {
        const val DEFAULT_VALUE = 1.0
        const val DEFAULT_MIN = -5.0
        const val DEFAULT_MAX = 5.0
        const val DEFAULT_STEP = 0.0
        const val MIN_SPAN = 1e-9
        // Matches historical 2.2 units/s over -5..5 (span 10.0) and scales proportionally for any range.
        const val BOUNCE_SPAN_FRACTION_PER_SEC = 0.22

        fun validate(
            min: Double?,
            max: Double?,
            step: Double?,
            value: Double?
        ): ParamBoundsValidation {
            if (min == null || max == null || step == null || value == null ||
                !min.isFinite() || !max.isFinite() || !step.isFinite() || !value.isFinite() ||
                !min.toFloat().isFinite() || !max.toFloat().isFinite()
            ) {
                return ParamBoundsValidation.Invalid(ParamBoundsError.INVALID_NUMBER)
            }
            if (max <= min || max.toFloat() <= min.toFloat()) {
                return ParamBoundsValidation.Invalid(ParamBoundsError.MIN_GE_MAX)
            }
            if (step < 0.0) {
                return ParamBoundsValidation.Invalid(ParamBoundsError.NEGATIVE_STEP)
            }
            val clampedValue = value.coerceIn(min, max)
            return ParamBoundsValidation.Valid(
                ParamConfig(
                    value = if (abs(clampedValue) < 1e-12) 0.0 else clampedValue,
                    min = min,
                    max = max,
                    step = step
                )
            )
        }

        fun parseAndValidate(
            minText: String,
            maxText: String,
            stepText: String,
            valueText: String
        ): ParamBoundsValidation {
            val parsedMin = GraphExprHelper.parseBoundScalar(minText.replace(',', '.'))
            val parsedMax = GraphExprHelper.parseBoundScalar(maxText.replace(',', '.'))
            val parsedStep = if (stepText.trim().isEmpty()) {
                0.0
            } else {
                GraphExprHelper.parseBoundScalar(stepText.replace(',', '.'))
            }
            val parsedValue = GraphExprHelper.parseBoundScalar(valueText.replace(',', '.'))
            return validate(parsedMin, parsedMax, parsedStep, parsedValue)
        }
    }
}

data class InspectedGraphPoint(
    val kind: String,
    val x: Double,
    val y: Double,
    val colorArgb: Long,
    val curveIds: List<String>
)

data class GraphUiState(
    val mode: GraphMode = GraphMode.TWO_D,
    val controlSubMode: ControlSubMode = ControlSubMode.BODE,
    val curves: List<GraphCurveEntry> = emptyList(),
    val selectedCurveId: String? = null,
    val editingField: GraphEditField = GraphEditField.EXPR_X,
    val bodeNum: String = "1",
    val bodeDen: String = "1, 1, 1",
    val phaseDx: String = "y",
    val phaseDy: String = "-x - 0.3*y",
    val playingParam: String? = null,
    val domain3dXMin: String = "-3",
    val domain3dXMax: String = "3",
    val domain3dYMin: String = "-3",
    val domain3dYMax: String = "3",
    val traceMode: Boolean = false,
    val panelExpanded: Boolean = true,
    val keypadVisible: Boolean = false,
    val editorLatex: String = "",
    val editorPlain: String = "",
    val showTableSheet: Boolean = false,
    val tableStart: String = "-5",
    val tableEnd: String = "5",
    val tableStep: String = "0.5",
    val tableData: GraphTableData? = null,
    val isTableEvaluating: Boolean = false,
    val curveErrors: Map<String, String> = emptyMap(),
    val eval3dError: String? = null,
    val controlError: String? = null
)

data class GraphRenderState(
    val viewport: GraphViewport = GraphViewport.Default,
    val canvasWidthPx: Int = 0,
    val canvasHeightPx: Int = 0,
    val eval2dResult: Eval2dResult? = null,
    val eval3dResult: Eval3dResult? = null,
    val controlResult: ControlResult? = null,
    val yawRad: Float = 0.65f,
    val pitchRad: Float = 0.48f,
    val zoom3d: Float = 1.0f,
    val traceResult: Trace2dResult? = null,
    val traceCurveId: String? = null,
    val inspectedPoint: InspectedGraphPoint? = null,
    val isEvaluating: Boolean = false
)

data class GraphParamState(
    val params: Map<String, Double> = emptyMap(),
    val paramConfigs: Map<String, ParamConfig> = emptyMap()
)

object GraphPalette {
    val CurveColors: List<Long> = listOf(
        0xFF10B981L, // Emerald
        0xFF3B82F6L, // Cobalt Blue
        0xFFF59E0BL, // Amber
        0xFFA855F7L, // Violet
        0xFFEF4444L, // Coral Red
        0xFF06B6D4L  // Cyan
    )
}

object GraphExprHelper {
    private val KNOWN_WORDS = MathFunctionRegistry.KNOWN_FUNCS + setOf(
        "pi", "tau", "theta", "phi", "alpha", "beta", "gamma", "omega", "lambda", "mu", "sigma",
        "e", "i", "oo", "inf"
    )

    val QUICK_PARAM_TOKENS: List<String> = listOf("a", "b", "k", "c", "m")

    private val RESERVED_SINGLE_VARS = setOf("x", "y", "z", "t", "e", "i")

    private val IDENT_REGEX = Regex("[A-Za-z][A-Za-z0-9_]*")
    private val VAR_Y_REGEX = Regex("(?<![A-Za-z_])y(?![A-Za-z0-9_])")
    private val UNESCAPED_PI_REGEX = Regex("(?i)(?<!\\\\)pi")
    private val UNESCAPED_TAU_REGEX = Regex("(?i)(?<!\\\\)tau")
    private val COEFF_SPLIT_REGEX = Regex("[,;\\s]+")

    fun normalizeForRust(raw: String): String {
        val base = raw.trim()
            .replace('×', '*')
            .replace('·', '*')
            .replace('−', '-')
            .replace('÷', '/')
            .replace("π", "pi")
            .replace("τ", "tau")
            .replace("θ", "theta")
        if (base.isEmpty()) return ""
        return IDENT_REGEX.replace(base) { match ->
            val word = match.value
            val lower = word.lowercase()
            if (lower in KNOWN_WORDS || word.length == 1) {
                if (lower == "pi" || lower == "tau" || lower == "theta") lower else word
            } else {
                // Split adjacent single-letter symbols (e.g. "ax" -> "a*x") so Rust VM maps params cleanly.
                word.toCharArray().joinToString("*")
            }
        }
    }

    fun containsVarY(expr: String): Boolean {
        val norm = normalizeForRust(expr)
        return VAR_Y_REGEX.containsMatchIn(norm)
    }

    fun normalizeImplicitForRust(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val eqIdx = trimmed.indexOf('=')
        return if (eqIdx >= 0) {
            val lhs = normalizeForRust(trimmed.substring(0, eqIdx))
            val rhs = normalizeForRust(trimmed.substring(eqIdx + 1).trimStart('='))
            if (lhs.isEmpty() || rhs.isEmpty()) null else "($lhs)-($rhs)"
        } else {
            val norm = normalizeForRust(trimmed)
            norm.ifEmpty { null }
        }
    }

    fun formatParamValue(v: Double): String {
        if (!v.isFinite()) return "—"
        val clean = if (abs(v) < 1e-12) 0.0 else v
        val av = abs(clean)
        return when {
            av >= 1e4 || (av > 0.0 && av < 1e-2) -> String.format(Locale.US, "%.2e", clean)
            else -> String.format(Locale.US, "%.2f", clean)
        }
    }

    fun formatParamInput(v: Double): String {
        if (!v.isFinite()) return "0"
        val clean = if (abs(v) < 1e-12) 0.0 else v
        val av = abs(clean)
        return when {
            av >= 1e6 || (av > 0.0 && av < 1e-4) -> String.format(Locale.US, "%.4e", clean)
            abs(clean - round(clean)) < 1e-9 && av < 1e9 -> round(clean).toLong().toString()
            else -> String.format(Locale.US, "%.4f", clean).trimEnd('0').trimEnd('.')
        }
    }

    fun formatTableValue(v: Double): String {
        if (!v.isFinite()) return "—"
        if (kotlin.math.abs(v) < 1e-11) return "0"
        val av = kotlin.math.abs(v)
        return when {
            av >= 1e6 || av < 1e-4 -> String.format(java.util.Locale.US, "%.4e", v)
            kotlin.math.abs(v - kotlin.math.round(v)) < 1e-9 && av < 1e9 ->
                kotlin.math.round(v).toLong().toString()
            else -> String.format(java.util.Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
        }
    }

    fun extractExplicitTwoDBody(exprRaw: String): String? {
        val raw = exprRaw.trim()
        if (raw.isEmpty()) return null
        val eqIdx = raw.indexOf('=')
        return if (eqIdx >= 0) {
            val lhs = raw.substring(0, eqIdx).trim()
            val rhs = raw.substring(eqIdx + 1).trimStart('=').trim()
            if (rhs.isEmpty()) return null
            if ((lhs.equals("y", ignoreCase = true) || lhs.equals("f(x)", ignoreCase = true)) &&
                !containsVarY(rhs)
            ) {
                rhs
            } else {
                null
            }
        } else if (containsVarY(raw)) {
            null
        } else {
            raw
        }
    }

    fun isExplicitTwoDCurve(exprRaw: String): Boolean = extractExplicitTwoDBody(exprRaw) != null

    fun twoDCurvePrefixLatex(exprRaw: String, index: Int): String =
        if (exprRaw.contains('=')) "" else "f_${index + 1}(x) ="

    fun toCurveSpec(entry: GraphCurveEntry, mode: GraphMode): CurveSpec? {
        val raw = entry.exprRaw.trim()
        if (raw.isEmpty()) return null
        return when (mode) {
            GraphMode.TWO_D -> {
                val explicitBody = extractExplicitTwoDBody(raw)
                if (explicitBody != null) {
                    buildCartSpec(entry, normalizeForRust(explicitBody))
                } else if (raw.contains('=')) {
                    val implicitExpr = normalizeImplicitForRust(raw) ?: return null
                    CurveSpec(id = entry.id, expr = implicitExpr, mode = "implicit")
                } else if (containsVarY(raw)) {
                    CurveSpec(id = entry.id, expr = normalizeForRust(raw), mode = "implicit")
                } else {
                    null
                }
            }
            GraphMode.IMPLICIT -> {
                val implicitExpr = normalizeImplicitForRust(raw) ?: return null
                CurveSpec(id = entry.id, expr = implicitExpr, mode = "implicit")
            }
            GraphMode.POLAR -> {
                val body = raw.replace(Regex("^\\s*r\\s*=\\s*", RegexOption.IGNORE_CASE), "")
                val norm = normalizeForRust(body)
                if (norm.isEmpty()) return null
                val (tLo, tHi) = resolveDomainBounds(entry.tMinRaw, entry.tMaxRaw) ?: (entry.tMin to entry.tMax)
                CurveSpec(
                    id = entry.id,
                    expr = norm,
                    mode = "polar",
                    tMin = tLo,
                    tMax = tHi
                )
            }
            GraphMode.PARAM -> {
                val nx = normalizeForRust(raw)
                val ny = normalizeForRust(entry.exprYRaw)
                if (nx.isEmpty() || ny.isEmpty()) return null
                val (tLo, tHi) = resolveDomainBounds(entry.tMinRaw, entry.tMaxRaw) ?: (entry.tMin to entry.tMax)
                CurveSpec(
                    id = entry.id,
                    expr = nx,
                    mode = "param",
                    exprY = ny,
                    tMin = tLo,
                    tMax = tHi
                )
            }
            GraphMode.THREE_D, GraphMode.BODE -> null
        }
    }

    private fun buildCartSpec(entry: GraphCurveEntry, rustExpr: String): CurveSpec? {
        if (rustExpr.isEmpty()) return null
        val range = if (entry.integralEnabled) {
            val a = parseBoundScalar(entry.integralA)
            val b = parseBoundScalar(entry.integralB)
            if (a != null && b != null && a.isFinite() && b.isFinite()) {
                IntegralRange(a, b)
            } else {
                null
            }
        } else {
            null
        }
        return CurveSpec(
            id = entry.id,
            expr = rustExpr,
            mode = "cart",
            showDeriv = entry.showDeriv,
            integral = range
        )
    }

    fun parseBoundScalar(raw: String): Double? {
        val clean = raw.trim()
            .replace('−', '-')
            .replace('×', '*')
            .replace('·', '*')
            .replace('÷', '/')
            .replace(',', '.')
        if (clean.isEmpty()) return null
        val parser = BoundScalarParser(clean)
        val value = parser.parseExpression() ?: return null
        if (!parser.isAtEnd() || !value.isFinite()) return null
        return value
    }

    fun resolveDomainBounds(minRaw: String, maxRaw: String): Pair<Double, Double>? {
        val lo = parseBoundScalar(minRaw) ?: return null
        val hi = parseBoundScalar(maxRaw) ?: return null
        if (!lo.isFinite() || !hi.isFinite() || hi <= lo) return null
        return lo to hi
    }

    fun formatBoundDisplay(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return fallback
        return trimmed
            .replace(UNESCAPED_PI_REGEX, "π")
            .replace(UNESCAPED_TAU_REGEX, "τ")
            .replace("*π", "π")
            .replace("*τ", "τ")
    }

    fun boundDisplayToLatex(displayText: String): String =
        displayText
            .replace("π", "\\pi")
            .replace("θ", "\\theta")
            .replace("τ", "\\tau")

    fun formatBoundLatex(raw: String, fallback: String): String =
        boundDisplayToLatex(formatBoundDisplay(raw, fallback))

    fun normalize3dAxis(value: Double, min: Double, max: Double): Float {
        val mid = 0.5 * (min + max)
        val halfSpan = (0.5 * (max - min)).coerceAtLeast(1e-9)
        return ((value - mid) / halfSpan).toFloat()
    }

    private class BoundScalarParser(private val s: String) {
        private var pos = 0

        fun isAtEnd(): Boolean {
            skipWhitespace()
            return pos >= s.length
        }

        private fun skipWhitespace() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun parseExpression(): Double? {
            var left = parseTerm() ?: return null
            while (true) {
                skipWhitespace()
                if (pos >= s.length) break
                val ch = s[pos]
                if (ch == '+' || ch == '-') {
                    pos++
                    val right = parseTerm() ?: return null
                    left = if (ch == '+') left + right else left - right
                } else {
                    break
                }
            }
            return left
        }

        private fun parseTerm(): Double? {
            var left = parseUnary() ?: return null
            while (true) {
                skipWhitespace()
                if (pos >= s.length) break
                val ch = s[pos]
                when {
                    ch == '*' -> {
                        pos++
                        val right = parseUnary() ?: return null
                        left *= right
                    }
                    ch == '/' -> {
                        pos++
                        val right = parseUnary() ?: return null
                        if (right == 0.0) return null
                        left /= right
                    }
                    ch == '(' || ch == 'π' || ch == 'τ' || ch.isLetter() -> {
                        // Implicit multiplication such as 4pi, 4π, 2(pi)
                        val right = parseUnary() ?: return null
                        left *= right
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseUnary(): Double? {
            skipWhitespace()
            if (pos >= s.length) return null
            return when (s[pos]) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    parseUnary()?.let { -it }
                }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double? {
            skipWhitespace()
            if (pos >= s.length) return null
            val ch = s[pos]
            if (ch == '(') {
                pos++
                val inner = parseExpression() ?: return null
                skipWhitespace()
                if (pos >= s.length || s[pos] != ')') return null
                pos++
                return inner
            }
            if (ch == 'π') {
                pos++
                return Math.PI
            }
            if (ch == 'τ') {
                pos++
                return 2.0 * Math.PI
            }
            if (ch.isDigit() || ch == '.') {
                val start = pos
                var hasDot = false
                while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                    if (s[pos] == '.') {
                        if (hasDot) return null
                        hasDot = true
                    }
                    pos++
                }
                // Optional scientific notation exponent (e.g. 1e-3, 2.5E+2)
                if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                    val expStart = pos
                    var scan = pos + 1
                    if (scan < s.length && (s[scan] == '+' || s[scan] == '-')) scan++
                    val digitStart = scan
                    while (scan < s.length && s[scan].isDigit()) scan++
                    if (scan > digitStart) {
                        pos = scan
                    } else {
                        pos = expStart
                    }
                }
                return s.substring(start, pos).toDoubleOrNull()
            }
            if (ch.isLetter()) {
                val start = pos
                while (pos < s.length && s[pos].isLetter()) pos++
                return when (s.substring(start, pos).lowercase()) {
                    "pi" -> Math.PI
                    "tau" -> 2.0 * Math.PI
                    "e" -> Math.E
                    else -> null
                }
            }
            return null
        }
    }

    fun extractParameters(expressions: List<String>): List<String> {
        val found = LinkedHashSet<String>()
        for (raw in expressions) {
            val norm = normalizeForRust(raw)
            for (m in IDENT_REGEX.findAll(norm)) {
                val w = m.value
                val lower = w.lowercase()
                if (lower in KNOWN_WORDS) continue
                if (w.length == 1 && lower !in RESERVED_SINGLE_VARS) {
                    found.add(w)
                }
            }
        }
        return found.take(6)
    }

    fun parseCoeffListStrict(
        raw: String,
        requireNonZero: Boolean = false
    ): CoeffListValidation {
        val parts = raw.trim()
            .split(COEFF_SPLIT_REGEX)
            .map { it.trim().replace('−', '-') }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) {
            return CoeffListValidation.Invalid(CoeffListError.EMPTY)
        }
        val coeffs = ArrayList<Double>(parts.size)
        for (token in parts) {
            val parsed = token.toDoubleOrNull()
                ?: return CoeffListValidation.Invalid(CoeffListError.INVALID_TOKEN, token)
            if (!parsed.isFinite()) {
                return CoeffListValidation.Invalid(CoeffListError.NON_FINITE, token)
            }
            coeffs.add(parsed)
        }
        if (requireNonZero && coeffs.all { abs(it) == 0.0 }) {
            return CoeffListValidation.Invalid(CoeffListError.ALL_ZERO)
        }
        return CoeffListValidation.Valid(coeffs)
    }

    fun parseCoeffList(raw: String): List<Double> =
        (parseCoeffListStrict(raw) as? CoeffListValidation.Valid)?.coeffs.orEmpty()

    fun formatPolynomialLatex(coeffs: List<Double>, variable: String = "s"): String {
        if (coeffs.isEmpty()) return "0"
        val degree = coeffs.size - 1
        val sb = StringBuilder()
        for ((idx, rawCoeff) in coeffs.withIndex()) {
            if (!rawCoeff.isFinite() || abs(rawCoeff) == 0.0) continue
            val power = degree - idx
            val isNegative = rawCoeff < 0.0
            val magnitude = abs(rawCoeff)
            if (sb.isEmpty()) {
                if (isNegative) sb.append("-")
            } else {
                sb.append(if (isNegative) " - " else " + ")
            }
            val omitCoeff = power > 0 && abs(magnitude - 1.0) < 1e-12
            if (!omitCoeff) {
                sb.append(formatParamInput(magnitude))
            }
            when (power) {
                0 -> Unit
                1 -> sb.append(variable)
                else -> sb.append(variable).append("^{").append(power).append("}")
            }
        }
        return if (sb.isEmpty()) "0" else sb.toString()
    }

    fun formatTransferFunctionLatex(numRaw: String, denRaw: String): String? {
        val num = (parseCoeffListStrict(numRaw, requireNonZero = false) as? CoeffListValidation.Valid)?.coeffs
            ?: return null
        val den = (parseCoeffListStrict(denRaw, requireNonZero = true) as? CoeffListValidation.Valid)?.coeffs
            ?: return null
        return "H(s) = \\frac{${formatPolynomialLatex(num)}}{${formatPolynomialLatex(den)}}"
    }

    fun toLatexDisplay(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "\\square"
        return runCatching {
            val buf = ExprBuffer()
            buf.setExpression(trimmed)
            buf.toLatex(showCursor = false).ifBlank { "\\square" }
        }.getOrElse { trimmed }
    }

    fun sanitizeIncomingExpr(raw: String): String {
        var s = raw.trim()
            .replace("·", "*")
            .replace("×", "*")
            .replace("−", "-")
            .replace("÷", "/")
        // Strip outer "f(x) =" if present
        s = s.replace(Regex("^\\s*[a-zA-Z]\\s*\\(\\s*x\\s*\\)\\s*=\\s*"), "")
        return s
    }
}

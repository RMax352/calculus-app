package com.ahmed.calculus.ui.screens.tools

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.AreaChart
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.ui.graphics.vector.ImageVector
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

data class SympyPayload(
    val kind: String,
    val a: String = "",
    val b: String = "",
    val c: String = "",
    val d: String = ""
)

enum class ToolCategory(
    val titlePt: String,
    val titleEn: String,
    val subtitlePt: String,
    val subtitleEn: String,
    val icon: ImageVector
) {
    CALCULUS_ADV(
        titlePt = "Cálculo Avançado",
        titleEn = "Advanced Calculus",
        subtitlePt = "Estudo de funções, séries, áreas e integrais múltiplas",
        subtitleEn = "Function analysis, series, areas & multiple integrals",
        icon = Icons.AutoMirrored.Rounded.ShowChart
    ),
    VECTOR_LINEAR(
        titlePt = "Cálculo Vetorial & Álgebra Linear",
        titleEn = "Vector Calculus & Linear Algebra",
        subtitlePt = "Operadores diferenciais, vetores 3D e matrizes",
        subtitleEn = "Differential operators, 3D vectors & matrices",
        icon = Icons.Rounded.GridView
    ),
    MECH_ENG(
        titlePt = "Engenharia Mecânica & Física",
        titleEn = "Mechanical Engineering & Physics",
        subtitlePt = "Vigas isostáticas, forças, cinemática, EDOs e Laplace",
        subtitleEn = "Beams, statics, kinematics, ODEs & transforms",
        icon = Icons.Rounded.Engineering
    ),
    COMPLEX_STATS(
        titlePt = "Complexos, Estatística & Geral",
        titleEn = "Complex, Statistics & General",
        subtitlePt = "Fasores, estatística descritiva, unidades e treino",
        subtitleEn = "Phasors, descriptive stats, units & guided practice",
        icon = Icons.Rounded.Analytics
    );

    fun title(isPt: Boolean): String = if (isPt) titlePt else titleEn
    fun subtitle(isPt: Boolean): String = if (isPt) subtitlePt else subtitleEn
}

enum class ToolId {
    // 1. CALCULUS_ADV
    FUNC_ANALYZE,
    TAYLOR_FOURIER,
    TANGENT_AREA,
    MULTI_INTEGRAL,

    // 2. VECTOR_LINEAR
    VECTOR_CALC,
    VECTORS_3D,
    MATRIX,

    // 3. MECH_ENG
    BEAM,
    FORCES,
    KINEMATICS,
    ODE_TRANSFORMS,

    // 4. COMPLEX_STATS
    COMPLEX_PHASOR,
    STATS,
    UNITS,
    PRACTICE
}

data class ToolDescriptor(
    val id: ToolId,
    val category: ToolCategory,
    val icon: ImageVector,
    val titlePt: String,
    val titleEn: String,
    val subtitlePt: String,
    val subtitleEn: String,
    val keywords: List<String>,
    val subtitleLatexPt: String = "",
    val subtitleLatexEn: String = ""
) {
    fun title(isPt: Boolean): String = if (isPt) titlePt else titleEn
    fun subtitle(isPt: Boolean): String = if (isPt) subtitlePt else subtitleEn
    fun subtitleDisplay(isPt: Boolean): String =
        (if (isPt) subtitleLatexPt else subtitleLatexEn).ifBlank { subtitle(isPt) }
}

// =============================================================================
// Structured Domain Models for Tool Inputs & Presets
// =============================================================================

enum class SeriesMode {
    TAYLOR,
    FOURIER
}

enum class TangentAreaMode {
    TANGENT,
    AREA
}

enum class MultiCoord(val wire: String) {
    CART("cart"),
    POLAR("polar"),
    CYL("cyl"),
    SPH("sph")
}

data class MultiBound(
    val variable: String,
    val lo: String,
    val hi: String
)

enum class VectorCalcOp(val wire: String, val isVectorField: Boolean) {
    GRAD("grad", false),
    DIV("div", true),
    CURL("curl", true),
    LAP("lap", false)
}

enum class Vector3dOp(val wire: String, val usesSecondVector: Boolean) {
    DOT("dot", true),
    CROSS("cross", true),
    ANGLE("angle", true),
    PROJ("proj", true),
    NORM("norm", false),
    UNIT("unit", false)
}

enum class BeamLoadKind {
    POINT,
    DISTRIBUTED
}

data class BeamLoad(
    val kind: BeamLoadKind,
    val magnitude: String,
    val posOrStart: String,
    val endPos: String = ""
)

data class BeamPreset(
    val labelPt: String,
    val labelEn: String,
    val spanL: String,
    val loads: List<BeamLoad>,
    val labelLatexPt: String = "",
    val labelLatexEn: String = ""
) {
    fun label(isPt: Boolean): String = if (isPt) labelPt else labelEn
    fun displayLabel(isPt: Boolean): String =
        (if (isPt) labelLatexPt else labelLatexEn).ifBlank { label(isPt) }
}

data class ForceRow(
    val magnitude: String,
    val angleDeg: String
)

data class ForcesPreset(
    val labelPt: String,
    val labelEn: String,
    val rows: List<ForceRow>,
    val labelLatexPt: String = "",
    val labelLatexEn: String = ""
) {
    fun label(isPt: Boolean): String = if (isPt) labelPt else labelEn
    fun displayLabel(isPt: Boolean): String =
        (if (isPt) labelLatexPt else labelLatexEn).ifBlank { label(isPt) }
}

enum class KinematicsMode {
    SUVAT,
    PROJECTILE
}

data class SuvatPreset(
    val labelPt: String,
    val labelEn: String,
    val s: String = "",
    val u: String = "",
    val v: String = "",
    val a: String = "",
    val t: String = "",
    val labelLatexPt: String = "",
    val labelLatexEn: String = ""
) {
    fun label(isPt: Boolean): String = if (isPt) labelPt else labelEn
    fun displayLabel(isPt: Boolean): String =
        (if (isPt) labelLatexPt else labelLatexEn).ifBlank { label(isPt) }
}

data class ProjectilePreset(
    val labelPt: String,
    val labelEn: String,
    val v0: String,
    val angleDeg: String,
    val h0: String = "0",
    val g: String = "9.81",
    val labelLatexPt: String = "",
    val labelLatexEn: String = ""
) {
    fun label(isPt: Boolean): String = if (isPt) labelPt else labelEn
    fun displayLabel(isPt: Boolean): String =
        (if (isPt) labelLatexPt else labelLatexEn).ifBlank { label(isPt) }
}

enum class UnitCategory(
    val labelPt: String,
    val labelEn: String,
    val units: List<String>
) {
    PRESSURE("Pressão", "Pressure", listOf("MPa", "psi", "bar", "kPa", "Pa", "GPa", "atm")),
    POWER("Potência", "Power", listOf("kW", "hp", "W", "MW")),
    FORCE("Força", "Force", listOf("kN", "N", "MN", "lbf", "kgf")),
    ENERGY("Energia / Torque", "Energy / Torque", listOf("J", "kJ", "MJ", "N*m", "Wh", "kWh", "cal")),
    SPEED("Velocidade", "Speed", listOf("km/h", "m/s", "mph", "knot")),
    LENGTH("Comprimento", "Length", listOf("m", "mm", "cm", "km", "in", "ft", "yd", "mi")),
    MASS("Massa", "Mass", listOf("kg", "g", "mg", "ton", "lb")),
    TEMP("Temperatura", "Temperature", listOf("C", "F", "K"));

    fun label(isPt: Boolean): String = if (isPt) labelPt else labelEn
}

data class UnitPreset(
    val labelPt: String,
    val labelEn: String,
    val expressionQuery: String,
    val category: UnitCategory? = null,
    val value: String = "",
    val fromUnit: String = "",
    val toUnit: String = "",
    val labelLatexPt: String = "",
    val labelLatexEn: String = ""
) {
    fun label(isPt: Boolean): String = if (isPt) labelPt else labelEn
    fun displayLabel(isPt: Boolean): String =
        (if (isPt) labelLatexPt else labelLatexEn).ifBlank { label(isPt) }
}

data class ExprPreset(
    val labelPt: String,
    val labelEn: String,
    val expr: String,
    val b: String = "",
    val c: String = "",
    val d: String = "",
    val labelLatexPt: String = "",
    val labelLatexEn: String = ""
) {
    fun label(isPt: Boolean): String = if (isPt) labelPt else labelEn
    fun displayLabel(isPt: Boolean): String =
        (if (isPt) labelLatexPt else labelLatexEn).ifBlank { label(isPt) }
}

// =============================================================================
// Deterministic Payload Builders (Shared by ViewModel & JVM Tests)
// =============================================================================

object ToolsPayloadBuilder {

    fun buildAnalyze(expr: String): SympyPayload =
        SympyPayload(kind = "analyze", a = expr.trim())

    fun buildSeries(
        mode: SeriesMode,
        expr: String,
        centerOrHalfPeriod: String,
        orderOrTerms: Int
    ): SympyPayload = when (mode) {
        SeriesMode.TAYLOR -> SympyPayload(
            kind = "taylor",
            a = expr.trim(),
            b = centerOrHalfPeriod.trim(),
            c = orderOrTerms.coerceIn(1, 12).toString()
        )
        SeriesMode.FOURIER -> SympyPayload(
            kind = "fourier",
            a = expr.trim(),
            b = centerOrHalfPeriod.trim(),
            c = orderOrTerms.coerceIn(1, 8).toString()
        )
    }

    fun buildTangentOrArea(
        mode: TangentAreaMode,
        fExpr: String,
        x0OrGExpr: String,
        xMin: String = "",
        xMax: String = "",
        autoIntersection: Boolean = false
    ): SympyPayload = when (mode) {
        TangentAreaMode.TANGENT -> SympyPayload(
            kind = "tangent",
            a = fExpr.trim(),
            b = x0OrGExpr.trim()
        )
        TangentAreaMode.AREA -> SympyPayload(
            kind = "area",
            a = fExpr.trim(),
            b = x0OrGExpr.trim(),
            c = if (autoIntersection) "" else xMin.trim(),
            d = if (autoIntersection) "" else xMax.trim()
        )
    }

    fun buildMultiSpecJsonArray(bounds: List<MultiBound>): JSONArray {
        val arr = JSONArray()
        for (b in bounds) {
            arr.put(
                JSONArray().apply {
                    put(b.variable.trim())
                    put(b.lo.trim())
                    put(b.hi.trim())
                }
            )
        }
        return arr
    }

    fun buildMultiIntegral(
        integrand: String,
        coord: MultiCoord,
        bounds: List<MultiBound>
    ): SympyPayload {
        val payloadJson = JSONObject()
            .put("coord", coord.wire)
            .put("spec", buildMultiSpecJsonArray(bounds))
            .toString()
        return SympyPayload(
            kind = "multi",
            a = integrand.trim(),
            b = payloadJson
        )
    }

    fun buildMultiSwap(
        integrand: String,
        bounds: List<MultiBound>
    ): SympyPayload = SympyPayload(
        kind = "swap",
        a = integrand.trim(),
        b = buildMultiSpecJsonArray(bounds).toString()
    )

    fun buildVectorCalc(
        op: VectorCalcOp,
        scalarExpr: String,
        fx: String,
        fy: String,
        fz: String,
        use3d: Boolean = true
    ): SympyPayload {
        val vars = if (use3d || op == VectorCalcOp.CURL) "x,y,z" else "x,y"
        return when (op) {
            VectorCalcOp.GRAD -> SympyPayload(
                kind = "grad",
                a = scalarExpr.trim(),
                b = vars
            )
            VectorCalcOp.LAP -> SympyPayload(
                kind = "vec",
                a = scalarExpr.trim(),
                b = "lap",
                c = vars
            )
            VectorCalcOp.DIV -> {
                val comps = if (use3d) {
                    "${fx.trim()}, ${fy.trim()}, ${fz.trim()}"
                } else {
                    "${fx.trim()}, ${fy.trim()}"
                }
                SympyPayload(
                    kind = "vec",
                    a = comps,
                    b = "div",
                    c = vars
                )
            }
            VectorCalcOp.CURL -> {
                val comps = "${fx.trim()}, ${fy.trim()}, ${fz.trim()}"
                SympyPayload(
                    kind = "vec",
                    a = comps,
                    b = "curl",
                    c = "x,y,z"
                )
            }
        }
    }

    fun buildVectors3d(
        op: Vector3dOp,
        ux: String,
        uy: String,
        uz: String,
        vx: String,
        vy: String,
        vz: String
    ): SympyPayload {
        val u1 = ux.trim()
        val u2 = uy.trim()
        val u3 = uz.trim()
        val v1 = vx.trim()
        val v2 = vy.trim()
        val v3 = vz.trim()

        return when (op) {
            Vector3dOp.DOT, Vector3dOp.CROSS -> SympyPayload(
                kind = "vecb",
                a = "$u1, $u2, $u3",
                b = op.wire,
                c = "$v1, $v2, $v3"
            )
            Vector3dOp.NORM -> SympyPayload(
                kind = "vecb",
                a = "$u1, $u2, $u3",
                b = "norm"
            )
            Vector3dOp.ANGLE, Vector3dOp.PROJ -> SympyPayload(
                kind = "matrix",
                a = "[[$u1],[$u2],[$u3]]",
                b = op.wire,
                c = "[[$v1],[$v2],[$v3]]"
            )
            Vector3dOp.UNIT -> SympyPayload(
                kind = "matrix",
                a = "[[$u1],[$u2],[$u3]]",
                b = "unit"
            )
        }
    }

    fun buildMatrix(
        grid: List<List<String>>,
        op: String,
        rhsVector: List<String> = emptyList()
    ): SympyPayload {
        val serializedA = grid.joinToString(prefix = "[", postfix = "]", separator = ",") { row ->
            row.joinToString(prefix = "[", postfix = "]", separator = ",") { cell ->
                cell.trim()
            }
        }
        val serializedB = if (op == "solve") {
            val rows = grid.size
            (0 until rows).joinToString(prefix = "[", postfix = "]", separator = ",") { r ->
                val cell = rhsVector.getOrNull(r)?.trim() ?: ""
                "[$cell]"
            }
        } else {
            ""
        }
        return SympyPayload(
            kind = "matrix",
            a = serializedA,
            b = op,
            c = serializedB
        )
    }

    fun serializeBeamSpec(spanL: String, loads: List<BeamLoad>): String {
        val parts = mutableListOf("L=${spanL.trim()}")
        for (ld in loads) {
            val mag = ld.magnitude.trim()
            val start = ld.posOrStart.trim()
            when (ld.kind) {
                BeamLoadKind.POINT -> parts.add("P=$mag@$start")
                BeamLoadKind.DISTRIBUTED -> {
                    val end = ld.endPos.trim()
                    parts.add("w=$mag@$start-$end")
                }
            }
        }
        return parts.joinToString("; ")
    }

    fun buildBeam(spanL: String, loads: List<BeamLoad>): SympyPayload =
        SympyPayload(kind = "beam", a = serializeBeamSpec(spanL, loads))

    fun serializeForcesSpec(rows: List<ForceRow>): String =
        rows.joinToString("; ") { row ->
            "${row.magnitude.trim()} ${row.angleDeg.trim()}"
        }

    fun buildForces(rows: List<ForceRow>): SympyPayload =
        SympyPayload(kind = "forces", a = serializeForcesSpec(rows))

    fun buildKinematics(
        mode: KinematicsMode,
        s: String,
        u: String,
        v: String,
        a: String,
        t: String,
        projV0: String,
        projAngle: String,
        projH0: String,
        projG: String
    ): SympyPayload = when (mode) {
        KinematicsMode.SUVAT -> {
            val pairs = buildList {
                if (s.isNotBlank()) add("s=${s.trim()}")
                if (u.isNotBlank()) add("u=${u.trim()}")
                if (v.isNotBlank()) add("v=${v.trim()}")
                if (a.isNotBlank()) add("a=${a.trim()}")
                if (t.isNotBlank()) add("t=${t.trim()}")
            }
            SympyPayload(kind = "suvat", a = pairs.joinToString("; "))
        }
        KinematicsMode.PROJECTILE -> {
            val spec = buildList {
                add("v0=${projV0.trim()}")
                add("angle=${projAngle.trim()}")
                add("h0=${projH0.trim()}")
                add("g=${projG.trim()}")
            }.joinToString("; ")
            SympyPayload(kind = "proj", a = spec)
        }
    }

    fun buildOdeOrTransform(op: String, expr: String): SympyPayload =
        SympyPayload(
            kind = op.trim().ifEmpty { "ode" },
            a = expr.trim()
        )

    fun buildComplex(expr: String): SympyPayload =
        SympyPayload(
            kind = "complex",
            a = expr.trim()
        )

    fun buildStats(dataset: String): SympyPayload =
        SympyPayload(
            kind = "stats",
            a = dataset.trim()
        )

    fun buildUnits(
        category: UnitCategory,
        value: String,
        fromUnit: String,
        toUnit: String,
        customExpression: String = ""
    ): SympyPayload {
        if (customExpression.isNotBlank()) {
            return SympyPayload(kind = "units", a = customExpression.trim())
        }
        val cleanVal = value.trim().replace(',', '.').ifEmpty { "0" }
        val from = fromUnit.trim().ifEmpty { category.units.first() }
        val to = toUnit.trim().ifEmpty { category.units.last() }
        return if (category == UnitCategory.TEMP) {
            SympyPayload(kind = "smart", a = "$cleanVal $from to $to")
        } else {
            SympyPayload(kind = "units", a = "$cleanVal $from to $to")
        }
    }

    fun buildPracticeGenerate(topic: String, level: Int): SympyPayload =
        SympyPayload(
            kind = "practice",
            a = "${topic.trim().ifEmpty { "diff" }}:${level.coerceIn(1, 3)}"
        )

    fun buildPracticeCheck(topic: String, problemExpr: String, userAnswer: String): SympyPayload =
        SympyPayload(
            kind = "check",
            a = topic.trim().ifEmpty { "diff" },
            b = problemExpr.trim(),
            c = userAnswer.trim()
        )

    fun buildPracticeHint(topic: String, problemExpr: String): SympyPayload =
        SympyPayload(
            kind = "practice_hint",
            a = topic.trim().ifEmpty { "diff" },
            b = problemExpr.trim()
        )

    fun buildPracticeReveal(topic: String, problemExpr: String): SympyPayload =
        SympyPayload(
            kind = "practice_reveal",
            a = topic.trim().ifEmpty { "diff" },
            b = problemExpr.trim()
        )

    fun buildPracticeSteps(topic: String, problemExpr: String): SympyPayload {
        val cleanExpr = problemExpr.trim()
        return when (topic.trim().lowercase()) {
            "int" -> SympyPayload(kind = "int", a = cleanExpr)
            "limit" -> {
                val fx = cleanExpr.substringBefore('@').trim()
                val at = cleanExpr.substringAfter('@', "0").trim().ifEmpty { "0" }
                SympyPayload(kind = "limit", a = fx, b = at)
            }
            "solve" -> {
                val eq = if (cleanExpr.contains('=')) cleanExpr else "$cleanExpr = 0"
                SympyPayload(kind = "solve", a = eq)
            }
            else -> SympyPayload(kind = "diff", a = cleanExpr, b = "1")
        }
    }
}

// =============================================================================
// Catalog Registry (4 Categories, 15 Tools, Presets & Accent-Free Search)
// =============================================================================

object ToolsCatalog {

    val allTools: List<ToolDescriptor> = listOf(
        // 1. Cálculo Avançado (4 tools)
        ToolDescriptor(
            id = ToolId.FUNC_ANALYZE,
            category = ToolCategory.CALCULUS_ADV,
            icon = Icons.Rounded.QueryStats,
            titlePt = "Estudo de Função",
            titleEn = "Function Analysis",
            subtitlePt = "Domínio, extremos, inflexão e assíntotas",
            subtitleEn = "Domain, extrema, inflection & asymptotes",
            keywords = listOf(
                "funcao", "dominio", "imagem", "extremos", "maximo", "minimo",
                "inflexao", "concavidade", "assintota", "analyze", "domain", "range", "asymptote"
            )
        ),
        ToolDescriptor(
            id = ToolId.TAYLOR_FOURIER,
            category = ToolCategory.CALCULUS_ADV,
            icon = Icons.Rounded.Waves,
            titlePt = "Taylor & Fourier",
            titleEn = "Taylor & Fourier",
            subtitlePt = "Séries polinomiais de Maclaurin/Taylor e Fourier",
            subtitleEn = "Taylor/Maclaurin & harmonic Fourier series",
            keywords = listOf(
                "taylor", "maclaurin", "fourier", "serie", "series", "harmonico", "polinomio", "expansao"
            )
        ),
        ToolDescriptor(
            id = ToolId.TANGENT_AREA,
            category = ToolCategory.CALCULUS_ADV,
            icon = Icons.Rounded.AreaChart,
            titlePt = "Tangente & Área",
            titleEn = "Tangent & Area",
            subtitlePt = "Reta tangente em x₀ e área entre curvas",
            subtitleEn = "Tangent line at x₀ & area between curves",
            keywords = listOf(
                "tangente", "reta", "inclinacao", "area", "curvas", "intersecao", "tangent", "slope"
            ),
            subtitleLatexPt = "Reta tangente em \$x_0\$ e área entre curvas",
            subtitleLatexEn = "Tangent line at \$x_0\$ & area between curves"
        ),
        ToolDescriptor(
            id = ToolId.MULTI_INTEGRAL,
            category = ToolCategory.CALCULUS_ADV,
            icon = Icons.Rounded.Layers,
            titlePt = "Integrais Múltiplas",
            titleEn = "Multiple Integrals",
            subtitlePt = "Duplas e triplas em cartesiana, polar, cil. e esf.",
            subtitleEn = "Double & triple in Cartesian, polar, cyl. & sph.",
            keywords = listOf(
                "integral", "multipla", "dupla", "tripla", "polar", "cilindrica",
                "esferica", "jacobiano", "fubini", "multiple", "double", "triple"
            )
        ),

        // 2. Cálculo Vetorial & Álgebra Linear (3 tools)
        ToolDescriptor(
            id = ToolId.VECTOR_CALC,
            category = ToolCategory.VECTOR_LINEAR,
            icon = Icons.Rounded.Explore,
            titlePt = "Grad, Div & Rot",
            titleEn = "Grad, Div & Curl",
            subtitlePt = "Gradiente ∇f, divergente, rotacional e laplaciano",
            subtitleEn = "Gradient ∇f, divergence, curl & Laplacian",
            keywords = listOf(
                "gradiente", "divergente", "rotacional", "laplaciano", "hessiana",
                "nabla", "campo vetorial", "gradient", "divergence", "curl", "laplacian"
            ),
            subtitleLatexPt = "Gradiente \$\\nabla f\$, divergente, rotacional e laplaciano",
            subtitleLatexEn = "Gradient \$\\nabla f\$, divergence, curl & Laplacian"
        ),
        ToolDescriptor(
            id = ToolId.VECTORS_3D,
            category = ToolCategory.VECTOR_LINEAR,
            icon = Icons.Rounded.NorthEast,
            titlePt = "Vetores 3D",
            titleEn = "3D Vectors",
            subtitlePt = "Escalar, vetorial, ângulo, projeção e norma",
            subtitleEn = "Dot, cross, angle, projection & norm",
            keywords = listOf(
                "vetor", "vetores", "3d", "produto escalar", "produto vetorial",
                "angulo", "projecao", "norma", "versor", "dot", "cross", "projection"
            )
        ),
        ToolDescriptor(
            id = ToolId.MATRIX,
            category = ToolCategory.VECTOR_LINEAR,
            icon = Icons.Rounded.GridOn,
            titlePt = "Matrizes & Sistemas",
            titleEn = "Matrices & Systems",
            subtitlePt = "Det, inversa, RREF, autovalores, LU/QR e Ax=b",
            subtitleEn = "Det, inverse, RREF, eigenvalues, LU/QR & Ax=b",
            keywords = listOf(
                "matriz", "matrizes", "determinante", "inversa", "rref", "gauss",
                "autovalores", "autovetores", "posto", "sistema linear", "lu", "qr", "matrix", "eigenvalues"
            ),
            subtitleLatexPt = "Det, inversa, RREF, autovalores, LU/QR e \$Ax=b\$",
            subtitleLatexEn = "Det, inverse, RREF, eigenvalues, LU/QR & \$Ax=b\$"
        ),

        // 3. Engenharia Mecânica & Física (4 tools)
        ToolDescriptor(
            id = ToolId.BEAM,
            category = ToolCategory.MECH_ENG,
            icon = Icons.Rounded.Architecture,
            titlePt = "Vigas Isostáticas",
            titleEn = "Simply Supported Beams",
            subtitlePt = "Reações de apoio RA, RB e momento fletor Mmáx",
            subtitleEn = "Support reactions RA, RB & max bending moment",
            keywords = listOf(
                "viga", "vigas", "isostatica", "reacoes", "apoio", "momento fletor",
                "carga", "distribuida", "resistencia dos materiais", "beam", "bending"
            ),
            subtitleLatexPt = "Reações \$R_A\$, \$R_B\$ e momento \$M_{\\mathrm{max}}\$",
            subtitleLatexEn = "Reactions \$R_A\$, \$R_B\$ & moment \$M_{\\mathrm{max}}\$"
        ),
        ToolDescriptor(
            id = ToolId.FORCES,
            category = ToolCategory.MECH_ENG,
            icon = Icons.Rounded.OpenWith,
            titlePt = "Resultante de Forças",
            titleEn = "Coplanar Forces",
            subtitlePt = "Soma vetorial de forças (F, θ°) e direção",
            subtitleEn = "Resultant magnitude R & angle θ° of forces",
            keywords = listOf(
                "forca", "forcas", "resultante", "estatica", "coplanares", "equilibrio",
                "tracao", "forces", "statics", "resultant"
            ),
            subtitleLatexPt = "Soma vetorial de forças (\$(F, \\theta^{\\circ})\$) e direção",
            subtitleLatexEn = "Resultant \$R\$ & angle \$\\theta^{\\circ}\$ of forces"
        ),
        ToolDescriptor(
            id = ToolId.KINEMATICS,
            category = ToolCategory.MECH_ENG,
            icon = Icons.Rounded.RocketLaunch,
            titlePt = "Cinemática & Projéteis",
            titleEn = "Kinematics & Projectiles",
            subtitlePt = "MRUV (SUVAT) e lançamento oblíquo de projéteis",
            subtitleEn = "SUVAT motion & projectile trajectory H, T, R",
            keywords = listOf(
                "cinematica", "mruv", "suvat", "projetil", "lancamento", "obliquo",
                "velocidade", "aceleracao", "alcance", "kinematics", "projectile"
            )
        ),
        ToolDescriptor(
            id = ToolId.ODE_TRANSFORMS,
            category = ToolCategory.MECH_ENG,
            icon = Icons.Rounded.Functions,
            titlePt = "EDOs & Transformadas",
            titleEn = "ODEs & Transforms",
            subtitlePt = "Equações diferenciais, Laplace, Fourier e Z",
            subtitleEn = "Differential equations, Laplace, Fourier & Z",
            keywords = listOf(
                "edo", "edos", "equacao diferencial", "pvi", "laplace", "fourier",
                "transformada z", "ode", "differential", "transform"
            )
        ),

        // 4. Complexos, Estatística & Geral (4 tools)
        ToolDescriptor(
            id = ToolId.COMPLEX_PHASOR,
            category = ToolCategory.COMPLEX_STATS,
            icon = Icons.Rounded.Hub,
            titlePt = "Complexos & Fasores",
            titleEn = "Complex & Phasors",
            subtitlePt = "Forma retangular a+bi, polar |z|∠θ e potências",
            subtitleEn = "Rectangular a+bi, polar |z|∠θ & powers",
            keywords = listOf(
                "complexo", "complexos", "fasor", "fasores", "polar", "retangular",
                "impedancia", "modulo", "conjugado", "moivre", "complex", "phasor"
            ),
            subtitleLatexPt = "Retangular \$a+bi\$, polar \$|z|\\angle\\theta\$ e potências",
            subtitleLatexEn = "Rectangular \$a+bi\$, polar \$|z|\\angle\\theta\$ & powers"
        ),
        ToolDescriptor(
            id = ToolId.STATS,
            category = ToolCategory.COMPLEX_STATS,
            icon = Icons.Rounded.BarChart,
            titlePt = "Estatística Descritiva",
            titleEn = "Descriptive Statistics",
            subtitlePt = "Média, mediana, moda, variância e desvio padrão",
            subtitleEn = "Mean, median, mode, variance & std deviation",
            keywords = listOf(
                "estatistica", "media", "mediana", "moda", "variancia", "desvio padrao",
                "amostra", "stats", "statistics", "mean", "variance"
            )
        ),
        ToolDescriptor(
            id = ToolId.UNITS,
            category = ToolCategory.COMPLEX_STATS,
            icon = Icons.Rounded.Straighten,
            titlePt = "Conversor Dimensional",
            titleEn = "Dimensional Converter",
            subtitlePt = "Pressão, potência, torque e análise dimensional SI",
            subtitleEn = "Pressure, power, torque & SI dimensional analysis",
            keywords = listOf(
                "unidades", "conversor", "dimensional", "mpa", "psi", "kw", "hp",
                "torque", "pressao", "potencia", "temperatura", "units", "converter"
            )
        ),
        ToolDescriptor(
            id = ToolId.PRACTICE,
            category = ToolCategory.COMPLEX_STATS,
            icon = Icons.Rounded.School,
            titlePt = "Treino Guiado",
            titleEn = "Guided Practice",
            subtitlePt = "Exercícios de derivadas, integrais, limites e equações",
            subtitleEn = "Generated calculus drills with symbolic verification",
            keywords = listOf(
                "treino", "pratica", "exercicios", "estudo", "quiz", "corrigir", "practice", "drill"
            )
        )
    )

    fun descriptor(id: ToolId): ToolDescriptor =
        allTools.first { it.id == id }

    fun normalizeQuery(text: String): String {
        val decomposed = Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    fun search(query: String, isPt: Boolean = true): List<ToolDescriptor> {
        val q = normalizeQuery(query)
        if (q.isEmpty()) return allTools
        val tokens = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return allTools.filter { tool ->
            val haystack = buildString {
                append(normalizeQuery(tool.titlePt)).append(' ')
                append(normalizeQuery(tool.titleEn)).append(' ')
                append(normalizeQuery(tool.subtitlePt)).append(' ')
                append(normalizeQuery(tool.subtitleEn)).append(' ')
                append(normalizeQuery(tool.category.title(isPt))).append(' ')
                tool.keywords.forEach { append(normalizeQuery(it)).append(' ') }
            }
            tokens.all { tk -> haystack.contains(tk) }
        }
    }

    fun groupedByCategory(query: String = "", isPt: Boolean = true): List<Pair<ToolCategory, List<ToolDescriptor>>> {
        val filtered = search(query, isPt)
        return ToolCategory.entries.mapNotNull { cat ->
            val tools = filtered.filter { it.category == cat }
            if (tools.isNotEmpty()) cat to tools else null
        }
    }

    // -------------------------------------------------------------------------
    // Presets Catalog for All 15 Tools
    // -------------------------------------------------------------------------

    val analyzePresets: List<ExprPreset> = listOf(
        ExprPreset("Cúbica x³−3x", "Cubic x³−3x", "x^3 - 3*x", labelLatexPt = "Cúbica \$x^{3}-3x\$", labelLatexEn = "Cubic \$x^{3}-3x\$"),
        ExprPreset("Racional", "Rational", "(x^2 - 1)/(x^2 - 4)"),
        ExprPreset("Gaussiana x·e^(−x²)", "Damped x·e^(−x²)", "x*e^(-x^2)", labelLatexPt = "Gaussiana \$x e^{-x^{2}}\$", labelLatexEn = "Damped \$x e^{-x^{2}}\$"),
        ExprPreset("Quártica x⁴−4x²", "Quartic x⁴−4x²", "x^4 - 4*x^2", labelLatexPt = "Quártica \$x^{4}-4x^{2}\$", labelLatexEn = "Quartic \$x^{4}-4x^{2}\$")
    )

    val taylorPresets: List<ExprPreset> = listOf(
        ExprPreset("sin(x) em 0", "sin(x) at 0", "sin(x)", b = "0", c = "5", labelLatexPt = "\$\\sin(x)\$ em \$0\$", labelLatexEn = "\$\\sin(x)\$ at \$0\$"),
        ExprPreset("e^x em 0", "e^x at 0", "e^x", b = "0", c = "5", labelLatexPt = "\$e^{x}\$ em \$0\$", labelLatexEn = "\$e^{x}\$ at \$0\$"),
        ExprPreset("cos(x) em 0", "cos(x) at 0", "cos(x)", b = "0", c = "6", labelLatexPt = "\$\\cos(x)\$ em \$0\$", labelLatexEn = "\$\\cos(x)\$ at \$0\$"),
        ExprPreset("ln(x) em 1", "ln(x) at 1", "ln(x)", b = "1", c = "4", labelLatexPt = "\$\\ln(x)\$ em \$1\$", labelLatexEn = "\$\\ln(x)\$ at \$1\$")
    )

    val fourierPresets: List<ExprPreset> = listOf(
        ExprPreset("Dente de serra (x)", "Sawtooth (x)", "x", b = "pi", c = "3", labelLatexPt = "Dente de serra (\$x\$)", labelLatexEn = "Sawtooth (\$x\$)"),
        ExprPreset("Parábola (x²)", "Parabola (x²)", "x^2", b = "pi", c = "3", labelLatexPt = "Parábola (\$x^{2}\$)", labelLatexEn = "Parabola (\$x^{2}\$)"),
        ExprPreset("Triangular |x|", "Triangular |x|", "abs(x)", b = "pi", c = "3", labelLatexPt = "Triangular \$|x|\$", labelLatexEn = "Triangular \$|x|\$")
    )

    val tangentPresets: List<ExprPreset> = listOf(
        ExprPreset("x²+1 em x=2", "x²+1 at x=2", "x^2 + 1", b = "2", labelLatexPt = "\$x^{2}+1\$ em \$x=2\$", labelLatexEn = "\$x^{2}+1\$ at \$x=2\$"),
        ExprPreset("sin(x) em π/4", "sin(x) at π/4", "sin(x)", b = "pi/4", labelLatexPt = "\$\\sin(x)\$ em \$\\pi/4\$", labelLatexEn = "\$\\sin(x)\$ at \$\\pi/4\$"),
        ExprPreset("e^x em x=0", "e^x at x=0", "e^x", b = "0", labelLatexPt = "\$e^{x}\$ em \$x=0\$", labelLatexEn = "\$e^{x}\$ at \$x=0\$")
    )

    val areaPresets: List<ExprPreset> = listOf(
        ExprPreset("x e x² [0, 1]", "x & x² [0, 1]", "x", b = "x^2", c = "0", d = "1", labelLatexPt = "\$x\$ e \$x^{2}\$ \$[0,1]\$", labelLatexEn = "\$x\$ & \$x^{2}\$ \$[0,1]\$"),
        ExprPreset("sin(x) e 0 [0, π]", "sin(x) & 0 [0, π]", "sin(x)", b = "0", c = "0", d = "pi", labelLatexPt = "\$\\sin(x)\$ e \$0\$ \$[0,\\pi]\$", labelLatexEn = "\$\\sin(x)\$ & \$0\$ \$[0,\\pi]\$"),
        ExprPreset("4−x² e 0 (auto)", "4−x² & 0 (auto)", "4 - x^2", b = "0", c = "", d = "", labelLatexPt = "\$4-x^{2}\$ e \$0\$ (auto)", labelLatexEn = "\$4-x^{2}\$ & \$0\$ (auto)")
    )

    val beamPresets: List<BeamPreset> = listOf(
        BeamPreset(
            labelPt = "Carga Central (PL/4)",
            labelEn = "Midspan Point Load",
            spanL = "6",
            loads = listOf(BeamLoad(BeamLoadKind.POINT, "12", "3")),
            labelLatexPt = "Central (\$PL/4\$)",
            labelLatexEn = "Midspan (\$PL/4\$)"
        ),
        BeamPreset(
            labelPt = "Distribuída Total (wL²/8)",
            labelEn = "Full UDL (wL²/8)",
            spanL = "6",
            loads = listOf(BeamLoad(BeamLoadKind.DISTRIBUTED, "4", "0", "6")),
            labelLatexPt = "Distribuída (\$wL^{2}/8\$)",
            labelLatexEn = "Full UDL (\$wL^{2}/8\$)"
        ),
        BeamPreset(
            labelPt = "Combinada P + w",
            labelEn = "Combined P + UDL",
            spanL = "6",
            loads = listOf(
                BeamLoad(BeamLoadKind.POINT, "10", "2"),
                BeamLoad(BeamLoadKind.DISTRIBUTED, "3", "3", "6")
            ),
            labelLatexPt = "Combinada \$P+w\$",
            labelLatexEn = "Combined \$P+w\$"
        )
    )

    val forcesPresets: List<ForcesPreset> = listOf(
        ForcesPreset(
            labelPt = "Duas Trações (30° e 120°)",
            labelEn = "Two Tensions (30° & 120°)",
            rows = listOf(ForceRow("100", "30"), ForceRow("80", "120")),
            labelLatexPt = "Duas Trações (\$30^{\\circ}\$ e \$120^{\\circ}\$)",
            labelLatexEn = "Two Tensions (\$30^{\\circ}\$ & \$120^{\\circ}\$)"
        ),
        ForcesPreset(
            labelPt = "Chapa de Ligação (3 Forças)",
            labelEn = "Gusset Plate (3 Forces)",
            rows = listOf(ForceRow("150", "0"), ForceRow("100", "60"), ForceRow("120", "135"))
        ),
        ForcesPreset(
            labelPt = "Içamento Simétrico",
            labelEn = "Symmetric Rigging",
            rows = listOf(ForceRow("200", "45"), ForceRow("200", "135"))
        )
    )

    val suvatPresets: List<SuvatPreset> = listOf(
        SuvatPreset(labelPt = "Queda Livre (3 s)", labelEn = "Free Fall (3 s)", u = "0", a = "9.81", t = "3"),
        SuvatPreset(
            labelPt = "Frenagem (25→0 m/s)",
            labelEn = "Braking (25→0 m/s)",
            u = "25", v = "0", a = "-5",
            labelLatexPt = "Frenagem (\$25\\to 0\\,\\mathrm{m/s}\$)",
            labelLatexEn = "Braking (\$25\\to 0\\,\\mathrm{m/s}\$)"
        ),
        SuvatPreset(labelPt = "Arrancada 100 m", labelEn = "100 m Sprint", s = "100", u = "0", t = "10")
    )

    val projectilePresets: List<ProjectilePreset> = listOf(
        ProjectilePreset(
            labelPt = "Alcance Máx (45°)",
            labelEn = "Max Range (45°)",
            v0 = "25", angleDeg = "45", h0 = "0", g = "9.81",
            labelLatexPt = "Alcance Máx (\$45^{\\circ}\$)",
            labelLatexEn = "Max Range (\$45^{\\circ}\$)"
        ),
        ProjectilePreset(
            labelPt = "Penhasco (h₀=15 m)",
            labelEn = "Cliff (h₀=15 m)",
            v0 = "20", angleDeg = "30", h0 = "15", g = "9.81",
            labelLatexPt = "Penhasco (\$h_0=15\\,\\mathrm{m}\$)",
            labelLatexEn = "Cliff (\$h_0=15\\,\\mathrm{m}\$)"
        ),
        ProjectilePreset(labelPt = "Gravidade Lunar", labelEn = "Lunar Gravity", v0 = "20", angleDeg = "45", h0 = "0", g = "1.62")
    )

    val complexPresets: List<ExprPreset> = listOf(
        ExprPreset("Divisão (3+4i)/(1−2i)", "Division (3+4i)/(1−2i)", "(3 + 4*i)/(1 - 2*i)", labelLatexPt = "\$\\frac{3+4i}{1-2i}\$", labelLatexEn = "\$\\frac{3+4i}{1-2i}\$"),
        ExprPreset("Fasor Polar 4∠30°", "Polar Phasor 4∠30°", "4*(cos(pi/6) + i*sin(pi/6))", labelLatexPt = "Polar \$4\\angle 30^{\\circ}\$", labelLatexEn = "Polar \$4\\angle 30^{\\circ}\$"),
        ExprPreset("Euler 10·e^(i·π/3)", "Euler 10·e^(i·π/3)", "10*exp(i*pi/3)", labelLatexPt = "Euler \$10 e^{i\\pi/3}\$", labelLatexEn = "Euler \$10 e^{i\\pi/3}\$"),
        ExprPreset("Moivre (1+i)⁶", "De Moivre (1+i)⁶", "(1 + i)^6", labelLatexPt = "Moivre \$(1+i)^{6}\$", labelLatexEn = "De Moivre \$(1+i)^{6}\$")
    )

    val statsPresets: List<ExprPreset> = listOf(
        ExprPreset("Ensaio de Tração (MPa)", "Tensile Test (MPa)", "245, 250, 248, 252, 250, 247, 253"),
        ExprPreset("Amostra Padrão", "Standard Sample", "12, 15, 18, 22, 22, 25, 30"),
        ExprPreset("Controle Dimensional (mm)", "Dimensional QC (mm)", "10.02, 9.98, 10.00, 10.01, 9.99, 10.00")
    )

    val unitPresets: List<UnitPreset> = listOf(
        UnitPreset(
            labelPt = "10 MPa → psi",
            labelEn = "10 MPa → psi",
            expressionQuery = "10 MPa to psi",
            category = UnitCategory.PRESSURE,
            value = "10",
            fromUnit = "MPa",
            toUnit = "psi",
            labelLatexPt = "\$10\\,\\mathrm{MPa} \\to \\mathrm{psi}\$",
            labelLatexEn = "\$10\\,\\mathrm{MPa} \\to \\mathrm{psi}\$"
        ),
        UnitPreset(
            labelPt = "50 kW → hp",
            labelEn = "50 kW → hp",
            expressionQuery = "50 kW to hp",
            category = UnitCategory.POWER,
            value = "50",
            fromUnit = "kW",
            toUnit = "hp",
            labelLatexPt = "\$50\\,\\mathrm{kW} \\to \\mathrm{hp}\$",
            labelLatexEn = "\$50\\,\\mathrm{kW} \\to \\mathrm{hp}\$"
        ),
        UnitPreset(
            labelPt = "5 kN · 3 m → N·m",
            labelEn = "5 kN · 3 m → N·m",
            expressionQuery = "5 kN * 3 m to N*m",
            labelLatexPt = "\$5\\,\\mathrm{kN}\\cdot 3\\,\\mathrm{m} \\to \\mathrm{N\\cdot m}\$",
            labelLatexEn = "\$5\\,\\mathrm{kN}\\cdot 3\\,\\mathrm{m} \\to \\mathrm{N\\cdot m}\$"
        ),
        UnitPreset(
            labelPt = "100 km/h → m/s",
            labelEn = "100 km/h → m/s",
            expressionQuery = "100 km/h to m/s",
            category = UnitCategory.SPEED,
            value = "100",
            fromUnit = "km/h",
            toUnit = "m/s",
            labelLatexPt = "\$100\\,\\mathrm{km/h} \\to \\mathrm{m/s}\$",
            labelLatexEn = "\$100\\,\\mathrm{km/h} \\to \\mathrm{m/s}\$"
        ),
        UnitPreset(
            labelPt = "100 °C → °F",
            labelEn = "100 °C → °F",
            expressionQuery = "100 C to F",
            category = UnitCategory.TEMP,
            value = "100",
            fromUnit = "C",
            toUnit = "F",
            labelLatexPt = "\$100\\,^{\\circ}\\mathrm{C} \\to ^{\\circ}\\mathrm{F}\$",
            labelLatexEn = "\$100\\,^{\\circ}\\mathrm{C} \\to ^{\\circ}\\mathrm{F}\$"
        )
    )

    fun defaultPayload(id: ToolId): SympyPayload = when (id) {
        ToolId.FUNC_ANALYZE -> ToolsPayloadBuilder.buildAnalyze("x^3 - 3*x")
        ToolId.TAYLOR_FOURIER -> ToolsPayloadBuilder.buildSeries(SeriesMode.TAYLOR, "sin(x)", "0", 5)
        ToolId.TANGENT_AREA -> ToolsPayloadBuilder.buildTangentOrArea(TangentAreaMode.TANGENT, "x^2 + 1", "2")
        ToolId.MULTI_INTEGRAL -> ToolsPayloadBuilder.buildMultiIntegral(
            integrand = "x*y",
            coord = MultiCoord.CART,
            bounds = listOf(MultiBound("y", "0", "x"), MultiBound("x", "0", "1"))
        )
        ToolId.VECTOR_CALC -> ToolsPayloadBuilder.buildVectorCalc(
            op = VectorCalcOp.GRAD,
            scalarExpr = "x^2*y + y*z^2",
            fx = "x^2*y",
            fy = "y^2*z",
            fz = "z^2*x",
            use3d = true
        )
        ToolId.VECTORS_3D -> ToolsPayloadBuilder.buildVectors3d(
            op = Vector3dOp.DOT,
            ux = "1", uy = "2", uz = "3",
            vx = "4", vy = "-1", vz = "2"
        )
        ToolId.MATRIX -> ToolsPayloadBuilder.buildMatrix(
            grid = listOf(listOf("1", "2"), listOf("3", "4")),
            op = "det"
        )
        ToolId.BEAM -> ToolsPayloadBuilder.buildBeam(
            spanL = beamPresets[2].spanL,
            loads = beamPresets[2].loads
        )
        ToolId.FORCES -> ToolsPayloadBuilder.buildForces(forcesPresets[0].rows)
        ToolId.KINEMATICS -> ToolsPayloadBuilder.buildKinematics(
            mode = KinematicsMode.SUVAT,
            s = "", u = "0", v = "", a = "9.81", t = "3",
            projV0 = "25", projAngle = "45", projH0 = "0", projG = "9.81"
        )
        ToolId.ODE_TRANSFORMS -> ToolsPayloadBuilder.buildOdeOrTransform("ode", "y' + 2*y = e^(-x)")
        ToolId.COMPLEX_PHASOR -> ToolsPayloadBuilder.buildComplex("(3 + 4*i)/(1 - 2*i)")
        ToolId.STATS -> ToolsPayloadBuilder.buildStats("12, 15, 18, 22, 22, 25, 30")
        ToolId.UNITS -> ToolsPayloadBuilder.buildUnits(
            category = UnitCategory.PRESSURE,
            value = "10",
            fromUnit = "MPa",
            toUnit = "psi"
        )
        ToolId.PRACTICE -> ToolsPayloadBuilder.buildPracticeGenerate("diff", 2)
    }
}

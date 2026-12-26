package com.ahmed.calculus.core.history

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ahmed.calculus.core.text.SearchNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

private val Context.historyDataStore: DataStore<Preferences> by preferencesDataStore(name = "history_prefs")

data class HistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val expression: String,
    val latex: String = "",
    val result: String,
    val resultLatex: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val graphableExpr: String? = null
)

enum class FormulaCategory(val labelPt: String, val labelEn: String) {
    CALCULUS("Cálculo", "Calculus"),
    ALGEBRA("Álgebra", "Algebra"),
    ODE("EDOs", "ODEs"),
    TRIG("Trigonometria", "Trigonometry"),
    TRANSFORMS("Transformadas", "Transforms"),
    LINEAR_ALGEBRA("Álgebra Linear", "Linear Algebra")
}

data class FormulaItem(
    val id: String,
    val category: FormulaCategory,
    val titlePt: String,
    val titleEn: String,
    val expression: String,
    val latex: String,
    val descriptionPt: String = "",
    val descriptionEn: String = "",
    val graphableExpr: String? = null
)

class HistoryRepository(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.historyDataStore)

    private object Keys {
        val HISTORY_JSON = stringPreferencesKey("history_items_json")
    }

    val history: Flow<List<HistoryItem>> = dataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { prefs ->
            decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty())
        }
        .flowOn(Dispatchers.Default)

    val favorites: Flow<List<HistoryItem>> = history.map { list ->
        list.filter { it.isFavorite }
    }

    suspend fun addEntry(
        expression: String,
        latex: String,
        result: String,
        resultLatex: String = "",
        graphableExpr: String? = null
    ) {
        if (expression.isBlank() || result.isBlank()) return
        dataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty()).toMutableList()
            val existingFav = current.firstOrNull {
                it.expression == expression && it.result == result
            }?.isFavorite ?: false
            current.removeAll { it.expression == expression && it.result == result }
            current.add(
                0,
                HistoryItem(
                    expression = expression,
                    latex = latex,
                    result = result,
                    resultLatex = resultLatex,
                    timestampMs = System.currentTimeMillis(),
                    isFavorite = existingFav,
                    graphableExpr = graphableExpr
                )
            )
            val trimmed = trimHistory(current, MAX_HISTORY_ITEMS)
            prefs[Keys.HISTORY_JSON] = encodeHistory(trimmed)
        }
    }

    internal fun trimHistory(items: List<HistoryItem>, maxItems: Int = MAX_HISTORY_ITEMS): List<HistoryItem> {
        if (items.size <= maxItems) return items
        val mutable = items.toMutableList()
        var excess = mutable.size - maxItems
        var idx = mutable.lastIndex
        while (excess > 0 && idx >= 0) {
            if (!mutable[idx].isFavorite) {
                mutable.removeAt(idx)
                excess--
            }
            idx--
        }
        while (excess > 0 && mutable.isNotEmpty()) {
            mutable.removeAt(mutable.lastIndex)
            excess--
        }
        return mutable
    }

    suspend fun toggleFavorite(id: String) {
        dataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty()).map { item ->
                if (item.id == id) item.copy(isFavorite = !item.isFavorite) else item
            }
            prefs[Keys.HISTORY_JSON] = encodeHistory(current)
        }
    }

    suspend fun deleteEntry(id: String) {
        dataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty()).filterNot { it.id == id }
            prefs[Keys.HISTORY_JSON] = encodeHistory(current)
        }
    }

    suspend fun clearHistory(keepFavorites: Boolean = true) {
        dataStore.edit { prefs ->
            if (keepFavorites) {
                val favs = decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty()).filter { it.isFavorite }
                prefs[Keys.HISTORY_JSON] = encodeHistory(favs)
            } else {
                prefs[Keys.HISTORY_JSON] = "[]"
            }
        }
    }

    suspend fun restoreEntry(item: HistoryItem, index: Int = 0) {
        dataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.HISTORY_JSON].orEmpty()).toMutableList()
            current.removeAll { it.id == item.id }
            val targetIndex = index.coerceIn(0, current.size)
            current.add(targetIndex, item)
            val trimmed = trimHistory(current, MAX_HISTORY_ITEMS)
            prefs[Keys.HISTORY_JSON] = encodeHistory(trimmed)
        }
    }

    suspend fun restoreHistory(snapshot: List<HistoryItem>) {
        dataStore.edit { prefs ->
            val deduplicated = snapshot.distinctBy { it.id }
            val trimmed = trimHistory(deduplicated, MAX_HISTORY_ITEMS)
            prefs[Keys.HISTORY_JSON] = encodeHistory(trimmed)
        }
    }

    fun searchHistory(items: List<HistoryItem>, query: String): List<HistoryItem> {
        val tokens = SearchNormalizer.tokenize(query)
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            SearchNormalizer.matchesAllTokens(tokens, item.expression, item.result)
        }
    }

    fun searchFormulas(query: String, category: FormulaCategory? = null): List<FormulaItem> {
        val tokens = SearchNormalizer.tokenize(query)
        return builtInFormulas.filter { f ->
            (category == null || f.category == category) &&
                SearchNormalizer.matchesAllTokens(
                    tokens,
                    f.titlePt,
                    f.titleEn,
                    f.expression,
                    f.descriptionPt,
                    f.descriptionEn,
                    f.category.labelPt,
                    f.category.labelEn
                )
        }
    }

    private fun encodeHistory(items: List<HistoryItem>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("expression", item.expression)
                put("latex", item.latex)
                put("result", item.result)
                put("resultLatex", item.resultLatex)
                put("timestampMs", item.timestampMs)
                put("isFavorite", item.isFavorite)
                if (item.graphableExpr != null) put("graphableExpr", item.graphableExpr)
            })
        }
        return arr.toString()
    }

    private fun decodeHistory(raw: String): List<HistoryItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        HistoryItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            expression = obj.optString("expression", ""),
                            latex = obj.optString("latex", ""),
                            result = obj.optString("result", ""),
                            resultLatex = obj.optString("resultLatex", ""),
                            timestampMs = obj.optLong("timestampMs", 0L),
                            isFavorite = obj.optBoolean("isFavorite", false),
                            graphableExpr = if (obj.has("graphableExpr") && !obj.isNull("graphableExpr")) {
                                obj.optString("graphableExpr")
                            } else {
                                null
                            }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_HISTORY_ITEMS = 120

        val builtInFormulas: List<FormulaItem> = listOf(
            FormulaItem(
                id = "calc_power_deriv",
                category = FormulaCategory.CALCULUS,
                titlePt = "Derivada da Potência",
                titleEn = "Power Rule",
                expression = "d/dx (x^n)",
                latex = "\\frac{d}{dx}\\left(x^n\\right) = n x^{n-1}",
                descriptionPt = "Derivada fundamental para potências de x.",
                descriptionEn = "Fundamental derivative for powers of x."
            ),
            FormulaItem(
                id = "calc_prod_rule",
                category = FormulaCategory.CALCULUS,
                titlePt = "Regra do Produto",
                titleEn = "Product Rule",
                expression = "d/dx (x^3*sin(x))",
                latex = "(fg)' = f'g + fg'",
                descriptionPt = "Exemplo clássico com x³·sin(x).",
                descriptionEn = "Classic product rule example with x³·sin(x).",
                graphableExpr = "x^3*sin(x)"
            ),
            FormulaItem(
                id = "calc_quot_rule",
                category = FormulaCategory.CALCULUS,
                titlePt = "Regra do Quociente",
                titleEn = "Quotient Rule",
                expression = "d/dx ((x^2+1)/(x-1))",
                latex = "\\left(\\frac{f}{g}\\right)' = \\frac{f'g - fg'}{g^2}",
                descriptionPt = "Derivada de fração racional.",
                descriptionEn = "Derivative of a rational fraction.",
                graphableExpr = "(x^2+1)/(x-1)"
            ),
            FormulaItem(
                id = "calc_ibp",
                category = FormulaCategory.CALCULUS,
                titlePt = "Integração por Partes",
                titleEn = "Integration by Parts",
                expression = "integral x*e^x dx",
                latex = "\\int u\\,dv = uv - \\int v\\,du",
                descriptionPt = "Exemplo clássico: ∫ x·eˣ dx.",
                descriptionEn = "Classic example: ∫ x·eˣ dx.",
                graphableExpr = "x*e^x"
            ),
            FormulaItem(
                id = "calc_def_int",
                category = FormulaCategory.CALCULUS,
                titlePt = "Integral Definida (Seno)",
                titleEn = "Definite Integral (Sine)",
                expression = "integral from 0 to pi of sin(x) dx",
                latex = "\\int_{0}^{\\pi} \\sin(x)\\,dx = 2",
                descriptionPt = "Área sob um arco de sin(x).",
                descriptionEn = "Area under one arch of sin(x).",
                graphableExpr = "sin(x)"
            ),
            FormulaItem(
                id = "calc_std_limit",
                category = FormulaCategory.CALCULUS,
                titlePt = "Limite Trigonométrico Fundamental",
                titleEn = "Standard Trig Limit",
                expression = "lim x->0 sin(x)/x",
                latex = "\\lim_{x \\to 0} \\frac{\\sin(x)}{x} = 1",
                descriptionPt = "Indeterminação 0/0 clássica.",
                descriptionEn = "Classic 0/0 indeterminate form.",
                graphableExpr = "sin(x)/x"
            ),
            FormulaItem(
                id = "calc_euler_limit",
                category = FormulaCategory.CALCULUS,
                titlePt = "Limite Exponencial Fundamental",
                titleEn = "Euler Limit",
                expression = "lim x->oo (1+1/x)^x",
                latex = "\\lim_{x \\to \\infty} \\left(1 + \\frac{1}{x}\\right)^x = e",
                descriptionPt = "Definição clássica do número de Euler.",
                descriptionEn = "Classic limit definition of e.",
                graphableExpr = "(1+1/x)^x"
            ),
            FormulaItem(
                id = "calc_p_series",
                category = FormulaCategory.CALCULUS,
                titlePt = "Série p (Problema da Basileia)",
                titleEn = "Basel p-Series",
                expression = "sum n from 1 to oo of 1/n^2",
                latex = "\\sum_{n=1}^{\\infty} \\frac{1}{n^2} = \\frac{\\pi^2}{6}",
                descriptionPt = "Convergência para p = 2 > 1.",
                descriptionEn = "Converges since p = 2 > 1."
            ),
            FormulaItem(
                id = "alg_quadratic",
                category = FormulaCategory.ALGEBRA,
                titlePt = "Fórmula de Bhaskara (Quadrática)",
                titleEn = "Quadratic Formula",
                expression = "x^2-5*x+6=0",
                latex = "x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}",
                descriptionPt = "Resolve equações do 2º grau.",
                descriptionEn = "Solves second-degree polynomial equations.",
                graphableExpr = "x^2-5*x+6"
            ),
            FormulaItem(
                id = "alg_diff_squares",
                category = FormulaCategory.ALGEBRA,
                titlePt = "Diferença de Quadrados",
                titleEn = "Difference of Squares",
                expression = "factor x^2-9",
                latex = "a^2 - b^2 = (a - b)(a + b)",
                descriptionPt = "Fatoração imediata de binômios quadráticos.",
                descriptionEn = "Immediate factoring of quadratic binomials.",
                graphableExpr = "x^2-9"
            ),
            FormulaItem(
                id = "alg_binomial",
                category = FormulaCategory.ALGEBRA,
                titlePt = "Teorema Binomial",
                titleEn = "Binomial Expansion",
                expression = "expand (x+1)^4",
                latex = "(a+b)^n = \\sum_{k=0}^{n} \\binom{n}{k} a^{n-k} b^k",
                descriptionPt = "Expansão de potências de binômios.",
                descriptionEn = "Expansion of binomial powers.",
                graphableExpr = "(x+1)^4"
            ),
            FormulaItem(
                id = "trig_pythagorean",
                category = FormulaCategory.TRIG,
                titlePt = "Identidade Fundamental",
                titleEn = "Pythagorean Identity",
                expression = "sin(x)^2+cos(x)^2",
                latex = "\\sin^2(x) + \\cos^2(x) = 1",
                descriptionPt = "Identidade trigonométrica básica.",
                descriptionEn = "Fundamental trigonometric identity.",
                graphableExpr = "sin(x)^2+cos(x)^2"
            ),
            FormulaItem(
                id = "trig_double_angle",
                category = FormulaCategory.TRIG,
                titlePt = "Seno do Arco Duplo",
                titleEn = "Double Angle Sine",
                expression = "sin(2*x)",
                latex = "\\sin(2x) = 2\\sin(x)\\cos(x)",
                descriptionPt = "Relação para ângulo dobrado.",
                descriptionEn = "Double-angle identity.",
                graphableExpr = "sin(2*x)"
            ),
            FormulaItem(
                id = "ode_first_linear",
                category = FormulaCategory.ODE,
                titlePt = "EDO Linear de 1ª Ordem",
                titleEn = "First-Order Linear ODE",
                expression = "y'+2*y=e^(-x)",
                latex = "y' + P(x)y = Q(x)",
                descriptionPt = "Resolvida com fator integrante μ(x) = e^(∫P dx).",
                descriptionEn = "Solved via integrating factor μ(x) = e^(∫P dx)."
            ),
            FormulaItem(
                id = "ode_harmonic",
                category = FormulaCategory.ODE,
                titlePt = "Oscilador Harmônico",
                titleEn = "Harmonic Oscillator",
                expression = "y''+4*y=0",
                latex = "y'' + \\omega^2 y = 0",
                descriptionPt = "EDO de 2ª ordem com coeficientes constantes.",
                descriptionEn = "Second-order ODE with constant coefficients."
            ),
            FormulaItem(
                id = "trans_laplace_exp",
                category = FormulaCategory.TRANSFORMS,
                titlePt = "Laplace de Exponencial",
                titleEn = "Laplace of Exponential",
                expression = "laplace e^(3*t)",
                latex = "\\mathcal{L}\\{e^{at}\\} = \\frac{1}{s - a}",
                descriptionPt = "Transformada direta para sistemas lineares.",
                descriptionEn = "Direct transform for linear systems."
            ),
            FormulaItem(
                id = "trans_laplace_sin",
                category = FormulaCategory.TRANSFORMS,
                titlePt = "Laplace de Seno",
                titleEn = "Laplace of Sine",
                expression = "laplace sin(2*t)",
                latex = "\\mathcal{L}\\{\\sin(\\omega t)\\} = \\frac{\\omega}{s^2 + \\omega^2}",
                descriptionPt = "Resposta oscilatória no domínio s.",
                descriptionEn = "Oscillatory response in the s-domain."
            ),
            FormulaItem(
                id = "la_det_2x2",
                category = FormulaCategory.LINEAR_ALGEBRA,
                titlePt = "Determinante 2×2",
                titleEn = "2×2 Determinant",
                expression = "det [[2,1],[3,4]]",
                latex = "\\det\\begin{pmatrix}a&b\\\\c&d\\end{pmatrix} = ad - bc",
                descriptionPt = "Determinante básico de matriz quadrada 2×2.",
                descriptionEn = "Basic determinant of a 2×2 square matrix."
            ),
            FormulaItem(
                id = "la_eig_2x2",
                category = FormulaCategory.LINEAR_ALGEBRA,
                titlePt = "Autovalores e Polinômio Característico",
                titleEn = "Eigenvalues & Characteristic Polynomial",
                expression = "[[2,1],[1,2]]",
                latex = "\\det(A - \\lambda I) = 0",
                descriptionPt = "Cálculo de autovalores e autovetores.",
                descriptionEn = "Eigenvalues and eigenvectors calculation."
            )
        )
    }
}

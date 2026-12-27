package com.ahmed.calculus.ui.screens.guide

import com.ahmed.calculus.core.handoff.CalculatorHandoffPayload
import com.ahmed.calculus.core.handoff.HandoffSanitizer
import com.ahmed.calculus.core.settings.AppLanguage
import com.ahmed.calculus.core.text.SearchNormalizer

enum class GuideCategory {
    ALGEBRA,
    TRIG,
    CALCULUS,
    CONTROLS
}

data class GuideExample(
    val titlePt: String,
    val titleEn: String,
    val expression: String,
    val latex: String,
    val notePt: String? = null,
    val noteEn: String? = null
) {
    fun title(lang: AppLanguage): String = if (lang == AppLanguage.PT_BR) titlePt else titleEn
    fun note(lang: AppLanguage): String? = if (lang == AppLanguage.PT_BR) notePt else noteEn
}

data class GuideEntry(
    val id: String,
    val category: GuideCategory,
    val keyLabel: String,
    val keyLatex: String? = null,
    val titlePt: String,
    val titleEn: String,
    val summaryPt: String,
    val summaryEn: String,
    val longPressVariants: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val examples: List<GuideExample> = emptyList()
) {
    fun title(lang: AppLanguage): String = if (lang == AppLanguage.PT_BR) titlePt else titleEn
    fun summary(lang: AppLanguage): String = if (lang == AppLanguage.PT_BR) summaryPt else summaryEn
}

object GuideCatalog {

    val entries: List<GuideEntry> = listOf(
        // ── Álgebra ───────────────────────────────────────────────────────────
        GuideEntry(
            id = "alg_x",
            category = GuideCategory.ALGEBRA,
            keyLabel = "x",
            keyLatex = "x",
            titlePt = "Variável principal",
            titleEn = "Primary variable",
            summaryPt = "Insere a variável x em expressões, equações e derivadas. Segure a tecla para escolher y, z, t ou θ.",
            summaryEn = "Inserts variable x in expressions, equations, and derivatives. Long-press to pick y, z, t, or θ.",
            longPressVariants = listOf("y", "z", "t", "θ"),
            keywords = listOf("variavel", "variable", "incognita", "theta", "z"),
            examples = listOf(
                GuideExample(
                    titlePt = "Resolver equação quadrática",
                    titleEn = "Solve a quadratic equation",
                    expression = "x^2 - 5*x + 6 = 0",
                    latex = "x^{2} - 5x + 6 = 0"
                )
            )
        ),
        GuideEntry(
            id = "alg_frac",
            category = GuideCategory.ALGEBRA,
            keyLabel = "a/b",
            keyLatex = "\\frac{a}{b}",
            titlePt = "Fração",
            titleEn = "Fraction",
            summaryPt = "Cria um numerador e um denominador estruturados. Use > para avançar do numerador para o denominador e sair da fração.",
            summaryEn = "Creates a structured numerator and denominator. Use > to move between numerator, denominator, and exit.",
            keywords = listOf("fracao", "fraction", "divisao", "razao", "a/b"),
            examples = listOf(
                GuideExample(
                    titlePt = "Soma exata de frações",
                    titleEn = "Exact fraction addition",
                    expression = "3/4 + 1/8",
                    latex = "\\frac{3}{4} + \\frac{1}{8}"
                )
            )
        ),
        GuideEntry(
            id = "alg_x2",
            category = GuideCategory.ALGEBRA,
            keyLabel = "x²",
            keyLatex = "x^{2}",
            titlePt = "Ao quadrado",
            titleEn = "Square",
            summaryPt = "Eleva o termo anterior à potência 2 sem precisar digitar o expoente manualmente.",
            summaryEn = "Raises the preceding term to the power of 2 without typing the exponent manually.",
            keywords = listOf("quadrado", "square", "potencia", "expoente"),
            examples = listOf(
                GuideExample(
                    titlePt = "Binômio ao quadrado",
                    titleEn = "Square of a binomial",
                    expression = "(x + 3)^2",
                    latex = "(x + 3)^{2}"
                )
            )
        ),
        GuideEntry(
            id = "alg_xy",
            category = GuideCategory.ALGEBRA,
            keyLabel = "xʸ",
            keyLatex = "x^{y}",
            titlePt = "Potência e exponenciais",
            titleEn = "Power and exponentials",
            summaryPt = "Abre um slot de expoente para qualquer expressão. Segure a tecla para atalhos rápidos: x³, eˣ e 10ˣ.",
            summaryEn = "Opens an exponent slot for any expression. Long-press for quick shortcuts: x³, eˣ, and 10ˣ.",
            longPressVariants = listOf("x³", "eˣ", "10ˣ"),
            keywords = listOf("potencia", "power", "expoente", "cubo", "exponencial", "e^x", "10^x"),
            examples = listOf(
                GuideExample(
                    titlePt = "Exponencial natural",
                    titleEn = "Natural exponential",
                    expression = "e^(2*x)",
                    latex = "e^{2x}"
                )
            )
        ),
        GuideEntry(
            id = "alg_sqrt",
            category = GuideCategory.ALGEBRA,
            keyLabel = "√",
            keyLatex = "\\sqrt{\\square}",
            titlePt = "Raiz quadrada",
            titleEn = "Square root",
            summaryPt = "Insere o radical quadrado com slot interno. Segure a tecla para inserir raiz cúbica (∛). Para índice livre, use ⁿ√ na aba Cálculo.",
            summaryEn = "Inserts a square root with an inner slot. Long-press for cube root (∛). For an arbitrary index, use ⁿ√ in Calculus.",
            longPressVariants = listOf("∛"),
            keywords = listOf("raiz", "root", "sqrt", "cubica", "radical"),
            examples = listOf(
                GuideExample(
                    titlePt = "Simplificação de raiz",
                    titleEn = "Radical simplification",
                    expression = "sqrt(72)",
                    latex = "\\sqrt{72}"
                )
            )
        ),
        GuideEntry(
            id = "alg_lparen",
            category = GuideCategory.ALGEBRA,
            keyLabel = "(",
            titlePt = "Abre parênteses",
            titleEn = "Open parenthesis",
            summaryPt = "Abre manualmente um grupo para controlar a ordem de operações ou argumentos de funções.",
            summaryEn = "Manually opens a grouping parenthesis for operator precedence or function arguments.",
            keywords = listOf("parenteses", "parenthesis", "grupo", "ordem")
        ),
        GuideEntry(
            id = "alg_rparen",
            category = GuideCategory.ALGEBRA,
            keyLabel = ")",
            titlePt = "Fecha parênteses",
            titleEn = "Close parenthesis",
            summaryPt = "Fecha manualmente um parêntese aberto.",
            summaryEn = "Manually closes an open parenthesis.",
            keywords = listOf("parenteses", "parenthesis", "fechar")
        ),
        GuideEntry(
            id = "alg_pi",
            category = GuideCategory.ALGEBRA,
            keyLabel = "π",
            keyLatex = "\\pi",
            titlePt = "Constante pi (π)",
            titleEn = "Constant pi (π)",
            summaryPt = "Insere o valor simbólico exato de π (≈ 3,14159) para cálculos trigonométricos e integrais.",
            summaryEn = "Inserts the exact symbolic constant π (≈ 3.14159) for trigonometry and integrals.",
            keywords = listOf("pi", "constante", "radianos", "angulo"),
            examples = listOf(
                GuideExample(
                    titlePt = "Seno exato em radianos",
                    titleEn = "Exact sine in radians",
                    expression = "sin(pi/4)",
                    latex = "\\sin\\left(\\frac{\\pi}{4}\\right)"
                )
            )
        ),
        GuideEntry(
            id = "alg_e",
            category = GuideCategory.ALGEBRA,
            keyLabel = "e",
            keyLatex = "e",
            titlePt = "Número de Euler (e)",
            titleEn = "Euler's number (e)",
            summaryPt = "Insere a base dos logaritmos naturais (≈ 2,71828) com precisão simbólica.",
            summaryEn = "Inserts the base of the natural logarithm (≈ 2.71828) with symbolic precision.",
            keywords = listOf("euler", "constante", "ln", "exp"),
            examples = listOf(
                GuideExample(
                    titlePt = "Logaritmo natural de e²",
                    titleEn = "Natural log of e²",
                    expression = "ln(e^2)",
                    latex = "\\ln(e^{2})"
                )
            )
        ),
        GuideEntry(
            id = "alg_ans",
            category = GuideCategory.ALGEBRA,
            keyLabel = "Ans",
            titlePt = "Resposta anterior",
            titleEn = "Previous answer",
            summaryPt = "Reutiliza o resultado da última conta avaliada sem precisar redigitar.",
            summaryEn = "Reuses the result of the last evaluated expression without retyping.",
            keywords = listOf("ans", "anterior", "resposta", "memoria", "history")
        ),

        // ── Trig ──────────────────────────────────────────────────────────────
        GuideEntry(
            id = "trig_inv",
            category = GuideCategory.TRIG,
            keyLabel = "INV",
            titlePt = "Modo inverso (INV)",
            titleEn = "Inverse mode (INV)",
            summaryPt = "Alterna sin/cos/tan para as funções inversas sin⁻¹ (arcsin), cos⁻¹ (arccos) e tan⁻¹ (arctan). Combina com HYP para hiperbólicas inversas.",
            summaryEn = "Switches sin/cos/tan to inverse functions sin⁻¹ (arcsin), cos⁻¹ (arccos), and tan⁻¹ (arctan). Combines with HYP for inverse hyperbolic.",
            keywords = listOf("inv", "inversa", "arcsin", "arccos", "arctan", "asin", "acos", "atan")
        ),
        GuideEntry(
            id = "trig_hyp",
            category = GuideCategory.TRIG,
            keyLabel = "HYP",
            titlePt = "Modo hiperbólico (HYP)",
            titleEn = "Hyperbolic mode (HYP)",
            summaryPt = "Alterna sin/cos/tan para sinh, cosh e tanh. Junto com INV ativa sinh⁻¹, cosh⁻¹ e tanh⁻¹.",
            summaryEn = "Switches sin/cos/tan to sinh, cosh, and tanh. Together with INV activates sinh⁻¹, cosh⁻¹, and tanh⁻¹.",
            keywords = listOf("hyp", "hiperbolica", "sinh", "cosh", "tanh")
        ),
        GuideEntry(
            id = "trig_sin",
            category = GuideCategory.TRIG,
            keyLabel = "sin",
            keyLatex = "\\sin",
            titlePt = "Seno (e variantes)",
            titleEn = "Sine (and variants)",
            summaryPt = "Calcula o seno conforme a unidade angular ativa (DEG/RAD/GRAD). Use INV/HYP para sin⁻¹, sinh e sinh⁻¹.",
            summaryEn = "Computes sine using the active angle unit (DEG/RAD/GRAD). Use INV/HYP for sin⁻¹, sinh, and sinh⁻¹.",
            longPressVariants = listOf("sin⁻¹", "sinh", "sinh⁻¹"),
            keywords = listOf("seno", "sin", "trig", "arcsin", "sinh")
        ),
        GuideEntry(
            id = "trig_cos",
            category = GuideCategory.TRIG,
            keyLabel = "cos",
            keyLatex = "\\cos",
            titlePt = "Cosseno (e variantes)",
            titleEn = "Cosine (and variants)",
            summaryPt = "Calcula o cosseno conforme a unidade angular ativa (DEG/RAD/GRAD). Use INV/HYP para cos⁻¹, cosh e cosh⁻¹.",
            summaryEn = "Computes cosine using the active angle unit (DEG/RAD/GRAD). Use INV/HYP for cos⁻¹, cosh, and cosh⁻¹.",
            longPressVariants = listOf("cos⁻¹", "cosh", "cosh⁻¹"),
            keywords = listOf("cosseno", "cos", "trig", "arccos", "cosh"),
            examples = listOf(
                GuideExample(
                    titlePt = "Identidade trigonométrica",
                    titleEn = "Trigonometric identity",
                    expression = "sin(x)^2 + cos(x)^2",
                    latex = "\\sin^{2}(x) + \\cos^{2}(x)"
                )
            )
        ),
        GuideEntry(
            id = "trig_tan",
            category = GuideCategory.TRIG,
            keyLabel = "tan",
            keyLatex = "\\tan",
            titlePt = "Tangente (e variantes)",
            titleEn = "Tangent (and variants)",
            summaryPt = "Calcula a tangente conforme a unidade angular ativa. Use INV/HYP para tan⁻¹, tanh e tanh⁻¹.",
            summaryEn = "Computes tangent using the active angle unit. Use INV/HYP for tan⁻¹, tanh, and tanh⁻¹.",
            longPressVariants = listOf("tan⁻¹", "tanh", "tanh⁻¹"),
            keywords = listOf("tangente", "tan", "trig", "arctan", "tanh")
        ),
        GuideEntry(
            id = "trig_ln",
            category = GuideCategory.TRIG,
            keyLabel = "ln",
            keyLatex = "\\ln",
            titlePt = "Logaritmo natural",
            titleEn = "Natural logarithm",
            summaryPt = "Logaritmo na base e. Ideal para simplificações simbólicas, derivadas e integrais de 1/x.",
            summaryEn = "Base-e logarithm. Ideal for symbolic simplification, derivatives, and integrals of 1/x.",
            keywords = listOf("ln", "logaritmo", "natural", "euler")
        ),
        GuideEntry(
            id = "trig_log",
            category = GuideCategory.TRIG,
            keyLabel = "log",
            keyLatex = "\\log",
            titlePt = "Logaritmo (base 10 e base personalizada)",
            titleEn = "Logarithm (base 10 and custom base)",
            summaryPt = "Toque curto calcula o logaritmo decimal (base 10). Segure a tecla para inserir log_□(□) com base personalizada (qualquer número ou variável) ou log₂.",
            summaryEn = "Short tap computes the common (base-10) logarithm. Long-press to insert log_□(□) for any custom base (number or variable) or log₂.",
            longPressVariants = listOf("log_□", "log₂"),
            keywords = listOf("log", "logaritmo", "base 10", "decimal", "base", "personalizada", "log2", "binario"),
            examples = listOf(
                GuideExample(
                    titlePt = "Logaritmo decimal",
                    titleEn = "Base-10 log",
                    expression = "log(1000)",
                    latex = "\\log(1000)"
                ),
                GuideExample(
                    titlePt = "Logaritmo em base personalizada",
                    titleEn = "Custom-base log",
                    expression = "log(8, 2)",
                    latex = "\\log_{2}(8)",
                    notePt = "Use o toque longo log_□ ou digite log(argumento, base).",
                    noteEn = "Use the log_□ long-press variant or enter log(argument, base)."
                )
            )
        ),
        GuideEntry(
            id = "trig_abs",
            category = GuideCategory.TRIG,
            keyLabel = "|x|",
            keyLatex = "\\left|x\\right|",
            titlePt = "Valor absoluto (módulo)",
            titleEn = "Absolute value",
            summaryPt = "Insere abs( ) para obter o módulo de um número ou expressão.",
            summaryEn = "Inserts abs( ) to compute the magnitude of a number or expression.",
            keywords = listOf("modulo", "absoluto", "abs", "distancia"),
            examples = listOf(
                GuideExample(
                    titlePt = "Módulo de expressão",
                    titleEn = "Absolute value",
                    expression = "abs(-7)",
                    latex = "\\left|-7\\right|"
                )
            )
        ),
        GuideEntry(
            id = "trig_fact",
            category = GuideCategory.TRIG,
            keyLabel = "!",
            keyLatex = "n!",
            titlePt = "Fatorial",
            titleEn = "Factorial",
            summaryPt = "Calcula n! = n·(n−1)·...·1 para inteiros não negativos.",
            summaryEn = "Computes n! = n·(n−1)·...·1 for non-negative integers.",
            keywords = listOf("fatorial", "factorial", "combinatoria", "permutacao"),
            examples = listOf(
                GuideExample(
                    titlePt = "Cálculo de fatorial",
                    titleEn = "Factorial evaluation",
                    expression = "6!",
                    latex = "6!"
                )
            )
        ),
        GuideEntry(
            id = "trig_comma",
            category = GuideCategory.TRIG,
            keyLabel = ",",
            titlePt = "Vírgula (separador)",
            titleEn = "Comma separator",
            summaryPt = "Separa argumentos de funções ou condições iniciais em EDOs (ex.: y(0)=1, y'(0)=0).",
            summaryEn = "Separates function arguments or initial conditions in ODEs (e.g. y(0)=1, y'(0)=0).",
            keywords = listOf("virgula", "comma", "condicao inicial", "edo", "separador")
        ),

        // ── Cálculo ───────────────────────────────────────────────────────────
        GuideEntry(
            id = "calc_ddx",
            category = GuideCategory.CALCULUS,
            keyLabel = "d/dx",
            keyLatex = "\\frac{d}{dx}",
            titlePt = "Derivada",
            titleEn = "Derivative",
            summaryPt = "Calcula a derivada simbólica de uma expressão em relação a x, com passo a passo didático. Segure para escolher d/dt ou d/dy.",
            summaryEn = "Computes the symbolic derivative with respect to x with didactic steps. Long-press to switch to d/dt or d/dy.",
            longPressVariants = listOf("d/dt", "d/dy"),
            keywords = listOf("derivada", "derivative", "diferencial", "d/dx", "d/dt", "d/dy"),
            examples = listOf(
                GuideExample(
                    titlePt = "Regra do produto",
                    titleEn = "Product rule",
                    expression = "d/dx (sin(x)*cos(x))",
                    latex = "\\frac{d}{dx}\\left(\\sin(x)\\cos(x)\\right)"
                ),
                GuideExample(
                    titlePt = "Derivada em relação ao tempo",
                    titleEn = "Derivative with respect to time",
                    expression = "d/dt (t^3 + 2*t)",
                    latex = "\\frac{d}{dt}\\left(t^{3} + 2t\\right)"
                )
            )
        ),
        GuideEntry(
            id = "calc_int",
            category = GuideCategory.CALCULUS,
            keyLabel = "∫",
            keyLatex = "\\int",
            titlePt = "Integral indefinida e definida",
            titleEn = "Indefinite & definite integral",
            summaryPt = "Calcula primitivas passo a passo. Segure a tecla para inserir integral definida (∫ₐᵇ) com limites inferior e superior.",
            summaryEn = "Computes antiderivatives step by step. Long-press to insert a definite integral (∫ₐᵇ) with lower and upper limits.",
            longPressVariants = listOf("∫ₐᵇ"),
            keywords = listOf("integral", "primitiva", "definida", "indefinida", "area"),
            examples = listOf(
                GuideExample(
                    titlePt = "Integral indefinida",
                    titleEn = "Indefinite integral",
                    expression = "integral x^2 dx",
                    latex = "\\int x^{2}\\,dx"
                ),
                GuideExample(
                    titlePt = "Integral definida de 0 a π",
                    titleEn = "Definite integral from 0 to π",
                    expression = "integral from 0 to pi sin(x) dx",
                    latex = "\\int_{0}^{\\pi} \\sin(x)\\,dx"
                )
            )
        ),
        GuideEntry(
            id = "calc_lim",
            category = GuideCategory.CALCULUS,
            keyLabel = "lim",
            keyLatex = "\\lim",
            titlePt = "Limite",
            titleEn = "Limit",
            summaryPt = "Avalia limites laterais, finitos ou no infinito (use ∞ na mesma aba).",
            summaryEn = "Evaluates finite, one-sided, or infinite limits (use ∞ on the same tab).",
            keywords = listOf("limite", "limit", "tendencia", "infinito", "l'hopital"),
            examples = listOf(
                GuideExample(
                    titlePt = "Limite trigonométrico fundamental",
                    titleEn = "Fundamental trig limit",
                    expression = "lim x -> 0 sin(x)/x",
                    latex = "\\lim_{x \\to 0} \\frac{\\sin(x)}{x}"
                )
            )
        ),
        GuideEntry(
            id = "calc_sum",
            category = GuideCategory.CALCULUS,
            keyLabel = "∑",
            keyLatex = "\\sum",
            titlePt = "Somatório",
            titleEn = "Summation",
            summaryPt = "Calcula somas finitas ou séries convergentes especificando índice, início, fim e termo geral.",
            summaryEn = "Evaluates finite sums or convergent series by specifying index, lower/upper bounds, and term.",
            keywords = listOf("somatorio", "soma", "serie", "sum", "sigma"),
            examples = listOf(
                GuideExample(
                    titlePt = "Soma dos 10 primeiros quadrados",
                    titleEn = "Sum of first 10 squares",
                    expression = "sum n from 1 to 10 of n^2",
                    latex = "\\sum_{n=1}^{10} n^{2}"
                )
            )
        ),
        GuideEntry(
            id = "calc_nroot",
            category = GuideCategory.CALCULUS,
            keyLabel = "ⁿ√",
            keyLatex = "\\sqrt[n]{\\square}",
            titlePt = "Raiz de índice n",
            titleEn = "n-th root",
            summaryPt = "Permite escolher qualquer índice no radical. Digite o índice, pressione > e digite o radicando.",
            summaryEn = "Lets you specify any root index. Type the index, press >, and enter the radicand.",
            keywords = listOf("raiz", "indice", "nroot", "radical", "quarta"),
            examples = listOf(
                GuideExample(
                    titlePt = "Raiz quarta de 81",
                    titleEn = "Fourth root of 81",
                    expression = "81^(1/4)",
                    latex = "\\sqrt[4]{81}"
                )
            )
        ),
        GuideEntry(
            id = "calc_y",
            category = GuideCategory.CALCULUS,
            keyLabel = "y",
            keyLatex = "y",
            titlePt = "Variável dependente y",
            titleEn = "Dependent variable y",
            summaryPt = "Atalho direto para equações diferenciais (ex.: y' + 2y = 0) e equações implícitas.",
            summaryEn = "Direct shortcut for differential equations (e.g. y' + 2y = 0) and implicit equations.",
            keywords = listOf("y", "edo", "ode", "variavel")
        ),
        GuideEntry(
            id = "calc_t",
            category = GuideCategory.CALCULUS,
            keyLabel = "t",
            keyLatex = "t",
            titlePt = "Variável t (tempo/parâmetro)",
            titleEn = "Variable t (time/parameter)",
            summaryPt = "Usada em derivadas temporais, transformada de Laplace e EDOs.",
            summaryEn = "Used in time derivatives, Laplace transforms, and ODEs.",
            keywords = listOf("t", "tempo", "parametro", "laplace")
        ),
        GuideEntry(
            id = "calc_prime",
            category = GuideCategory.CALCULUS,
            keyLabel = "'",
            keyLatex = "\\square'",
            titlePt = "Linha de derivada (notação de EDO)",
            titleEn = "Prime derivative mark (ODE notation)",
            summaryPt = "Insere apenas o símbolo linha (') após a variável para escrever EDOs e condições iniciais. Diferente de d/dx (que calcula a derivada de uma expressão), toque 1× para y', 2× para y'' e assim por diante.",
            summaryEn = "Inserts only the prime symbol (') after a variable to write ODEs and initial conditions. Unlike d/dx (which differentiates an expression), tap once for y', twice for y'', etc.",
            keywords = listOf("linha", "prime", "apostrofo", "edo", "ode", "f'", "y'", "y''", "derivada"),
            examples = listOf(
                GuideExample(
                    titlePt = "EDO linear de 1ª ordem",
                    titleEn = "First-order linear ODE",
                    expression = "y' + 2*y = exp(-x)",
                    latex = "y' + 2y = e^{-x}",
                    notePt = "Digite y, toque em □' e continue a equação.",
                    noteEn = "Type y, tap □', and finish the equation."
                ),
                GuideExample(
                    titlePt = "EDO linear de 2ª ordem",
                    titleEn = "Second-order linear ODE",
                    expression = "y'' + 3*y' + 2*y = 0",
                    latex = "y'' + 3y' + 2y = 0",
                    notePt = "Toque duas vezes em □' para y''. Para PVI, acrescente , y(0)=1, y'(0)=0 na calculadora.",
                    noteEn = "Tap □' twice for y''. For an IVP, append , y(0)=1, y'(0)=0 in the calculator."
                )
            )
        ),
        GuideEntry(
            id = "calc_inf",
            category = GuideCategory.CALCULUS,
            keyLabel = "∞",
            keyLatex = "\\infty",
            titlePt = "Infinito (∞)",
            titleEn = "Infinity (∞)",
            summaryPt = "Representa infinito em limites, integrais impróprias e somatórios.",
            summaryEn = "Represents infinity in limits, improper integrals, and series.",
            keywords = listOf("infinito", "infinity", "inf", "impropria")
        ),
        GuideEntry(
            id = "calc_eq",
            category = GuideCategory.CALCULUS,
            keyLabel = "=",
            titlePt = "Sinal de igual (equações)",
            titleEn = "Equals sign (equations)",
            summaryPt = "Separa os dois lados de uma equação ou EDO. Para resolver a expressão, use o botão laranja = no canto inferior direito.",
            summaryEn = "Separates both sides of an equation or ODE. To evaluate/solve, press the orange = button in the bottom-right corner.",
            keywords = listOf("igual", "equals", "equacao", "edo")
        ),

        // ── Controles ─────────────────────────────────────────────────────────
        GuideEntry(
            id = "ctrl_cursor",
            category = GuideCategory.CONTROLS,
            keyLabel = "< / >",
            titlePt = "Navegação do cursor",
            titleEn = "Cursor navigation",
            summaryPt = "Move o cursor entre slots de fração, expoente, raiz, integral e limite. Segure < para subir (↑) e > para descer (↓) entre numerador e denominador.",
            summaryEn = "Moves the cursor across fraction, exponent, root, integral, and limit slots. Long-press < to move up (↑) and > to move down (↓).",
            longPressVariants = listOf("↑", "↓"),
            keywords = listOf("cursor", "seta", "slot", "mover", "cima", "baixo")
        ),
        GuideEntry(
            id = "ctrl_ac",
            category = GuideCategory.CONTROLS,
            keyLabel = "AC",
            titlePt = "Limpar tudo",
            titleEn = "All clear",
            summaryPt = "Apaga toda a expressão atual e o resultado exibido.",
            summaryEn = "Clears the entire current expression and displayed result.",
            keywords = listOf("ac", "limpar", "clear", "apagar")
        ),
        GuideEntry(
            id = "ctrl_smart_parens",
            category = GuideCategory.CONTROLS,
            keyLabel = "( )",
            titlePt = "Parênteses inteligentes",
            titleEn = "Smart parentheses",
            summaryPt = "Abre ou fecha automaticamente o parêntese conforme o contexto da expressão.",
            summaryEn = "Automatically inserts an opening or closing parenthesis based on context.",
            keywords = listOf("parenteses", "inteligente", "smart", "parens")
        ),
        GuideEntry(
            id = "ctrl_percent",
            category = GuideCategory.CONTROLS,
            keyLabel = "%",
            titlePt = "Porcentagem",
            titleEn = "Percent",
            summaryPt = "Aplica o operador percentual (divisão por 100) ao valor anterior.",
            summaryEn = "Applies the percent operator (divide by 100) to the preceding value.",
            keywords = listOf("porcento", "porcentagem", "percent")
        ),
        GuideEntry(
            id = "ctrl_backspace",
            category = GuideCategory.CONTROLS,
            keyLabel = "⌫",
            titlePt = "Apagar (backspace)",
            titleEn = "Backspace",
            summaryPt = "Remove o último token ou sai de um slot vazio. Segure a tecla para limpar toda a expressão.",
            summaryEn = "Deletes the last token or exits an empty slot. Long-press to clear the entire expression.",
            longPressVariants = listOf("AC"),
            keywords = listOf("backspace", "apagar", "delete", "remover")
        )
    )

    fun filter(
        category: GuideCategory?,
        query: String,
        lang: AppLanguage
    ): List<GuideEntry> {
        val tokens = SearchNormalizer.tokenize(query)
        return entries.filter { entry ->
            if (category != null && entry.category != category) return@filter false
            if (tokens.isEmpty()) return@filter true
            val fields = buildList {
                add(entry.keyLabel)
                add(entry.title(lang))
                add(entry.summary(lang))
                addAll(entry.longPressVariants)
                addAll(entry.keywords)
                for (ex in entry.examples) {
                    add(ex.title(lang))
                    add(ex.expression)
                }
            }
            SearchNormalizer.matchesAllTokens(tokens, fields)
        }
    }

    fun toHandoffPayload(example: GuideExample): CalculatorHandoffPayload? =
        HandoffSanitizer.sanitizeCalcPayload(example.expression)
}

package com.ahmed.calculus.core.i18n

data class UiStrings(
    val appName: String,
    val navCalculator: String,
    val navGraph: String,
    val navTools: String,
    val navLibrary: String,
    val navSettings: String,
    val sympyReady: String,
    val sympyLoading: String,
    val showStepsCount: (Int) -> String,
    val stepsTitle: String,
    val copyLatex: String,
    val copiedLatex: String,
    val plotInGraph: String,
    val openInCalculator: String,
    val openInGraph: String,
    val whyRuleTitle: String,
    val close: String,
    val cancel: String,
    val clear: String,
    val historyEmpty: String,
    val pullForHistory: String,
    val recentHistory: String,
    val graphMode2d: String,
    val graphModePolar: String,
    val graphModeParam: String,
    val graphMode3d: String,
    val graphModeBode: String,
    val controlBode: String,
    val controlNyquist: String,
    val controlPhase: String,
    val addFunction: String,
    val derivativeToggle: String,
    val integralToggle: String,
    val parametersTitle: String,
    val traceReadout: String,
    val toolsTitle: String,
    val toolMultiIntegral: String,
    val toolMatrix: String,
    val toolOdeLaplace: String,
    val toolUnits: String,
    val toolPractice: String,
    val compute: String,
    val swapOrder: String,
    val coordinates: String,
    val coordCart: String,
    val coordPolar: String,
    val coordCyl: String,
    val coordSph: String,
    val matrixRows: String,
    val matrixCols: String,
    val practiceNewProblem: String,
    val practiceCheckAnswer: String,
    val practiceCorrect: String,
    val practiceIncorrect: String,
    val libraryTitle: String,
    val tabHistory: String,
    val tabFavorites: String,
    val tabFormulas: String,
    val searchHint: String,
    val clearHistory: String,
    val noFavorites: String,
    val settingsTitle: String,
    val settingsAppearance: String,
    val settingsThemeMode: String,
    val themeSystem: String,
    val themeLight: String,
    val themeDarkEmerald: String,
    val themeTrueOled: String,
    val settingsDynamicColor: String,
    val settingsDynamicColorDesc: String,
    val settingsPalette: String,
    val paletteEmerald: String,
    val paletteCobalt: String,
    val paletteViolet: String,
    val paletteAmber: String,
    val settingsKeyShape: String,
    val keyShapeGeometric: String,
    val keyShapeRounded: String,
    val keyShapeCompact: String,
    val settingsFontScale: String,
    val settingsCalculation: String,
    val settingsAngleUnit: String,
    val settingsPrecision: String,
    val settingsNotation: String,
    val notationNormal: String,
    val notationScientific: String,
    val notationEngineering: String,
    val settingsDecimalSep: String,
    val decimalDot: String,
    val decimalComma: String,
    val settingsLivePreview: String,
    val settingsExperience: String,
    val settingsHaptics: String,
    val settingsKeepScreenOn: String,
    val settingsLanguage: String,
    val langPtBr: String,
    val langEn: String,
    val settingsAbout: String,
    val settingsAboutOffline: String,
    // Accessibility & spoken labels
    val openNavigationDrawer: String,
    val navigateBack: String,
    val graphModeImplicit: String,
    val tableOfValues: String,
    val exportGraphPng: String,
    val zoomIn: String,
    val zoomOut: String,
    val resetViewport: String,
    val showCurve: String,
    val hideCurve: String,
    val deleteCurve: String,
    val playParameter: (String) -> String,
    val pauseParameter: (String) -> String,
    val removeItem: String,
    val clearField: String,
    val swapUnits: String,
    val decreaseValue: (String) -> String,
    val increaseValue: (String) -> String,
    val expandedState: String,
    val collapsedState: String,
    val backspace: String,
    val moveCursorLeft: String,
    val moveCursorRight: String,
    val collapseScientificDrawer: String,
    val expandScientificDrawer: String,
    val keyLabelSpoken: (String) -> String
)

object AppStrings {
    val PtBr = UiStrings(
        appName = "d/dx",
        navCalculator = "Calculadora",
        navGraph = "Gráficos",
        navTools = "Ferramentas",
        navLibrary = "Biblioteca e Histórico",
        navSettings = "Configurações",
        sympyReady = "Motor simbólico pronto",
        sympyLoading = "Carregando SymPy...",
        showStepsCount = { n -> "Ver passos ($n)" },
        stepsTitle = "Passo a passo",
        copyLatex = "Copiar LaTeX",
        copiedLatex = "LaTeX copiado",
        plotInGraph = "Plotar no gráfico",
        openInCalculator = "Abrir na calculadora",
        openInGraph = "Abrir no gráfico",
        whyRuleTitle = "Por que essa regra?",
        close = "Fechar",
        cancel = "Cancelar",
        clear = "Limpar",
        historyEmpty = "Nenhum cálculo no histórico ainda.",
        pullForHistory = "Histórico recente",
        recentHistory = "Histórico recente",
        graphMode2d = "2D",
        graphModePolar = "Polar",
        graphModeParam = "Param",
        graphMode3d = "3D",
        graphModeBode = "Bode",
        controlBode = "Bode",
        controlNyquist = "Nyquist",
        controlPhase = "Retrato de Fase",
        addFunction = "Adicionar função",
        derivativeToggle = "f'",
        integralToggle = "∫",
        parametersTitle = "Parâmetros",
        traceReadout = "Traço",
        toolsTitle = "Ferramentas",
        toolMultiIntegral = "Integrais Múltiplas",
        toolMatrix = "Matrizes",
        toolOdeLaplace = "EDOs e Transformadas",
        toolUnits = "Unidades",
        toolPractice = "Prática",
        compute = "Calcular",
        swapOrder = "Trocar ordem",
        coordinates = "Coordenadas",
        coordCart = "Cartesiana",
        coordPolar = "Polar",
        coordCyl = "Cilíndrica",
        coordSph = "Esférica",
        matrixRows = "Linhas",
        matrixCols = "Colunas",
        practiceNewProblem = "Novo exercício",
        practiceCheckAnswer = "Verificar",
        practiceCorrect = "Correto",
        practiceIncorrect = "Incorreto",
        libraryTitle = "Biblioteca",
        tabHistory = "Histórico",
        tabFavorites = "Favoritos",
        tabFormulas = "Fórmulas",
        searchHint = "Buscar expressões ou fórmulas...",
        clearHistory = "Limpar histórico",
        noFavorites = "Nenhum favorito salvo.",
        settingsTitle = "Configurações",
        settingsAppearance = "Aparência",
        settingsThemeMode = "Tema",
        themeSystem = "Sistema",
        themeLight = "Claro",
        themeDarkEmerald = "Esmeralda Escuro",
        themeTrueOled = "True OLED",
        settingsDynamicColor = "Cor Dinâmica (Material You)",
        settingsDynamicColorDesc = "Usar cores do papel de parede no Android 12+",
        settingsPalette = "Paleta de Cores",
        paletteEmerald = "Esmeralda",
        paletteCobalt = "Cobalto",
        paletteViolet = "Violeta",
        paletteAmber = "Âmbar",
        settingsKeyShape = "Estilo das Teclas",
        keyShapeGeometric = "Geométrico",
        keyShapeRounded = "Arredondado",
        keyShapeCompact = "Compacto",
        settingsFontScale = "Tamanho da Fonte",
        settingsCalculation = "Cálculo",
        settingsAngleUnit = "Unidade Angular",
        settingsPrecision = "Precisão Decimal",
        settingsNotation = "Notação de Saída",
        notationNormal = "Normal",
        notationScientific = "Científica",
        notationEngineering = "Engenharia",
        settingsDecimalSep = "Separador Decimal",
        decimalDot = "Ponto (.)",
        decimalComma = "Vírgula (,)",
        settingsLivePreview = "Prévia ao Vivo",
        settingsExperience = "Experiência",
        settingsHaptics = "Resposta Tátil",
        settingsKeepScreenOn = "Manter Tela Ligada",
        settingsLanguage = "Idioma",
        langPtBr = "Português (BR)",
        langEn = "English",
        settingsAbout = "Sobre",
        settingsAboutOffline = "100% Offline — zero permissões de rede, zero telemetria. Motores locais Rust + SymPy.",
        openNavigationDrawer = "Abrir menu de navegação",
        navigateBack = "Voltar",
        graphModeImplicit = "Implícita",
        tableOfValues = "Tabela de valores",
        exportGraphPng = "Exportar gráfico PNG",
        zoomIn = "Aproximar gráfico",
        zoomOut = "Afastar gráfico",
        resetViewport = "Redefinir visualização do gráfico",
        showCurve = "Mostrar curva",
        hideCurve = "Ocultar curva",
        deleteCurve = "Excluir curva",
        playParameter = { name -> "Animar parâmetro $name" },
        pauseParameter = { name -> "Pausar animação do parâmetro $name" },
        removeItem = "Remover",
        clearField = "Limpar campo",
        swapUnits = "Trocar unidades",
        decreaseValue = { label -> "Diminuir $label" },
        increaseValue = { label -> "Aumentar $label" },
        expandedState = "Expandido",
        collapsedState = "Recolhido",
        backspace = "Apagar",
        moveCursorLeft = "Mover cursor para a esquerda",
        moveCursorRight = "Mover cursor para a direita",
        collapseScientificDrawer = "Recolher painel científico",
        expandScientificDrawer = "Expandir painel científico",
        keyLabelSpoken = { label -> spokenKeyPt(label) }
    )

    val En = UiStrings(
        appName = "d/dx",
        navCalculator = "Calculator",
        navGraph = "Graphing",
        navTools = "Tools",
        navLibrary = "Library & History",
        navSettings = "Settings",
        sympyReady = "Symbolic engine ready",
        sympyLoading = "Loading SymPy...",
        showStepsCount = { n -> "Show steps ($n)" },
        stepsTitle = "Step-by-step",
        copyLatex = "Copy LaTeX",
        copiedLatex = "LaTeX copied",
        plotInGraph = "Plot in graph",
        openInCalculator = "Open in calculator",
        openInGraph = "Open in graph",
        whyRuleTitle = "Why this rule?",
        close = "Close",
        cancel = "Cancel",
        clear = "Clear",
        historyEmpty = "No calculations in history yet.",
        pullForHistory = "Recent history",
        recentHistory = "Recent history",
        graphMode2d = "2D",
        graphModePolar = "Polar",
        graphModeParam = "Param",
        graphMode3d = "3D",
        graphModeBode = "Bode",
        controlBode = "Bode",
        controlNyquist = "Nyquist",
        controlPhase = "Phase Portrait",
        addFunction = "Add function",
        derivativeToggle = "f'",
        integralToggle = "∫",
        parametersTitle = "Parameters",
        traceReadout = "Trace",
        toolsTitle = "Tools",
        toolMultiIntegral = "Multiple Integrals",
        toolMatrix = "Matrices",
        toolOdeLaplace = "ODEs & Transforms",
        toolUnits = "Units",
        toolPractice = "Practice",
        compute = "Compute",
        swapOrder = "Swap order",
        coordinates = "Coordinates",
        coordCart = "Cartesian",
        coordPolar = "Polar",
        coordCyl = "Cylindrical",
        coordSph = "Spherical",
        matrixRows = "Rows",
        matrixCols = "Cols",
        practiceNewProblem = "New problem",
        practiceCheckAnswer = "Check",
        practiceCorrect = "Correct",
        practiceIncorrect = "Incorrect",
        libraryTitle = "Library",
        tabHistory = "History",
        tabFavorites = "Favorites",
        tabFormulas = "Formulas",
        searchHint = "Search expressions or formulas...",
        clearHistory = "Clear history",
        noFavorites = "No favorites saved.",
        settingsTitle = "Settings",
        settingsAppearance = "Appearance",
        settingsThemeMode = "Theme",
        themeSystem = "System",
        themeLight = "Light",
        themeDarkEmerald = "Dark Emerald",
        themeTrueOled = "True OLED",
        settingsDynamicColor = "Dynamic Color (Material You)",
        settingsDynamicColorDesc = "Use wallpaper palette on Android 12+",
        settingsPalette = "Seed Palette",
        paletteEmerald = "Emerald",
        paletteCobalt = "Cobalt",
        paletteViolet = "Violet",
        paletteAmber = "Amber",
        settingsKeyShape = "Key Shape Style",
        keyShapeGeometric = "Geometric",
        keyShapeRounded = "Rounded",
        keyShapeCompact = "Compact",
        settingsFontScale = "Font Scale",
        settingsCalculation = "Calculation",
        settingsAngleUnit = "Angle Unit",
        settingsPrecision = "Decimal Precision",
        settingsNotation = "Output Notation",
        notationNormal = "Normal",
        notationScientific = "Scientific",
        notationEngineering = "Engineering",
        settingsDecimalSep = "Decimal Separator",
        decimalDot = "Dot (.)",
        decimalComma = "Comma (,)",
        settingsLivePreview = "Live Preview",
        settingsExperience = "Experience",
        settingsHaptics = "Haptic Feedback",
        settingsKeepScreenOn = "Keep Screen On",
        settingsLanguage = "Language",
        langPtBr = "Português (BR)",
        langEn = "English",
        settingsAbout = "About",
        settingsAboutOffline = "100% Offline — zero network permissions, zero telemetry. Local Rust + SymPy engines.",
        openNavigationDrawer = "Open navigation menu",
        navigateBack = "Navigate back",
        graphModeImplicit = "Implicit",
        tableOfValues = "Table of values",
        exportGraphPng = "Export graph PNG",
        zoomIn = "Zoom in",
        zoomOut = "Zoom out",
        resetViewport = "Reset graph viewport",
        showCurve = "Show curve",
        hideCurve = "Hide curve",
        deleteCurve = "Delete curve",
        playParameter = { name -> "Play parameter $name animation" },
        pauseParameter = { name -> "Pause parameter $name animation" },
        removeItem = "Remove",
        clearField = "Clear field",
        swapUnits = "Swap units",
        decreaseValue = { label -> "Decrease $label" },
        increaseValue = { label -> "Increase $label" },
        expandedState = "Expanded",
        collapsedState = "Collapsed",
        backspace = "Backspace",
        moveCursorLeft = "Move cursor left",
        moveCursorRight = "Move cursor right",
        collapseScientificDrawer = "Collapse scientific drawer",
        expandScientificDrawer = "Expand scientific drawer",
        keyLabelSpoken = { label -> spokenKeyEn(label) }
    )

    private fun spokenKeyPt(label: String): String = when (label) {
        "AC" -> "Limpar tudo"
        "( )" -> "Parênteses"
        "(" -> "Abre parênteses"
        ")" -> "Fecha parênteses"
        "%" -> "Por cento"
        "÷" -> "Dividir"
        "×" -> "Multiplicar"
        "−", "-" -> "Menos"
        "+" -> "Mais"
        "=" -> "Igual"
        "." -> "Ponto decimal"
        "," -> "Vírgula"
        "a/b" -> "Fração"
        "x²" -> "Ao quadrado"
        "x³" -> "Ao cubo"
        "xʸ" -> "Potência"
        "eˣ" -> "Exponencial de e"
        "10ˣ" -> "Dez elevado a"
        "√" -> "Raiz quadrada"
        "∛" -> "Raiz cúbica"
        "π" -> "Pi"
        "e" -> "Constante e"
        "Ans" -> "Resposta anterior"
        "INV" -> "Funções inversas"
        "HYP" -> "Funções hiperbólicas"
        "sin" -> "Seno"
        "cos" -> "Cosseno"
        "tan" -> "Tangente"
        "asin" -> "Arco seno"
        "acos" -> "Arco cosseno"
        "atan" -> "Arco tangente"
        "sinh" -> "Seno hiperbólico"
        "cosh" -> "Cosseno hiperbólico"
        "tanh" -> "Tangente hiperbólica"
        "asinh" -> "Arco seno hiperbólico"
        "acosh" -> "Arco cosseno hiperbólico"
        "atanh" -> "Arco tangente hiperbólica"
        "ln" -> "Logaritmo natural"
        "log" -> "Logaritmo"
        "|x|" -> "Valor absoluto"
        "!" -> "Fatorial"
        "d/dx" -> "Derivada em x"
        "d/dt" -> "Derivada em t"
        "d/dy" -> "Derivada em y"
        "∫" -> "Integral indefinida"
        "∫ₐᵇ" -> "Integral definida"
        "lim" -> "Limite"
        "∑" -> "Somatório"
        "'" -> "Derivada linha"
        "∞" -> "Infinito"
        "θ" -> "Teta"
        else -> label
    }

    private fun spokenKeyEn(label: String): String = when (label) {
        "AC" -> "Clear all"
        "( )" -> "Parentheses"
        "(" -> "Open parenthesis"
        ")" -> "Close parenthesis"
        "%" -> "Percent"
        "÷" -> "Divide"
        "×" -> "Multiply"
        "−", "-" -> "Minus"
        "+" -> "Plus"
        "=" -> "Equals"
        "." -> "Decimal point"
        "," -> "Comma"
        "a/b" -> "Fraction"
        "x²" -> "Squared"
        "x³" -> "Cubed"
        "xʸ" -> "Power"
        "eˣ" -> "e to the power of"
        "10ˣ" -> "Ten to the power of"
        "√" -> "Square root"
        "∛" -> "Cube root"
        "π" -> "Pi"
        "e" -> "Constant e"
        "Ans" -> "Previous answer"
        "INV" -> "Inverse functions"
        "HYP" -> "Hyperbolic functions"
        "sin" -> "Sine"
        "cos" -> "Cosine"
        "tan" -> "Tangent"
        "asin" -> "Arcsine"
        "acos" -> "Arccosine"
        "atan" -> "Arctangent"
        "sinh" -> "Hyperbolic sine"
        "cosh" -> "Hyperbolic cosine"
        "tanh" -> "Hyperbolic tangent"
        "asinh" -> "Inverse hyperbolic sine"
        "acosh" -> "Inverse hyperbolic cosine"
        "atanh" -> "Inverse hyperbolic tangent"
        "ln" -> "Natural logarithm"
        "log" -> "Logarithm"
        "|x|" -> "Absolute value"
        "!" -> "Factorial"
        "d/dx" -> "Derivative with respect to x"
        "d/dt" -> "Derivative with respect to t"
        "d/dy" -> "Derivative with respect to y"
        "∫" -> "Indefinite integral"
        "∫ₐᵇ" -> "Definite integral"
        "lim" -> "Limit"
        "∑" -> "Summation"
        "'" -> "Prime derivative"
        "∞" -> "Infinity"
        "θ" -> "Theta"
        else -> label
    }

    fun forLanguage(langCode: String): UiStrings =
        if (langCode.trim().lowercase().startsWith("pt")) PtBr else En
}

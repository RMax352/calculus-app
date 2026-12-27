package com.ahmed.calculus.core.i18n

data class UiStrings(
    val appName: String,
    val navCalculator: String,
    val navGraph: String,
    val navTools: String,
    val navLibrary: String,
    val navGuide: String,
    val navSettings: String,
    val guideSubtitle: String,
    val guideSearchPlaceholder: String,
    val guideCategoryAll: String,
    val guideCategoryAlgebra: String,
    val guideCategoryTrig: String,
    val guideCategoryCalculus: String,
    val guideCategoryControls: String,
    val guideLongPressLabel: String,
    val guideTryInCalculator: String,
    val guideEmptyResults: String,
    val sympyReady: String,
    val sympyLoading: String,
    val showStepsCount: (Int) -> String,
    val stepsTitle: String,
    val copyLatex: String,
    val copiedLatex: String,
    val plotInGraph: String,
    val openInCalculator: String,
    val openInGraph: String,
    val close: String,
    val cancel: String,
    val clear: String,
    val historyEmpty: String,
    val pullForHistory: String,
    val keypadTabAlgebra: String,
    val keypadTabTrig: String,
    val keypadTabCalculus: String,
    val keypadTabFunctions: String,
    val keypadTabTrigConst: String,
    val graphMode2d: String,
    val graphModePolar: String,
    val graphModeParam: String,
    val graphMode3d: String,
    val graphModeBode: String,
    val controlBode: String,
    val controlNyquist: String,
    val controlPhase: String,
    val bodeCoeffFormatHint: String,
    val bodeNumHint: String,
    val bodeDenHint: String,
    val bodeErrorEmptyNum: String,
    val bodeErrorEmptyDen: String,
    val bodeErrorInvalidNum: (String) -> String,
    val bodeErrorInvalidDen: (String) -> String,
    val bodeErrorNonFiniteNum: (String) -> String,
    val bodeErrorNonFiniteDen: (String) -> String,
    val bodeErrorZeroDen: String,
    val addFunction: String,
    val derivativeToggle: String,
    val integralToggle: String,
    val parametersTitle: String,
    val paramBounds: String,
    val paramMin: String,
    val paramMax: String,
    val paramStep: String,
    val paramValue: String,
    val apply: String,
    val paramBoundsErrorRange: String,
    val paramBoundsErrorStep: String,
    val paramBoundsErrorNumber: String,
    val traceReadout: String,
    val graphExportSuccess: String,
    val graphExportError: String,
    val dismiss: String,
    val graph3dErrorBadge: String,
    val graph3dInvalidDomainError: String,
    val toolsTitle: String,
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
    val practiceHint: String,
    val practiceShowAnswer: String,
    val practiceViewSteps: String,
    val practiceExpectedAnswer: String,
    val practiceSyntaxError: String,
    val practiceSyntaxErrorDetail: String,
    val practiceCommaHint: String,
    val libraryTitle: String,
    val tabHistory: String,
    val tabFavorites: String,
    val tabFormulas: String,
    val searchHint: String,
    val clearHistory: String,
    val noFavorites: String,
    val undo: String,
    val clearHistoryConfirmTitle: String,
    val clearHistoryConfirmBody: (Int) -> String,
    val historyCleared: (Int) -> String,
    val entryDeleted: String,
    val noSearchResults: String,
    val clearSearchFilters: String,
    val addToFavorites: String,
    val removeFromFavorites: String,
    val deleteHistoryEntry: String,
    val useResult: String,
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
    val settingsDarkEmeraldPaletteNote: String,
    val settingsDynamicColorPaletteNote: String,
    val pdfExportError: String,
    val keypadBackspaceDesc: String,
    val keypadCursorLeftDesc: String,
    val keypadCursorRightDesc: String,
    val keypadCursorUpDesc: String,
    val keypadCursorDownDesc: String,
    val keypadCollapseDrawerDesc: String,
    val keypadExpandDrawerDesc: String,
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
    val keyLabelSpoken: (String) -> String,
    val graphSummary2d: (modeLabel: String, visibleCount: Int, xMin: String, xMax: String, yMin: String, yMax: String) -> String,
    val graphSummary3d: (xMin: String, xMax: String, yMin: String, yMax: String, zSummary: String?) -> String,
    val graphSummary3dZRange: (zMin: String, zMax: String) -> String,
    val graphSummary3dZConstant: (zVal: String) -> String,
    val graphSummaryBode: (num: String, den: String, detail: String?) -> String,
    val graphSummaryBodeFreqRange: (fMin: String, fMax: String) -> String,
    val graphSummaryNyquist: (num: String, den: String, pointCount: Int?) -> String,
    val graphSummaryPhase: (dx: String, dy: String, xMin: String, xMax: String, yMin: String, yMax: String) -> String,
    val graphSummaryControlError: String
)

object AppStrings {
    val PtBr = UiStrings(
        appName = "d/dx",
        navCalculator = "Calculadora",
        navGraph = "Gráficos",
        navTools = "Ferramentas",
        navLibrary = "Biblioteca e Histórico",
        navGuide = "Guia de Teclas",
        navSettings = "Configurações",
        guideSubtitle = "O que cada botão faz, atalhos por toque longo e exemplos testáveis.",
        guideSearchPlaceholder = "Buscar tecla ou exemplo (ex.: d/dx, EDO, raiz)",
        guideCategoryAll = "Todas",
        guideCategoryAlgebra = "Álgebra",
        guideCategoryTrig = "Trig",
        guideCategoryCalculus = "Cálculo",
        guideCategoryControls = "Controles",
        guideLongPressLabel = "Toque longo:",
        guideTryInCalculator = "Testar na calculadora",
        guideEmptyResults = "Nenhuma tecla encontrada para esta busca.",
        sympyReady = "Motor simbólico pronto",
        sympyLoading = "Carregando SymPy...",
        showStepsCount = { n -> "Ver passos ($n)" },
        stepsTitle = "Passo a passo",
        copyLatex = "Copiar LaTeX",
        copiedLatex = "LaTeX copiado",
        plotInGraph = "Plotar no gráfico",
        openInCalculator = "Abrir na calculadora",
        openInGraph = "Abrir no gráfico",
        close = "Fechar",
        cancel = "Cancelar",
        clear = "Limpar",
        historyEmpty = "Nenhum cálculo no histórico ainda.",
        pullForHistory = "Histórico recente",
        keypadTabAlgebra = "Álgebra",
        keypadTabTrig = "Trig",
        keypadTabCalculus = "Cálculo",
        keypadTabFunctions = "Funções",
        keypadTabTrigConst = "Trig & Const",
        graphMode2d = "2D",
        graphModePolar = "Polar",
        graphModeParam = "Param",
        graphMode3d = "3D",
        graphModeBode = "Bode",
        controlBode = "Bode",
        controlNyquist = "Nyquist",
        controlPhase = "Retrato de Fase",
        bodeCoeffFormatHint = "Coeficientes decrescentes de s separados por vírgula (ex.: 1, 2, 1)",
        bodeNumHint = "coefs (ex.: 1)",
        bodeDenHint = "coefs (ex.: 1, 2, 1)",
        bodeErrorEmptyNum = "Num(s) vazio. Informe coeficientes numéricos separados por vírgula (ex.: 1, 0).",
        bodeErrorEmptyDen = "Den(s) vazio. Informe coeficientes numéricos separados por vírgula (ex.: 1, 2, 1).",
        bodeErrorInvalidNum = { token -> "Coeficiente inválido em Num(s): \"$token\". Use apenas números separados por vírgula." },
        bodeErrorInvalidDen = { token -> "Coeficiente inválido em Den(s): \"$token\". Use apenas números separados por vírgula." },
        bodeErrorNonFiniteNum = { token -> "Coeficiente não finito em Num(s): \"$token\"." },
        bodeErrorNonFiniteDen = { token -> "Coeficiente não finito em Den(s): \"$token\"." },
        bodeErrorZeroDen = "Den(s) não pode ter todos os coeficientes iguais a zero.",
        addFunction = "Adicionar função",
        derivativeToggle = "f'",
        integralToggle = "∫",
        parametersTitle = "Parâmetros",
        paramBounds = "Limites",
        paramMin = "Mín",
        paramMax = "Máx",
        paramStep = "Passo",
        paramValue = "Valor",
        apply = "Aplicar",
        paramBoundsErrorRange = "Máx deve ser maior que Mín.",
        paramBoundsErrorStep = "Passo deve ser ≥ 0.",
        paramBoundsErrorNumber = "Informe números válidos (ex.: -5, 25, pi/2).",
        traceReadout = "Traço",
        graphExportSuccess = "Gráfico exportado como PNG",
        graphExportError = "Falha ao exportar gráfico PNG",
        dismiss = "Dispensar",
        graph3dErrorBadge = "Erro na expressão 3D",
        graph3dInvalidDomainError = "Domínio inválido: é necessário xMín < xMáx e yMín < yMáx.",
        toolsTitle = "Ferramentas",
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
        practiceHint = "Dica",
        practiceShowAnswer = "Mostrar resposta",
        practiceViewSteps = "Ver passos",
        practiceExpectedAnswer = "Resposta esperada",
        practiceSyntaxError = "Erro de sintaxe",
        practiceSyntaxErrorDetail = "Revise a sintaxe da expressão e tente novamente.",
        practiceCommaHint = "Separe múltiplas raízes com vírgula (ex.: -2, 3)",
        libraryTitle = "Biblioteca",
        tabHistory = "Histórico",
        tabFavorites = "Favoritos",
        tabFormulas = "Fórmulas",
        searchHint = "Buscar expressões ou fórmulas...",
        clearHistory = "Limpar histórico",
        noFavorites = "Nenhum favorito salvo.",
        undo = "Desfazer",
        clearHistoryConfirmTitle = "Limpar histórico?",
        clearHistoryConfirmBody = { count ->
            if (count == 1) {
                "Isso removerá 1 cálculo não favorito. Seus favoritos permanecerão salvos."
            } else {
                "Isso removerá $count cálculos não favoritos. Seus favoritos permanecerão salvos."
            }
        },
        historyCleared = { count ->
            if (count == 1) {
                "1 cálculo removido do histórico"
            } else {
                "$count cálculos removidos do histórico"
            }
        },
        entryDeleted = "Cálculo removido",
        noSearchResults = "Nenhum resultado encontrado para a busca.",
        clearSearchFilters = "Limpar filtros",
        addToFavorites = "Adicionar aos favoritos",
        removeFromFavorites = "Remover dos favoritos",
        deleteHistoryEntry = "Excluir entrada do histórico",
        useResult = "Usar resultado",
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
        settingsDarkEmeraldPaletteNote = "Esmeralda Escuro usa uma paleta fixa; Cor Dinâmica e Paleta de Cores ficam desativadas.",
        settingsDynamicColorPaletteNote = "A Cor Dinâmica está ativa. Toque em uma paleta para mudar para essa cor fixa.",
        pdfExportError = "Não foi possível exportar o PDF.",
        keypadBackspaceDesc = "Apagar",
        keypadCursorLeftDesc = "Mover cursor para a esquerda",
        keypadCursorRightDesc = "Mover cursor para a direita",
        keypadCursorUpDesc = "Mover cursor para cima",
        keypadCursorDownDesc = "Mover cursor para baixo",
        keypadCollapseDrawerDesc = "Recolher painel científico",
        keypadExpandDrawerDesc = "Expandir painel científico",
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
        keyLabelSpoken = { label -> spokenKeyPt(label) },
        graphSummary2d = { modeLabel, visibleCount, xMin, xMax, yMin, yMax ->
            val curveWord = if (visibleCount == 1) "curva visível" else "curvas visíveis"
            "Gráfico $modeLabel, $visibleCount $curveWord, x de $xMin até $xMax, y de $yMin até $yMax"
        },
        graphSummary3d = { xMin, xMax, yMin, yMax, zSummary ->
            val base = "Gráfico de superfície 3D, x de $xMin até $xMax, y de $yMin até $yMax"
            if (zSummary.isNullOrBlank()) base else "$base, $zSummary"
        },
        graphSummary3dZRange = { zMin, zMax -> "z de $zMin até $zMax" },
        graphSummary3dZConstant = { zVal -> "z constante igual a $zVal" },
        graphSummaryBode = { num, den, detail ->
            val base = "Diagrama de Bode, numerador $num, denominador $den"
            if (detail.isNullOrBlank()) base else "$base, $detail"
        },
        graphSummaryBodeFreqRange = { fMin, fMax -> "frequência de $fMin até $fMax rad/s" },
        graphSummaryNyquist = { num, den, pointCount ->
            val base = "Diagrama de Nyquist, numerador $num, denominador $den"
            when {
                pointCount == null -> base
                pointCount == 1 -> "$base, 1 ponto"
                else -> "$base, $pointCount pontos"
            }
        },
        graphSummaryPhase = { dx, dy, xMin, xMax, yMin, yMax ->
            "Retrato de Fase, dx/dt igual a $dx, dy/dt igual a $dy, x de $xMin até $xMax, y de $yMin até $yMax"
        },
        graphSummaryControlError = "erro nos parâmetros de controle"
    )

    val En = UiStrings(
        appName = "d/dx",
        navCalculator = "Calculator",
        navGraph = "Graphing",
        navTools = "Tools",
        navLibrary = "Library & History",
        navGuide = "Key Guide",
        navSettings = "Settings",
        guideSubtitle = "What every key does, long-press shortcuts, and runnable examples.",
        guideSearchPlaceholder = "Search key or example (e.g. d/dx, ODE, root)",
        guideCategoryAll = "All",
        guideCategoryAlgebra = "Algebra",
        guideCategoryTrig = "Trig",
        guideCategoryCalculus = "Calculus",
        guideCategoryControls = "Controls",
        guideLongPressLabel = "Long-press:",
        guideTryInCalculator = "Try in calculator",
        guideEmptyResults = "No keys match your search.",
        sympyReady = "Symbolic engine ready",
        sympyLoading = "Loading SymPy...",
        showStepsCount = { n -> "Show steps ($n)" },
        stepsTitle = "Step-by-step",
        copyLatex = "Copy LaTeX",
        copiedLatex = "LaTeX copied",
        plotInGraph = "Plot in graph",
        openInCalculator = "Open in calculator",
        openInGraph = "Open in graph",
        close = "Close",
        cancel = "Cancel",
        clear = "Clear",
        historyEmpty = "No calculations in history yet.",
        pullForHistory = "Recent history",
        keypadTabAlgebra = "Algebra",
        keypadTabTrig = "Trig",
        keypadTabCalculus = "Calculus",
        keypadTabFunctions = "Functions",
        keypadTabTrigConst = "Trig & Const",
        graphMode2d = "2D",
        graphModePolar = "Polar",
        graphModeParam = "Param",
        graphMode3d = "3D",
        graphModeBode = "Bode",
        controlBode = "Bode",
        controlNyquist = "Nyquist",
        controlPhase = "Phase Portrait",
        bodeCoeffFormatHint = "Descending s-coefficients separated by commas (e.g. 1, 2, 1)",
        bodeNumHint = "coeffs (e.g. 1)",
        bodeDenHint = "coeffs (e.g. 1, 2, 1)",
        bodeErrorEmptyNum = "Num(s) is empty. Enter comma-separated numeric coefficients (e.g. 1, 0).",
        bodeErrorEmptyDen = "Den(s) is empty. Enter comma-separated numeric coefficients (e.g. 1, 2, 1).",
        bodeErrorInvalidNum = { token -> "Invalid coefficient in Num(s): \"$token\". Use comma-separated numbers only." },
        bodeErrorInvalidDen = { token -> "Invalid coefficient in Den(s): \"$token\". Use comma-separated numbers only." },
        bodeErrorNonFiniteNum = { token -> "Non-finite coefficient in Num(s): \"$token\"." },
        bodeErrorNonFiniteDen = { token -> "Non-finite coefficient in Den(s): \"$token\"." },
        bodeErrorZeroDen = "Den(s) cannot have all zero coefficients.",
        addFunction = "Add function",
        derivativeToggle = "f'",
        integralToggle = "∫",
        parametersTitle = "Parameters",
        paramBounds = "Bounds",
        paramMin = "Min",
        paramMax = "Max",
        paramStep = "Step",
        paramValue = "Value",
        apply = "Apply",
        paramBoundsErrorRange = "Max must be greater than Min.",
        paramBoundsErrorStep = "Step must be ≥ 0.",
        paramBoundsErrorNumber = "Enter valid numbers (e.g. -5, 25, pi/2).",
        traceReadout = "Trace",
        graphExportSuccess = "Graph exported as PNG",
        graphExportError = "Failed to export graph PNG",
        dismiss = "Dismiss",
        graph3dErrorBadge = "3D expression error",
        graph3dInvalidDomainError = "Invalid domain: require xMin < xMax and yMin < yMax.",
        toolsTitle = "Tools",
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
        practiceHint = "Hint",
        practiceShowAnswer = "Show answer",
        practiceViewSteps = "View steps",
        practiceExpectedAnswer = "Expected answer",
        practiceSyntaxError = "Syntax error",
        practiceSyntaxErrorDetail = "Check your expression syntax and try again.",
        practiceCommaHint = "Separate multiple roots with commas (e.g. -2, 3)",
        libraryTitle = "Library",
        tabHistory = "History",
        tabFavorites = "Favorites",
        tabFormulas = "Formulas",
        searchHint = "Search expressions or formulas...",
        clearHistory = "Clear history",
        noFavorites = "No favorites saved.",
        undo = "Undo",
        clearHistoryConfirmTitle = "Clear history?",
        clearHistoryConfirmBody = { count ->
            if (count == 1) {
                "This will remove 1 non-favorite calculation. Your favorites will remain saved."
            } else {
                "This will remove $count non-favorite calculations. Your favorites will remain saved."
            }
        },
        historyCleared = { count ->
            if (count == 1) {
                "1 calculation removed from history"
            } else {
                "$count calculations removed from history"
            }
        },
        entryDeleted = "Calculation removed",
        noSearchResults = "No matching results found.",
        clearSearchFilters = "Clear filters",
        addToFavorites = "Add to favorites",
        removeFromFavorites = "Remove from favorites",
        deleteHistoryEntry = "Delete history entry",
        useResult = "Use result",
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
        settingsDarkEmeraldPaletteNote = "Dark Emerald uses a fixed palette; Dynamic Color and Seed Palette are disabled.",
        settingsDynamicColorPaletteNote = "Dynamic Color is active. Tap a palette to switch to that fixed color.",
        pdfExportError = "Could not export PDF.",
        keypadBackspaceDesc = "Backspace",
        keypadCursorLeftDesc = "Move cursor left",
        keypadCursorRightDesc = "Move cursor right",
        keypadCursorUpDesc = "Move cursor up",
        keypadCursorDownDesc = "Move cursor down",
        keypadCollapseDrawerDesc = "Collapse scientific drawer",
        keypadExpandDrawerDesc = "Expand scientific drawer",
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
        keyLabelSpoken = { label -> spokenKeyEn(label) },
        graphSummary2d = { modeLabel, visibleCount, xMin, xMax, yMin, yMax ->
            val curveWord = if (visibleCount == 1) "visible curve" else "visible curves"
            "$modeLabel graph, $visibleCount $curveWord, x from $xMin to $xMax, y from $yMin to $yMax"
        },
        graphSummary3d = { xMin, xMax, yMin, yMax, zSummary ->
            val base = "3D surface graph, x from $xMin to $xMax, y from $yMin to $yMax"
            if (zSummary.isNullOrBlank()) base else "$base, $zSummary"
        },
        graphSummary3dZRange = { zMin, zMax -> "z from $zMin to $zMax" },
        graphSummary3dZConstant = { zVal -> "constant z equal to $zVal" },
        graphSummaryBode = { num, den, detail ->
            val base = "Bode plot, numerator $num, denominator $den"
            if (detail.isNullOrBlank()) base else "$base, $detail"
        },
        graphSummaryBodeFreqRange = { fMin, fMax -> "frequency from $fMin to $fMax rad/s" },
        graphSummaryNyquist = { num, den, pointCount ->
            val base = "Nyquist plot, numerator $num, denominator $den"
            when {
                pointCount == null -> base
                pointCount == 1 -> "$base, 1 point"
                else -> "$base, $pointCount points"
            }
        },
        graphSummaryPhase = { dx, dy, xMin, xMax, yMin, yMax ->
            "Phase Portrait, dx/dt equals $dx, dy/dt equals $dy, x from $xMin to $xMax, y from $yMin to $yMax"
        },
        graphSummaryControlError = "control plot error"
    )

    private fun spokenKeyPt(label: String): String = when (label) {
        "AC" -> "Limpar tudo"
        "( )" -> "Parênteses"
        "(" -> "Abre parênteses"
        ")" -> "Fecha parênteses"
        "%" -> "Por cento"
        "÷", "/" -> "Dividir"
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
        "ⁿ√" -> "Raiz enésima"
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
        "log_□" -> "Logaritmo na base variável"
        "log₂" -> "Logaritmo na base 2"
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
        "÷", "/" -> "Divide"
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
        "ⁿ√" -> "Nth root"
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
        "log_□" -> "Logarithm with custom base"
        "log₂" -> "Base-2 logarithm"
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

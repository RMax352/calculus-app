package com.ahmed.calculus.ui.screens.tools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.expr.OpKind
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympyStep
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.components.MathKeypad

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    settings: AppSettings,
    sympyBridge: SympyBridge,
    translator: Translator,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlotInGraph: (String) -> Unit,
    onOpenInCalculator: (String) -> Unit,
) {
    val vm: ToolsViewModel = viewModel()
    val state by vm.uiState.collectAsStateWithLifecycle()
    val sympyReady by sympyBridge.isReady.collectAsStateWithLifecycle()
    val strings = AppStrings.forLanguage(settings.language.code)
    val lang = settings.language.code
    val isPt = lang.startsWith("pt")
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        keyboardController?.hide()
    }
    LaunchedEffect(state.keypadVisible) {
        if (state.keypadVisible) keyboardController?.hide()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = strings.toolsTitle)
                    }
                },
                title = {
                    Text(
                        text = strings.toolsTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = strings.navSettings)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (!sympyReady) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Tool Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    ToolTab.MULTI to strings.toolMultiIntegral,
                    ToolTab.MATRIX to strings.toolMatrix,
                    ToolTab.ODE_TRANS to strings.toolOdeLaplace,
                    ToolTab.UNITS to strings.toolUnits,
                    ToolTab.PRACTICE to strings.toolPractice
                )
                tabs.forEach { (tab, label) ->
                    FilterChip(
                        selected = state.activeTab == tab,
                        onClick = { vm.selectTab(tab) },
                        label = { Text(label, maxLines = 1) }
                    )
                }
            }

            // Scrollable main content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (state.activeTab) {
                    ToolTab.MULTI -> MultiIntegralSection(
                        state = state,
                        strings = strings,
                        isPt = isPt,
                        onSelectCoord = vm::setMultiCoord,
                        onToggle3d = vm::toggle3dCartesian,
                        onEditIntegrand = vm::editMultiIntegrand,
                        onEditBound = vm::editMultiBound,
                        onCompute = { vm.computeMulti(sympyBridge, lang) },
                        onSwapOrder = { vm.swapMultiOrder(sympyBridge, lang) }
                    )
                    ToolTab.MATRIX -> MatrixSection(
                        state = state,
                        strings = strings,
                        isPt = isPt,
                        onResize = vm::resizeMatrix,
                        onEditCell = vm::editMatrixCell,
                        onSelectOp = vm::selectMatrixOp,
                        onCompute = { vm.computeMatrix(sympyBridge, lang) }
                    )
                    ToolTab.ODE_TRANS -> OdeTransformSection(
                        state = state,
                        strings = strings,
                        isPt = isPt,
                        onSelectOp = vm::selectOdeOp,
                        onSelectPreset = vm::setOdePreset,
                        onEditExpr = vm::editOdeExpr,
                        onCompute = { vm.computeOdeOrTransform(sympyBridge, lang) }
                    )
                    ToolTab.UNITS -> UnitsSection(
                        state = state,
                        strings = strings,
                        isPt = isPt,
                        onSelectCategory = vm::selectUnitCategory,
                        onSelectFrom = vm::setUnitFrom,
                        onSelectTo = vm::setUnitTo,
                        onSwapUnits = vm::swapUnits,
                        onDigit = vm::appendUnitDigit,
                        onCompute = { vm.computeUnits(sympyBridge, lang) }
                    )
                    ToolTab.PRACTICE -> PracticeSection(
                        state = state,
                        strings = strings,
                        isPt = isPt,
                        translator = translator,
                        lang = lang,
                        onSelectTopic = vm::selectPracticeTopic,
                        onSelectLevel = vm::selectPracticeLevel,
                        onNewProblem = { vm.generatePracticeProblem(sympyBridge, lang) },
                        onEditAnswer = vm::editPracticeAnswer,
                        onCheckAnswer = { vm.checkPracticeAnswer(sympyBridge, lang) }
                    )
                }

                if (state.isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (isPt) "Calculando..." else "Computing...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                // Shared SymPy Result card for Multi / Matrix / ODE / Units
                if (state.activeTab != ToolTab.PRACTICE) {
                    state.result?.let { res ->
                        val cleanRes = translator.translateSympyResult(res, lang)
                        val plotExpr = when (state.activeTab) {
                            ToolTab.MULTI -> state.multiIntegrand
                            ToolTab.ODE_TRANS -> cleanRes.result.takeIf { it.isNotBlank() && !cleanRes.error }
                            else -> null
                        }
                        val calcExpr = when (state.activeTab) {
                            ToolTab.MULTI -> state.multiIntegrand
                            ToolTab.ODE_TRANS -> state.odeExpr
                            else -> cleanRes.result.takeIf { it.isNotBlank() && !cleanRes.error }
                        }
                        SympyResultCard(
                            result = cleanRes,
                            strings = strings,
                            isPt = isPt,
                            plotCandidate = plotExpr,
                            calcCandidate = calcExpr,
                            onPlotInGraph = onPlotInGraph,
                            onOpenInCalculator = onOpenInCalculator
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
            }

            // Dedicated MathKeypad Dock (never system QWERTY keyboard)
            AnimatedVisibility(visible = state.keypadVisible && state.activeTab != ToolTab.UNITS) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(top = 6.dp, bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .horizontalScroll(rememberScrollState())
                        ) {
                            LatexView(
                                tex = state.activeEditorLatex.ifBlank { "\\fgcolor{#FFA451}{\\vert}" },
                                textSizeSp = 18f,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalIconButton(onClick = vm::hideKeypad) {
                            Icon(Icons.Rounded.Check, contentDescription = strings.close)
                        }
                    }

                    // Contextual variable chips for Tools (r, theta, phi, rho, z, s, w, n, ', =)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val extraVars = when (state.activeTab) {
                            ToolTab.MULTI -> listOf("z", "r", "theta", "phi", "rho")
                            ToolTab.ODE_TRANS -> listOf("s", "w", "n", "z")
                            ToolTab.MATRIX -> listOf("a", "b", "k")
                            ToolTab.PRACTICE -> listOf("x", "a", "b")
                            ToolTab.UNITS -> emptyList()
                        }
                        extraVars.forEach { v ->
                            val label = when (v) {
                                "theta" -> "θ"
                                "phi" -> "φ"
                                "rho" -> "ρ"
                                else -> v
                            }
                            FilterChip(
                                selected = false,
                                onClick = { vm.onInsertToken(MathKeyToken.Variable(v)) },
                                label = { Text(label) }
                            )
                        }
                        if (state.activeTab == ToolTab.ODE_TRANS) {
                            FilterChip(
                                selected = false,
                                onClick = vm::onInsertPrime,
                                label = { Text("'") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { vm.onInsertToken(MathKeyToken.Operator(OpKind.EQ)) },
                                label = { Text("=") }
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { vm.onInsertToken(MathKeyToken.MoveLeft) },
                            label = { Text("◀") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { vm.onInsertToken(MathKeyToken.MoveRight) },
                            label = { Text("▶") }
                        )
                    }

                    MathKeypad(
                        keyShapeStyle = settings.keyShapeStyle,
                        hapticsEnabled = settings.hapticsEnabled,
                        showGraphKeys = true,
                        showCalculusStrip = false,
                        decimalSeparator = settings.decimalSeparator,
                        isSolving = state.isLoading,
                        onInsertToken = vm::onInsertToken,
                        onBackspace = vm::onBackspace,
                        onClear = vm::onClearEditor,
                        onSubmit = { vm.onKeypadSubmit(sympyBridge, lang) }
                    )
                }
            }
        }
    }
}

// =============================================================================
// Tool 1: Multiple Integrals
// =============================================================================

@Composable
private fun MultiIntegralSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectCoord: (MultiCoord) -> Unit,
    onToggle3d: () -> Unit,
    onEditIntegrand: () -> Unit,
    onEditBound: (Int, Boolean) -> Unit,
    onCompute: () -> Unit,
    onSwapOrder: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.coordinates,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    MultiCoord.CART to strings.coordCart,
                    MultiCoord.POLAR to strings.coordPolar,
                    MultiCoord.CYL to strings.coordCyl,
                    MultiCoord.SPH to strings.coordSph
                ).forEach { (c, label) ->
                    FilterChip(
                        selected = state.multiCoord == c,
                        onClick = { onSelectCoord(c) },
                        label = { Text(label) }
                    )
                }
                if (state.multiCoord == MultiCoord.CART) {
                    FilterChip(
                        selected = state.multiBounds.size == 3,
                        onClick = onToggle3d,
                        label = { Text(if (state.multiBounds.size == 3) "3D (dx dy dz)" else "2D (dx dy)") }
                    )
                }
            }

            // Integrand field
            Text(
                text = if (isPt) "Integrando f" else "Integrand f",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ClickableLatexField(
                rawExpr = state.multiIntegrand,
                isActive = state.keypadVisible && state.multiEditTarget == MultiEditTarget.INTEGRAND,
                onClick = onEditIntegrand
            )

            // Bounds (inner to outer)
            Text(
                text = if (isPt) "Limites (de dentro para fora)" else "Bounds (inner to outer)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.multiBounds.forEachIndexed { idx, bound ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "d${bound.variable}",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ClickableLatexField(
                            rawExpr = bound.lo,
                            isActive = state.keypadVisible &&
                                state.multiEditTarget == MultiEditTarget.BOUND_LO &&
                                state.multiEditBoundIndex == idx,
                            onClick = { onEditBound(idx, false) }
                        )
                    }
                    Text("→", style = MaterialTheme.typography.bodyMedium)
                    Box(modifier = Modifier.weight(1f)) {
                        ClickableLatexField(
                            rawExpr = bound.hi,
                            isActive = state.keypadVisible &&
                                state.multiEditTarget == MultiEditTarget.BOUND_HI &&
                                state.multiEditBoundIndex == idx,
                            onClick = { onEditBound(idx, true) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCompute,
                    modifier = Modifier.weight(1f),
                    enabled = !state.isLoading
                ) {
                    Text(strings.compute)
                }
                if (state.multiCoord == MultiCoord.CART && state.multiBounds.size == 2) {
                    FilledTonalButton(
                        onClick = onSwapOrder,
                        enabled = !state.isLoading
                    ) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(strings.swapOrder)
                    }
                }
            }
        }
    }
}

// =============================================================================
// Tool 2: Matrices
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatrixSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onResize: (Int, Int) -> Unit,
    onEditCell: (Int, Int) -> Unit,
    onSelectOp: (String) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Dimension controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DimensionStepper(
                    label = "${strings.matrixRows}: ${state.matrixRows}",
                    canMinus = state.matrixRows > 1,
                    canPlus = state.matrixRows < 5,
                    onMinus = { onResize(-1, 0) },
                    onPlus = { onResize(1, 0) }
                )
                DimensionStepper(
                    label = "${strings.matrixCols}: ${state.matrixCols}",
                    canMinus = state.matrixCols > 1,
                    canPlus = state.matrixCols < 5,
                    onMinus = { onResize(0, -1) },
                    onPlus = { onResize(0, 1) }
                )
            }

            // Visual editable M x N grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (r in 0 until state.matrixRows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (c in 0 until state.matrixCols) {
                            val valText = state.matrixGrid.getOrNull(r)?.getOrNull(c) ?: "0"
                            val isEditing = state.keypadVisible && state.editingCell == (r to c)
                            Surface(
                                onClick = { onEditCell(r, c) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .border(
                                        width = if (isEditing) 1.5.dp else 1.dp,
                                        color = if (isEditing) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isEditing) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = valText.ifBlank { "0" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Matrix operations
            val ops = listOf(
                "det" to "det(A)",
                "inv" to "A⁻¹",
                "rref" to "RREF",
                "eig" to if (isPt) "Autovalores (eig)" else "Eigen (eig)",
                "rank" to if (isPt) "Posto (rank)" else "Rank",
                "transpose" to "Aᵀ"
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.selectedMatrixOp == op,
                        onClick = { onSelectOp(op) },
                        label = { Text(label) }
                    )
                }
            }

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

@Composable
private fun DimensionStepper(
    label: String,
    canMinus: Boolean,
    canPlus: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onMinus, enabled = canMinus, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Remove, contentDescription = null)
        }
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = onPlus, enabled = canPlus, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null)
        }
    }
}

// =============================================================================
// Tool 3: ODEs & Transforms
// =============================================================================

@Composable
private fun OdeTransformSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectOp: (String) -> Unit,
    onSelectPreset: (String) -> Unit,
    onEditExpr: () -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val ops = listOf(
                "ode" to if (isPt) "EDO" else "ODE",
                "laplace" to "Laplace",
                "ilaplace" to "L⁻¹",
                "ftrans" to "Fourier",
                "iftrans" to "F⁻¹",
                "ztrans" to "Z",
                "iztrans" to "Z⁻¹"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ops.forEach { (op, label) ->
                    FilterChip(
                        selected = state.odeOp == op,
                        onClick = { onSelectOp(op) },
                        label = { Text(label) }
                    )
                }
            }

            val presets = when (state.odeOp) {
                "ode" -> listOf("y'+y=0", "y''+4*y=0", "y'-2*x*y=0", "y'+2*y=e^(-x)")
                "laplace" -> listOf("t^2*e^(-3*t)", "sin(2*t)", "cos(3*t)*e^(-t)")
                "ilaplace" -> listOf("1/(s^2+4)", "s/(s^2+2*s+5)", "1/(s*(s+1))")
                "ftrans" -> listOf("e^(-abs(t))", "e^(-t^2)")
                "iftrans" -> listOf("1/(1+w^2)", "e^(-w^2)")
                "ztrans" -> listOf("2^n", "n*(1/2)^n", "cos(n*pi/3)")
                "iztrans" -> listOf("z/(z-2)", "z/((z-1)*(z-2))")
                else -> emptyList()
            }
            if (presets.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = { onSelectPreset(preset) },
                            label = { Text(preset, maxLines = 1) }
                        )
                    }
                }
            }

            ClickableLatexField(
                rawExpr = state.odeExpr,
                isActive = state.keypadVisible,
                onClick = onEditExpr
            )

            Button(
                onClick = onCompute,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Text(strings.compute)
            }
        }
    }
}

// =============================================================================
// Tool 4: Units (Pure numeric keypad + unit chips, zero QWERTY keyboard)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitsSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    onSelectCategory: (UnitCategory) -> Unit,
    onSelectFrom: (String) -> Unit,
    onSelectTo: (String) -> Unit,
    onSwapUnits: () -> Unit,
    onDigit: (String) -> Unit,
    onCompute: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val catLabels = listOf(
                UnitCategory.LENGTH to if (isPt) "Comprimento" else "Length",
                UnitCategory.SPEED to if (isPt) "Velocidade" else "Speed",
                UnitCategory.TEMP to if (isPt) "Temperatura" else "Temperature",
                UnitCategory.PRESSURE to if (isPt) "Pressão" else "Pressure",
                UnitCategory.MASS to if (isPt) "Massa" else "Mass",
                UnitCategory.ENERGY to if (isPt) "Energia" else "Energy"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                catLabels.forEach { (cat, label) ->
                    FilterChip(
                        selected = state.unitCategory == cat,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(label) }
                    )
                }
            }

            // Value readout
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.unitValue.ifBlank { "0" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${state.unitFrom} → ${state.unitTo}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // From -> To unit chips
            Text(
                text = if (isPt) "De:" else "From:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.unitCategory.units.forEach { u ->
                    FilterChip(
                        selected = state.unitFrom == u,
                        onClick = { onSelectFrom(u) },
                        label = { Text(u) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isPt) "Para:" else "To:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalIconButton(onClick = onSwapUnits, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.unitCategory.units.forEach { u ->
                    FilterChip(
                        selected = state.unitTo == u,
                        onClick = { onSelectTo(u) },
                        label = { Text(u) }
                    )
                }
            }

            // Dedicated inline numeric keypad
            val rows = listOf(
                listOf("7", "8", "9", "DEL"),
                listOf("4", "5", "6", "AC"),
                listOf("1", "2", "3", "-"),
                listOf("0", ".", "=")
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { key ->
                            val weight = if (key == "=") 2f else 1f
                            val isAction = key == "="
                            Surface(
                                onClick = {
                                    if (isAction) onCompute() else onDigit(key)
                                },
                                modifier = Modifier
                                    .weight(weight)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = if (isAction) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (key == "DEL") {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Backspace,
                                            contentDescription = "Backspace",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text(
                                            text = if (isAction) strings.compute else key,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isAction) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// Tool 5: Practice
// =============================================================================

@Composable
private fun PracticeSection(
    state: ToolsUiState,
    strings: UiStrings,
    isPt: Boolean,
    translator: Translator,
    lang: String,
    onSelectTopic: (String) -> Unit,
    onSelectLevel: (Int) -> Unit,
    onNewProblem: () -> Unit,
    onEditAnswer: () -> Unit,
    onCheckAnswer: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val topics = listOf(
                "diff" to if (isPt) "Derivadas" else "Derivatives",
                "int" to if (isPt) "Integrais" else "Integrals",
                "limit" to if (isPt) "Limites" else "Limits",
                "solve" to if (isPt) "Equações" else "Equations"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                topics.forEach { (t, label) ->
                    FilterChip(
                        selected = state.practiceTopic == t,
                        onClick = { onSelectTopic(t) },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val levels = listOf(
                    1 to if (isPt) "Fácil" else "Easy",
                    2 to if (isPt) "Médio" else "Medium",
                    3 to if (isPt) "Difícil" else "Hard"
                )
                levels.forEach { (lv, label) ->
                    FilterChip(
                        selected = state.practiceLevel == lv,
                        onClick = { onSelectLevel(lv) },
                        label = { Text(label) }
                    )
                }
            }

            Button(
                onClick = onNewProblem,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.practiceNewProblem)
            }

            if (state.practiceProblemExpr.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = Translator.sanitizeZeroArabic(
                                translator.translateText(state.practiceProblemText, lang)
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val cleanTex = remember(state.practiceProblemExpr) {
                            runCatching {
                                val raw = state.practiceProblemExpr.substringBefore('@')
                                val buf = ExprBuffer()
                                buf.setExpression(raw)
                                buf.toLatex(showCursor = false)
                            }.getOrElse { state.practiceProblemExpr }
                        }
                        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            LatexView(
                                tex = cleanTex,
                                textSizeSp = 20f,
                                displayMode = true,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Text(
                    text = if (isPt) "Sua resposta:" else "Your answer:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ClickableLatexField(
                    rawExpr = state.practiceUserAnswer,
                    isActive = state.keypadVisible,
                    onClick = onEditAnswer
                )

                Button(
                    onClick = onCheckAnswer,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isLoading && state.practiceUserAnswer.isNotBlank()
                ) {
                    Text(strings.practiceCheckAnswer)
                }
            }

            state.practiceCheckResult?.let { chk ->
                val clean = translator.translateSympyResult(chk, lang)
                val isOk = clean.correct
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOk) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (isOk) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isOk) strings.practiceCorrect else strings.practiceIncorrect,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (clean.expected.isNotBlank()) {
                            val expTex = remember(clean.expected) {
                                runCatching {
                                    val buf = ExprBuffer()
                                    buf.setExpression(clean.expected)
                                    buf.toLatex(showCursor = false)
                                }.getOrElse { clean.expected }
                            }
                            LatexView(
                                tex = expTex,
                                textSizeSp = 18f,
                                color = if (isOk) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// Shared UI Helpers
// =============================================================================

@Composable
private fun ClickableLatexField(
    rawExpr: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val tex = remember(rawExpr) {
        if (rawExpr.isBlank()) {
            "\\square"
        } else {
            runCatching {
                val buf = ExprBuffer()
                buf.setExpression(rawExpr)
                buf.toLatex(showCursor = false).ifBlank { "\\square" }
            }.getOrElse { rawExpr }
        }
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .horizontalScroll(rememberScrollState())
        ) {
            LatexView(
                tex = tex,
                textSizeSp = 18f,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SympyResultCard(
    result: SympyResult,
    strings: UiStrings,
    isPt: Boolean,
    plotCandidate: String?,
    calcCandidate: String?,
    onPlotInGraph: (String) -> Unit,
    onOpenInCalculator: (String) -> Unit
) {
    var expandedSteps by remember(result) { mutableStateOf(true) }
    val isError = result.error || !result.ok

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = result.title.ifBlank { if (isPt) "Resultado" else "Result" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                if (result.check.isNotBlank()) {
                    Text(
                        text = result.check,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            if (result.latex.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    LatexView(
                        tex = result.latex,
                        textSizeSp = 22f,
                        displayMode = true,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (result.result.isNotBlank()) {
                Text(
                    text = result.result,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
            if (result.decimal.isNotBlank()) {
                Text(
                    text = "≈ ${result.decimal}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (result.steps.isNotEmpty()) {
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedSteps = !expandedSteps }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.showStepsCount(result.steps.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                AnimatedVisibility(visible = expandedSteps) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        result.steps.forEachIndexed { idx, step ->
                            StepRow(index = idx + 1, step = step, strings = strings)
                        }
                    }
                }
            }

            if (!isError && (plotCandidate != null || calcCandidate != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (calcCandidate != null) {
                        OutlinedButton(
                            onClick = { onOpenInCalculator(calcCandidate) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.openInCalculator, maxLines = 1)
                        }
                    }
                    if (plotCandidate != null) {
                        OutlinedButton(
                            onClick = { onPlotInGraph(plotCandidate) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.plotInGraph, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepRow(
    index: Int,
    step: SympyStep,
    strings: UiStrings
) {
    var showWhy by remember(step) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$index. ${step.rule.ifBlank { step.en }}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (step.why.isNotBlank() || step.whyEn.isNotBlank()) {
                    IconButton(
                        onClick = { showWhy = !showWhy },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Rounded.HelpOutline,
                            contentDescription = strings.whyRuleTitle,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (step.segs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    step.segs.forEach { seg ->
                        if (seg.k == "m") {
                            Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                LatexView(
                                    tex = seg.v,
                                    textSizeSp = 15f,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        } else if (seg.v.isNotBlank()) {
                            Text(
                                text = seg.v,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            } else if (step.t.isNotBlank()) {
                Text(
                    text = step.t,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            AnimatedVisibility(visible = showWhy) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = step.why.ifBlank { step.whyEn },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

package com.ahmed.calculus.ui.components

import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.export.SolutionExporter
import com.ahmed.calculus.core.export.resolveStepHeaderTitle
import com.ahmed.calculus.core.export.resolveStepLaymanText
import com.ahmed.calculus.core.export.resolveStepMicroSteps
import com.ahmed.calculus.core.export.resolveStepRuleTitle
import com.ahmed.calculus.core.export.resolveVerificationText
import com.ahmed.calculus.core.format.NumberFormatter
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympyStep
import com.ahmed.calculus.ui.theme.LocalCalculusColors
import com.ahmed.calculus.ui.theme.LocalCalculusDesignTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class StepsDisplayMode {
    DIDACTIC,
    SUMMARY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepsBottomSheet(
    result: SympyResult,
    strings: UiStrings,
    graphHandoff: GraphHandoffPayload?,
    onDismiss: () -> Unit,
    onPlotInGraph: (GraphHandoffPayload) -> Unit,
    settings: AppSettings = AppSettings()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val isPt = strings.stepsTitle == AppStrings.PtBr.stepsTitle

    var displayMode by rememberSaveable { mutableStateOf(StepsDisplayMode.DIDACTIC) }
    var copied by remember { mutableStateOf(false) }
    var exportingPdf by remember { mutableStateOf(false) }
    var pdfExportError by remember(result) { mutableStateOf(false) }
    val expandedMicroSteps = remember(result) { mutableStateMapOf<Int, Boolean>() }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val tokens = LocalCalculusDesignTokens.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.sheetContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            // 1. Header: Title + LaTeX Problem Statement (fallback to result.title)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = strings.stepsTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (result.problemLatex.isNotBlank()) {
                        if (result.title.isNotBlank()) {
                            val headerLabel = remember(result.title, result.problemLatex) {
                                resolveStepHeaderTitle(result.title, result.problemLatex)
                            }
                            Text(
                                text = headerLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            LatexView(
                                tex = result.problemLatex,
                                textSizeSp = 16.5f,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (result.title.isNotBlank()) {
                        Text(
                            text = result.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.close
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Segmented Mode Toggle: Didático (default) | Resumido
            val modes = remember(isPt) {
                listOf(
                    StepsDisplayMode.DIDACTIC to if (isPt) "Didático" else "Didactic",
                    StepsDisplayMode.SUMMARY to if (isPt) "Resumido" else "Summary"
                )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { idx, (mode, label) ->
                    SegmentedButton(
                        selected = displayMode == mode,
                        onClick = { displayMode = mode },
                        shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = LocalCalculusColors.current.subtleBorder)

            // 2. Scrollable Content: Result & Verification, Actions, Steps List (Didático vs Resumido), Sections
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (displayMode == StepsDisplayMode.DIDACTIC) 12.dp else 8.dp)
            ) {
                item(key = "result_summary") {
                    // Result & Verification Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (result.rootsTex.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    LatexView(
                                        tex = result.rootsTex,
                                        textSizeSp = 20f,
                                        color = MaterialTheme.colorScheme.primary,
                                        displayMode = true
                                    )
                                }
                            } else if (result.latex.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    LatexView(
                                        tex = result.latex,
                                        textSizeSp = 22f,
                                        color = MaterialTheme.colorScheme.primary,
                                        displayMode = true
                                    )
                                }
                            } else if (result.result.isNotBlank()) {
                                Text(
                                    text = result.result,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            val formattedDecimal = NumberFormatter.formatDecimalString(result.decimal, settings)
                            if (formattedDecimal.isNotBlank()) {
                                Text(
                                    text = "≈ $formattedDecimal",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val verif = resolveVerificationText(result, isPt)

                            if (verif.isNotBlank() || result.verificationLatex.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = tokens.verificationAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            MixedLatexText(
                                                text = verif.ifBlank {
                                                    if (isPt) "Verificação simbólica" else "Symbolic verification"
                                                },
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                textSizeSp = 13f,
                                                mathSizeSp = 14f,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        if (result.verificationLatex.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState())
                                            ) {
                                                LatexView(
                                                    tex = result.verificationLatex,
                                                    textSizeSp = 14.5f,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "action_row") {
                    // Action Row: Copiar LaTeX | Plotar | PDF
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val texToCopy = result.latex.ifBlank { result.result }
                        if (texToCopy.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        clipboard.setClipEntry(
                                            ClipEntry(ClipData.newPlainText("LaTeX", texToCopy))
                                        )
                                        copied = true
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (copied) strings.copiedLatex else strings.copyLatex,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (graphHandoff != null) {
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    onPlotInGraph(graphHandoff)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isPt) "Plotar" else "Plot",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                if (!exportingPdf) {
                                    scope.launch {
                                        exportingPdf = true
                                        pdfExportError = false
                                        try {
                                            val exported = SolutionExporter.shareSolutionPdf(
                                            context = context,
                                            result = result,
                                            isPt = isPt,
                                            settings = settings
                                        )
                                            if (!exported) {
                                                pdfExportError = true
                                            }
                                        } finally {
                                            exportingPdf = false
                                        }
                                    }
                                }
                            },
                            enabled = !exportingPdf,
                            modifier = Modifier.weight(0.85f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            if (exportingPdf) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = if (isPt) "Exportar PDF" else "Export PDF",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PDF",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (pdfExportError) {
                    item(key = "pdf_export_error") {
                        PdfExportErrorBanner(
                            message = strings.pdfExportError,
                            closeDescription = strings.close,
                            onDismiss = { pdfExportError = false }
                        )
                    }
                }
                itemsIndexed(result.steps) { index, step ->
                    if (displayMode == StepsDisplayMode.DIDACTIC) {
                        DidacticStepCard(
                            index = index,
                            step = step,
                            isPt = isPt,
                            isMicroExpanded = expandedMicroSteps[index] == true,
                            onToggleMicro = {
                                expandedMicroSteps[index] = !(expandedMicroSteps[index] ?: false)
                            }
                        )
                    } else {
                        SummaryStepCard(
                            index = index,
                            step = step,
                            isPt = isPt
                        )
                    }
                }

                if (result.sections.isNotEmpty()) {
                    itemsIndexed(result.sections) { _, sec ->
                        SymbolicSectionCard(
                            section = sec,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            cornerRadius = 16.dp,
                            contentPadding = 12.dp,
                            latexSizeSp = 17f,
                            titleStyle = MaterialTheme.typography.titleSmall,
                            showBorder = true
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun DidacticStepCard(
    index: Int,
    step: SympyStep,
    isPt: Boolean,
    isMicroExpanded: Boolean,
    onToggleMicro: () -> Unit
) {
    val ruleTitle = remember(step.rule, index, isPt) {
        resolveStepRuleTitle(step.rule, index, isPt)
    }
    val layman = resolveStepLaymanText(step, isPt)

    val hasFormulaOrSub = step.formulaLatex.isNotBlank() || step.substitutionLatex.isNotBlank()
    val microSteps = remember(step.how, step.howEn, isPt) {
        resolveStepMicroSteps(step, isPt)
    }

    val tokens = LocalCalculusDesignTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.didacticCardCornerRadius),
        color = tokens.didacticCardContainer,
        border = BorderStroke(1.dp, tokens.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(tokens.didacticCardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Number badge + semantic step.rule
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Box(
                        modifier = Modifier.size(26.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = ruleTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Feynman Layman explanation
            if (layman.isNotBlank()) {
                MixedLatexText(
                    text = layman,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    mathSizeSp = 16f
                )
            }

            // Tonal Rule & Substitution sub-card
            if (hasFormulaOrSub) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (step.formulaLatex.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isPt) "Regra / Fórmula" else "Rule / Formula",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    LatexView(
                                        tex = step.formulaLatex,
                                        textSizeSp = 15f,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        displayMode = false
                                    )
                                }
                            }
                        }

                        if (step.substitutionLatex.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = if (isPt) "Substituição" else "Substitution",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    LatexView(
                                        tex = step.substitutionLatex,
                                        textSizeSp = 15f,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        displayMode = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Main equation transformation inside highlighted horizontally-scrollable box
            val hasEquationContent = step.stepLatex.isNotBlank() ||
                step.segs.isNotEmpty() ||
                step.t.isNotBlank() ||
                step.en.isNotBlank()
            if (hasEquationContent) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (step.stepLatex.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                LatexView(
                                    tex = step.stepLatex,
                                    textSizeSp = 17.5f,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    displayMode = true
                                )
                            }
                        } else {
                            StepFallbackContent(
                                step = step,
                                isPt = isPt,
                                mathSizeSp = 17f,
                                textSizeSp = 14f
                            )
                        }
                    }
                }
            }

            // Expandable micro-steps (step.how)
            if (microSteps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val microStateDesc = if (isMicroExpanded) {
                        if (isPt) AppStrings.PtBr.expandedState else AppStrings.En.expandedState
                    } else {
                        if (isPt) AppStrings.PtBr.collapsedState else AppStrings.En.collapsedState
                    }
                    Row(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .semantics { stateDescription = microStateDesc }
                            .clickable(role = Role.Button, onClick = onToggleMicro)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isMicroExpanded) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isPt) {
                                "Subpassos algébricos (${microSteps.size})"
                            } else {
                                "Algebraic micro-steps (${microSteps.size})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    AnimatedVisibility(
                        visible = isMicroExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (sub in microSteps) {
                                    MixedLatexText(
                                        text = "• $sub",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textSizeSp = 13f,
                                        mathSizeSp = 14.5f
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

@Composable
private fun SummaryStepCard(
    index: Int,
    step: SympyStep,
    isPt: Boolean
) {
    val ruleTitle = remember(step.rule, index, isPt) {
        resolveStepRuleTitle(step.rule, index, isPt)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "[${index + 1}] $ruleTitle",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            if (step.stepLatex.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    LatexView(
                        tex = step.stepLatex,
                        textSizeSp = 17f,
                        color = MaterialTheme.colorScheme.onSurface,
                        displayMode = true
                    )
                }
            } else {
                StepFallbackContent(
                    step = step,
                    isPt = isPt,
                    mathSizeSp = 17f,
                    textSizeSp = 13.5f
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepFallbackContent(
    step: SympyStep,
    isPt: Boolean,
    mathSizeSp: Float,
    textSizeSp: Float
) {
    if (step.segs.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            for (seg in step.segs) {
                if (seg.k == "m") {
                    Box(
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        LatexView(
                            tex = seg.v,
                            textSizeSp = mathSizeSp,
                            color = MaterialTheme.colorScheme.onSurface,
                            displayMode = false
                        )
                    }
                } else if (seg.v.isNotBlank()) {
                    MixedLatexText(
                        text = seg.v,
                        color = MaterialTheme.colorScheme.onSurface,
                        textSizeSp = textSizeSp,
                        mathSizeSp = mathSizeSp
                    )
                }
            }
        }
    } else {
        val fallbackText = if (isPt) step.t else step.en.ifBlank { step.t }
        if (fallbackText.isNotBlank()) {
            MixedLatexText(
                text = fallbackText,
                color = MaterialTheme.colorScheme.onSurface,
                textSizeSp = textSizeSp,
                mathSizeSp = mathSizeSp
            )
        }
    }
}

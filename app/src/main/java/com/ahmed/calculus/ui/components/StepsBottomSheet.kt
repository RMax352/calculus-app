package com.ahmed.calculus.ui.components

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
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.export.SolutionExporter
import com.ahmed.calculus.core.format.NumberFormatter
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympyStep
import com.ahmed.calculus.ui.theme.LocalCalculusColors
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
    graphableExpr: String?,
    onDismiss: () -> Unit,
    onPlotInGraph: (String) -> Unit,
    settings: AppSettings = AppSettings()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isPt = strings.stepsTitle == AppStrings.PtBr.stepsTitle

    var displayMode by rememberSaveable { mutableStateOf(StepsDisplayMode.DIDACTIC) }
    var copied by remember { mutableStateOf(false) }
    var exportingPdf by remember { mutableStateOf(false) }
    var exportError by remember { mutableStateOf<String?>(null) }
    val expandedMicroSteps = remember { mutableStateMapOf<Int, Boolean>() }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    LaunchedEffect(exportError) {
        if (exportError != null) {
            delay(4000)
            exportError = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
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
                            Text(
                                text = result.title,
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

            Spacer(modifier = Modifier.height(10.dp))

            // 2. Result & Verification Card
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

                    val verifPrimary = result.verificationText.ifBlank {
                        if (isPt) result.verificationPt else result.verificationEn
                    }
                    val sanitizedCheck = result.check.trim().let { raw ->
                        if (raw == "✓" || raw.equals("ok", ignoreCase = true)) {
                            if (isPt) {
                                "Resultado verificado simbolicamente"
                            } else {
                                "Symbolically verified result"
                            }
                        } else {
                            raw
                        }
                    }
                    val verif = verifPrimary.ifBlank { sanitizedCheck }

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
                                        tint = MaterialTheme.colorScheme.primary,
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

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Action Row: Copiar LaTeX | Plotar | PDF
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val texToCopy = result.latex.ifBlank { result.result }
                if (texToCopy.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(texToCopy))
                            copied = true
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

                if (!graphableExpr.isNullOrBlank()) {
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onPlotInGraph(graphableExpr)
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
                                exportError = null
                                try {
                                    val ok = SolutionExporter.shareSolutionPdf(context, result, isPt)
                                    if (!ok) {
                                        exportError = if (isPt) {
                                            "Não foi possível exportar o PDF."
                                        } else {
                                            "Could not export PDF."
                                        }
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
                            contentDescription = "PDF",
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

            AnimatedVisibility(visible = exportError != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = exportError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = LocalCalculusColors.current.subtleBorder)

            // 4. Steps List (Didático vs Resumido)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (displayMode == StepsDisplayMode.DIDACTIC) 12.dp else 8.dp)
            ) {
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
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (sec.title.isNotBlank()) {
                                    Text(
                                        text = sec.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (sec.latex.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        LatexView(
                                            tex = sec.latex,
                                            textSizeSp = 17f,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                } else if (sec.value.isNotBlank()) {
                                    MixedLatexText(
                                        text = sec.value,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

private fun semanticRuleTitle(rawRule: String, index: Int, isPt: Boolean): String {
    val trimmed = rawRule.trim()
    val isBareGeneric = trimmed.isEmpty() ||
        trimmed.equals("Passo", ignoreCase = true) ||
        trimmed.equals("Step", ignoreCase = true)
    return if (isBareGeneric) {
        if (isPt) "Etapa ${index + 1}" else "Step ${index + 1}"
    } else {
        trimmed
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
        semanticRuleTitle(step.rule, index, isPt)
    }
    val layman = step.laymanText
        .ifBlank { if (isPt) step.laymanPt else step.laymanEn }
        .ifBlank { if (isPt) step.why else step.whyEn.ifBlank { step.why } }

    val hasFormulaOrSub = step.formulaLatex.isNotBlank() || step.substitutionLatex.isNotBlank()
    val microSteps = remember(step.how, step.howEn, isPt) {
        val rawList = if (isPt) step.how else step.howEn.ifEmpty { step.how }
        rawList.filter { it.isNotBlank() }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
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
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Feynman Layman explanation
            if (layman.isNotBlank()) {
                MixedLatexText(
                    text = layman,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textSizeSp = 14f,
                    mathSizeSp = 15f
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
            val hasEquationContent = step.stepLatex.isNotBlank() || step.segs.isNotEmpty() || step.t.isNotBlank()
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
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleMicro)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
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
        semanticRuleTitle(step.rule, index, isPt)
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
    } else if (step.t.isNotBlank()) {
        MixedLatexText(
            text = step.t,
            color = MaterialTheme.colorScheme.onSurface,
            textSizeSp = textSizeSp,
            mathSizeSp = mathSizeSp
        )
    }
}

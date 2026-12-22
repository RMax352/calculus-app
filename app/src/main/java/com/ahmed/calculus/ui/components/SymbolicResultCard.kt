package com.ahmed.calculus.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.handoff.CalculatorHandoffPayload
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympySection
import com.ahmed.calculus.ui.theme.LocalCalculusColors

@Composable
fun SymbolicSectionCard(
    section: SympySection,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    cornerRadius: Dp = 12.dp,
    contentPadding: Dp = 10.dp,
    latexSizeSp: Float = 16f,
    titleStyle: TextStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
    showBorder: Boolean = false
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = if (showBorder) {
            BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (section.title.isNotBlank()) {
                Text(
                    text = section.title,
                    style = titleStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (section.latex.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    LatexView(
                        tex = section.latex,
                        textSizeSp = latexSizeSp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else if (section.value.isNotBlank()) {
                MixedLatexText(
                    text = section.value,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun PdfExportErrorBanner(
    message: String,
    closeDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = closeDescription,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun SymbolicResultCard(
    result: SympyResult,
    strings: UiStrings,
    isPt: Boolean,
    plotCandidate: GraphHandoffPayload?,
    calcCandidate: CalculatorHandoffPayload?,
    isExportingPdf: Boolean,
    pdfExportError: Boolean,
    onDismissPdfError: () -> Unit,
    onOpenSteps: () -> Unit,
    onExportPdf: () -> Unit,
    onPlotInGraph: (GraphHandoffPayload) -> Unit,
    onOpenInCalculator: (CalculatorHandoffPayload) -> Unit,
    modifier: Modifier = Modifier
) {
    val isError = result.error || !result.ok

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                val verif = result.verificationText.ifBlank {
                    if (isPt) result.verificationPt else result.verificationEn
                }.ifBlank { result.check }
                if (verif.isNotBlank() && !isError) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = verif,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (result.latex.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        LatexView(
                            tex = result.latex,
                            textSizeSp = 21f,
                            displayMode = true,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (result.latex.isBlank() || isError) {
                val plainText = if (isError) {
                    result.errorMessage.ifBlank { result.result }
                } else {
                    result.result
                }
                if (plainText.isNotBlank()) {
                    Text(
                        text = plainText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (result.decimal.isNotBlank()) {
                Text(
                    text = "≈ ${result.decimal}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (result.sections.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    result.sections.forEach { sec ->
                        SymbolicSectionCard(section = sec)
                    }
                }
            }

            if (!isError) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (result.steps.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = onOpenSteps,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPt) "Ver passo a passo" else "Step-by-step",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onExportPdf,
                        enabled = !isExportingPdf,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (isExportingPdf) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isPt) "Exportar PDF" else "Export PDF",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (pdfExportError) {
                    PdfExportErrorBanner(
                        message = strings.pdfExportError,
                        closeDescription = strings.close,
                        onDismiss = onDismissPdfError
                    )
                }

                if (plotCandidate != null || calcCandidate != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (plotCandidate != null) {
                            FilledTonalButton(
                                onClick = { onPlotInGraph(plotCandidate) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ShowChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(strings.plotInGraph, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (calcCandidate != null) {
                            OutlinedButton(
                                onClick = { onOpenInCalculator(calcCandidate) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Calculate,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(strings.openInCalculator, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.ahmed.calculus.core.export

import com.ahmed.calculus.core.sympy.SympyResult
import com.ahmed.calculus.core.sympy.SympySection
import com.ahmed.calculus.core.sympy.SympyStep

enum class BoxFitDecision {
    FITS_CURRENT_PAGE,
    NEEDS_NEW_PAGE,
    OMIT_BOX_TOO_TALL
}

fun buildPdfFilename(isPt: Boolean, timestampMs: Long = System.currentTimeMillis()): String {
    val prefix = if (isPt) "resolucao" else "solution"
    return "${prefix}_${timestampMs}.pdf"
}

fun defaultPngFilenamePrefix(isPt: Boolean): String {
    return if (isPt) "grafico" else "graph"
}

fun buildPngFilename(
    filenamePrefix: String?,
    isPt: Boolean,
    timestampMs: Long = System.currentTimeMillis()
): String {
    val prefix = filenamePrefix?.trim()?.takeIf { it.isNotEmpty() }
        ?: defaultPngFilenamePrefix(isPt)
    return "${prefix}_${timestampMs}.png"
}

fun resolveVerificationText(result: SympyResult, isPt: Boolean): String {
    val verifPrimary = result.verificationText.ifBlank {
        if (isPt) result.verificationPt else result.verificationEn
    }
    val sanitizedCheck = result.check.trim().let { raw ->
        if (raw == "✓" || raw.equals("ok", ignoreCase = true)) {
            if (isPt) "Resultado verificado simbolicamente" else "Symbolically verified result"
        } else {
            raw
        }
    }
    return verifPrimary.ifBlank { sanitizedCheck }
}

fun resolveStepRuleTitle(rawRule: String, index: Int, isPt: Boolean): String {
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

fun resolveStepLaymanText(step: SympyStep, isPt: Boolean): String {
    return step.laymanText
        .ifBlank { if (isPt) step.laymanPt else step.laymanEn }
        .ifBlank { if (isPt) step.why else step.whyEn.ifBlank { step.why } }
}

fun resolveStepMicroSteps(step: SympyStep, isPt: Boolean): List<String> {
    val rawList = if (isPt) step.how else step.howEn.ifEmpty { step.how }
    return rawList.map { it.trim() }.filter { it.isNotEmpty() }
}

fun resolveRenderableSections(result: SympyResult): List<SympySection> {
    return result.sections.filter { sec ->
        sec.title.isNotBlank() || sec.latex.isNotBlank() || sec.value.isNotBlank()
    }
}

fun decideBoxFit(
    currentY: Float,
    blockHeight: Float,
    pageHeight: Float,
    margin: Float
): BoxFitDecision {
    val usablePageHeight = (pageHeight - margin * 2f).coerceAtLeast(0f)
    if (blockHeight > usablePageHeight) {
        return BoxFitDecision.OMIT_BOX_TOO_TALL
    }
    return if (currentY + blockHeight <= pageHeight - margin) {
        BoxFitDecision.FITS_CURRENT_PAGE
    } else {
        BoxFitDecision.NEEDS_NEW_PAGE
    }
}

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

private val RAW_ASCII_TITLE_EXPR_REGEX = Regex("""^(derivada|derivative|integral|limite|limit)\s+(.+)$""", RegexOption.IGNORE_CASE)

/**
 * Avoids showing a duplicate raw ASCII expression (e.g. "derivada exp(x)") above
 * an already-rendered [problemLatex] header in [StepsBottomSheet].
 */
fun resolveStepHeaderTitle(rawTitle: String, problemLatex: String): String {
    val trimmed = rawTitle.trim()
    if (trimmed.isEmpty() || problemLatex.isBlank()) return trimmed
    val match = RAW_ASCII_TITLE_EXPR_REGEX.matchEntire(trimmed) ?: return trimmed
    val verb = match.groupValues[1]
    return verb.replaceFirstChar { it.uppercaseChar() }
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

fun resolveAnswerLatex(result: SympyResult): String {
    return result.rootsTex
        .ifBlank { result.latex }
        .ifBlank { result.result }
        .trim()
}

fun resolveStepFallbackMixedText(step: SympyStep, isPt: Boolean): String {
    if (step.segs.isNotEmpty()) {
        val serialized = step.segs.mapNotNull { seg ->
            if (seg.k == "m") {
                val math = seg.v.trim().trim('$').trim()
                if (math.isNotEmpty()) "\$$math\$" else null
            } else {
                seg.v.trim().takeIf { it.isNotEmpty() }
            }
        }.joinToString(" ")
        if (serialized.isNotBlank()) return serialized
    }
    return (if (isPt) step.t else step.en.ifBlank { step.t }).trim()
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

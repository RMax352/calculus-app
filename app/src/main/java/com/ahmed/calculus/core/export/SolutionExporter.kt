package com.ahmed.calculus.core.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.ahmed.calculus.core.latex.JLatexMathSanitizer
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.noties.jlatexmath.JLatexMathAndroid
import ru.noties.jlatexmath.JLatexMathDrawable
import java.io.File
import java.io.FileOutputStream

internal data class AnswerBoxMetrics(
    val topPadding: Float = 10f,
    val labelHeight: Float,
    val answerHeight: Float,
    val verificationHeight: Float = 0f,
    val bottomPadding: Float = 4f
) {
    val totalHeight: Float
        get() = topPadding + labelHeight + answerHeight + verificationHeight + bottomPadding
}

internal data class AnswerBoxPlacement(
    val pageNumber: Int,
    val needsPageBreak: Boolean,
    val top: Float,
    val bottom: Float
) {
    init {
        require(bottom >= top) { "Answer box bounds must not invert: top=$top, bottom=$bottom" }
    }
}

internal object PdfLayoutPlanner {
    const val PAGE_WIDTH = 595   // A4 @ 72 dpi
    const val PAGE_HEIGHT = 842
    const val MARGIN = 36f

    fun planAnswerBox(
        currentPage: Int,
        currentY: Float,
        metrics: AnswerBoxMetrics,
        pageHeight: Float = PAGE_HEIGHT.toFloat(),
        margin: Float = MARGIN
    ): AnswerBoxPlacement {
        val total = metrics.totalHeight.coerceAtLeast(0f)
        val needsBreak = currentY > margin && (currentY + total > pageHeight - margin)
        val targetPage = if (needsBreak) currentPage + 1 else currentPage
        val startY = if (needsBreak) margin else currentY
        val endY = startY + total
        return AnswerBoxPlacement(
            pageNumber = targetPage,
            needsPageBreak = needsBreak,
            top = startY,
            bottom = endY
        )
    }

    fun clampBoxBounds(
        startPage: Int,
        startY: Float,
        endPage: Int,
        endY: Float,
        margin: Float = MARGIN
    ): Pair<Float, Float> {
        val safeTop = if (endPage == startPage) startY else margin
        val safeBottom = maxOf(safeTop, endY)
        return safeTop to safeBottom
    }
}

object SolutionExporter {

    private const val PAGE_WIDTH = PdfLayoutPlanner.PAGE_WIDTH
    private const val PAGE_HEIGHT = PdfLayoutPlanner.PAGE_HEIGHT
    private const val MARGIN = PdfLayoutPlanner.MARGIN

    internal inline fun <T, R> usePdfResource(
        resource: T,
        crossinline close: (T) -> Unit,
        block: (T) -> R
    ): R {
        return try {
            block(resource)
        } finally {
            close(resource)
        }
    }

    suspend fun shareSolutionPdf(
        context: Context,
        result: SympyResult,
        isPt: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            runCatching { JLatexMathAndroid.init(context.applicationContext ?: context) }
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "resolucao_${System.currentTimeMillis()}.pdf")

            usePdfResource(PdfDocument(), close = { it.close() }) { doc ->
                var pageNum = 1
                var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                var canvas = page.canvas
                var y = MARGIN

                val contentW = (PAGE_WIDTH - MARGIN * 2).toInt()
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#003320")
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    textSize = 11f
                }
                val stepTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#005C3D")
                    textSize = 12.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1E293B")
                    textSize = 11f
                }
                val boxFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F1F8F5")
                    style = Paint.Style.FILL
                }
                val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#B6DFCE")
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }

                fun startNextPage() {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = MARGIN
                }

                fun ensureSpace(needed: Float) {
                    if (y > MARGIN && y + needed > PAGE_HEIGHT - MARGIN) {
                        startNextPage()
                    }
                }

                fun buildStaticLayout(text: String, paint: TextPaint, indent: Float = 0f): StaticLayout {
                    return StaticLayout.Builder
                        .obtain(text, 0, text.length, paint, (contentW - indent.toInt()).coerceAtLeast(80))
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2f, 1.15f)
                        .build()
                }

                fun drawWrappedText(text: String, paint: TextPaint, indent: Float = 0f) {
                    if (text.isBlank()) return
                    val layout = buildStaticLayout(text, paint, indent)
                    ensureSpace(layout.height + 6f)
                    canvas.save()
                    canvas.translate(MARGIN + indent, y)
                    layout.draw(canvas)
                    canvas.restore()
                    y += layout.height + 6f
                }

                fun buildLatexDrawable(tex: String, textSize: Float, colorHex: String): JLatexMathDrawable? {
                    val clean = tex.trim()
                    if (clean.isEmpty()) return null
                    val prepared = JLatexMathSanitizer.sanitizeForJLatexMath(clean, displayMode = true)
                    return runCatching {
                        JLatexMathDrawable.builder(prepared)
                            .textSize(textSize)
                            .color(Color.parseColor(colorHex))
                            .padding(4)
                            .build()
                    }.getOrNull()
                }

                fun drawLatex(tex: String, textSize: Float, colorHex: String, indent: Float = 0f) {
                    val clean = tex.trim()
                    if (clean.isEmpty()) return
                    val drawable = buildLatexDrawable(clean, textSize, colorHex)
                    if (drawable != null) {
                        val dw = drawable.intrinsicWidth.coerceAtLeast(1)
                        val dh = drawable.intrinsicHeight.coerceAtLeast(1)
                        val availW = contentW - indent
                        val scale = if (dw > availW) availW / dw.toFloat() else 1f
                        val drawH = dh * scale
                        ensureSpace(drawH + 8f)
                        canvas.save()
                        canvas.translate(MARGIN + indent, y)
                        canvas.scale(scale, scale)
                        drawable.setBounds(0, 0, dw, dh)
                        drawable.draw(canvas)
                        canvas.restore()
                        y += drawH + 8f
                    } else {
                        drawWrappedText(JLatexMathSanitizer.fallbackPlainText(clean), bodyPaint, indent)
                    }
                }

                // Header
                drawWrappedText(
                    if (isPt) "d/dx — Resolução Passo a Passo" else "d/dx — Step-by-Step Solution",
                    titlePaint
                )
                if (result.title.isNotBlank()) {
                    drawWrappedText(result.title, subPaint)
                }
                if (result.problemLatex.isNotBlank()) {
                    drawLatex(result.problemLatex, 16f, "#0F172A")
                }

                // Answer summary box: pre-measure height so box never inverts across a page break
                val ansTex = result.latex.ifBlank { result.result }
                if (ansTex.isNotBlank()) {
                    val labelText = if (isPt) "Resultado Final:" else "Final Result:"
                    val labelLayout = buildStaticLayout(labelText, stepTitlePaint, 10f)
                    val ansDrawable = buildLatexDrawable(ansTex, 18f, "#005C3D")
                    val ansFallbackLayout = if (ansDrawable == null) {
                        buildStaticLayout(JLatexMathSanitizer.fallbackPlainText(ansTex.trim()), bodyPaint, 10f)
                    } else null
                    val ansHeight = if (ansDrawable != null) {
                        val dw = ansDrawable.intrinsicWidth.coerceAtLeast(1)
                        val dh = ansDrawable.intrinsicHeight.coerceAtLeast(1)
                        val availW = contentW - 10f
                        val scale = if (dw > availW) availW / dw.toFloat() else 1f
                        dh * scale + 8f
                    } else {
                        (ansFallbackLayout?.height ?: 0) + 6f
                    }
                    val verif = result.verificationText.ifBlank {
                        if (isPt) result.verificationPt else result.verificationEn
                    }
                    val verifLayout = if (verif.isNotBlank()) buildStaticLayout(verif, subPaint, 10f) else null
                    val metrics = AnswerBoxMetrics(
                        topPadding = 10f,
                        labelHeight = labelLayout.height + 6f,
                        answerHeight = ansHeight,
                        verificationHeight = if (verifLayout != null) verifLayout.height + 6f else 0f,
                        bottomPadding = 4f
                    )
                    val placement = PdfLayoutPlanner.planAnswerBox(
                        currentPage = pageNum,
                        currentY = y,
                        metrics = metrics
                    )
                    if (placement.needsPageBreak) {
                        startNextPage()
                    }
                    val startPage = pageNum
                    val startY = y
                    if (metrics.totalHeight <= PAGE_HEIGHT - MARGIN * 2) {
                        canvas.drawRoundRect(
                            RectF(MARGIN, placement.top, PAGE_WIDTH - MARGIN, placement.bottom),
                            8f,
                            8f,
                            boxFill
                        )
                    }
                    y += metrics.topPadding
                    drawWrappedText(labelText, stepTitlePaint, 10f)
                    drawLatex(ansTex, 18f, "#005C3D", 10f)
                    if (verif.isNotBlank()) {
                        drawWrappedText(verif, subPaint, 10f)
                    }
                    val (boxTop, boxBottom) = PdfLayoutPlanner.clampBoxBounds(
                        startPage = startPage,
                        startY = startY,
                        endPage = pageNum,
                        endY = y + metrics.bottomPadding
                    )
                    canvas.drawRoundRect(RectF(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxBottom), 8f, 8f, boxStroke)
                    y = boxBottom + 12f
                }

                // Steps
                result.steps.forEachIndexed { idx, step ->
                    ensureSpace(48f)
                    val ruleLabel = step.rule.ifBlank { if (isPt) "Etapa ${idx + 1}" else "Step ${idx + 1}" }
                    drawWrappedText("${idx + 1}. $ruleLabel", stepTitlePaint)

                    val layman = step.laymanText.ifBlank { if (isPt) step.laymanPt else step.laymanEn }
                    if (layman.isNotBlank()) {
                        drawWrappedText(layman, bodyPaint, 10f)
                    }
                    if (step.formulaLatex.isNotBlank()) {
                        drawLatex(step.formulaLatex, 13.5f, "#334155", 14f)
                    }
                    if (step.substitutionLatex.isNotBlank()) {
                        drawLatex(step.substitutionLatex, 13.5f, "#475569", 14f)
                    }
                    if (step.stepLatex.isNotBlank()) {
                        drawLatex(step.stepLatex, 15f, "#0F172A", 10f)
                    } else if (step.t.isNotBlank()) {
                        drawWrappedText(step.t.replace("$", ""), bodyPaint, 10f)
                    }
                    y += 6f
                }

                doc.finishPage(page)
                FileOutputStream(file).use { out -> doc.writeTo(out) }
            }

            withContext(Dispatchers.Main) {
                launchShareIntent(
                    context = context,
                    file = file,
                    mimeType = "application/pdf",
                    chooserTitle = if (isPt) "Exportar resolução (PDF)" else "Export solution (PDF)"
                )
            }
            true
        }.getOrElse { false }
    }

    suspend fun shareBitmapPng(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String = "grafico",
        isPt: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "${filenamePrefix}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            withContext(Dispatchers.Main) {
                launchShareIntent(
                    context = context,
                    file = file,
                    mimeType = "image/png",
                    chooserTitle = if (isPt) "Exportar imagem (PNG)" else "Export image (PNG)"
                )
            }
            true
        }.getOrElse { false }
    }

    private fun launchShareIntent(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}

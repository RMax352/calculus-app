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

object SolutionExporter {

    private const val PAGE_WIDTH = 595   // A4 @ 72 dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    suspend fun shareSolutionPdf(
        context: Context,
        result: SympyResult,
        isPt: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            runCatching { JLatexMathAndroid.init(context.applicationContext ?: context) }
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "resolucao_${System.currentTimeMillis()}.pdf")

            val doc = PdfDocument()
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

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_HEIGHT - MARGIN) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = MARGIN
                }
            }

            fun drawWrappedText(text: String, paint: TextPaint, indent: Float = 0f) {
                if (text.isBlank()) return
                val layout = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, (contentW - indent.toInt()).coerceAtLeast(80))
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1.15f)
                    .build()
                ensureSpace(layout.height + 6f)
                canvas.save()
                canvas.translate(MARGIN + indent, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 6f
            }

            fun drawLatex(tex: String, textSize: Float, colorHex: String, indent: Float = 0f) {
                val clean = tex.trim()
                if (clean.isEmpty()) return
                val prepared = JLatexMathSanitizer.sanitizeForJLatexMath(clean, displayMode = true)
                val drawable = runCatching {
                    JLatexMathDrawable.builder(prepared)
                        .textSize(textSize)
                        .color(Color.parseColor(colorHex))
                        .padding(4)
                        .build()
                }.getOrNull()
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

            // Answer summary box
            val ansTex = result.latex.ifBlank { result.result }
            if (ansTex.isNotBlank()) {
                ensureSpace(56f)
                val startY = y
                y += 10f
                drawWrappedText(if (isPt) "Resultado Final:" else "Final Result:", stepTitlePaint, 10f)
                drawLatex(ansTex, 18f, "#005C3D", 10f)
                val verif = result.verificationText.ifBlank {
                    if (isPt) result.verificationPt else result.verificationEn
                }
                if (verif.isNotBlank()) {
                    drawWrappedText(verif, subPaint, 10f)
                }
                val endY = y + 4f
                canvas.drawRoundRect(RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, endY), 8f, 8f, boxStroke)
                y = endY + 12f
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
            doc.close()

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

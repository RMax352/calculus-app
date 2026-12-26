package com.ahmed.calculus.core.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.ahmed.calculus.core.format.NumberFormatter
import com.ahmed.calculus.core.latex.JLatexMathSanitizer
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.noties.jlatexmath.JLatexMathAndroid
import ru.noties.jlatexmath.JLatexMathDrawable
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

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
    private const val BOX_PAD_X = 10f
    private const val BOX_PAD_TOP = 10f
    private const val BOX_PAD_BOTTOM = 6f
    private const val INLINE_GAP = 3f
    private const val MIXED_LINE_SPACING = 3f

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

    private sealed class MixedToken {
        class TextRun(
            val layout: StaticLayout,
            val height: Float
        ) : MixedToken()

        class MathRun(
            val drawable: JLatexMathDrawable,
            val dw: Int,
            val dh: Int,
            val scale: Float,
            val height: Float
        ) : MixedToken()
    }

    private data class MixedLine(
        val items: List<Pair<Float, MixedToken>>,
        val height: Float
    )

    private sealed class PdfBlockItem {
        abstract val totalHeight: Float

        class TextBlock(
            val layout: StaticLayout,
            val indent: Float,
            val bottomGap: Float = 6f
        ) : PdfBlockItem() {
            override val totalHeight: Float get() = layout.height + bottomGap
        }

        class LatexBlock(
            val drawable: JLatexMathDrawable,
            val dw: Int,
            val dh: Int,
            val scale: Float,
            val drawH: Float,
            val indent: Float,
            val bottomGap: Float = 8f
        ) : PdfBlockItem() {
            override val totalHeight: Float get() = drawH + bottomGap
        }

        class MixedBlock(
            val lines: List<MixedLine>,
            val indent: Float,
            val lineSpacing: Float = MIXED_LINE_SPACING,
            val bottomGap: Float = 6f
        ) : PdfBlockItem() {
            override val totalHeight: Float
                get() = lines.foldIndexed(0f) { idx, acc, line ->
                    acc + line.height + if (idx < lines.lastIndex) lineSpacing else 0f
                } + bottomGap
        }
    }

    suspend fun shareSolutionPdf(
        context: Context,
        result: SympyResult,
        isPt: Boolean = true,
        settings: AppSettings = AppSettings()
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            runCatching { JLatexMathAndroid.init(context.applicationContext ?: context) }
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, buildPdfFilename(isPt = isPt))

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
                val microHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#005C3D")
                    textSize = 10.5f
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

                fun startNewPage() {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = MARGIN
                }

                fun ensureSpace(needed: Float) {
                    if (y > MARGIN && y + needed > PAGE_HEIGHT - MARGIN) {
                        startNewPage()
                    }
                }

                fun measureWrappedText(
                    text: String,
                    paint: TextPaint,
                    indent: Float = 0f,
                    rightPadding: Float = 0f
                ): PdfBlockItem.TextBlock? {
                    if (text.isBlank()) return null
                    val width = (contentW - indent.toInt() - rightPadding.toInt()).coerceAtLeast(80)
                    val layout = StaticLayout.Builder
                        .obtain(text, 0, text.length, paint, width)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2f, 1.15f)
                        .build()
                    return PdfBlockItem.TextBlock(layout = layout, indent = indent)
                }

                fun measureLatex(
                    tex: String,
                    textSize: Float,
                    colorHex: String,
                    indent: Float = 0f,
                    rightPadding: Float = 0f
                ): PdfBlockItem? {
                    val clean = tex.trim()
                    if (clean.isEmpty()) return null
                    val prepared = JLatexMathSanitizer.sanitizeForJLatexMath(clean, displayMode = true)
                    val drawable = runCatching {
                        JLatexMathDrawable.builder(prepared)
                            .textSize(textSize)
                            .color(Color.parseColor(colorHex))
                            .padding(4)
                            .build()
                    }.getOrNull()
                    return if (drawable != null) {
                        val dw = drawable.intrinsicWidth.coerceAtLeast(1)
                        val dh = drawable.intrinsicHeight.coerceAtLeast(1)
                        val availW = (contentW - indent - rightPadding).coerceAtLeast(80f)
                        val scale = if (dw > availW) availW / dw.toFloat() else 1f
                        val drawH = dh * scale
                        PdfBlockItem.LatexBlock(
                            drawable = drawable,
                            dw = dw,
                            dh = dh,
                            scale = scale,
                            drawH = drawH,
                            indent = indent
                        )
                    } else {
                        val fallback = stripInlineLatexFallback(clean).ifBlank { clean }
                        measureWrappedText(fallback, bodyPaint, indent, rightPadding)
                    }
                }

                fun measureMixedText(
                    text: String,
                    paint: TextPaint,
                    mathSize: Float = paint.textSize + 1.5f,
                    indent: Float = 0f,
                    rightPadding: Float = 0f
                ): PdfBlockItem? {
                    if (text.isBlank()) return null
                    val parts = splitInlineLatex(text)
                    if (parts.isEmpty()) return null
                    if (parts.none { it is InlineLatexSegment.InlineMath || it is InlineLatexSegment.DisplayMath }) {
                        return measureWrappedText(text, paint, indent, rightPadding)
                    }

                    val availW = (contentW - indent - rightPadding).coerceAtLeast(80f)
                    val lines = mutableListOf<MixedLine>()
                    val currentItems = mutableListOf<Pair<Float, MixedToken>>()
                    var currentX = 0f
                    val textBuffer = StringBuilder()

                    fun flushTextBuffer() {
                        if (textBuffer.isEmpty()) return
                        val chunk = textBuffer.toString()
                        textBuffer.setLength(0)
                        if (chunk.isEmpty()) return
                        val measuredW = ceil(paint.measureText(chunk).toDouble()).toInt().coerceAtLeast(1)
                        val layoutW = (measuredW + 2).coerceAtMost(availW.toInt().coerceAtLeast(80))
                        val layout = StaticLayout.Builder
                            .obtain(chunk, 0, chunk.length, paint, layoutW)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(2f, 1.15f)
                            .build()
                        currentItems.add(currentX to MixedToken.TextRun(layout, layout.height.toFloat()))
                        currentX += measuredW.toFloat()
                    }

                    fun flushLine() {
                        flushTextBuffer()
                        if (currentItems.isNotEmpty()) {
                            val lineH = currentItems.maxOf { (_, tok) ->
                                when (tok) {
                                    is MixedToken.TextRun -> tok.height
                                    is MixedToken.MathRun -> tok.height
                                }
                            }
                            lines.add(MixedLine(currentItems.toList(), lineH))
                            currentItems.clear()
                        }
                        currentX = 0f
                    }

                    val tokenRegex = Regex("\\S+|\\s+")
                    fun appendPlainText(raw: String) {
                        val rawLines = raw.split('\n')
                        rawLines.forEachIndexed { lineIdx, linePart ->
                            if (lineIdx > 0) flushLine()
                            for (match in tokenRegex.findAll(linePart)) {
                                val tok = match.value
                                if (tok.isBlank()) {
                                    if (currentX == 0f && textBuffer.isEmpty()) continue
                                    val space = " "
                                    val candidateW = paint.measureText(textBuffer.toString() + space)
                                    if (currentX + candidateW <= availW) {
                                        textBuffer.append(space)
                                    }
                                } else {
                                    val candidate = textBuffer.toString() + tok
                                    val candidateW = paint.measureText(candidate)
                                    if (currentX + candidateW <= availW) {
                                        textBuffer.append(tok)
                                    } else {
                                        if (currentX > 0f || textBuffer.isNotEmpty()) {
                                            flushLine()
                                        }
                                        if (paint.measureText(tok) <= availW) {
                                            textBuffer.append(tok)
                                        } else {
                                            textBuffer.append(tok)
                                            flushLine()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    for (segment in parts) {
                        when (segment) {
                            is InlineLatexSegment.Text -> appendPlainText(segment.content)
                            is InlineLatexSegment.InlineMath,
                            is InlineLatexSegment.DisplayMath -> {
                                val content = segment.content
                                val isDisplay = segment is InlineLatexSegment.DisplayMath
                                if (isDisplay) {
                                    flushLine()
                                }
                                val drawable = runCatching {
                                    val sanitized = JLatexMathSanitizer.sanitizeForJLatexMath(
                                        raw = content,
                                        displayMode = isDisplay
                                    )
                                    JLatexMathDrawable.builder(sanitized)
                                        .textSize(mathSize)
                                        .color(paint.color)
                                        .padding(2)
                                        .build()
                                }.getOrNull()

                                if (drawable != null) {
                                    flushTextBuffer()
                                    val dw = drawable.intrinsicWidth.coerceAtLeast(1)
                                    val dh = drawable.intrinsicHeight.coerceAtLeast(1)
                                    val scale = if (dw > availW) availW / dw.toFloat() else 1f
                                    val drawW = dw * scale
                                    val drawH = dh * scale
                                    val gapBefore = if (currentItems.isNotEmpty()) INLINE_GAP else 0f
                                    if (currentX > 0f && currentX + gapBefore + drawW > availW) {
                                        flushLine()
                                    }
                                    val xPos = if (currentItems.isNotEmpty()) currentX + INLINE_GAP else currentX
                                    currentItems.add(xPos to MixedToken.MathRun(drawable, dw, dh, scale, drawH))
                                    currentX = xPos + drawW + INLINE_GAP
                                    if (isDisplay) {
                                        flushLine()
                                    }
                                } else {
                                    val fallback = stripInlineLatexFallback(content)
                                    if (fallback.isNotEmpty()) {
                                        appendPlainText(fallback)
                                        if (isDisplay) {
                                            flushLine()
                                        }
                                    }
                                }
                            }
                        }
                    }
                    flushLine()

                    if (lines.isEmpty()) return null
                    return PdfBlockItem.MixedBlock(lines = lines, indent = indent)
                }

                fun drawBlockItem(item: PdfBlockItem, allowPageBreaks: Boolean) {
                    when (item) {
                        is PdfBlockItem.TextBlock -> {
                            if (allowPageBreaks) ensureSpace(item.totalHeight)
                            canvas.save()
                            canvas.translate(MARGIN + item.indent, y)
                            item.layout.draw(canvas)
                            canvas.restore()
                            y += item.totalHeight
                        }

                        is PdfBlockItem.LatexBlock -> {
                            if (allowPageBreaks) ensureSpace(item.totalHeight)
                            canvas.save()
                            canvas.translate(MARGIN + item.indent, y)
                            canvas.scale(item.scale, item.scale)
                            item.drawable.setBounds(0, 0, item.dw, item.dh)
                            item.drawable.draw(canvas)
                            canvas.restore()
                            y += item.totalHeight
                        }

                        is PdfBlockItem.MixedBlock -> {
                            item.lines.forEachIndexed { lineIdx, line ->
                                val stepH = line.height + if (lineIdx < item.lines.lastIndex) item.lineSpacing else 0f
                                if (allowPageBreaks) ensureSpace(stepH)
                                for ((offsetX, token) in line.items) {
                                    when (token) {
                                        is MixedToken.TextRun -> {
                                            val itemY = y + (line.height - token.height) / 2f
                                            canvas.save()
                                            canvas.translate(MARGIN + item.indent + offsetX, itemY)
                                            token.layout.draw(canvas)
                                            canvas.restore()
                                        }

                                        is MixedToken.MathRun -> {
                                            val itemY = y + (line.height - token.height) / 2f
                                            canvas.save()
                                            canvas.translate(MARGIN + item.indent + offsetX, itemY)
                                            canvas.scale(token.scale, token.scale)
                                            token.drawable.setBounds(0, 0, token.dw, token.dh)
                                            token.drawable.draw(canvas)
                                            canvas.restore()
                                        }
                                    }
                                }
                                y += stepH
                            }
                            y += item.bottomGap
                        }
                    }
                }

                fun drawWrappedText(text: String, paint: TextPaint, indent: Float = 0f) {
                    measureWrappedText(text, paint, indent)?.let { drawBlockItem(it, allowPageBreaks = true) }
                }

                fun drawLatex(tex: String, textSize: Float, colorHex: String, indent: Float = 0f) {
                    measureLatex(tex, textSize, colorHex, indent)?.let { drawBlockItem(it, allowPageBreaks = true) }
                }

                fun drawMixedText(
                    text: String,
                    paint: TextPaint,
                    mathSize: Float = paint.textSize + 1.5f,
                    indent: Float = 0f
                ) {
                    measureMixedText(text, paint, mathSize, indent)?.let { drawBlockItem(it, allowPageBreaks = true) }
                }

                fun drawSafeBox(items: List<PdfBlockItem>) {
                    if (items.isEmpty()) return
                    val contentH = items.fold(0f) { acc, item -> acc + item.totalHeight }
                    val boxH = BOX_PAD_TOP + contentH + BOX_PAD_BOTTOM
                    when (decideBoxFit(y, boxH, PAGE_HEIGHT.toFloat(), MARGIN)) {
                        BoxFitDecision.FITS_CURRENT_PAGE -> {
                            val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH)
                            canvas.drawRoundRect(rect, 8f, 8f, boxFill)
                            y += BOX_PAD_TOP
                            items.forEach { drawBlockItem(it, allowPageBreaks = false) }
                            canvas.drawRoundRect(rect, 8f, 8f, boxStroke)
                            y = rect.bottom + 12f
                        }

                        BoxFitDecision.NEEDS_NEW_PAGE -> {
                            startNewPage()
                            val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH)
                            canvas.drawRoundRect(rect, 8f, 8f, boxFill)
                            y += BOX_PAD_TOP
                            items.forEach { drawBlockItem(it, allowPageBreaks = false) }
                            canvas.drawRoundRect(rect, 8f, 8f, boxStroke)
                            y = rect.bottom + 12f
                        }

                        BoxFitDecision.OMIT_BOX_TOO_TALL -> {
                            items.forEach { drawBlockItem(it, allowPageBreaks = true) }
                            y += 8f
                        }
                    }
                }

                // Header
                drawWrappedText(
                    if (isPt) "d/dx — Resolução Passo a Passo" else "d/dx — Step-by-Step Solution",
                    titlePaint
                )
                val headerTitle = resolveStepHeaderTitle(result.title, result.problemLatex)
                if (headerTitle.isNotBlank()) {
                    drawMixedText(headerTitle, subPaint)
                }
                if (result.problemLatex.isNotBlank()) {
                    drawLatex(result.problemLatex, 16f, "#0F172A")
                }

                // Answer summary box (pre-measured for page-safe box fill + border)
                val ansTex = resolveAnswerLatex(result)
                val formattedDecimal = NumberFormatter.formatDecimalString(result.decimal, settings)
                val verif = resolveVerificationText(result, isPt)
                val hasSummary = ansTex.isNotBlank() ||
                    formattedDecimal.isNotBlank() ||
                    verif.isNotBlank() ||
                    result.verificationLatex.isNotBlank()

                if (hasSummary) {
                    val summaryItems = buildList {
                        measureWrappedText(
                            if (isPt) "Resultado Final:" else "Final Result:",
                            stepTitlePaint,
                            indent = BOX_PAD_X,
                            rightPadding = BOX_PAD_X
                        )?.let(::add)

                        if (ansTex.isNotBlank()) {
                            measureLatex(
                                ansTex,
                                18f,
                                "#005C3D",
                                indent = BOX_PAD_X,
                                rightPadding = BOX_PAD_X
                            )?.let(::add)
                        }

                        if (formattedDecimal.isNotBlank()) {
                            measureWrappedText(
                                "≈ $formattedDecimal",
                                subPaint,
                                indent = BOX_PAD_X,
                                rightPadding = BOX_PAD_X
                            )?.let(::add)
                        }

                        if (verif.isNotBlank() || result.verificationLatex.isNotBlank()) {
                            val verifLabel = verif.ifBlank {
                                if (isPt) "Verificação simbólica" else "Symbolic verification"
                            }
                            measureMixedText(
                                "✓ $verifLabel",
                                subPaint,
                                mathSize = 12f,
                                indent = BOX_PAD_X,
                                rightPadding = BOX_PAD_X
                            )?.let(::add)
                        }

                        if (result.verificationLatex.isNotBlank()) {
                            measureLatex(
                                result.verificationLatex,
                                13.5f,
                                "#334155",
                                indent = BOX_PAD_X,
                                rightPadding = BOX_PAD_X
                            )?.let(::add)
                        }
                    }
                    drawSafeBox(summaryItems)
                }

                // Steps
                result.steps.forEachIndexed { idx, step ->
                    ensureSpace(48f)
                    val ruleLabel = resolveStepRuleTitle(step.rule, idx, isPt)
                    drawMixedText("${idx + 1}. $ruleLabel", stepTitlePaint, mathSize = 13f)

                    val layman = resolveStepLaymanText(step, isPt)
                    if (layman.isNotBlank()) {
                        drawMixedText(layman, bodyPaint, mathSize = 12.5f, indent = 10f)
                    }
                    if (step.formulaLatex.isNotBlank()) {
                        drawLatex(step.formulaLatex, 13.5f, "#334155", 14f)
                    }
                    if (step.substitutionLatex.isNotBlank()) {
                        drawLatex(step.substitutionLatex, 13.5f, "#475569", 14f)
                    }
                    if (step.stepLatex.isNotBlank()) {
                        drawLatex(step.stepLatex, 15f, "#0F172A", 10f)
                    } else {
                        val fallbackText = resolveStepFallbackMixedText(step, isPt)
                        if (fallbackText.isNotBlank()) {
                            drawMixedText(fallbackText, bodyPaint, mathSize = 12.5f, indent = 10f)
                        }
                    }

                    val microSteps = resolveStepMicroSteps(step, isPt)
                    if (microSteps.isNotEmpty()) {
                        drawWrappedText(
                            if (isPt) "Subpassos algébricos:" else "Algebraic micro-steps:",
                            microHeaderPaint,
                            indent = 10f
                        )
                        for (sub in microSteps) {
                            drawMixedText("• $sub", subPaint, mathSize = 12f, indent = 16f)
                        }
                    }
                    y += 6f
                }

                // Structured sections
                val sections = resolveRenderableSections(result)
                for (sec in sections) {
                    val sectionItems = buildList {
                        if (sec.title.isNotBlank()) {
                            measureMixedText(
                                sec.title,
                                stepTitlePaint,
                                mathSize = 13f,
                                indent = BOX_PAD_X,
                                rightPadding = BOX_PAD_X
                            )?.let(::add)
                        }
                        if (sec.latex.isNotBlank()) {
                            measureLatex(
                                sec.latex,
                                15f,
                                "#0F172A",
                                indent = BOX_PAD_X,
                                rightPadding = BOX_PAD_X
                            )?.let(::add)
                        } else if (sec.value.isNotBlank()) {
                            measureMixedText(
                                sec.value,
                                bodyPaint,
                                mathSize = 12.5f,
                                indent = BOX_PAD_X,
                                rightPadding = BOX_PAD_X
                            )?.let(::add)
                        }
                    }
                    drawSafeBox(sectionItems)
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
        filenamePrefix: String? = null,
        isPt: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, buildPngFilename(filenamePrefix = filenamePrefix, isPt = isPt))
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

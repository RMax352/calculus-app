package com.ahmed.calculus.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.calculus.core.export.InlineLatexSegment
import com.ahmed.calculus.core.export.splitInlineLatex
import com.ahmed.calculus.core.i18n.MathSpeechFormatter
import com.ahmed.calculus.core.latex.JLatexMathSanitizer
import com.ahmed.calculus.ui.theme.LocalCalculusDesignTokens
import com.ahmed.calculus.ui.theme.LocalIsPortuguese
import com.ahmed.calculus.ui.theme.LocalMathFontScale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.noties.jlatexmath.JLatexMathAndroid
import ru.noties.jlatexmath.JLatexMathDrawable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

@OptIn(ExperimentalCoroutinesApi::class)
internal val LatexRenderDispatcher: CoroutineDispatcher =
    Dispatchers.Default.limitedParallelism(1)

object JLatexMathInitializer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initStarted = AtomicBoolean(false)
    private val initLock = Any()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    internal val isInitStarted: Boolean
        get() = initStarted.get()

    fun initAsync(appContext: Context) {
        if (_isReady.value) return
        if (!initStarted.compareAndSet(false, true)) return
        val safeContext = appContext.applicationContext ?: appContext
        scope.launch {
            synchronized(initLock) {
                if (!_isReady.value) {
                    runCatching { JLatexMathAndroid.init(safeContext) }
                        .onSuccess { _isReady.value = true }
                        .onFailure { initStarted.set(false) }
                }
            }
        }
    }
}

internal data class LatexCacheKey(
    val tex: String,
    val textSizePx: Int,
    val colorArgb: Int,
    val displayMode: Boolean,
    val paddingPx: Int = 4
)

internal data class MeasuredLatexDrawable(
    val width: Int,
    val height: Int,
    val byteCount: Int,
    val render: () -> ImageBitmap
)

private data class CachedBitmap(
    val imageBitmap: ImageBitmap,
    val byteCount: Int
)

private sealed interface LatexRenderState {
    data object Loading : LatexRenderState
    data class Ready(val bitmap: ImageBitmap) : LatexRenderState
    data object Failed : LatexRenderState
}

private class PreviousBitmapHolder(var value: ImageBitmap? = null)

internal object LatexBitmapCache {
    private const val MIN_CACHE_BYTES = 2 * 1024 * 1024
    private const val MAX_CACHE_BYTES = 12 * 1024 * 1024
    internal const val MAX_BITMAP_WIDTH = 4096
    internal const val MAX_BITMAP_HEIGHT = 2048
    internal const val MIN_READABLE_TEXT_SIZE_PX = 8f
    private const val DOWNSCALE_SAFETY_MARGIN = 0.98f

    internal fun computeCacheBudgetBytes(
        maxHeapBytes: Long = Runtime.getRuntime().maxMemory()
    ): Int {
        val heapFraction = (maxHeapBytes / 16L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return heapFraction.coerceIn(MIN_CACHE_BYTES, MAX_CACHE_BYTES)
    }

    private val lru = object : LruCache<LatexCacheKey, CachedBitmap>(computeCacheBudgetBytes()) {
        override fun sizeOf(key: LatexCacheKey, value: CachedBitmap): Int {
            return value.byteCount.coerceAtLeast(1)
        }
    }

    internal fun buildKey(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean,
        paddingPx: Int = 4
    ): LatexCacheKey? {
        val trimmed = tex.trim()
        if (trimmed.isEmpty()) return null
        val sizePxInt = textSizePx.roundToInt().coerceIn(8, 240)
        return LatexCacheKey(trimmed, sizePxInt, colorArgb, displayMode, paddingPx.coerceIn(0, 16))
    }

    /**
     * Computes a proportionally downscaled text size in pixels so that an oversized drawable
     * fits within [maxWidth] x [maxHeight], clamped to [minTextSizePx]. Returns `null` when
     * already at or below [minTextSizePx] and still oversized.
     */
    internal fun computeDownscaledTextSizePx(
        currentTextSizePx: Float,
        intrinsicWidth: Int,
        intrinsicHeight: Int,
        maxWidth: Int = MAX_BITMAP_WIDTH,
        maxHeight: Int = MAX_BITMAP_HEIGHT,
        minTextSizePx: Float = MIN_READABLE_TEXT_SIZE_PX
    ): Float? {
        if (intrinsicWidth <= maxWidth && intrinsicHeight <= maxHeight) {
            return currentTextSizePx
        }
        if (intrinsicWidth <= 0 || intrinsicHeight <= 0 || currentTextSizePx <= 0f) {
            return null
        }
        val widthScale = maxWidth.toFloat() / intrinsicWidth.toFloat()
        val heightScale = maxHeight.toFloat() / intrinsicHeight.toFloat()
        val fitted = currentTextSizePx * minOf(widthScale, heightScale) * DOWNSCALE_SAFETY_MARGIN
        return if (fitted < minTextSizePx) {
            if (currentTextSizePx > minTextSizePx) minTextSizePx else null
        } else {
            fitted
        }
    }

    fun getCached(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean,
        paddingPx: Int = 4
    ): ImageBitmap? {
        val key = buildKey(tex, textSizePx, colorArgb, displayMode, paddingPx) ?: return null
        return synchronized(lru) { lru.get(key) }?.imageBitmap
    }

    fun renderOrNull(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean,
        cacheable: Boolean = true,
        paddingPx: Int = 4
    ): ImageBitmap? {
        val safePadding = paddingPx.coerceIn(0, 16)
        return renderOrNullWithFactory(
            tex = tex,
            textSizePx = textSizePx,
            colorArgb = colorArgb,
            displayMode = displayMode,
            cacheable = cacheable,
            paddingPx = safePadding
        ) { preparedTex, sizePx, color ->
            val drawable = JLatexMathDrawable.builder(preparedTex)
                .textSize(sizePx)
                .color(color)
                .padding(safePadding)
                .build()
            val width = drawable.intrinsicWidth.coerceAtLeast(1)
            val height = drawable.intrinsicHeight.coerceAtLeast(1)
            val estimatedBytes = (width.toLong() * height.toLong() * 4L)
                .coerceIn(1L, Int.MAX_VALUE.toLong())
                .toInt()
            MeasuredLatexDrawable(
                width = width,
                height = height,
                byteCount = estimatedBytes,
                render = {
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    drawable.setBounds(0, 0, width, height)
                    drawable.draw(canvas)
                    bitmap.asImageBitmap()
                }
            )
        }
    }

    internal fun renderOrNullWithFactory(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean,
        cacheable: Boolean = true,
        paddingPx: Int = 4,
        buildDrawable: (preparedTex: String, sizePx: Float, color: Int) -> MeasuredLatexDrawable
    ): ImageBitmap? {
        val key = buildKey(tex, textSizePx, colorArgb, displayMode, paddingPx) ?: return null
        if (cacheable) {
            synchronized(lru) { lru.get(key) }?.let { return it.imageBitmap }
        }

        val preparedTex = JLatexMathSanitizer.sanitizeForJLatexMath(key.tex, displayMode)
        return try {
            var currentSizePx = key.textSizePx.toFloat()
            var measured = buildDrawable(preparedTex, currentSizePx, colorArgb)
            if (measured.width > MAX_BITMAP_WIDTH || measured.height > MAX_BITMAP_HEIGHT) {
                val fittedSizePx = computeDownscaledTextSizePx(
                    currentTextSizePx = currentSizePx,
                    intrinsicWidth = measured.width,
                    intrinsicHeight = measured.height
                ) ?: return null
                currentSizePx = fittedSizePx
                measured = buildDrawable(preparedTex, currentSizePx, colorArgb)
                if (measured.width > MAX_BITMAP_WIDTH || measured.height > MAX_BITMAP_HEIGHT) {
                    return null
                }
            }

            val imageBitmap = measured.render()
            val byteCount = measured.byteCount.coerceAtLeast(1)
            if (cacheable && byteCount <= lru.maxSize()) {
                synchronized(lru) { lru.put(key, CachedBitmap(imageBitmap, byteCount)) }
            }
            imageBitmap
        } catch (_: Throwable) {
            null
        }
    }

    internal fun sanitizeForJLatexMath(
        raw: String,
        displayMode: Boolean,
        cursorColorHex: String? = null
    ): String = JLatexMathSanitizer.sanitizeForJLatexMath(raw, displayMode, cursorColorHex)

    fun fallbackPlainText(raw: String): String =
        JLatexMathSanitizer.fallbackPlainText(raw)
}

@Composable
fun LatexView(
    tex: String,
    modifier: Modifier = Modifier,
    textSizeSp: Float = 20f,
    color: Color = LocalContentColor.current,
    displayMode: Boolean = false,
    spokenDescription: String? = null,
    keepPreviousWhileLoading: Boolean = false,
    cacheable: Boolean = true,
    paddingPx: Int = 4,
    fallbackText: String? = null,
    scaleWithMathFont: Boolean = true
) {
    val safePaddingPx = paddingPx.coerceIn(0, 16)
    val scaledTextSizeSp = if (scaleWithMathFont) {
        textSizeSp * LocalMathFontScale.current
    } else {
        textSizeSp
    }
    if (tex.isBlank()) {
        Spacer(modifier = modifier.height((scaledTextSizeSp * 1.2f).dp))
        return
    }

    val isReady by JLatexMathInitializer.isReady.collectAsState()
    val isPortuguese = LocalIsPortuguese.current
    val cursorColorHex = LocalCalculusDesignTokens.current.latexCursorHex
    val themedTex = remember(tex, cursorColorHex) {
        JLatexMathSanitizer.applyCursorColor(tex, cursorColorHex)
    }
    val resolvedDescription = spokenDescription
        ?: remember(tex, isPortuguese) { MathSpeechFormatter.fromLatex(tex, isPortuguese) }
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    LaunchedEffect(appContext) {
        if (!isReady) {
            withFrameNanos { }
            if (!JLatexMathInitializer.isReady.value) {
                JLatexMathInitializer.initAsync(appContext)
            }
        }
    }

    val density = LocalDensity.current
    val textSizePx = with(density) { scaledTextSizeSp.sp.toPx() }
    val sizePxInt = textSizePx.roundToInt().coerceIn(8, 240)
    val colorArgb = color.toArgb()
    val renderKey = remember(themedTex, sizePxInt, colorArgb, displayMode, safePaddingPx) {
        LatexCacheKey(themedTex.trim(), sizePxInt, colorArgb, displayMode, safePaddingPx)
    }

    val cachedBitmap = remember(isReady, renderKey, cacheable) {
        if (isReady && cacheable) {
            LatexBitmapCache.getCached(
                tex = themedTex,
                textSizePx = textSizePx,
                colorArgb = colorArgb,
                displayMode = displayMode,
                paddingPx = safePaddingPx
            )
        } else {
            null
        }
    }

    val previousBitmapHolder = remember(keepPreviousWhileLoading, colorArgb) {
        PreviousBitmapHolder()
    }

    @Suppress("ProduceStateDoesNotAssignValue")
    val renderResult by produceState<Pair<LatexCacheKey, LatexRenderState>>(
        initialValue = if (cachedBitmap != null) {
            renderKey to LatexRenderState.Ready(cachedBitmap)
        } else {
            renderKey to LatexRenderState.Loading
        },
        isReady,
        renderKey,
        cacheable
    ) {
        if (cachedBitmap != null) {
            value = renderKey to LatexRenderState.Ready(cachedBitmap)
            return@produceState
        }
        if (!isReady) {
            value = renderKey to LatexRenderState.Loading
            return@produceState
        }
        value = renderKey to LatexRenderState.Loading
        val rendered = withContext(LatexRenderDispatcher) {
            ensureActive()
            LatexBitmapCache.renderOrNull(
                tex = themedTex,
                textSizePx = textSizePx,
                colorArgb = colorArgb,
                displayMode = displayMode,
                cacheable = cacheable,
                paddingPx = safePaddingPx
            )
        }
        value = if (rendered != null) {
            renderKey to LatexRenderState.Ready(rendered)
        } else {
            renderKey to LatexRenderState.Failed
        }
    }

    val currentState: LatexRenderState = when {
        cachedBitmap != null -> LatexRenderState.Ready(cachedBitmap)
        renderResult.first == renderKey -> renderResult.second
        else -> LatexRenderState.Loading
    }

    val displayBitmap: ImageBitmap? = when (currentState) {
        is LatexRenderState.Ready -> currentState.bitmap
        LatexRenderState.Loading -> if (keepPreviousWhileLoading) previousBitmapHolder.value else null
        LatexRenderState.Failed -> null
    }

    SideEffect {
        if (keepPreviousWhileLoading) {
            when (currentState) {
                is LatexRenderState.Ready -> previousBitmapHolder.value = currentState.bitmap
                LatexRenderState.Failed -> previousBitmapHolder.value = null
                LatexRenderState.Loading -> Unit
            }
        }
    }

    if (displayBitmap != null) {
        Image(
            bitmap = displayBitmap,
            contentDescription = resolvedDescription,
            contentScale = ContentScale.Inside,
            modifier = modifier
        )
    } else {
        val fallback = fallbackText ?: remember(themedTex) { JLatexMathSanitizer.fallbackPlainText(themedTex) }
        Text(
            text = fallback,
            modifier = modifier.semantics { contentDescription = resolvedDescription },
            color = color,
            fontSize = scaledTextSizeSp.sp,
            fontFamily = if (fallbackText != null) FontFamily.Default else FontFamily.Monospace,
            maxLines = if (fallbackText != null) 1 else 3,
            softWrap = fallbackText == null,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun computeEditorScrollTargetPx(
    cursorProgress: Float,
    currentScrollPx: Int,
    maxScrollPx: Int,
    viewportWidthPx: Int,
    contentWidthPx: Int,
    marginPx: Int
): Int? {
    if (maxScrollPx <= 0 || viewportWidthPx <= 0 || contentWidthPx <= 0) {
        return if (currentScrollPx != 0) 0 else null
    }
    val progress = cursorProgress.coerceIn(0f, 1f)
    val cursorX = (progress * contentWidthPx).roundToInt().coerceIn(0, contentWidthPx)
    val safeMargin = marginPx.coerceIn(0, viewportWidthPx / 3)
    val visibleLeft = currentScrollPx + safeMargin
    val visibleRight = currentScrollPx + viewportWidthPx - safeMargin
    val target = when {
        cursorX < visibleLeft -> (cursorX - safeMargin).coerceIn(0, maxScrollPx)
        cursorX > visibleRight -> (cursorX - viewportWidthPx + safeMargin).coerceIn(0, maxScrollPx)
        else -> return null
    }
    return if (target != currentScrollPx) target else null
}

/**
 * Shared live math editor viewport for Calculator, Graph, and Tools inputs.
 * Keeps the previous rendered bitmap visible while the next frame renders, bypasses
 * [LatexBitmapCache] so transient edits never evict static formulas, applies the
 * theme-aware cursor fallback when blank, and smoothly scrolls horizontally only when
 * the estimated active cursor leaves the visible window.
 */
@Composable
fun LiveLatexEditorViewport(
    tex: String,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.CenterStart,
    textSizeSp: Float = 18f,
    color: Color = LocalContentColor.current,
    displayMode: Boolean = false,
    spokenDescription: String? = null,
    latexModifier: Modifier = Modifier,
    cursorProgress: Float = 1f
) {
    val tokens = LocalCalculusDesignTokens.current
    val resolvedTex = tex.ifBlank { tokens.latexCursorTex }
    val scrollState = rememberScrollState()
    val marginPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var contentWidthPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(resolvedTex, cursorProgress, scrollState.maxValue, viewportWidthPx, contentWidthPx) {
        val target = computeEditorScrollTargetPx(
            cursorProgress = cursorProgress,
            currentScrollPx = scrollState.value,
            maxScrollPx = scrollState.maxValue,
            viewportWidthPx = viewportWidthPx,
            contentWidthPx = contentWidthPx,
            marginPx = marginPx
        )
        if (target != null) {
            scrollState.animateScrollTo(target)
        }
    }
    Box(
        modifier = modifier
            .onSizeChanged { viewportWidthPx = it.width }
            .horizontalScroll(scrollState),
        contentAlignment = contentAlignment
    ) {
        LatexView(
            tex = resolvedTex,
            modifier = latexModifier.onSizeChanged { contentWidthPx = it.width },
            textSizeSp = textSizeSp,
            color = color,
            displayMode = displayMode,
            spokenDescription = spokenDescription,
            keepPreviousWhileLoading = true,
            cacheable = false
        )
    }
}

internal sealed interface MixedLatexBlock {
    data class InlineParagraph(val segments: List<InlineLatexSegment>) : MixedLatexBlock
    data class DisplayBlock(val tex: String) : MixedLatexBlock
}

internal fun groupMixedLatexBlocks(segments: List<InlineLatexSegment>): List<MixedLatexBlock> {
    if (segments.isEmpty()) return emptyList()
    val blocks = mutableListOf<MixedLatexBlock>()
    val currentInline = mutableListOf<InlineLatexSegment>()

    fun flushInline() {
        if (currentInline.isEmpty()) return
        val hasMath = currentInline.any { it is InlineLatexSegment.InlineMath }
        val trimmed = currentInline.toMutableList()
        if (trimmed.firstOrNull() is InlineLatexSegment.Text) {
            val first = trimmed.first() as InlineLatexSegment.Text
            val t = first.content.trimStart()
            if (t.isEmpty()) trimmed.removeAt(0) else trimmed[0] = InlineLatexSegment.Text(t)
        }
        if (trimmed.lastOrNull() is InlineLatexSegment.Text) {
            val last = trimmed.last() as InlineLatexSegment.Text
            val t = last.content.trimEnd()
            if (t.isEmpty()) trimmed.removeAt(trimmed.lastIndex) else trimmed[trimmed.lastIndex] = InlineLatexSegment.Text(t)
        }
        if (trimmed.isNotEmpty() && (hasMath || trimmed.any { it.content.isNotBlank() })) {
            blocks.add(MixedLatexBlock.InlineParagraph(trimmed))
        }
        currentInline.clear()
    }

    for (seg in segments) {
        when (seg) {
            is InlineLatexSegment.DisplayMath -> {
                flushInline()
                if (seg.content.isNotBlank()) {
                    blocks.add(MixedLatexBlock.DisplayBlock(seg.content))
                }
            }
            is InlineLatexSegment.Text,
            is InlineLatexSegment.InlineMath -> currentInline.add(seg)
        }
    }
    flushInline()
    return blocks
}

internal fun resolveMixedLatexTextStyle(
    textSizeSp: Float?,
    textStyle: TextStyle?,
    defaultStyle: TextStyle,
    mathFontScale: Float
): TextStyle {
    return when {
        textSizeSp != null -> (textStyle ?: defaultStyle).copy(fontSize = (textSizeSp * mathFontScale).sp)
        textStyle != null && textStyle.fontSize != TextUnit.Unspecified -> textStyle
        textStyle != null -> textStyle.copy(fontSize = (14f * mathFontScale).sp)
        else -> defaultStyle.copy(fontSize = (14f * mathFontScale).sp)
    }
}

/**
 * Renders prose containing inline `$...$` LaTeX spans via Compose [Text] + [InlineTextContent]
 * so prose wraps word-by-word without orphan punctuation gaps, and renders display `$$...$$`
 * blocks as separate horizontally scrollable [LatexView] rows.
 */
@Composable
fun MixedLatexText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    textSizeSp: Float? = null,
    mathSizeSp: Float = 15f,
    textStyle: TextStyle? = null,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    overflow: TextOverflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
    paddingPx: Int = 4,
    scaleWithMathFont: Boolean = true
) {
    if (text.isBlank()) return
    val mathFontScale = if (scaleWithMathFont) LocalMathFontScale.current else 1f
    val resolvedStyle = resolveMixedLatexTextStyle(
        textSizeSp = textSizeSp,
        textStyle = textStyle,
        defaultStyle = LocalTextStyle.current,
        mathFontScale = mathFontScale
    )
    val segments = remember(text) { splitInlineLatex(text) }
    if (segments.isEmpty()) return

    if (segments.size == 1 && segments[0] is InlineLatexSegment.Text) {
        Text(
            text = segments[0].content,
            modifier = modifier,
            color = color,
            style = resolvedStyle,
            maxLines = maxLines,
            softWrap = !singleLine,
            overflow = overflow
        )
        return
    }

    val blocks = remember(segments) { groupMixedLatexBlocks(segments) }
    if (blocks.isEmpty()) return

    if (blocks.size == 1 && blocks[0] is MixedLatexBlock.InlineParagraph) {
        MixedInlineParagraph(
            segments = (blocks[0] as MixedLatexBlock.InlineParagraph).segments,
            modifier = modifier,
            color = color,
            mathSizeSp = mathSizeSp,
            textStyle = resolvedStyle,
            singleLine = singleLine,
            maxLines = maxLines,
            overflow = overflow,
            paddingPx = paddingPx,
            scaleWithMathFont = scaleWithMathFont
        )
        return
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (block in blocks) {
            when (block) {
                is MixedLatexBlock.InlineParagraph -> {
                    MixedInlineParagraph(
                        segments = block.segments,
                        modifier = Modifier.fillMaxWidth(),
                        color = color,
                        mathSizeSp = mathSizeSp,
                        textStyle = resolvedStyle,
                        singleLine = singleLine,
                        maxLines = maxLines,
                        overflow = overflow,
                        paddingPx = paddingPx,
                        scaleWithMathFont = scaleWithMathFont
                    )
                }
                is MixedLatexBlock.DisplayBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        LatexView(
                            tex = block.tex,
                            textSizeSp = mathSizeSp,
                            color = color,
                            displayMode = true,
                            paddingPx = paddingPx,
                            scaleWithMathFont = scaleWithMathFont
                        )
                    }
                }
            }
        }
    }
}

internal fun resolveInlineParagraphMaxWidthPx(
    hasBoundedWidth: Boolean,
    maxWidthConstraintPx: Int
): Float = if (hasBoundedWidth && maxWidthConstraintPx > 0) {
    maxWidthConstraintPx.toFloat()
} else {
    Float.POSITIVE_INFINITY
}

internal suspend fun resolveInlineMathBitmaps(
    isReady: Boolean,
    inlineMathEntries: List<Pair<Int, String>>,
    initialCached: Map<Int, ImageBitmap>,
    currentValue: Map<Int, ImageBitmap?>,
    onValueUpdate: (Map<Int, ImageBitmap?>) -> Unit,
    renderMissing: suspend (List<Pair<Int, String>>) -> Map<Int, ImageBitmap?>
) {
    if (currentValue != initialCached) {
        onValueUpdate(initialCached)
    }
    if (!isReady) return
    val missing = inlineMathEntries.filter { (idx, _) -> !initialCached.containsKey(idx) }
    if (missing.isEmpty()) return
    val resolved = initialCached.toMutableMap<Int, ImageBitmap?>()
    resolved.putAll(renderMissing(missing))
    onValueUpdate(resolved.toMap())
}

@Composable
private fun MixedInlineParagraph(
    segments: List<InlineLatexSegment>,
    modifier: Modifier,
    color: Color,
    mathSizeSp: Float,
    textStyle: TextStyle,
    singleLine: Boolean,
    maxLines: Int,
    overflow: TextOverflow,
    paddingPx: Int,
    scaleWithMathFont: Boolean
) {
    val safePaddingPx = paddingPx.coerceIn(0, 16)
    val hasInlineMath = remember(segments) {
        segments.any { it is InlineLatexSegment.InlineMath }
    }
    if (!hasInlineMath) {
        val plain = remember(segments) { segments.joinToString(separator = "") { it.content } }
        Text(
            text = plain,
            modifier = modifier,
            color = color,
            style = textStyle,
            maxLines = maxLines,
            softWrap = !singleLine,
            overflow = overflow
        )
        return
    }

    val isReady by JLatexMathInitializer.isReady.collectAsState()
    val isPortuguese = LocalIsPortuguese.current
    val cursorColorHex = LocalCalculusDesignTokens.current.latexCursorHex
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    LaunchedEffect(appContext) {
        if (!isReady) {
            withFrameNanos { }
            if (!JLatexMathInitializer.isReady.value) {
                JLatexMathInitializer.initAsync(appContext)
            }
        }
    }

    val density = LocalDensity.current
    val scaledMathSizeSp = mathSizeSp * if (scaleWithMathFont) LocalMathFontScale.current else 1f
    val mathSizePx = with(density) { scaledMathSizeSp.sp.toPx() }
    val sizePxInt = mathSizePx.roundToInt().coerceIn(8, 240)
    val colorArgb = color.toArgb()

    val inlineMathEntries = remember(segments, cursorColorHex) {
        segments.mapIndexedNotNull { idx, seg ->
            if (seg is InlineLatexSegment.InlineMath) {
                idx to JLatexMathSanitizer.applyCursorColor(seg.content, cursorColorHex)
            } else {
                null
            }
        }
    }

    val initialCached = remember(isReady, inlineMathEntries, sizePxInt, colorArgb, safePaddingPx) {
        if (!isReady) {
            emptyMap()
        } else {
            buildMap<Int, ImageBitmap> {
                for ((idx, tex) in inlineMathEntries) {
                    LatexBitmapCache.getCached(
                        tex = tex,
                        textSizePx = mathSizePx,
                        colorArgb = colorArgb,
                        displayMode = false,
                        paddingPx = safePaddingPx
                    )?.let { put(idx, it) }
                }
            }
        }
    }

    val renderedBitmaps by produceState<Map<Int, ImageBitmap?>>(
        initialValue = initialCached,
        isReady,
        inlineMathEntries,
        sizePxInt,
        colorArgb,
        safePaddingPx
    ) {
        resolveInlineMathBitmaps(
            isReady = isReady,
            inlineMathEntries = inlineMathEntries,
            initialCached = initialCached,
            currentValue = value,
            onValueUpdate = { value = it }
        ) { missing ->
            withContext(LatexRenderDispatcher) {
                buildMap<Int, ImageBitmap?> {
                    for ((idx, tex) in missing) {
                        ensureActive()
                        put(
                            idx,
                            LatexBitmapCache.renderOrNull(
                                tex = tex,
                                textSizePx = mathSizePx,
                                colorArgb = colorArgb,
                                displayMode = false,
                                cacheable = true,
                                paddingPx = safePaddingPx
                            )
                        )
                    }
                }
            }
        }
    }

    val renderContent: @Composable (Float) -> Unit = { maxWidthPx ->
        val annotated = remember(segments, isPortuguese) {
            buildAnnotatedString {
                segments.forEachIndexed { idx, seg ->
                    when (seg) {
                        is InlineLatexSegment.Text -> append(seg.content)
                        is InlineLatexSegment.InlineMath -> {
                            val spoken = MathSpeechFormatter.fromLatex(seg.content, isPortuguese)
                                .ifBlank { JLatexMathSanitizer.fallbackPlainText(seg.content) }
                            appendInlineContent(id = "math_$idx", alternateText = spoken)
                        }
                        is InlineLatexSegment.DisplayMath -> Unit
                    }
                }
            }
        }

        val inlineContent = remember(
            segments,
            renderedBitmaps,
            maxWidthPx,
            mathSizePx,
            scaledMathSizeSp,
            color,
            density
        ) {
            buildMap<String, InlineTextContent> {
                segments.forEachIndexed { idx, seg ->
                    if (seg is InlineLatexSegment.InlineMath) {
                        val bitmap = renderedBitmaps[idx]
                        if (bitmap != null) {
                            val rawW = bitmap.width.coerceAtLeast(1).toFloat()
                            val rawH = bitmap.height.coerceAtLeast(1).toFloat()
                            val scale = if (rawW > maxWidthPx) maxWidthPx / rawW else 1f
                            val widthSp = with(density) { (rawW * scale).toSp() }
                            val heightSp = with(density) { (rawH * scale).toSp() }
                            put(
                                "math_$idx",
                                InlineTextContent(
                                    placeholder = Placeholder(
                                        width = widthSp,
                                        height = heightSp,
                                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                                    )
                                ) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            )
                        } else {
                            val fallback = JLatexMathSanitizer.fallbackPlainText(seg.content)
                            val estW = (fallback.length.coerceAtLeast(1) * mathSizePx * 0.62f)
                                .coerceAtMost(maxWidthPx)
                            val estH = mathSizePx * 1.25f
                            put(
                                "math_$idx",
                                InlineTextContent(
                                    placeholder = Placeholder(
                                        width = with(density) { estW.toSp() },
                                        height = with(density) { estH.toSp() },
                                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                                    )
                                ) {
                                    Text(
                                        text = fallback,
                                        color = color,
                                        fontSize = scaledMathSizeSp.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = annotated,
            inlineContent = inlineContent,
            color = color,
            style = textStyle,
            maxLines = maxLines,
            softWrap = !singleLine,
            overflow = overflow
        )
    }

    if (singleLine) {
        Box(modifier = modifier) {
            renderContent(Float.POSITIVE_INFINITY)
        }
    } else {
        BoxWithConstraints(modifier = modifier) {
            val maxWidthPx = resolveInlineParagraphMaxWidthPx(
                hasBoundedWidth = constraints.hasBoundedWidth,
                maxWidthConstraintPx = constraints.maxWidth
            )
            renderContent(maxWidthPx)
        }
    }
}


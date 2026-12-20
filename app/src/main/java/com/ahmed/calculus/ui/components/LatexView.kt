package com.ahmed.calculus.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.calculus.core.i18n.MathSpeechFormatter
import com.ahmed.calculus.ui.theme.LocalIsPortuguese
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
    val displayMode: Boolean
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
    private const val MAX_BITMAP_WIDTH = 4096
    private const val MAX_BITMAP_HEIGHT = 2048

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
        displayMode: Boolean
    ): LatexCacheKey? {
        val trimmed = tex.trim()
        if (trimmed.isEmpty()) return null
        val sizePxInt = textSizePx.roundToInt().coerceIn(8, 240)
        return LatexCacheKey(trimmed, sizePxInt, colorArgb, displayMode)
    }

    fun getCached(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean
    ): ImageBitmap? {
        val key = buildKey(tex, textSizePx, colorArgb, displayMode) ?: return null
        return synchronized(lru) { lru.get(key) }?.imageBitmap
    }

    fun renderOrNull(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean,
        cacheable: Boolean = true
    ): ImageBitmap? {
        val key = buildKey(tex, textSizePx, colorArgb, displayMode) ?: return null
        if (cacheable) {
            synchronized(lru) { lru.get(key) }?.let { return it.imageBitmap }
        }

        val preparedTex = sanitizeForJLatexMath(key.tex, displayMode)
        return try {
            val drawable = JLatexMathDrawable.builder(preparedTex)
                .textSize(key.textSizePx.toFloat())
                .color(colorArgb)
                .padding(4)
                .build()

            val width = drawable.intrinsicWidth.coerceAtLeast(1)
            val height = drawable.intrinsicHeight.coerceAtLeast(1)
            if (width > MAX_BITMAP_WIDTH || height > MAX_BITMAP_HEIGHT) {
                return null
            }

            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)

            val byteCount = bitmap.allocationByteCount.coerceAtLeast(1)
            val imageBitmap = bitmap.asImageBitmap()
            if (cacheable && byteCount <= lru.maxSize()) {
                synchronized(lru) { lru.put(key, CachedBitmap(imageBitmap, byteCount)) }
            }
            imageBitmap
        } catch (_: Throwable) {
            null
        }
    }

    internal fun sanitizeForJLatexMath(raw: String, displayMode: Boolean): String {
        var s = raw
            .replace("\\color{", "\\fgcolor{")
            .replace("\\displaystyle", "")
            .trim()
        if (displayMode) {
            s = "\\displaystyle $s"
        }
        return s
    }

    fun fallbackPlainText(raw: String): String {
        return raw
            .replace(Regex("\\\\fgcolor\\{[^}]*\\}\\{([^}]*)\\}"), "|")
            .replace("\\left", "")
            .replace("\\right", "")
            .replace("\\times", "×")
            .replace("\\div", "÷")
            .replace("\\pi", "π")
            .replace("\\infty", "∞")
            .replace("\\cdot", "·")
            .replace("\\to", "→")
            .replace("\\vert", "|")
            .replace("\\square", "□")
            .replace("{", "")
            .replace("}", "")
            .replace("\\", "")
            .trim()
    }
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
    cacheable: Boolean = true
) {
    if (tex.isBlank()) {
        Spacer(modifier = modifier.height((textSizeSp * 1.2f).dp))
        return
    }

    val isReady by JLatexMathInitializer.isReady.collectAsState()
    val isPortuguese = LocalIsPortuguese.current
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
    val textSizePx = with(density) { textSizeSp.sp.toPx() }
    val sizePxInt = textSizePx.roundToInt().coerceIn(8, 240)
    val colorArgb = color.toArgb()
    val renderKey = remember(tex, sizePxInt, colorArgb, displayMode) {
        LatexCacheKey(tex.trim(), sizePxInt, colorArgb, displayMode)
    }

    val cachedBitmap = remember(isReady, renderKey, cacheable) {
        if (isReady && cacheable) {
            LatexBitmapCache.getCached(
                tex = tex,
                textSizePx = textSizePx,
                colorArgb = colorArgb,
                displayMode = displayMode
            )
        } else {
            null
        }
    }

    val previousBitmapHolder = remember(keepPreviousWhileLoading, colorArgb) {
        PreviousBitmapHolder()
    }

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
                tex = tex,
                textSizePx = textSizePx,
                colorArgb = colorArgb,
                displayMode = displayMode,
                cacheable = cacheable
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
        val fallback = remember(tex) { LatexBitmapCache.fallbackPlainText(tex) }
        Text(
            text = fallback,
            modifier = modifier.semantics { contentDescription = resolvedDescription },
            color = color,
            fontSize = textSizeSp.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Renders prose containing inline `$...$` LaTeX spans seamlessly using Text + LatexView.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MixedLatexText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    textSizeSp: Float = 14f,
    mathSizeSp: Float = 15f
) {
    if (text.isBlank()) return
    val parts = remember(text) { splitInlineLatex(text) }
    if (parts.size == 1 && !parts[0].second) {
        Text(
            text = parts[0].first,
            modifier = modifier,
            color = color,
            style = LocalTextStyle.current.copy(fontSize = textSizeSp.sp)
        )
        return
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        for ((content, isMath) in parts) {
            if (isMath) {
                LatexView(
                    tex = content,
                    textSizeSp = mathSizeSp,
                    color = color,
                    displayMode = false
                )
            } else if (content.isNotBlank()) {
                Text(
                    text = content.trim(),
                    color = color,
                    style = LocalTextStyle.current.copy(fontSize = textSizeSp.sp)
                )
            }
        }
    }
}

private fun splitInlineLatex(input: String): List<Pair<String, Boolean>> {
    val result = mutableListOf<Pair<String, Boolean>>()
    var idx = 0
    while (idx < input.length) {
        val start = input.indexOf('$', idx)
        if (start < 0) {
            val tail = input.substring(idx)
            if (tail.isNotEmpty()) result.add(tail to false)
            break
        }
        if (start > idx) {
            result.add(input.substring(idx, start) to false)
        }
        val end = input.indexOf('$', start + 1)
        if (end < 0) {
            result.add(input.substring(start) to false)
            break
        }
        val math = input.substring(start + 1, end).trim()
        if (math.isNotEmpty()) {
            result.add(math to true)
        }
        idx = end + 1
    }
    return result
}

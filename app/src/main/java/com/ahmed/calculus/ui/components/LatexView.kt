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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.noties.jlatexmath.JLatexMathAndroid
import ru.noties.jlatexmath.JLatexMathDrawable
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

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

private data class LatexCacheKey(
    val tex: String,
    val textSizePx: Int,
    val colorArgb: Int,
    val displayMode: Boolean
)

private object LatexBitmapCache {
    private const val MAX_ENTRIES = 128
    private const val MAX_BITMAP_WIDTH = 4096
    private const val MAX_BITMAP_HEIGHT = 2048

    private val lru = LruCache<LatexCacheKey, ImageBitmap>(MAX_ENTRIES)

    fun renderOrNull(
        tex: String,
        textSizePx: Float,
        colorArgb: Int,
        displayMode: Boolean
    ): ImageBitmap? {
        val trimmed = tex.trim()
        if (trimmed.isEmpty()) return null
        val sizePxInt = textSizePx.roundToInt().coerceIn(8, 240)
        val key = LatexCacheKey(trimmed, sizePxInt, colorArgb, displayMode)
        synchronized(lru) { lru.get(key) }?.let { return it }

        val preparedTex = sanitizeForJLatexMath(trimmed, displayMode)
        return try {
            val drawable = JLatexMathDrawable.builder(preparedTex)
                .textSize(sizePxInt.toFloat())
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

            val imageBitmap = bitmap.asImageBitmap()
            synchronized(lru) { lru.put(key, imageBitmap) }
            imageBitmap
        } catch (_: Throwable) {
            null
        }
    }

    private fun sanitizeForJLatexMath(raw: String, displayMode: Boolean): String {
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
    spokenDescription: String? = null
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
            JLatexMathInitializer.initAsync(appContext)
        }
    }

    val density = LocalDensity.current
    val textSizePx = with(density) { textSizeSp.sp.toPx() }
    val colorArgb = color.toArgb()

    val rendered = if (isReady) {
        remember(tex, textSizePx.roundToInt(), colorArgb, displayMode) {
            LatexBitmapCache.renderOrNull(
                tex = tex,
                textSizePx = textSizePx,
                colorArgb = colorArgb,
                displayMode = displayMode
            )
        }
    } else {
        null
    }

    if (rendered != null) {
        Image(
            bitmap = rendered,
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

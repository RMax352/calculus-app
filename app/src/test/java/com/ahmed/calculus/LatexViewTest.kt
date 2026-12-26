package com.ahmed.calculus.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import com.ahmed.calculus.core.export.InlineLatexSegment
import com.ahmed.calculus.core.export.splitInlineLatex
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

class LatexViewTest {

    private class FakeImageBitmap(
        override val width: Int,
        override val height: Int
    ) : ImageBitmap {
        override val colorSpace: ColorSpace = ColorSpaces.Srgb
        override val config: ImageBitmapConfig = ImageBitmapConfig.Argb8888
        override val hasAlpha: Boolean = true
        override fun prepareToDraw() = Unit
        override fun readPixels(
            buffer: IntArray,
            startX: Int,
            startY: Int,
            width: Int,
            height: Int,
            bufferOffset: Int,
            stride: Int
        ) = Unit
    }

    @Test
    fun computeCacheBudgetBytes_respectsHeapFractionAndCapsAt12MiB() {
        val mib = 1024 * 1024
        assertEquals(2 * mib, LatexBitmapCache.computeCacheBudgetBytes(16L * mib))
        assertEquals(4 * mib, LatexBitmapCache.computeCacheBudgetBytes(64L * mib))
        assertEquals(8 * mib, LatexBitmapCache.computeCacheBudgetBytes(128L * mib))
        assertEquals(12 * mib, LatexBitmapCache.computeCacheBudgetBytes(256L * mib))
        assertEquals(12 * mib, LatexBitmapCache.computeCacheBudgetBytes(1024L * mib))
    }

    @Test
    fun buildKey_normalizesBlankTrimAndClampsSize() {
        assertNull(LatexBitmapCache.buildKey("   ", 20f, 0xFF000000.toInt(), false))

        val smallKey = LatexBitmapCache.buildKey("  x^2  ", 2.4f, 0xFF112233.toInt(), true)
        assertEquals(LatexCacheKey("x^2", 8, 0xFF112233.toInt(), true), smallKey)

        val largeKey = LatexBitmapCache.buildKey("x", 999.9f, 0xFF000000.toInt(), false)
        assertEquals(LatexCacheKey("x", 240, 0xFF000000.toInt(), false, paddingPx = 4), largeKey)

        val compactKey = LatexBitmapCache.buildKey("\\frac{d}{dx}", 13f, 0xFFFFFFFF.toInt(), false, paddingPx = 1)
        assertEquals(LatexCacheKey("\\frac{d}{dx}", 13, 0xFFFFFFFF.toInt(), false, paddingPx = 1), compactKey)
        assertEquals(
            LatexCacheKey("x", 16, 0xFFFFFFFF.toInt(), false, paddingPx = 0),
            LatexBitmapCache.buildKey("x", 16f, 0xFFFFFFFF.toInt(), false, paddingPx = -3)
        )
        assertEquals(
            LatexCacheKey("x", 16, 0xFFFFFFFF.toInt(), false, paddingPx = 16),
            LatexBitmapCache.buildKey("x", 16f, 0xFFFFFFFF.toInt(), false, paddingPx = 99)
        )
    }

    @Test
    fun sanitizeForJLatexMath_replacesColorAndAppliesDisplayMode() {
        assertEquals(
            "\\fgcolor{#FFA451}{\\vert}x",
            LatexBitmapCache.sanitizeForJLatexMath("\\color{#FFA451}{\\vert}x", displayMode = false)
        )
        assertEquals(
            "\\displaystyle \\frac{1}{2}",
            LatexBitmapCache.sanitizeForJLatexMath("\\displaystyle \\frac{1}{2}", displayMode = true)
        )
    }

    @Test
    fun fallbackPlainText_stripsLatexCommandsAndCursorMarkup() {
        assertEquals(
            "2× 3|",
            LatexBitmapCache.fallbackPlainText("2\\times 3\\fgcolor{#FFA451}{\\vert}")
        )
    }

    @Test
    fun latexRenderDispatcher_runsOffCallingThreadAndSerializesWork() = runBlocking {
        val callerThread = Thread.currentThread().name
        val activeCount = AtomicInteger(0)
        val maxConcurrent = AtomicInteger(0)

        val workerThreads = (1..8).map {
            async(LatexRenderDispatcher) {
                val now = activeCount.incrementAndGet()
                maxConcurrent.accumulateAndGet(now, ::maxOf)
                Thread.sleep(10)
                activeCount.decrementAndGet()
                Thread.currentThread().name
            }
        }.awaitAll()

        assertEquals(1, maxConcurrent.get())
        assertTrue(workerThreads.all { it != callerThread })
    }

    @Test
    fun latexRenderDispatcher_cancelsQueuedJobBeforeExecution() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val startedFirst = CompletableDeferred<Unit>()
        val secondExecuted = AtomicBoolean(false)

        val firstJob = launch(LatexRenderDispatcher) {
            startedFirst.complete(Unit)
            withContext(Dispatchers.IO) {
                gate.await()
            }
        }
        startedFirst.await()

        val blockerEntered = CompletableDeferred<Unit>()
        val releaseBlocker = AtomicBoolean(false)
        val blockingJob = launch(LatexRenderDispatcher) {
            blockerEntered.complete(Unit)
            while (!releaseBlocker.get()) {
                Thread.sleep(5)
            }
        }
        blockerEntered.await()

        val queuedJob = launch(LatexRenderDispatcher) {
            secondExecuted.set(true)
        }

        // Cancel queued job while the single worker slot is occupied
        queuedJob.cancel()
        releaseBlocker.set(true)
        gate.complete(Unit)

        blockingJob.join()
        firstJob.join()
        queuedJob.cancelAndJoin()

        assertFalse("Cancelled queued render job should not execute", secondExecuted.get())
    }

    @Test
    fun computeDownscaledTextSizePx_scalesOversizedWidthAndHeightAndClampsToFloor() {
        // Within bounds: unchanged
        assertEquals(
            48f,
            LatexBitmapCache.computeDownscaledTextSizePx(48f, 1200, 300)!!,
            1e-3f
        )

        // Oversized width (8192 > 4096) scales proportionally with safety margin
        val widthScaled = LatexBitmapCache.computeDownscaledTextSizePx(60f, 8192, 200)
        assertNotNull(widthScaled)
        assertTrue("Expected downscaled text size < 30f, got $widthScaled", widthScaled!! in 28f..30f)

        // Oversized height (4096 > 2048) scales proportionally
        val heightScaled = LatexBitmapCache.computeDownscaledTextSizePx(60f, 800, 4096)
        assertNotNull(heightScaled)
        assertTrue("Expected downscaled text size < 30f, got $heightScaled", heightScaled!! in 28f..30f)

        // Extremely wide formula clamps to minimum readable floor (8f)
        val clamped = LatexBitmapCache.computeDownscaledTextSizePx(24f, 40000, 100)
        assertEquals(LatexBitmapCache.MIN_READABLE_TEXT_SIZE_PX, clamped!!, 1e-3f)

        // Already at minimum floor and still oversized -> null
        assertNull(
            LatexBitmapCache.computeDownscaledTextSizePx(
                LatexBitmapCache.MIN_READABLE_TEXT_SIZE_PX,
                8000,
                100
            )
        )
    }

    @Test
    fun renderOrNullWithFactory_downscalesOversizedWidthAndHeightToFitWithinBounds() {
        val requestedSizes = mutableListOf<Float>()
        val bitmap = LatexBitmapCache.renderOrNullWithFactory(
            tex = "\\sum_{n=0}^{20} \\frac{x^n}{n!}",
            textSizePx = 64f,
            colorArgb = 0xFF000000.toInt(),
            displayMode = true,
            cacheable = false
        ) { _, sizePx, _ ->
            requestedSizes.add(sizePx)
            val width = (sizePx * 120f).roundToInt().coerceAtLeast(1) // 7680px at 64f
            val height = (sizePx * 3f).roundToInt().coerceAtLeast(1)
            MeasuredLatexDrawable(
                width = width,
                height = height,
                byteCount = width * height * 4,
                render = { FakeImageBitmap(width, height) }
            )
        }

        assertNotNull("Oversized formula should downscale and render instead of returning null", bitmap)
        assertEquals("Expected initial attempt + downscaled rebuild", 2, requestedSizes.size)
        assertTrue(bitmap!!.width <= LatexBitmapCache.MAX_BITMAP_WIDTH)
        assertTrue(bitmap.height <= LatexBitmapCache.MAX_BITMAP_HEIGHT)
        assertTrue(requestedSizes[1] < requestedSizes[0])

        // Oversized height case
        val heightSizes = mutableListOf<Float>()
        val tallBitmap = LatexBitmapCache.renderOrNullWithFactory(
            tex = "\\begin{pmatrix} 1 \\\\ 2 \\\\ 3 \\end{pmatrix}",
            textSizePx = 64f,
            colorArgb = 0xFF000000.toInt(),
            displayMode = true,
            cacheable = false
        ) { _, sizePx, _ ->
            heightSizes.add(sizePx)
            val width = (sizePx * 10f).roundToInt().coerceAtLeast(1)
            val height = (sizePx * 64f).roundToInt().coerceAtLeast(1) // 4096px > 2048px at 64f
            MeasuredLatexDrawable(
                width = width,
                height = height,
                byteCount = width * height * 4,
                render = { FakeImageBitmap(width, height) }
            )
        }

        assertNotNull(tallBitmap)
        assertEquals(2, heightSizes.size)
        assertTrue(tallBitmap!!.width <= LatexBitmapCache.MAX_BITMAP_WIDTH)
        assertTrue(tallBitmap.height <= LatexBitmapCache.MAX_BITMAP_HEIGHT)
    }

    @Test
    fun renderOrNullWithFactory_returnsNullWhenStillOversizedAtMinimumFloor() {
        val requestedSizes = mutableListOf<Float>()
        val result = LatexBitmapCache.renderOrNullWithFactory(
            tex = "x_1 + x_2 + \\dots + x_{999}",
            textSizePx = 40f,
            colorArgb = 0xFF000000.toInt(),
            displayMode = true,
            cacheable = false
        ) { _, sizePx, _ ->
            requestedSizes.add(sizePx)
            val width = (sizePx * 1000f).roundToInt() // 8000px even at 8f floor
            val height = 40
            MeasuredLatexDrawable(
                width = width,
                height = height,
                byteCount = width * height * 4,
                render = { FakeImageBitmap(width, height) }
            )
        }

        assertNull("Formula still oversized at minimum floor must return null", result)
        assertEquals(2, requestedSizes.size)
        assertEquals(LatexBitmapCache.MIN_READABLE_TEXT_SIZE_PX, requestedSizes[1], 1e-3f)
    }

    @Test
    fun groupMixedLatexBlocks_preservesInlineFeynmanProseAndSeparatesDisplayMath() {
        val feynmanStep = "For a product: \$\\int u\\,dv = uv - \\int v\\,du\$. Pick \$u\$ so it gets simpler."
        val inlineBlocks = groupMixedLatexBlocks(splitInlineLatex(feynmanStep))
        assertEquals(1, inlineBlocks.size)
        val paragraph = inlineBlocks[0] as MixedLatexBlock.InlineParagraph
        assertEquals(
            listOf(
                InlineLatexSegment.Text("For a product: "),
                InlineLatexSegment.InlineMath("\\int u\\,dv = uv - \\int v\\,du"),
                InlineLatexSegment.Text(". Pick "),
                InlineLatexSegment.InlineMath("u"),
                InlineLatexSegment.Text(" so it gets simpler.")
            ),
            paragraph.segments
        )

        val withDisplay = "Apply the rule:\n\$\$\\frac{d}{dx}(x^n) = n x^{n-1}\$\$\nwhere \$n\$ is real."
        val mixedBlocks = groupMixedLatexBlocks(splitInlineLatex(withDisplay))
        assertEquals(3, mixedBlocks.size)
        assertEquals(
            MixedLatexBlock.InlineParagraph(listOf(InlineLatexSegment.Text("Apply the rule:"))),
            mixedBlocks[0]
        )
        assertEquals(
            MixedLatexBlock.DisplayBlock("\\frac{d}{dx}(x^n) = n x^{n-1}"),
            mixedBlocks[1]
        )
        assertEquals(
            MixedLatexBlock.InlineParagraph(
                listOf(
                    InlineLatexSegment.Text("where "),
                    InlineLatexSegment.InlineMath("n"),
                    InlineLatexSegment.Text(" is real.")
                )
            ),
            mixedBlocks[2]
        )
    }

    @Test
    fun computeEditorScrollTargetPx_keepsCursorVisibleWithoutSnappingToMaxValue() {
        val viewportWidth = 400
        val contentWidth = 1200
        val maxScroll = 800
        val margin = 48

        // Cursor already inside visible window at right edge: moving slightly left does NOT snap back
        assertNull(
            computeEditorScrollTargetPx(
                cursorProgress = 0.85f,
                currentScrollPx = 800,
                maxScrollPx = maxScroll,
                viewportWidthPx = viewportWidth,
                contentWidthPx = contentWidth,
                marginPx = margin
            )
        )

        // Cursor moves left past visibleLeft (800 + 48 = 848): scrolls left to reveal cursor with margin
        val scrollLeft = computeEditorScrollTargetPx(
            cursorProgress = 0.5f, // cursorX = 600
            currentScrollPx = 800,
            maxScrollPx = maxScroll,
            viewportWidthPx = viewportWidth,
            contentWidthPx = contentWidth,
            marginPx = margin
        )
        assertEquals(552, scrollLeft)

        // Cursor at start (0f) scrolls all the way to 0
        val scrollStart = computeEditorScrollTargetPx(
            cursorProgress = 0f,
            currentScrollPx = 552,
            maxScrollPx = maxScroll,
            viewportWidthPx = viewportWidth,
            contentWidthPx = contentWidth,
            marginPx = margin
        )
        assertEquals(0, scrollStart)

        // Editing near the start of a long expression stays at scroll 0 instead of jumping to maxScroll
        assertNull(
            computeEditorScrollTargetPx(
                cursorProgress = 0.08f, // cursorX = 96, within [48, 352]
                currentScrollPx = 0,
                maxScrollPx = maxScroll,
                viewportWidthPx = viewportWidth,
                contentWidthPx = contentWidth,
                marginPx = margin
            )
        )

        // Typing at the far right edge (1f) scrolls right to maxScroll
        val scrollEnd = computeEditorScrollTargetPx(
            cursorProgress = 1f,
            currentScrollPx = 700,
            maxScrollPx = maxScroll,
            viewportWidthPx = viewportWidth,
            contentWidthPx = contentWidth,
            marginPx = margin
        )
        assertEquals(maxScroll, scrollEnd)

        // Content fits within viewport (maxScroll == 0): no-op when already at 0
        assertNull(
            computeEditorScrollTargetPx(
                cursorProgress = 0.5f,
                currentScrollPx = 0,
                maxScrollPx = 0,
                viewportWidthPx = viewportWidth,
                contentWidthPx = 300,
                marginPx = margin
            )
        )
    }
}

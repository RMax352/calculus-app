package com.ahmed.calculus.ui.components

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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class LatexViewTest {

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
        assertEquals(LatexCacheKey("x", 240, 0xFF000000.toInt(), false), largeKey)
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
}

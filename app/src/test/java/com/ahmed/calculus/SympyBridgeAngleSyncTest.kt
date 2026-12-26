package com.ahmed.calculus.core.sympy

import com.ahmed.calculus.core.i18n.Translator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SympyBridgeAngleSyncTest {

    private class RecordingExecutor(
        private val onRunSettings: (String) -> Unit = {},
        private val onRunLimited: (String, String) -> String = { _, _ ->
            """{"ok":true,"result":"1","decimal":"1","latex":"1","steps":[]}"""
        }
    ) : SympyApiExecutor {
        val calls: MutableList<String> = Collections.synchronizedList(mutableListOf())

        override fun callRunSettings(payloadJson: String) {
            calls.add("settings:$payloadJson")
            onRunSettings(payloadJson)
        }

        override fun callRunLimited(
            kind: String,
            a: String,
            b: String,
            c: String,
            d: String,
            timeoutSeconds: Int
        ): String {
            calls.add("run_limited:$kind:$a")
            return onRunLimited(kind, a)
        }

        override fun callCancelAll() {
            calls.add("cancel_all")
        }
    }

    @Test
    fun enqueueAngleBeforeRun_appliesAngleUnderMutexBeforeRunLimited() = runBlocking {
        val executor = RecordingExecutor()
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(Translator("{}")),
            executorOverride = executor,
            initialReady = true
        )

        bridge.enqueueAngle("DEG")
        val res = bridge.run(kind = "smart", a = "sin(90)", lang = "en")

        assertTrue(res.ok)
        assertEquals(
            listOf(
                """settings:{"angle":"deg"}""",
                "run_limited:smart:sin(90)"
            ),
            executor.calls
        )
    }

    @Test
    fun repeatedRunsWithoutAngleChange_doNotResendSettings() = runBlocking {
        val executor = RecordingExecutor()
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(Translator("{}")),
            executorOverride = executor,
            initialReady = true
        )

        bridge.setAngle("grad")
        bridge.run(kind = "smart", a = "sin(100)", lang = "en")
        bridge.run(kind = "smart", a = "cos(100)", lang = "en")

        assertEquals(
            listOf(
                """settings:{"angle":"grad"}""",
                "run_limited:smart:sin(100)",
                "run_limited:smart:cos(100)"
            ),
            executor.calls
        )
    }

    @Test
    fun rapidAngleSwitchFollowedByConcurrentRun_serializesLatestAngleBeforeSolve() = runBlocking {
        val executor = RecordingExecutor()
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(Translator("{}")),
            executorOverride = executor,
            initialReady = true
        )

        bridge.enqueueAngle("deg")
        bridge.enqueueAngle("grad")
        val setJob = async { bridge.setAngle("grad") }
        val runJob = async { bridge.run(kind = "smart", a = "sin(100)", lang = "en") }

        setJob.await()
        val res = runJob.await()

        assertTrue(res.ok)
        val settingsIdx = executor.calls.indexOf("""settings:{"angle":"grad"}""")
        val runIdx = executor.calls.indexOf("run_limited:smart:sin(100)")
        assertTrue("Expected settings call before run_limited, got ${executor.calls}", settingsIdx in 0 until runIdx)
        assertEquals(1, executor.calls.count { it.startsWith("settings:") })
    }

    @Test
    fun setAngleAndNewRunProceedWithoutBlockingWhileCancelledPriorRunIsUnwinding() = runBlocking(Dispatchers.Default) {
        val firstRunEntered = CountDownLatch(1)
        val releaseUnwindingRun = CountDownLatch(1)
        val executor = RecordingExecutor(
            onRunLimited = { _, a ->
                if (a == "heavy_integral") {
                    firstRunEntered.countDown()
                    releaseUnwindingRun.await(5, TimeUnit.SECONDS)
                    """{"ok":false,"title":"Stopped","result":"■","error":true}"""
                } else {
                    """{"ok":true,"result":"0","decimal":"0","latex":"0","steps":[]}"""
                }
            }
        )
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(Translator("{}")),
            executorOverride = executor,
            initialReady = true
        )

        val cancelledJob = launch {
            bridge.run(kind = "smart", a = "heavy_integral", lang = "en")
        }
        assertTrue("First solve should enter runLimited", firstRunEntered.await(3, TimeUnit.SECONDS))

        // Cancel the prior solve while its Python call is still unwinding (blocked on releaseUnwindingRun)
        cancelledJob.cancel()

        try {
            // Both setAngle() and a new run() MUST complete promptly without waiting for releaseUnwindingRun
            val secondRes = withTimeout(2_000) {
                bridge.setAngle("deg")
                bridge.run(kind = "smart", a = "cos(90)", lang = "en")
            }

            assertTrue("New solve must succeed while prior solve is still unwinding", secondRes.ok)
            assertEquals("0", secondRes.result)
            val settingsIdx = executor.calls.indexOf("""settings:{"angle":"deg"}""")
            val secondRunIdx = executor.calls.indexOf("run_limited:smart:cos(90)")
            assertTrue("setAngle must be applied before the new solve: ${executor.calls}", settingsIdx in 0 until secondRunIdx)
        } finally {
            releaseUnwindingRun.countDown()
            cancelledJob.join()
        }
    }
}

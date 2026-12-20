package com.ahmed.calculus.core.sympy

import com.ahmed.calculus.core.i18n.Translator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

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
}

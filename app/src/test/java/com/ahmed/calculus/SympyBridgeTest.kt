package com.ahmed.calculus.core.sympy

import android.content.Context
import com.ahmed.calculus.core.i18n.Translator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SympyBridgeTest {

    private lateinit var translator: Translator

    @Before
    fun setUp() {
        translator = requireNotNull(Translator.fromAssetFileOrNull()) {
            "Could not load i18n_pt_en.json for SympyBridgeTest"
        }
    }

    private class FakeSympyPythonGateway : SympyPythonGateway {
        var started = false
        var startAttempts = 0
        var cancelAllCalls = 0
        val settingsPayloads = mutableListOf<String>()
        val runCalls = mutableListOf<List<String>>()

        var onStart: (Int) -> Unit = {}
        var onRunLimited: (String, String, String, String, String, Int) -> String = { _, _, _, _, _, _ ->
            """{"ok":true,"title":"Result","result":"2*x","latex":"2x"}"""
        }

        override fun ensureStarted(context: Context?) {
            startAttempts++
            onStart(startAttempts)
            started = true
        }

        override fun runLimited(
            kind: String,
            a: String,
            b: String,
            c: String,
            d: String,
            timeoutSeconds: Int
        ): String {
            runCalls.add(listOf(kind, a, b, c, d, timeoutSeconds.toString()))
            return onRunLimited(kind, a, b, c, d, timeoutSeconds)
        }

        override fun runSettings(payloadJson: String) {
            settingsPayloads.add(payloadJson)
        }

        override fun cancelAll() {
            cancelAllCalls++
        }

        override fun isStarted(): Boolean = started
    }

    @Test
    fun run_rethrowsCancellationExceptionInsteadOfSwallowingIt() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gateway = FakeSympyPythonGateway()
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = backgroundScope
        )

        var caughtCancellation = false
        val job = launch(dispatcher) {
            try {
                bridge.run(kind = "diff", a = "x^2", lang = "en")
            } catch (ce: CancellationException) {
                caughtCancellation = true
                throw ce
            }
        }

        // Advance so job suspends waiting for readySignal
        testScheduler.runCurrent()
        job.cancel()
        advanceUntilIdle()

        assertTrue("Expected CancellationException to be rethrown", caughtCancellation)
        assertTrue(job.isCancelled)
    }

    @Test
    fun startAsync_resetsStateOnFailureAndRecoversOnRetry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gateway = FakeSympyPythonGateway().apply {
            onStart = { attempt ->
                if (attempt == 1) throw IllegalStateException("Simulated Chaquopy init failure")
            }
        }
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = this
        )

        // First startup attempt fails
        val firstRun = async(dispatcher) { bridge.run(kind = "smart", a = "2+2", lang = "en") }
        bridge.startAsync(null)
        advanceUntilIdle()

        val firstRes = firstRun.await()
        assertFalse(firstRes.ok)
        assertTrue(firstRes.error)
        assertFalse(bridge.isReady.value)
        assertEquals(1, gateway.startAttempts)

        // Second startup attempt succeeds after recovery
        bridge.startAsync(null)
        advanceUntilIdle()

        assertTrue(bridge.isReady.value)
        assertEquals(2, gateway.startAttempts)

        val secondRes = bridge.run(kind = "smart", a = "x^2", lang = "en")
        assertTrue(secondRes.ok)
        assertEquals("2*x", secondRes.result)
    }

    @Test
    fun setAngle_racingWithStartupAppliesPendingAndSubsequentModes() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gateway = FakeSympyPythonGateway()
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = this
        )

        // Called before startup begins
        bridge.setAngle("deg")
        assertTrue(gateway.settingsPayloads.isEmpty())

        // Simulate another setAngle arriving during startup before _isReady flips
        gateway.onStart = {
            launch(dispatcher) {
                bridge.setAngle("grad")
            }
        }

        bridge.startAsync(null)
        advanceUntilIdle()

        assertTrue(bridge.isReady.value)
        assertTrue(
            "Expected pending angle mode(s) to be applied during startup: ${gateway.settingsPayloads}",
            gateway.settingsPayloads.any { it.contains("deg") } || gateway.settingsPayloads.any { it.contains("grad") }
        )

        // Called after ready should apply immediately
        bridge.setAngle("rad")
        advanceUntilIdle()
        assertTrue(gateway.settingsPayloads.last().contains("rad"))
    }

    @Test
    fun run_translatesOutputWithZeroArabicAndSupportsCommitAndCancel() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gateway = FakeSympyPythonGateway().apply {
            onRunLimited = { kind, _, _, _, _, _ ->
                if (kind == "commit") {
                    """{"ok":true}"""
                } else {
                    """{"ok":true,"title":"مشتقة x^2","result":"2*x","check":"تم التحقق من النتيجة ✓"}"""
                }
            }
        }
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = this
        )

        bridge.startAsync(null)
        advanceUntilIdle()

        val res = bridge.run(kind = "diff", a = "x^2", lang = "pt-BR")
        assertTrue(res.ok)
        assertEquals("2*x", res.result)
        val arabicRegex = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF]")
        assertFalse("Arabic leaked in title: ${res.title}", arabicRegex.containsMatchIn(res.title))
        assertFalse("Arabic leaked in check: ${res.check}", arabicRegex.containsMatchIn(res.check))

        bridge.cancelAll()
        advanceUntilIdle()

        assertEquals(1, gateway.cancelAllCalls)
    }

    @Test
    fun startAsync_withDefaultRadSkipsRunSettingsBeforeReady() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gateway = FakeSympyPythonGateway()
        val bridge = SympyBridge(
            translatorDeferred = CompletableDeferred(translator),
            gateway = gateway,
            ioDispatcher = dispatcher,
            scope = this
        )

        bridge.setAngle("rad")
        bridge.startAsync(null)
        advanceUntilIdle()

        assertTrue(bridge.isReady.value)
        assertEquals(1, gateway.startAttempts)
        assertTrue(
            "Expected zero runSettings calls for default rad, got ${gateway.settingsPayloads}",
            gateway.settingsPayloads.isEmpty()
        )

        val res = bridge.run(kind = "smart", a = "sin(pi/2)", lang = "en")
        assertTrue(res.ok)
        assertTrue(
            "Expected zero runSettings calls after run in default rad, got ${gateway.settingsPayloads}",
            gateway.settingsPayloads.isEmpty()
        )
    }

    @Test
    fun startAsync_withNonDefaultAngleAppliesBeforeReadyAndSyncsBackToRad() = runTest {
        for (mode in listOf("deg", "grad")) {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val gateway = FakeSympyPythonGateway()
            lateinit var bridge: SympyBridge
            var readyDuringSettings: Boolean? = null
            val recordingGateway = object : SympyPythonGateway by gateway {
                override fun runSettings(payloadJson: String) {
                    if (readyDuringSettings == null) {
                        readyDuringSettings = bridge.isReady.value
                    }
                    gateway.runSettings(payloadJson)
                }
            }
            bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(translator),
                gateway = recordingGateway,
                ioDispatcher = dispatcher,
                scope = this
            )

            bridge.setAngle(mode)
            bridge.startAsync(null)
            advanceUntilIdle()

            assertTrue(bridge.isReady.value)
            assertEquals("Expected $mode sync before isReady flips true", false, readyDuringSettings)
            assertEquals(listOf("""{"angle":"$mode"}"""), gateway.settingsPayloads)

            // Returning to rad after a non-default angle must synchronize back to Python
            bridge.setAngle("rad")
            advanceUntilIdle()
            assertEquals(
                listOf("""{"angle":"$mode"}""", """{"angle":"rad"}"""),
                gateway.settingsPayloads
            )
        }
    }
}

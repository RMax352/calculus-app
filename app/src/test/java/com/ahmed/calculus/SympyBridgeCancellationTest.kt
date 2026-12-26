package com.ahmed.calculus

import android.content.Context
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyPythonGateway
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SympyBridgeCancellationTest {

    @Test
    fun runRethrowsCancellationExceptionInsteadOfReturningSyntheticError() = runBlocking {
        val bridge = SympyBridge(CompletableDeferred<Translator>())
        var returnedResult: SympyResult? = null
        var caughtCancellation = false

        val job = launch {
            try {
                returnedResult = bridge.run(kind = "smart", a = "x^2", lang = "en")
            } catch (ce: CancellationException) {
                caughtCancellation = true
                throw ce
            }
        }

        delay(50)
        job.cancel()
        job.join()

        assertTrue("Expected CancellationException to be rethrown", caughtCancellation)
        assertNull("Cancelled SympyBridge.run must not return a synthetic error SympyResult", returnedResult)
    }

    @Test
    fun delayedCancelAllDispatchedBeforeNewRunNeverCancelsNewerSolve() = runBlocking(Dispatchers.Default) {
        val cancelGate = CountDownLatch(1)
        val firstStarted = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)
        val cancelCompleted = CountDownLatch(1)
        val cancelledTokens = CopyOnWriteArrayList<Long>()
        val activeTokens = java.util.concurrent.ConcurrentHashMap<Long, CountDownLatch>()
        val abortedTokens = CopyOnWriteArrayList<Long>()

        val gateway = object : SympyPythonGateway {
            override fun ensureStarted(context: Context?) {}
            override fun runSettings(payloadJson: String) {}
            override fun isStarted(): Boolean = true

            override fun runLimited(
                kind: String,
                a: String,
                b: String,
                c: String,
                d: String,
                timeoutSeconds: Int
            ): String = runLimited(kind, a, b, c, d, timeoutSeconds, 0L)

            override fun runLimited(
                kind: String,
                a: String,
                b: String,
                c: String,
                d: String,
                timeoutSeconds: Int,
                requestToken: Long
            ): String {
                val latch = CountDownLatch(1)
                activeTokens[requestToken] = latch
                if (a == "first") {
                    firstStarted.countDown()
                    latch.await(5, TimeUnit.SECONDS)
                    return """{"ok":false,"title":"Stopped","result":"■","error":true}"""
                } else {
                    secondStarted.countDown()
                    // Wait until delayed cancelAll has finished executing
                    cancelCompleted.await(5, TimeUnit.SECONDS)
                    val wasAborted = abortedTokens.contains(requestToken)
                    return if (wasAborted) {
                        """{"ok":false,"title":"Stopped","result":"■","error":true}"""
                    } else {
                        """{"ok":true,"title":"OK","result":"42","latex":"42","steps":[]}"""
                    }
                }
            }

            override fun cancelAll() = cancelAll(Long.MAX_VALUE)

            override fun cancelAll(maxToken: Long) {
                // Delay until the second solve is already in flight
                cancelGate.await(5, TimeUnit.SECONDS)
                cancelledTokens.add(maxToken)
                for ((tok, latch) in activeTokens) {
                    if (tok <= maxToken) {
                        abortedTokens.add(tok)
                        latch.countDown()
                    }
                }
                cancelCompleted.countDown()
            }
        }

        val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(Translator("{}")),
                gateway = gateway,
                ioDispatcher = Dispatchers.IO,
                scope = bridgeScope,
                initialReady = true
            )

            val firstJob = async { bridge.run(kind = "smart", a = "first", lang = "en") }
            assertTrue("First solve should start", firstStarted.await(3, TimeUnit.SECONDS))

            // Dispatch cancelAll() BEFORE launching the second solve; gateway delays it until second is active
            bridge.cancelAll()

            val secondJob = async { bridge.run(kind = "smart", a = "second", lang = "en") }
            assertTrue("Second solve should start", secondStarted.await(3, TimeUnit.SECONDS))

            // Now let the delayed cancelAll() execute while both solves are registered
            cancelGate.countDown()

            val secondRes = secondJob.await()
            val firstRes = firstJob.await()

            assertTrue("Delayed cancelAll must target token 1, got $cancelledTokens", cancelledTokens.contains(1L))
            assertFalse("First solve should be aborted by cancelAll(1)", firstRes.ok)
            assertTrue("Second solve (token 2) must succeed unaffected by delayed cancelAll(1)", secondRes.ok)
            assertEquals("42", secondRes.result)
            assertFalse("Second solve token must never be marked aborted", abortedTokens.contains(2L))
        } finally {
            bridgeScope.cancel()
        }
    }

    @Test
    fun cancellingInFlightRunDispatchesTokenScopedCancelForThatRequest() = runBlocking(Dispatchers.Default) {
        val runEntered = CountDownLatch(1)
        val cancelReceived = CountDownLatch(1)
        val releaseRun = CountDownLatch(1)
        val observedRunTokens = CopyOnWriteArrayList<Long>()
        val observedCancelTokens = CopyOnWriteArrayList<Long>()

        val gateway = object : SympyPythonGateway {
            override fun ensureStarted(context: Context?) {}
            override fun runSettings(payloadJson: String) {}
            override fun isStarted(): Boolean = true

            override fun runLimited(
                kind: String,
                a: String,
                b: String,
                c: String,
                d: String,
                timeoutSeconds: Int
            ): String = runLimited(kind, a, b, c, d, timeoutSeconds, 0L)

            override fun runLimited(
                kind: String,
                a: String,
                b: String,
                c: String,
                d: String,
                timeoutSeconds: Int,
                requestToken: Long
            ): String {
                observedRunTokens.add(requestToken)
                runEntered.countDown()
                releaseRun.await(5, TimeUnit.SECONDS)
                return """{"ok":false,"title":"Stopped","result":"■","error":true}"""
            }

            override fun cancelAll() = cancelAll(Long.MAX_VALUE)

            override fun cancelAll(maxToken: Long) {
                observedCancelTokens.add(maxToken)
                cancelReceived.countDown()
                releaseRun.countDown()
            }
        }

        val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val bridge = SympyBridge(
                translatorDeferred = CompletableDeferred(Translator("{}")),
                gateway = gateway,
                ioDispatcher = Dispatchers.IO,
                scope = bridgeScope,
                initialReady = true
            )

            val job = launch {
                bridge.run(kind = "smart", a = "slow_integral", lang = "en")
            }
            assertTrue("runLimited should enter", runEntered.await(3, TimeUnit.SECONDS))

            job.cancel()
            assertTrue("Token-scoped cancel should be dispatched on coroutine cancel", cancelReceived.await(3, TimeUnit.SECONDS))
            job.join()

            assertEquals(listOf(1L), observedRunTokens)
            assertEquals(listOf(1L), observedCancelTokens)
        } finally {
            bridgeScope.cancel()
        }
    }
}

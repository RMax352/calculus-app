package com.ahmed.calculus

import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.core.sympy.SympyResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}

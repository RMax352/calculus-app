package com.ahmed.calculus.core.sympy

import android.content.Context
import com.ahmed.calculus.core.i18n.Translator
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

internal interface SympyApiExecutor {
    fun callRunSettings(payloadJson: String)
    fun callRunLimited(kind: String, a: String, b: String, c: String, d: String, timeoutSeconds: Int): String
    fun callCancelAll()
}

private class PyObjectSympyApiExecutor(
    private val moduleProvider: () -> PyObject
) : SympyApiExecutor {
    override fun callRunSettings(payloadJson: String) {
        moduleProvider().callAttr("run", "settings", payloadJson, "", "", "")
    }

    override fun callRunLimited(
        kind: String,
        a: String,
        b: String,
        c: String,
        d: String,
        timeoutSeconds: Int
    ): String = moduleProvider().callAttr("run_limited", kind, a, b, c, d, timeoutSeconds).toString()

    override fun callCancelAll() {
        moduleProvider().callAttr("cancel_all")
    }
}

class SympyBridge internal constructor(
    private val translatorDeferred: Deferred<Translator>,
    appContext: Context?,
    private val executorOverride: SympyApiExecutor?,
    initialReady: Boolean
) {
    internal constructor(
        translatorDeferred: Deferred<Translator>,
        executorOverride: SympyApiExecutor?,
        initialReady: Boolean
    ) : this(
        translatorDeferred = translatorDeferred,
        appContext = null,
        executorOverride = executorOverride,
        initialReady = initialReady
    )

    constructor(
        translatorDeferred: Deferred<Translator>,
        appContext: Context? = null
    ) : this(
        translatorDeferred = translatorDeferred,
        appContext = appContext,
        executorOverride = null,
        initialReady = false
    )

    constructor(translator: Translator) : this(CompletableDeferred(translator), null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initStarted = AtomicBoolean(initialReady)
    private val readySignal = CompletableDeferred<Unit>().apply {
        if (initialReady) complete(Unit)
    }
    private val callMutex = Mutex()

    @Volatile
    private var appContext: Context? = appContext?.applicationContext ?: appContext

    @Volatile
    private var apiModule: PyObject? = null

    @Volatile
    private var pendingAngleMode: String? = null

    private var appliedAngleMode: String? = null

    private val _isReady = MutableStateFlow(initialReady)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val defaultExecutor: SympyApiExecutor = PyObjectSympyApiExecutor {
        apiModule ?: Python.getInstance().getModule("api").also { apiModule = it }
    }

    private fun activeExecutor(): SympyApiExecutor = executorOverride ?: defaultExecutor

    fun startAsync(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext ?: context
        }
        ensureStarted()
    }

    fun ensureStarted() {
        val ctx = appContext ?: return
        if (!initStarted.compareAndSet(false, true)) return
        scope.launch {
            try {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(ctx))
                }
                val api = Python.getInstance().getModule("api")
                apiModule = api
                callMutex.withLock {
                    syncPendingAngleLocked(activeExecutor())
                }
                _isReady.value = true
                callMutex.withLock {
                    syncPendingAngleLocked(activeExecutor())
                }
                readySignal.complete(Unit)
            } catch (t: Throwable) {
                readySignal.completeExceptionally(t)
            }
        }
    }

    /**
     * Records the desired angle mode synchronously so any immediate [run] call
     * flushes it under [callMutex] before invoking Python `run_limited`.
     */
    fun enqueueAngle(mode: String) {
        pendingAngleMode = normalizeAngleMode(mode)
    }

    suspend fun run(
        kind: String,
        a: String = "",
        b: String = "",
        c: String = "",
        d: String = "",
        lang: String = "pt-BR",
        timeoutSeconds: Int = 22
    ): SympyResult = withContext(Dispatchers.IO) {
        try {
            ensureStarted()
            translatorDeferred.start()
            readySignal.await()
            val rawJson = callMutex.withLock {
                val executor = activeExecutor()
                syncPendingAngleLocked(executor)
                executor.callRunLimited(kind, a, b, c, d, timeoutSeconds)
            }
            val translator = translatorDeferred.await()
            val translatedJson = translator.translateSympyJson(rawJson, lang)
            SympyResult.fromJson(translatedJson)
        } catch (t: Throwable) {
            val msg = Translator.sanitizeZeroArabic(t.message ?: "Symbolic evaluation failed")
            val isPt = lang.trim().lowercase().startsWith("pt")
            SympyResult(
                ok = false,
                title = if (isPt) "Erro" else "Error",
                result = msg,
                error = true,
                errorMessage = msg
            )
        }
    }

    suspend fun setAngle(mode: String) {
        enqueueAngle(mode)
        if (!_isReady.value) return
        withContext(Dispatchers.IO) {
            try {
                readySignal.await()
                callMutex.withLock {
                    syncPendingAngleLocked(activeExecutor())
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun cancelAll() {
        if (executorOverride == null && !Python.isStarted()) return
        scope.launch {
            try {
                activeExecutor().callCancelAll()
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun commitAns(resultText: String) {
        if (resultText.isBlank() || !_isReady.value) return
        withContext(Dispatchers.IO) {
            try {
                readySignal.await()
                callMutex.withLock {
                    val executor = activeExecutor()
                    syncPendingAngleLocked(executor)
                    executor.callRunLimited("commit", resultText, "", "", "", 5)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun syncPendingAngleLocked(executor: SympyApiExecutor) {
        val desired = pendingAngleMode ?: return
        if (desired == appliedAngleMode) return
        val payload = JSONObject().put("angle", desired).toString()
        executor.callRunSettings(payload)
        appliedAngleMode = desired
    }

    companion object {
        internal fun normalizeAngleMode(mode: String): String = when (mode.trim().lowercase()) {
            "deg" -> "deg"
            "grad" -> "grad"
            else -> "rad"
        }
    }
}

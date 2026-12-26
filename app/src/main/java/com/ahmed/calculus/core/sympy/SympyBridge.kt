package com.ahmed.calculus.core.sympy

import android.content.Context
import com.ahmed.calculus.core.i18n.Translator
import com.chaquo.python.Kwarg
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

interface SympyPythonGateway {
    fun ensureStarted(context: Context?)
    fun runLimited(
        kind: String,
        a: String,
        b: String,
        c: String,
        d: String,
        timeoutSeconds: Int
    ): String

    fun runLimited(
        kind: String,
        a: String,
        b: String,
        c: String,
        d: String,
        timeoutSeconds: Int,
        requestToken: Long
    ): String = runLimited(kind, a, b, c, d, timeoutSeconds)

    fun runSettings(payloadJson: String)
    fun cancelAll()
    fun cancelAll(maxToken: Long) {
        cancelAll()
    }
    fun isStarted(): Boolean
}

class ChaquopySympyGateway : SympyPythonGateway {
    @Volatile
    private var apiModule: PyObject? = null

    private fun module(): PyObject =
        apiModule ?: Python.getInstance().getModule("api").also { apiModule = it }

    override fun ensureStarted(context: Context?) {
        if (!Python.isStarted()) {
            val appContext = requireNotNull(context?.applicationContext ?: context) {
                "Android Context is required to start Chaquopy Python runtime"
            }
            Python.start(AndroidPlatform(appContext))
        }
        apiModule = Python.getInstance().getModule("api")
    }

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
    ): String = module().callAttr(
        "run_limited",
        kind,
        a,
        b,
        c,
        d,
        timeoutSeconds,
        Kwarg("include_curves", false),
        Kwarg("request_token", requestToken)
    ).toString()

    override fun runSettings(payloadJson: String) {
        module().callAttr("run", "settings", payloadJson, "", "", "")
    }

    override fun cancelAll() {
        module().callAttr("cancel_all")
    }

    override fun cancelAll(maxToken: Long) {
        module().callAttr("cancel_all", Kwarg("max_token", maxToken))
    }

    override fun isStarted(): Boolean = Python.isStarted()
}

internal interface SympyApiExecutor {
    fun callRunSettings(payloadJson: String)
    fun callRunLimited(kind: String, a: String, b: String, c: String, d: String, timeoutSeconds: Int): String
    fun callRunLimited(
        kind: String,
        a: String,
        b: String,
        c: String,
        d: String,
        timeoutSeconds: Int,
        requestToken: Long
    ): String = callRunLimited(kind, a, b, c, d, timeoutSeconds)
    fun callCancelAll()
    fun callCancelAll(maxToken: Long) {
        callCancelAll()
    }
}

class SympyBridge internal constructor(
    private val translatorDeferred: Deferred<Translator>,
    appContext: Context? = null,
    private val gateway: SympyPythonGateway = ChaquopySympyGateway(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + ioDispatcher),
    initialReady: Boolean = false
) {
    internal constructor(
        translatorDeferred: Deferred<Translator>,
        executorOverride: SympyApiExecutor?,
        initialReady: Boolean
    ) : this(
        translatorDeferred = translatorDeferred,
        appContext = null,
        gateway = if (executorOverride != null) {
            object : SympyPythonGateway {
                override fun ensureStarted(context: Context?) {}
                override fun runLimited(
                    kind: String, a: String, b: String, c: String, d: String, timeoutSeconds: Int
                ): String = executorOverride.callRunLimited(kind, a, b, c, d, timeoutSeconds)
                override fun runLimited(
                    kind: String, a: String, b: String, c: String, d: String, timeoutSeconds: Int, requestToken: Long
                ): String = executorOverride.callRunLimited(kind, a, b, c, d, timeoutSeconds, requestToken)
                override fun runSettings(payloadJson: String) = executorOverride.callRunSettings(payloadJson)
                override fun cancelAll() = executorOverride.callCancelAll()
                override fun cancelAll(maxToken: Long) = executorOverride.callCancelAll(maxToken)
                override fun isStarted(): Boolean = true
            }
        } else {
            ChaquopySympyGateway()
        },
        initialReady = initialReady
    )

    constructor(
        translatorDeferred: Deferred<Translator>,
        appContext: Context? = null
    ) : this(
        translatorDeferred = translatorDeferred,
        appContext = appContext,
        gateway = ChaquopySympyGateway(),
        initialReady = false
    )

    constructor(translator: Translator) : this(CompletableDeferred(translator), null)

    @Volatile
    private var appContext: Context? = appContext?.applicationContext ?: appContext

    private val stateLock = Any()
    private var initStarted = initialReady
    private var readySignal = CompletableDeferred<Unit>().apply {
        if (initialReady) complete(Unit)
    }
    @Volatile
    private var pendingAngleMode: String? = null
    private val settingsMutex = Mutex()
    private val generationCounter = AtomicLong(0L)

    @Volatile
    private var appliedAngleMode: String = "rad"

    private val _isReady = MutableStateFlow(initialReady)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private fun currentReadySignal(): CompletableDeferred<Unit> =
        synchronized(stateLock) { readySignal }

    fun startAsync(context: Context? = null) {
        if (context != null) {
            appContext = context.applicationContext ?: context
        }
        launchStartup(context?.applicationContext ?: context ?: appContext)
    }

    fun ensureStarted() {
        val ctx = appContext ?: return
        launchStartup(ctx)
    }

    private fun launchStartup(context: Context?) {
        val signal: CompletableDeferred<Unit> = synchronized(stateLock) {
            if (initStarted) return
            initStarted = true
            readySignal
        }
        scope.launch {
            try {
                gateway.ensureStarted(context)
                while (true) {
                    val modeToApply: String? = synchronized(stateLock) {
                        val pending = pendingAngleMode
                        if (pending == null || pending == appliedAngleMode) {
                            _isReady.value = true
                            null
                        } else {
                            pending
                        }
                    }
                    if (modeToApply == null) break
                    val payload = JSONObject().put("angle", modeToApply).toString()
                    settingsMutex.withLock {
                        gateway.runSettings(payload)
                        appliedAngleMode = modeToApply
                    }
                    val done = synchronized(stateLock) {
                        if (pendingAngleMode == modeToApply) {
                            _isReady.value = true
                            true
                        } else {
                            false
                        }
                    }
                    if (done) break
                }
                signal.complete(Unit)
            } catch (ce: CancellationException) {
                synchronized(stateLock) {
                    _isReady.value = false
                    initStarted = false
                    if (readySignal === signal) {
                        readySignal = CompletableDeferred()
                    }
                }
                signal.completeExceptionally(ce)
                throw ce
            } catch (t: Throwable) {
                synchronized(stateLock) {
                    _isReady.value = false
                    initStarted = false
                    if (readySignal === signal) {
                        readySignal = CompletableDeferred()
                    }
                }
                signal.completeExceptionally(t)
            }
        }
    }

    /**
     * Records the desired angle mode synchronously so any immediate [run] call
     * flushes it under [settingsMutex] before invoking Python `run_limited`.
     */
    fun enqueueAngle(mode: String) {
        synchronized(stateLock) {
            pendingAngleMode = normalizeAngleMode(mode)
        }
    }

    suspend fun run(
        kind: String,
        a: String = "",
        b: String = "",
        c: String = "",
        d: String = "",
        lang: String = "pt-BR",
        timeoutSeconds: Int = 22
    ): SympyResult {
        val requestToken = generationCounter.incrementAndGet()
        return withContext(ioDispatcher) {
            try {
                ensureStarted()
                translatorDeferred.start()
                currentReadySignal().await()
                settingsMutex.withLock {
                    syncPendingAngleLocked()
                }
                ensureActive()
                val inFlight = AtomicBoolean(false)
                val cancelWatcher = launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        if (inFlight.compareAndSet(true, false)) {
                            dispatchCancel(requestToken)
                        }
                    }
                }
                val rawJson = try {
                    ensureActive()
                    inFlight.set(true)
                    if (!coroutineContext.isActive) {
                        inFlight.set(false)
                        ensureActive()
                    }
                    gateway.runLimited(kind, a, b, c, d, timeoutSeconds, requestToken)
                } finally {
                    inFlight.set(false)
                    cancelWatcher.cancel()
                }
                ensureActive()
                val translator = translatorDeferred.await()
                val parsed = SympyResult.fromJson(rawJson)
                translator.translateSympyResult(parsed, lang)
            } catch (ce: CancellationException) {
                throw ce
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
    }

    suspend fun setAngle(mode: String) {
        val normMode = normalizeAngleMode(mode)
        val shouldApplyNow = synchronized(stateLock) {
            pendingAngleMode = normMode
            _isReady.value
        }
        if (!shouldApplyNow) return
        withContext(ioDispatcher) {
            try {
                currentReadySignal().await()
                settingsMutex.withLock {
                    syncPendingAngleLocked()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    fun cancelAll() {
        val maxToken = generationCounter.get()
        dispatchCancel(maxToken)
    }

    private fun dispatchCancel(maxToken: Long) {
        if (!gateway.isStarted()) return
        scope.launch {
            try {
                gateway.cancelAll(maxToken)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    private fun syncPendingAngleLocked() {
        val desired = synchronized(stateLock) { pendingAngleMode } ?: return
        if (desired == appliedAngleMode) return
        val payload = JSONObject().put("angle", desired).toString()
        gateway.runSettings(payload)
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

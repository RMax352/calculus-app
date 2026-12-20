package com.ahmed.calculus.core.sympy

import android.content.Context
import com.ahmed.calculus.core.i18n.Translator
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

class SympyBridge(
    private val translatorDeferred: Deferred<Translator>,
    appContext: Context? = null
) {
    constructor(translator: Translator) : this(CompletableDeferred(translator), null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initStarted = AtomicBoolean(false)
    private val readySignal = CompletableDeferred<Unit>()
    private val callMutex = Mutex()

    @Volatile
    private var appContext: Context? = appContext?.applicationContext ?: appContext

    @Volatile
    private var apiModule: PyObject? = null

    @Volatile
    private var pendingAngleMode: String? = null

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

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
                var appliedMode: String? = null
                pendingAngleMode?.let { mode ->
                    val payload = JSONObject().put("angle", mode).toString()
                    api.callAttr("run", "settings", payload, "", "", "")
                    appliedMode = mode
                }
                apiModule = api
                _isReady.value = true
                val latestMode = pendingAngleMode
                if (latestMode != null && latestMode != appliedMode) {
                    callMutex.withLock {
                        val payload = JSONObject().put("angle", latestMode).toString()
                        api.callAttr("run", "settings", payload, "", "", "")
                    }
                }
                readySignal.complete(Unit)
            } catch (t: Throwable) {
                readySignal.completeExceptionally(t)
            }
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
    ): SympyResult = withContext(Dispatchers.IO) {
        try {
            ensureStarted()
            translatorDeferred.start()
            readySignal.await()
            val rawJson = callMutex.withLock {
                val api = apiModule ?: Python.getInstance().getModule("api").also { apiModule = it }
                api.callAttr("run_limited", kind, a, b, c, d, timeoutSeconds).toString()
            }
            ensureActive()
            val translator = translatorDeferred.await()
            val translatedJson = translator.translateSympyJson(rawJson, lang)
            SympyResult.fromJson(translatedJson)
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

    suspend fun setAngle(mode: String) {
        val normMode = when (mode.trim().lowercase()) {
            "deg" -> "deg"
            "grad" -> "grad"
            else -> "rad"
        }
        pendingAngleMode = normMode
        if (!_isReady.value) return
        withContext(Dispatchers.IO) {
            try {
                readySignal.await()
                callMutex.withLock {
                    val api = apiModule ?: Python.getInstance().getModule("api").also { apiModule = it }
                    val payload = JSONObject().put("angle", normMode).toString()
                    api.callAttr("run", "settings", payload, "", "", "")
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun cancelAll() {
        if (!Python.isStarted()) return
        scope.launch {
            try {
                val api = apiModule ?: Python.getInstance().getModule("api")
                api.callAttr("cancel_all")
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
                    val api = apiModule ?: Python.getInstance().getModule("api").also { apiModule = it }
                    api.callAttr("run_limited", "commit", resultText, "", "", "", 5)
                }
            } catch (_: Throwable) {
            }
        }
    }
}

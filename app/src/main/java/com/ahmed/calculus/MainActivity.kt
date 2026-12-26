package com.ahmed.calculus

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.ui.components.JLatexMathInitializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

private class AppRuntime(private val appContext: Context) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prewarmStarted = AtomicBoolean(false)

    val settingsRepository = SettingsRepository(appContext)
    val historyRepository = HistoryRepository(appContext)

    val translatorDeferred: Deferred<Translator> = ioScope.async(start = CoroutineStart.LAZY) {
        runCatching {
            appContext.assets.open("i18n_pt_en.json").use { stream ->
                Translator(stream)
            }
        }.getOrElse { Translator("{}") }
    }

    val sympyBridge = SympyBridge(translatorDeferred, appContext)

    fun prewarm() {
        if (!prewarmStarted.compareAndSet(false, true)) return
        JLatexMathInitializer.initAsync(appContext)
        translatorDeferred.start()
        ioScope.launch {
            delay(SYMPY_PREWARM_DELAY_MS)
            sympyBridge.ensureStarted()
        }
    }

    private companion object {
        const val SYMPY_PREWARM_DELAY_MS = 1_500L
    }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val runtime = getOrCreateRuntime(applicationContext)

        setContent {
            val settings by runtime.settingsRepository.settings.collectAsState(
                initial = AppSettings()
            )

            LaunchedEffect(Unit) {
                withFrameNanos { }
                JLatexMathInitializer.initAsync(applicationContext)
            }

            LaunchedEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            LaunchedEffect(settings.angleMode) {
                runtime.sympyBridge.setAngle(settings.angleMode.wireValue)
            }

            CalculusApp(
                settings = settings,
                settingsRepository = runtime.settingsRepository,
                historyRepository = runtime.historyRepository,
                sympyBridge = runtime.sympyBridge,
                translatorDeferred = runtime.translatorDeferred
            )
        }

        window.decorView.post {
            Looper.myQueue().addIdleHandler {
                runtime.prewarm()
                false
            }
        }
    }

    private companion object {
        @Volatile
        private var instance: AppRuntime? = null

        fun getOrCreateRuntime(context: Context): AppRuntime {
            return instance ?: synchronized(this) {
                instance ?: AppRuntime(context.applicationContext).also { instance = it }
            }
        }
    }
}

package com.ahmed.calculus

import android.content.Context
import android.os.Bundle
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
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private class AppRuntime(appContext: Context) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsRepository = SettingsRepository(appContext)
    val historyRepository = HistoryRepository(appContext)

    private val _translatorFlow = MutableStateFlow(Translator("{}"))
    val translatorFlow: StateFlow<Translator> = _translatorFlow.asStateFlow()

    val translatorDeferred: Deferred<Translator> = ioScope.async {
        val loaded = runCatching {
            appContext.assets.open("i18n_pt_en.json").use { stream ->
                Translator(stream)
            }
        }.getOrElse { Translator("{}") }
        _translatorFlow.value = loaded
        loaded
    }

    val sympyBridge = SympyBridge(translatorDeferred)

    init {
        sympyBridge.startAsync(appContext)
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
            val translator by runtime.translatorFlow.collectAsState()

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
                translator = translator
            )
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

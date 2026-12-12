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
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.sympy.SympyBridge
import ru.noties.jlatexmath.JLatexMathAndroid

private class AppRuntime(appContext: Context) {
    val settingsRepository = SettingsRepository(appContext)
    val historyRepository = HistoryRepository(appContext)
    val translator: Translator = appContext.assets.open("i18n_pt_en.json").use { stream ->
        Translator(stream)
    }
    val sympyBridge = SympyBridge(translator)

    init {
        JLatexMathAndroid.init(appContext)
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
                translator = runtime.translator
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

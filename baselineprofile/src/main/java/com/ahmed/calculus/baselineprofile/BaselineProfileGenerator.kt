package com.ahmed.calculus.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates a Baseline Profile and Startup Profile for d/dx (`com.ahmed.calculus`).
 *
 * Run on a connected API 28+ device or emulator with:
 * `./gradlew :app:generateReleaseBaselineProfile` (or `gradle :app:generateReleaseBaselineProfile`)
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val targetPackage = InstrumentationRegistry.getArguments()
            .getString("targetAppId")
            ?: "com.ahmed.calculus"

        rule.collect(
            packageName = targetPackage,
            includeInStartupProfile = true
        ) {
            // Cold start MainActivity and wait for first frame
            pressHome()
            startActivityAndWait()

            // Wait for CalculatorScreen keypad to be ready
            device.wait(Until.hasObject(By.text("7")), 5_000)

            // Trace core keypad input and clear flow on CalculatorScreen
            device.findObject(By.text("2"))?.click()
            device.findObject(By.text("+"))?.click()
            device.findObject(By.text("3"))?.click()
            device.waitForIdle()
            device.findObject(By.text("AC"))?.click()
            device.waitForIdle()

            // Trace navigation drawer and primary destinations in CalculusApp
            navigateViaDrawer(device, "Gráficos", "Graphing")
            navigateViaDrawer(device, "Ferramentas", "Tools")
            navigateViaDrawer(device, "Biblioteca e Histórico", "Library & History")
            navigateViaDrawer(device, "Configurações", "Settings")
            navigateViaDrawer(device, "Calculadora", "Calculator")
        }
    }

    private fun navigateViaDrawer(
        device: UiDevice,
        ptLabel: String,
        enLabel: String
    ) {
        val drawerDescriptions = listOf(
            "Abrir menu de navegação",
            "Open navigation menu"
        )
        val drawerButton = drawerDescriptions.firstNotNullOfOrNull { desc ->
            device.findObject(By.desc(desc))
        } ?: drawerDescriptions.firstNotNullOfOrNull { desc ->
            device.wait(Until.findObject(By.desc(desc)), 2_000)
        }

        assertNotNull(
            "Navigation drawer button not found (expected one of: $drawerDescriptions)",
            drawerButton
        )
        drawerButton!!.click()
        device.waitForIdle()

        val destination = device.wait(Until.findObject(By.text(ptLabel)), 2_000)
            ?: device.wait(Until.findObject(By.text(enLabel)), 2_000)
        assertNotNull(
            "Navigation drawer destination not found (expected '$ptLabel' or '$enLabel')",
            destination
        )
        destination!!.click()
        device.waitForIdle()
    }
}

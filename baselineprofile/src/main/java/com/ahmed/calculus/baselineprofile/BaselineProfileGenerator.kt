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
 * Generates Startup and Baseline Profiles for d/dx (`com.ahmed.calculus`).
 *
 * - [generateStartupProfile] captures only cold-start launch through the first
 *   rendered Calculator frame (`includeInStartupProfile = true`) so R8 DEX layout
 *   optimization packs cold-start classes into primary `classes.dex`.
 * - [generateBaselineProfile] captures post-startup journeys (`includeInStartupProfile = false`)
 *   including keypad input, JLaTeXMath rendering, Rust/SymPy evaluation, and drawer
 *   navigation across Graphing, Tools, Library, and Settings.
 *
 * Run on the configured headless Gradle Managed Device (`pixel6Api31`) with:
 * `./gradlew :app:generateReleaseBaselineProfile`
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    private val targetPackage: String
        get() = InstrumentationRegistry.getArguments()
            .getString("targetAppId")
            ?: "com.ahmed.calculus"

    @Test
    fun generateStartupProfile() {
        rule.collect(
            packageName = targetPackage,
            includeInStartupProfile = true
        ) {
            // Cold start MainActivity and stop once the first Calculator frame is drawn.
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.text("7")), 5_000)
        }
    }

    @Test
    fun generateBaselineProfile() {
        rule.collect(
            packageName = targetPackage,
            includeInStartupProfile = false
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.text("7")), 5_000)

            // 1. Keypad entry, live Rust scalar evaluation, and LaTeX expression rendering
            clickText(device, "2")
            clickText(device, "+")
            clickText(device, "3")
            device.waitForIdle()
            clickText(device, "=")
            device.waitForIdle()
            clickText(device, "AC")
            device.waitForIdle()

            // 2. Symbolic calculus evaluation via SymPy (Chaquopy) + JLaTeXMath rendering
            clickAnyText(device, "Cálculo", "Calculus")
            clickRequiredDesc(device, "Derivada em x", "Derivative with respect to x")
            clickAnyText(device, "Álgebra", "Algebra")
            clickRequiredDesc(device, "x")
            clickRequiredDesc(device, "Ao quadrado", "Squared")
            device.waitForIdle()
            clickText(device, "=")

            // Wait for symbolic result / steps pill if SymPy finishes within timeout
            val stepsButton = device.wait(Until.findObject(By.textContains("passo")), 8_000)
                ?: device.wait(Until.findObject(By.textContains("step")), 2_000)
            if (stepsButton != null) {
                stepsButton.click()
                device.waitForIdle()
                device.pressBack()
                device.waitForIdle()
            }
            clickText(device, "AC")
            device.waitForIdle()

            // 3. Drawer navigation across all secondary screens and back to Calculator
            navigateViaDrawer(device, "Gráficos", "Graphing")
            navigateViaDrawer(device, "Ferramentas", "Tools")
            navigateViaDrawer(
                device,
                "Biblioteca e Histórico",
                "Library & History",
                "Biblioteca",
                "Library"
            )
            navigateViaDrawer(device, "Configurações", "Settings")
            navigateViaDrawer(device, "Calculadora", "Calculator")
        }
    }

    private fun clickText(device: UiDevice, label: String) {
        val target = device.findObject(By.text(label))
            ?: device.wait(Until.findObject(By.text(label)), 2_000)
        assertNotNull("Expected clickable text node '$label' not found", target)
        target!!.click()
    }

    private fun clickAnyText(device: UiDevice, vararg labels: String) {
        val target = labels.firstNotNullOfOrNull { label ->
            device.findObject(By.text(label))
        } ?: labels.firstNotNullOfOrNull { label ->
            device.wait(Until.findObject(By.text(label)), 2_000)
        }
        assertNotNull(
            "Expected clickable text node not found (expected one of: ${labels.joinToString()})",
            target
        )
        target!!.click()
        device.waitForIdle()
    }

    private fun clickRequiredDesc(device: UiDevice, vararg descriptions: String) {
        val target = descriptions.firstNotNullOfOrNull { desc ->
            device.findObject(By.desc(desc))
        } ?: descriptions.firstNotNullOfOrNull { desc ->
            device.wait(Until.findObject(By.desc(desc)), 2_000)
        }
        assertNotNull(
            "Expected clickable contentDescription node not found (expected one of: ${descriptions.joinToString()})",
            target
        )
        target!!.click()
        device.waitForIdle()
    }

    private fun navigateViaDrawer(
        device: UiDevice,
        vararg labels: String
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

        val destination = labels.firstNotNullOfOrNull { label ->
            device.wait(Until.findObject(By.text(label)), 2_000)
        }
        assertNotNull(
            "Navigation drawer destination not found (expected one of: ${labels.joinToString()})",
            destination
        )
        destination!!.click()
        device.waitForIdle()
    }
}

package com.ahmed.calculus.baselineprofile

import android.util.Log
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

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
 * All UI lookups use stable, locale-independent Compose `testTag` values exposed via
 * `semantics { testTagsAsResourceId = true }` in `CalculusApp.kt`.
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
            // Cold start MainActivity and assert the first Calculator frame is drawn.
            pressHome()
            startActivityAndWait()
            waitForRes(device, TAG_SCREEN_CALCULATOR, STARTUP_TIMEOUT_MS, "Calculator screen")
            waitForRes(device, TAG_KEYPAD_7, STARTUP_TIMEOUT_MS, "Keypad key 7")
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
            waitForRes(device, TAG_SCREEN_CALCULATOR, STARTUP_TIMEOUT_MS, "Calculator screen")
            waitForRes(device, TAG_KEYPAD_7, STARTUP_TIMEOUT_MS, "Keypad key 7")

            // 1. Keypad entry, live Rust scalar evaluation, and LaTeX expression rendering
            clickRes(device, TAG_KEYPAD_2, description = "Keypad key 2")
            clickRes(device, TAG_KEYPAD_ADD, description = "Keypad key +")
            clickRes(device, TAG_KEYPAD_3, description = "Keypad key 3")
            device.waitForIdle()
            clickRes(device, TAG_KEYPAD_EQUALS, description = "Keypad key =")
            device.waitForIdle()
            clickRes(device, TAG_KEYPAD_AC, description = "Keypad key AC")
            device.waitForIdle()

            // 2. Symbolic calculus evaluation via SymPy (Chaquopy) + JLaTeXMath rendering
            clickRes(device, TAG_KEYPAD_TAB_CALCULUS, description = "Calculus drawer tab")
            device.waitForIdle()
            clickRes(device, TAG_KEYPAD_DRAWER_DDX, description = "Derivative key d/dx")
            device.waitForIdle()
            clickRes(device, TAG_KEYPAD_TAB_ALGEBRA, description = "Algebra drawer tab")
            device.waitForIdle()
            clickRes(device, TAG_KEYPAD_DRAWER_X, description = "Variable key x")
            clickRes(device, TAG_KEYPAD_DRAWER_X2, description = "Squared key x^2")
            device.waitForIdle()
            clickRes(device, TAG_KEYPAD_EQUALS, description = "Keypad key =")

            // Open steps sheet if SymPy finishes within timeout
            val stepsButton = device.wait(
                Until.findObject(By.res(TAG_CALC_STEPS_BUTTON)),
                SYMPY_STEPS_TIMEOUT_MS
            )
            if (stepsButton != null) {
                stepsButton.click()
                device.waitForIdle()
                device.pressBack()
                device.waitForIdle()
            }
            clickRes(device, TAG_KEYPAD_AC, description = "Keypad key AC")
            device.waitForIdle()

            // 3. Drawer navigation across all secondary screens and back to Calculator
            navigateViaDrawer(device, TAG_DRAWER_ITEM_GRAPH, TAG_SCREEN_GRAPH, "Graph")
            navigateViaDrawer(device, TAG_DRAWER_ITEM_TOOLS, TAG_SCREEN_TOOLS, "Tools")
            navigateViaDrawer(device, TAG_DRAWER_ITEM_LIBRARY, TAG_SCREEN_LIBRARY, "Library")
            navigateViaDrawer(device, TAG_DRAWER_ITEM_SETTINGS, TAG_SCREEN_SETTINGS, "Settings")
            navigateViaDrawer(device, TAG_DRAWER_ITEM_CALCULATOR, TAG_SCREEN_CALCULATOR, "Calculator")
        }
    }

    private fun waitForRes(
        device: UiDevice,
        resourceId: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        description: String = resourceId
    ): UiObject2 {
        val target = device.findObject(By.res(resourceId))
            ?: device.wait(Until.findObject(By.res(resourceId)), timeoutMs)
        if (target == null) {
            failWithHierarchyDump(
                device = device,
                message = "Timed out after ${timeoutMs}ms waiting for $description (res='$resourceId')"
            )
        }
        return target
    }

    private fun waitForSettledRes(
        device: UiDevice,
        resourceId: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        description: String = resourceId
    ): UiObject2 {
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastBounds: android.graphics.Rect? = null
        while (System.currentTimeMillis() < deadline) {
            val target = device.findObject(By.res(resourceId))
            if (target != null) {
                val bounds = runCatching { target.visibleBounds }.getOrNull()
                if (bounds != null && bounds.left >= 0 && bounds.width() > 40 && bounds.height() > 20) {
                    if (bounds == lastBounds) {
                        return target
                    }
                    lastBounds = bounds
                }
            }
            Thread.sleep(120)
        }
        return waitForRes(device, resourceId, 500L, description)
    }

    private fun clickRes(
        device: UiDevice,
        resourceId: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        description: String = resourceId
    ) {
        val target = waitForRes(device, resourceId, timeoutMs, description)
        target.click()
    }

    private fun navigateViaDrawer(
        device: UiDevice,
        destinationTag: String,
        expectedScreenTag: String,
        destinationName: String
    ) {
        clickRes(
            device = device,
            resourceId = TAG_NAV_DRAWER_BUTTON,
            description = "Navigation drawer button (before opening $destinationName)"
        )
        device.waitForIdle()

        // ModalNavigationDrawer exposes drawer items in the accessibility tree while sliding in;
        // wait until the item's on-screen bounds settle so the click cannot miss mid-animation.
        val drawerItem = waitForSettledRes(
            device = device,
            resourceId = destinationTag,
            description = "Navigation drawer destination '$destinationName'"
        )
        drawerItem.click()
        device.waitForIdle()

        if (device.wait(Until.findObject(By.res(expectedScreenTag)), 2_500L) == null) {
            // If the drawer remained open after an early tap, retry clicking the settled item once.
            val retryItem = device.findObject(By.res(destinationTag))
            if (retryItem != null) {
                retryItem.click()
                device.waitForIdle()
            }
            waitForRes(
                device = device,
                resourceId = expectedScreenTag,
                description = "Screen '$destinationName'"
            )
        }
        device.waitForIdle()
    }

    private fun failWithHierarchyDump(device: UiDevice, message: String): Nothing {
        val xml = runCatching {
            val out = ByteArrayOutputStream()
            device.dumpWindowHierarchy(out)
            out.toString(Charsets.UTF_8.name())
        }.getOrElse { err ->
            "<failed to dump window hierarchy: ${err.message}>"
        }

        val savedPath = runCatching {
            val cacheDir = InstrumentationRegistry.getInstrumentation().context.externalCacheDir
                ?: InstrumentationRegistry.getInstrumentation().context.cacheDir
            val dumpFile = File(cacheDir, "ui-hierarchy-failure-${System.currentTimeMillis()}.xml")
            dumpFile.writeText(xml, Charsets.UTF_8)
            dumpFile.absolutePath
        }.getOrNull()

        val observedIds = RESOURCE_ID_REGEX.findAll(xml)
            .map { it.groupValues[1] }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()

        val excerpt = if (xml.length > MAX_HIERARCHY_EXCERPT_CHARS) {
            xml.take(MAX_HIERARCHY_EXCERPT_CHARS) + "\n... [truncated ${xml.length - MAX_HIERARCHY_EXCERPT_CHARS} chars]"
        } else {
            xml
        }

        Log.e(LOG_TAG, "$message\nObserved resource-ids: $observedIds\nSaved dump: $savedPath\n$excerpt")

        throw AssertionError(
            buildString {
                append(message)
                append("\nObserved resource-ids: ")
                append(observedIds)
                if (savedPath != null) {
                    append("\nUI hierarchy dump saved to: ")
                    append(savedPath)
                }
                append("\nUI hierarchy excerpt:\n")
                append(excerpt)
            }
        )
    }

    companion object {
        private const val LOG_TAG = "BaselineProfileGen"
        private const val STARTUP_TIMEOUT_MS = 10_000L
        private const val DEFAULT_TIMEOUT_MS = 5_000L
        private const val SYMPY_STEPS_TIMEOUT_MS = 10_000L
        private const val MAX_HIERARCHY_EXCERPT_CHARS = 4_000

        private val RESOURCE_ID_REGEX = Regex("""resource-id="([^"]+)"""")

        // Keep in sync with com.ahmed.calculus.ui.UiTestTags in :app
        private const val TAG_NAV_DRAWER_BUTTON = "nav_drawer_button"

        private const val TAG_SCREEN_CALCULATOR = "screen_calculator"
        private const val TAG_SCREEN_GRAPH = "screen_graph"
        private const val TAG_SCREEN_TOOLS = "screen_tools"
        private const val TAG_SCREEN_LIBRARY = "screen_library"
        private const val TAG_SCREEN_SETTINGS = "screen_settings"

        private const val TAG_DRAWER_ITEM_CALCULATOR = "drawer_item_calculator"
        private const val TAG_DRAWER_ITEM_GRAPH = "drawer_item_graph"
        private const val TAG_DRAWER_ITEM_TOOLS = "drawer_item_tools"
        private const val TAG_DRAWER_ITEM_LIBRARY = "drawer_item_library"
        private const val TAG_DRAWER_ITEM_SETTINGS = "drawer_item_settings"

        private const val TAG_CALC_STEPS_BUTTON = "calc_steps_button"

        private const val TAG_KEYPAD_TAB_ALGEBRA = "keypad_tab_algebra"
        private const val TAG_KEYPAD_TAB_CALCULUS = "keypad_tab_calculus"

        private const val TAG_KEYPAD_2 = "keypad_key_2"
        private const val TAG_KEYPAD_3 = "keypad_key_3"
        private const val TAG_KEYPAD_7 = "keypad_key_7"
        private const val TAG_KEYPAD_ADD = "keypad_key_add"
        private const val TAG_KEYPAD_EQUALS = "keypad_key_equals"
        private const val TAG_KEYPAD_AC = "keypad_key_ac"

        private const val TAG_KEYPAD_DRAWER_DDX = "keypad_drawer_ddx"
        private const val TAG_KEYPAD_DRAWER_X = "keypad_drawer_x"
        private const val TAG_KEYPAD_DRAWER_X2 = "keypad_drawer_x2"
    }
}

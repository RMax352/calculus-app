package com.ahmed.calculus

import com.ahmed.calculus.ui.UiTestTags
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BaselineProfileSyncTest {

    @Test
    fun generatorUsesStableTestTagSelectorsAndFailFastAssertions() {
        val generatorFile = resolveRepoFile(
            "baselineprofile/src/main/java/com/ahmed/calculus/baselineprofile/BaselineProfileGenerator.kt"
        )
        assertTrue(
            "Expected BaselineProfileGenerator.kt at ${generatorFile.absolutePath}",
            generatorFile.isFile
        )

        val source = generatorFile.readText()
        assertFalse(
            "BaselineProfileGenerator must not silently ignore missing nodes with '?.click()'",
            source.contains("?.click()")
        )
        assertFalse(
            "BaselineProfileGenerator must use stable UiTestTags resource-ids instead of By.text(...)",
            source.contains("By.text(")
        )

        val requiredTags = listOf(
            UiTestTags.NAV_DRAWER_BUTTON,
            UiTestTags.SCREEN_CALCULATOR,
            UiTestTags.SCREEN_GRAPH,
            UiTestTags.SCREEN_TOOLS,
            UiTestTags.SCREEN_LIBRARY,
            UiTestTags.SCREEN_SETTINGS,
            UiTestTags.drawerItem(Routes.CALCULATOR),
            UiTestTags.drawerItem(Routes.GRAPH),
            UiTestTags.drawerItem(Routes.TOOLS),
            UiTestTags.drawerItem(Routes.LIBRARY),
            UiTestTags.drawerItem(Routes.SETTINGS),
            UiTestTags.KEYPAD_TAB_CALCULUS,
            UiTestTags.KEYPAD_TAB_ALGEBRA,
            UiTestTags.drawerKey("d/dx"),
            UiTestTags.drawerKey("x"),
            UiTestTags.drawerKey("x²")
        )
        for (tag in requiredTags) {
            assertTrue(
                "BaselineProfileGenerator.kt is missing stable UiTestTag '$tag'",
                source.contains("\"$tag\"")
            )
        }
    }

    @Test
    fun startupProfileContainsV230StartupClassesAndNoDriftedLambdas() {
        val startupProf = resolveRepoFile(
            "app/src/release/generated/baselineProfiles/startup-prof.txt"
        )
        assertTrue("Expected startup-prof.txt at ${startupProf.absolutePath}", startupProf.isFile)

        val lines = startupProf.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        assertTrue("startup-prof.txt must not be empty", lines.isNotEmpty())

        val lineSet = lines.toSet()

        val requiredStartupClasses = listOf(
            "Lcom/ahmed/calculus/CalculusAppKt;",
            "Lcom/ahmed/calculus/CalculusNavigator;",
            "Lcom/ahmed/calculus/NavControllerCalculusNavigator;",
            "Lcom/ahmed/calculus/core/handoff/GraphHandoffPayload;",
            "Lcom/ahmed/calculus/core/handoff/CalculatorHandoffPayload;",
            "Lcom/ahmed/calculus/ui/screens/graph/GraphViewModel;",
            "Lcom/ahmed/calculus/ui/screens/tools/ToolsViewModel;"
        )
        for (descriptor in requiredStartupClasses) {
            assertTrue(
                "startup-prof.txt is missing required v2.3.0 startup class: $descriptor",
                descriptor in lineSet
            )
        }

        val driftedLambdaPrefix = "Lcom/ahmed/calculus/CalculusAppKt\$CalculusApp\$1\$"
        val driftedLines = lines.filter { it.startsWith(driftedLambdaPrefix) }
        assertTrue(
            "startup-prof.txt still contains drifted pre-v2.3.0 CalculusAppKt lambdas: $driftedLines",
            driftedLines.isEmpty()
        )

        val wildcardLines = lines.filter { it.contains("**") }
        assertTrue(
            "startup-prof.txt must use concrete descriptors without '**' wildcards for R8: $wildcardLines",
            wildcardLines.isEmpty()
        )
    }

    @Test
    fun baselineProfileContainsRequiredColdStartClasses() {
        val baselineProf = resolveRepoFile(
            "app/src/release/generated/baselineProfiles/baseline-prof.txt"
        )
        assertTrue("Expected baseline-prof.txt at ${baselineProf.absolutePath}", baselineProf.isFile)

        val lines = baselineProf.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        assertTrue("baseline-prof.txt must not be empty", lines.isNotEmpty())

        val lineSet = lines.toSet()

        val requiredColdStartClasses = listOf(
            "Lcom/ahmed/calculus/ui/components/MathKeypadDockKt;",
            "Lcom/ahmed/calculus/ui/theme/AdaptiveLayoutKt;",
            "Lcom/ahmed/calculus/ui/theme/DesignTokensKt;",
            "Lcom/ahmed/calculus/ui/theme/TypeKt;",
            "Lcom/ahmed/calculus/NavControllerCalculusNavigator;",
            "Lcom/ahmed/calculus/core/handoff/GraphHandoffPayload;",
            "Lcom/ahmed/calculus/core/handoff/CalculatorHandoffPayload;"
        )
        for (descriptor in requiredColdStartClasses) {
            assertTrue(
                "baseline-prof.txt is missing required cold-start class descriptor: $descriptor",
                descriptor in lineSet
            )
            val hsplRule = "HSPL$descriptor->**(**)**"
            assertTrue(
                "baseline-prof.txt is missing required cold-start HSPL rule: $hsplRule",
                hsplRule in lineSet
            )
        }
    }

    private fun resolveRepoFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("..", relativePath)
        )
        return candidates.firstOrNull { it.exists() } ?: candidates.first()
    }
}

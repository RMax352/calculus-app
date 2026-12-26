package com.ahmed.calculus

import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.ui.components.CalcDrawerTab
import com.ahmed.calculus.ui.components.DrawerKeySpec
import com.ahmed.calculus.ui.components.buildCalculusDrawerRows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BaselineProfileSyncTest {

    @Test
    fun generatorKeycapSelectorsMatchActiveLocalizedSpokenDescriptions() {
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

        val ptStrings = AppStrings.forLanguage("pt-BR")
        val enStrings = AppStrings.forLanguage("en")

        val activeDrawerKeys = CalcDrawerTab.entries.flatMap { tab ->
            buildCalculusDrawerRows(
                tab = tab,
                invActive = false,
                hypActive = false,
                onToggleInv = {},
                onToggleHyp = {}
            ).flatten()
        }

        val latexDrawerLabels = activeDrawerKeys
            .filterIsInstance<DrawerKeySpec.Action>()
            .filter { it.latex != null }
            .map { it.label }
            .toSet()

        val validSpokenDescriptions = activeDrawerKeys
            .flatMap { spec ->
                val label = when (spec) {
                    is DrawerKeySpec.Action -> spec.label
                    is DrawerKeySpec.Toggle -> spec.label
                }
                listOf(ptStrings.keyLabelSpoken(label), enStrings.keyLabelSpoken(label))
            }
            .toSet()

        // Ensure LaTeX-rendered drawer keycaps are never queried via clickText(...)
        val clickTextCalls = Regex("""clickText\(\s*device\s*,\s*"([^"]+)"\s*\)""")
            .findAll(source)
            .map { it.groupValues[1] }
            .toList()
        assertTrue("Expected clickText calls in BaselineProfileGenerator.kt", clickTextCalls.isNotEmpty())
        for (label in clickTextCalls) {
            assertFalse(
                "LaTeX drawer key '$label' renders as an Image and must use clickRequiredDesc(...) instead of clickText(...)",
                label in latexDrawerLabels
            )
        }

        // Ensure every clickRequiredDesc(...) argument matches an active pt-BR or en spoken description
        val descCallRegex = Regex("""clickRequiredDesc\(\s*device\s*,([^)]+)\)""")
        val descCalls = descCallRegex.findAll(source).toList()
        assertTrue(
            "Expected clickRequiredDesc calls for LaTeX keycaps in BaselineProfileGenerator.kt",
            descCalls.size >= 3
        )

        val stringLiteralRegex = Regex(""""([^"]+)"""")
        for (call in descCalls) {
            val args = stringLiteralRegex.findAll(call.groupValues[1])
                .map { it.groupValues[1] }
                .toList()
            assertTrue("Expected at least one description in ${call.value}", args.isNotEmpty())
            for (desc in args) {
                assertTrue(
                    "Description '$desc' in ${call.value} does not match any active pt-BR or en AppStrings.keyLabelSpoken value",
                    desc in validSpokenDescriptions
                )
            }
        }

        // Explicitly verify the symbolic calculus journey keycaps (d/dx, x, x²)
        assertTrue(source.contains(ptStrings.keyLabelSpoken("d/dx")))
        assertTrue(source.contains(enStrings.keyLabelSpoken("d/dx")))
        assertTrue(source.contains(ptStrings.keyLabelSpoken("x")))
        assertTrue(source.contains(ptStrings.keyLabelSpoken("x²")))
        assertTrue(source.contains(enStrings.keyLabelSpoken("x²")))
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

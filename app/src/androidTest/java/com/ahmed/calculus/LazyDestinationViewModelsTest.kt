package com.ahmed.calculus

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ahmed.calculus.ui.screens.calculator.CalculatorViewModel
import com.ahmed.calculus.ui.screens.graph.GraphViewModel
import com.ahmed.calculus.ui.screens.tools.ToolId
import com.ahmed.calculus.ui.screens.tools.ToolsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LazyDestinationViewModelsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun graphAndToolsViewModels_areCreatedLazilyAndRetainedAcrossNavigation() {
        composeRule.waitForIdle()

        // 1. Initial Routes.CALCULATOR composition instantiates CalculatorViewModel only
        val initialVms = snapshotViewModels(composeRule.activity.viewModelStore)
        assertTrue(
            "CalculatorViewModel should be present on initial launch",
            initialVms.any { it is CalculatorViewModel }
        )
        assertFalse(
            "GraphViewModel must stay uninstantiated on initial Calculator launch",
            initialVms.any { it is GraphViewModel }
        )
        assertFalse(
            "ToolsViewModel must stay uninstantiated on initial Calculator launch",
            initialVms.any { it is ToolsViewModel }
        )

        // 2. Navigate to Graph via drawer: GraphViewModel is created, ToolsViewModel remains absent
        navigateViaDrawer("Gráficos", "Graphing")
        val afterGraphVms = snapshotViewModels(composeRule.activity.viewModelStore)
        val graphVm = afterGraphVms.filterIsInstance<GraphViewModel>().singleOrNull()
        assertNotNull("GraphViewModel should be created upon entering Routes.GRAPH", graphVm)
        assertFalse(
            "ToolsViewModel must remain uninstantiated before entering Routes.TOOLS",
            afterGraphVms.any { it is ToolsViewModel }
        )

        // 3. Navigate to Tools via drawer: ToolsViewModel is created and GraphViewModel is retained
        navigateViaDrawer("Ferramentas", "Tools")
        val afterToolsVms = snapshotViewModels(composeRule.activity.viewModelStore)
        val toolsVm = afterToolsVms.filterIsInstance<ToolsViewModel>().singleOrNull()
        assertNotNull("ToolsViewModel should be created upon entering Routes.TOOLS", toolsVm)
        composeRule.runOnUiThread {
            toolsVm!!.selectTool(ToolId.TAYLOR_FOURIER)
        }
        composeRule.waitForIdle()

        // 4. Open Settings, switch to Calculator, then revisit Graph and Tools
        navigateViaDrawer("Configurações", "Settings")
        navigateViaDrawer("Calculadora", "Calculator")
        navigateViaDrawer("Gráficos", "Graphing")
        navigateViaDrawer("Ferramentas", "Tools")

        val finalVms = snapshotViewModels(composeRule.activity.viewModelStore)
        val retainedGraphVm = finalVms.filterIsInstance<GraphViewModel>().singleOrNull()
        val retainedToolsVm = finalVms.filterIsInstance<ToolsViewModel>().singleOrNull()
        assertSame("GraphViewModel instance must be preserved across route switches", graphVm, retainedGraphVm)
        assertSame("ToolsViewModel instance must be preserved across route switches", toolsVm, retainedToolsVm)
        assertEquals(ToolId.TAYLOR_FOURIER, retainedToolsVm?.uiState?.value?.selectedTool)
    }

    private fun navigateViaDrawer(vararg labels: String) {
        val drawerButton = firstExistingNode(
            listOf("Abrir menu de navegação", "Open navigation menu").map { desc ->
                composeRule.onAllNodesWithContentDescription(desc)
            }
        )
        drawerButton.performClick()
        composeRule.waitForIdle()

        val destination = firstExistingNode(
            labels.map { label -> composeRule.onAllNodesWithText(label) }
        )
        destination.performClick()
        composeRule.waitForIdle()
    }

    private fun firstExistingNode(
        queries: List<androidx.compose.ui.test.SemanticsNodeInteractionCollection>
    ): SemanticsNodeInteraction {
        for (query in queries) {
            if (query.fetchSemanticsNodes().isNotEmpty()) {
                return query[0]
            }
        }
        error("Expected matching Compose semantics node for drawer navigation")
    }

    private fun snapshotViewModels(store: ViewModelStore): List<ViewModel> {
        val mapField = ViewModelStore::class.java.getDeclaredField("map").apply {
            isAccessible = true
        }
        @Suppress("UNCHECKED_CAST")
        val backingMap = mapField.get(store) as Map<String, ViewModel>
        return backingMap.values.toList()
    }
}

package com.ahmed.calculus

import androidx.compose.material3.DrawerValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculusNavigationTest {

    private data class TopLevelNavCall(
        val route: String,
        val popUpToRoute: String,
        val saveState: Boolean,
        val launchSingleTop: Boolean,
        val restoreState: Boolean
    )

    /**
     * Stateful fake modeling AndroidX Navigation's back stack, saveState, and restoreState
     * semantics for top-level routes rooted at [Routes.CALCULATOR].
     */
    private class FakeCalculusNavigator(
        startRoute: String = Routes.CALCULATOR
    ) : CalculusNavigator {
        val backStack = mutableListOf(startRoute)
        val savedStacks = mutableMapOf<String, List<String>>()
        val topLevelCalls = mutableListOf<TopLevelNavCall>()
        val singleTopCalls = mutableListOf<String>()
        val popCalls = mutableListOf<Pair<String, Boolean>>()

        override val currentRoute: String?
            get() = backStack.lastOrNull()

        override fun popBackStack(route: String, inclusive: Boolean): Boolean {
            popCalls.add(route to inclusive)
            val idx = backStack.lastIndexOf(route)
            if (idx < 0) return false
            val removeFrom = if (inclusive) idx else idx + 1
            while (backStack.size > removeFrom) {
                backStack.removeAt(backStack.lastIndex)
            }
            return true
        }

        fun popCurrent(): Boolean {
            if (backStack.size <= 1) return false
            backStack.removeAt(backStack.lastIndex)
            return true
        }

        override fun navigateSingleTop(route: String) {
            singleTopCalls.add(route)
            if (backStack.lastOrNull() == route) return
            backStack.add(route)
        }

        override fun navigateTopLevel(
            route: String,
            popUpToRoute: String,
            saveState: Boolean,
            launchSingleTop: Boolean,
            restoreState: Boolean
        ) {
            topLevelCalls.add(
                TopLevelNavCall(
                    route = route,
                    popUpToRoute = popUpToRoute,
                    saveState = saveState,
                    launchSingleTop = launchSingleTop,
                    restoreState = restoreState
                )
            )
            val popIdx = backStack.lastIndexOf(popUpToRoute)
            if (popIdx >= 0 && backStack.size > popIdx + 1) {
                val popped = backStack.subList(popIdx + 1, backStack.size).toList()
                while (backStack.size > popIdx + 1) {
                    backStack.removeAt(backStack.lastIndex)
                }
                if (saveState && popped.isNotEmpty()) {
                    // AndroidX saves the popped sub-stack keyed by its root destination.
                    savedStacks[popped.first()] = popped
                }
            }

            if (launchSingleTop && backStack.lastOrNull() == route) {
                return
            }

            if (restoreState && savedStacks.containsKey(route)) {
                val restored = savedStacks.remove(route).orEmpty()
                backStack.addAll(restored)
            } else {
                backStack.add(route)
            }
        }
    }

    @Test
    fun plotAndCalculatorHandoffs_useUnifiedSaveAndRestoreOptionsWithoutDuplicates() {
        val nav = FakeCalculusNavigator()

        // Calculator -> Graph (e.g. onPlotInGraph)
        navigateTopLevelRoute(nav, Routes.GRAPH)
        assertEquals(listOf(Routes.CALCULATOR, Routes.GRAPH), nav.backStack)
        assertEquals(
            TopLevelNavCall(
                route = Routes.GRAPH,
                popUpToRoute = Routes.CALCULATOR,
                saveState = true,
                launchSingleTop = true,
                restoreState = true
            ),
            nav.topLevelCalls.last()
        )

        // Graph -> Tools -> Graph (e.g. ToolsScreen.onPlotInGraph)
        navigateTopLevelRoute(nav, Routes.TOOLS)
        assertEquals(listOf(Routes.CALCULATOR, Routes.TOOLS), nav.backStack)
        assertEquals(listOf(Routes.GRAPH), nav.savedStacks[Routes.GRAPH])

        navigateTopLevelRoute(nav, Routes.GRAPH)
        assertEquals(listOf(Routes.CALCULATOR, Routes.GRAPH), nav.backStack)
        assertEquals(1, nav.backStack.count { it == Routes.GRAPH })
        assertEquals(listOf(Routes.TOOLS), nav.savedStacks[Routes.TOOLS])

        // Tools -> Calculator (e.g. ToolsScreen.onOpenInCalculator) saves Tools state
        navigateTopLevelRoute(nav, Routes.TOOLS)
        navigateTopLevelRoute(nav, Routes.CALCULATOR)
        assertEquals(listOf(Routes.CALCULATOR), nav.backStack)
        assertEquals(listOf(Routes.TOOLS), nav.savedStacks[Routes.TOOLS])
        assertTrue(nav.topLevelCalls.last().saveState)
        assertTrue(nav.topLevelCalls.last().restoreState)
        assertTrue(nav.topLevelCalls.last().launchSingleTop)
    }

    @Test
    fun libraryHandoffs_saveAndRestoreLibraryStateAcrossCalculatorAndGraph() {
        val nav = FakeCalculusNavigator()

        // Open Library
        navigateTopLevelRoute(nav, Routes.LIBRARY)
        assertEquals(listOf(Routes.CALCULATOR, Routes.LIBRARY), nav.backStack)

        // Library -> Calculator (onOpenInCalculator) must save Library state
        navigateTopLevelRoute(nav, Routes.CALCULATOR)
        assertEquals(listOf(Routes.CALCULATOR), nav.backStack)
        assertEquals(listOf(Routes.LIBRARY), nav.savedStacks[Routes.LIBRARY])

        // Returning to Library restores saved Library entry
        navigateTopLevelRoute(nav, Routes.LIBRARY)
        assertEquals(listOf(Routes.CALCULATOR, Routes.LIBRARY), nav.backStack)
        assertFalse(nav.savedStacks.containsKey(Routes.LIBRARY))

        // Library -> Graph (onOpenInGraph) must also save Library state
        navigateTopLevelRoute(nav, Routes.GRAPH)
        assertEquals(listOf(Routes.CALCULATOR, Routes.GRAPH), nav.backStack)
        assertEquals(listOf(Routes.LIBRARY), nav.savedStacks[Routes.LIBRARY])

        // Returning to Library restores saved Library entry
        navigateTopLevelRoute(nav, Routes.LIBRARY)
        assertEquals(listOf(Routes.CALCULATOR, Routes.LIBRARY), nav.backStack)
    }

    @Test
    fun settingsOpenedFromTab_neverPollutesSavedTabStackWhenSwitchingTabs() {
        val nav = FakeCalculusNavigator()

        // Go to Tools, then open Settings
        navigateTopLevelRoute(nav, Routes.TOOLS)
        navigateTopLevelRoute(nav, Routes.SETTINGS)
        assertEquals(listOf(Routes.CALCULATOR, Routes.TOOLS, Routes.SETTINGS), nav.backStack)

        // Switch from Settings to Calculator via drawer
        navigateTopLevelRoute(nav, Routes.CALCULATOR)
        assertEquals(listOf(Routes.CALCULATOR), nav.backStack)
        // Saved Tools stack must contain ONLY Tools, never Settings
        assertEquals(listOf(Routes.TOOLS), nav.savedStacks[Routes.TOOLS])
        assertFalse(nav.savedStacks.values.flatten().contains(Routes.SETTINGS))

        // Return to Tools: must land on Tools, NOT Settings
        navigateTopLevelRoute(nav, Routes.TOOLS)
        assertEquals(Routes.TOOLS, nav.currentRoute)
        assertEquals(listOf(Routes.CALCULATOR, Routes.TOOLS), nav.backStack)
    }

    @Test
    fun settingsOpenedFromTab_switchingToOriginatingTabPopsSettingsCleanly() {
        val nav = FakeCalculusNavigator()

        navigateTopLevelRoute(nav, Routes.GRAPH)
        navigateTopLevelRoute(nav, Routes.SETTINGS)
        assertEquals(listOf(Routes.CALCULATOR, Routes.GRAPH, Routes.SETTINGS), nav.backStack)

        val topLevelCountBefore = nav.topLevelCalls.size
        // Tapping Graph in drawer while on Settings pops Settings and stays on Graph
        navigateTopLevelRoute(nav, Routes.GRAPH)
        assertEquals(Routes.GRAPH, nav.currentRoute)
        assertEquals(listOf(Routes.CALCULATOR, Routes.GRAPH), nav.backStack)
        assertEquals(topLevelCountBefore, nav.topLevelCalls.size)
        assertEquals(Routes.SETTINGS to true, nav.popCalls.last())
    }

    @Test
    fun settingsBackNavigation_returnsToOriginatingTabAndNoOpOnSameRoute() {
        val nav = FakeCalculusNavigator()

        // Navigating to current route is a no-op
        navigateTopLevelRoute(nav, Routes.CALCULATOR)
        assertTrue(nav.topLevelCalls.isEmpty())

        // Open Library -> Settings -> Back returns to Library
        navigateTopLevelRoute(nav, Routes.LIBRARY)
        navigateTopLevelRoute(nav, Routes.SETTINGS)
        assertEquals(listOf(Routes.CALCULATOR, Routes.LIBRARY, Routes.SETTINGS), nav.backStack)

        assertTrue(nav.popCurrent())
        assertEquals(Routes.LIBRARY, nav.currentRoute)
    }

    @Test
    fun deferredDrawerBody_isSkippedWhenClosedBeforeAndAfterLayout() {
        assertFalse(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = false,
                targetValue = DrawerValue.Closed,
                currentOffset = Float.NaN,
                drawerWidthPx = 0f
            )
        )
        assertFalse(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = false,
                targetValue = DrawerValue.Closed,
                currentOffset = -945f,
                drawerWidthPx = 945f
            )
        )
        assertFalse(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = false,
                targetValue = DrawerValue.Closed,
                currentOffset = -944.7f,
                drawerWidthPx = 945f
            )
        )
        assertFalse(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = false,
                targetValue = DrawerValue.Closed,
                currentOffset = 945f,
                drawerWidthPx = 945f
            )
        )
    }

    @Test
    fun deferredDrawerBody_composesWhenOpenAnimatingTargetingOpenOrDragged() {
        assertTrue(
            shouldComposeDrawerBody(
                isOpen = true,
                isAnimationRunning = false,
                targetValue = DrawerValue.Open,
                currentOffset = 0f,
                drawerWidthPx = 945f
            )
        )
        assertTrue(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = true,
                targetValue = DrawerValue.Closed,
                currentOffset = -945f,
                drawerWidthPx = 945f
            )
        )
        assertTrue(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = false,
                targetValue = DrawerValue.Open,
                currentOffset = Float.NaN,
                drawerWidthPx = 0f
            )
        )
        assertTrue(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = false,
                targetValue = DrawerValue.Closed,
                currentOffset = -940f,
                drawerWidthPx = 945f
            )
        )
        assertTrue(
            shouldComposeDrawerBody(
                isOpen = false,
                isAnimationRunning = false,
                targetValue = DrawerValue.Closed,
                currentOffset = 940f,
                drawerWidthPx = 945f
            )
        )
    }
}

package com.ahmed.calculus

import com.ahmed.calculus.ui.UiTestTags
import com.ahmed.calculus.ui.components.CalcDrawerTab
import com.ahmed.calculus.ui.components.DrawerKeySpec
import com.ahmed.calculus.ui.components.GraphDrawerTab
import com.ahmed.calculus.ui.components.buildCalculusDrawerRows
import com.ahmed.calculus.ui.components.buildGraphDrawerRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiTestTagsTest {

    private val asciiTagRegex = Regex("^[a-z0-9_]+$")

    @Test
    fun screenAndDrawerItemTags_coverAllRoutesWithUniqueAsciiIds() {
        val routes = listOf(
            Routes.CALCULATOR,
            Routes.GRAPH,
            Routes.TOOLS,
            Routes.LIBRARY,
            Routes.GUIDE,
            Routes.SETTINGS
        )
        val drawerItemTags = routes.map(UiTestTags::drawerItem)
        assertEquals(routes.size, drawerItemTags.toSet().size)
        for (tag in drawerItemTags) {
            assertTrue("Drawer item tag must be ASCII snake_case: $tag", asciiTagRegex.matches(tag))
        }

        val screenTags = listOf(
            UiTestTags.SCREEN_CALCULATOR,
            UiTestTags.SCREEN_GRAPH,
            UiTestTags.SCREEN_TOOLS,
            UiTestTags.SCREEN_LIBRARY,
            UiTestTags.SCREEN_GUIDE,
            UiTestTags.SCREEN_SETTINGS,
            UiTestTags.NAV_DRAWER_BUTTON,
            UiTestTags.CALC_STEPS_BUTTON
        )
        assertEquals(screenTags.size, screenTags.toSet().size)
        for (tag in screenTags) {
            assertTrue("Screen/nav tag must be ASCII snake_case: $tag", asciiTagRegex.matches(tag))
        }
    }

    @Test
    fun keypadTabsAndPrimaryKeys_haveUniqueAsciiTags() {
        val tabTags = CalcDrawerTab.entries.map { it.testTag } + GraphDrawerTab.entries.map { it.testTag }
        assertEquals(tabTags.size, tabTags.toSet().size)
        for (tag in tabTags) {
            assertTrue("Tab tag must be ASCII snake_case: $tag", asciiTagRegex.matches(tag))
        }

        val primaryKeyTags = listOf(
            UiTestTags.KEYPAD_KEY_AC,
            UiTestTags.KEYPAD_KEY_PARENS,
            UiTestTags.KEYPAD_KEY_PERCENT,
            UiTestTags.KEYPAD_KEY_DIV,
            UiTestTags.KEYPAD_KEY_7,
            UiTestTags.KEYPAD_KEY_8,
            UiTestTags.KEYPAD_KEY_9,
            UiTestTags.KEYPAD_KEY_MUL,
            UiTestTags.KEYPAD_KEY_4,
            UiTestTags.KEYPAD_KEY_5,
            UiTestTags.KEYPAD_KEY_6,
            UiTestTags.KEYPAD_KEY_SUB,
            UiTestTags.KEYPAD_KEY_1,
            UiTestTags.KEYPAD_KEY_2,
            UiTestTags.KEYPAD_KEY_3,
            UiTestTags.KEYPAD_KEY_ADD,
            UiTestTags.KEYPAD_KEY_0,
            UiTestTags.KEYPAD_KEY_DECIMAL,
            UiTestTags.KEYPAD_KEY_BACKSPACE,
            UiTestTags.KEYPAD_KEY_EQUALS
        )
        assertEquals(20, primaryKeyTags.toSet().size)
        for (tag in primaryKeyTags) {
            assertTrue("Primary key tag must be ASCII snake_case: $tag", asciiTagRegex.matches(tag))
        }
    }

    @Test
    fun drawerKeyTags_areUniquePerTabAndDeterministicForProfiledKeys() {
        assertEquals("keypad_drawer_ddx", UiTestTags.drawerKey("d/dx"))
        assertEquals("keypad_drawer_x", UiTestTags.drawerKey("x"))
        assertEquals("keypad_drawer_x2", UiTestTags.drawerKey("x²"))

        for (tab in CalcDrawerTab.entries) {
            for (inv in listOf(false, true)) {
                for (hyp in listOf(false, true)) {
                    val specs = buildCalculusDrawerRows(
                        tab = tab,
                        invActive = inv,
                        hypActive = hyp,
                        onToggleInv = {},
                        onToggleHyp = {}
                    ).flatten()
                    val tags = specs.map { spec ->
                        val label = when (spec) {
                            is DrawerKeySpec.Action -> spec.label
                            is DrawerKeySpec.Toggle -> spec.label
                        }
                        UiTestTags.drawerKey(label)
                    }
                    assertEquals(
                        "Duplicate drawer key tag in $tab (inv=$inv, hyp=$hyp): $tags",
                        tags.size,
                        tags.toSet().size
                    )
                    for (tag in tags) {
                        assertTrue("Drawer key tag must be ASCII snake_case: $tag", asciiTagRegex.matches(tag))
                        assertTrue("Drawer key tag must start with keypad_drawer_: $tag", tag.startsWith("keypad_drawer_"))
                    }
                }
            }
        }

        for (tab in GraphDrawerTab.entries) {
            val specs = buildGraphDrawerRows(tab).flatten()
            val tags = specs.map { spec ->
                val label = when (spec) {
                    is DrawerKeySpec.Action -> spec.label
                    is DrawerKeySpec.Toggle -> spec.label
                }
                UiTestTags.drawerKey(label)
            }
            assertEquals("Duplicate graph drawer key tag in $tab: $tags", tags.size, tags.toSet().size)
            for (tag in tags) {
                assertTrue("Graph drawer key tag must be ASCII snake_case: $tag", asciiTagRegex.matches(tag))
                assertTrue("Graph drawer key tag must start with keypad_drawer_: $tag", tag.startsWith("keypad_drawer_"))
            }
        }
    }
}

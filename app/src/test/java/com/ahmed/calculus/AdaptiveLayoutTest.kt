package com.ahmed.calculus

import androidx.compose.ui.unit.dp
import com.ahmed.calculus.ui.theme.AdaptiveLayoutState
import com.ahmed.calculus.ui.theme.computeAdaptiveLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun portraitPhone_usesSinglePaneTwoColumnsAndNormalHeight() {
        val state = computeAdaptiveLayout(maxWidth = 360.dp, maxHeight = 800.dp)
        assertFalse(state.isTwoPane)
        assertFalse(state.isCompactHeight)
        assertEquals(2, state.toolGridColumns)
        assertEquals(16.dp, state.screenHorizontalPadding)
        assertEquals(20.dp, state.categorySectionSpacing)
    }

    @Test
    fun landscapePhone720x360_usesTwoPaneThreeColumnsAndCompactHeight() {
        val state = computeAdaptiveLayout(maxWidth = 720.dp, maxHeight = 360.dp)
        assertTrue(state.isTwoPane)
        assertTrue(state.isCompactHeight)
        assertEquals(3, state.toolGridColumns)
        assertEquals(16.dp, state.screenHorizontalPadding)
        assertEquals(20.dp, state.categorySectionSpacing)
    }

    @Test
    fun landscapePhone890x412_usesTwoPaneThreeColumnsAndCompactHeight() {
        val state = computeAdaptiveLayout(maxWidth = 890.dp, maxHeight = 412.dp)
        assertTrue(state.isTwoPane)
        assertTrue(state.isCompactHeight)
        assertEquals(3, state.toolGridColumns)
    }

    @Test
    fun tabletViewport_usesTwoPaneThreeColumnsAndNormalHeight() {
        val state = computeAdaptiveLayout(maxWidth = 800.dp, maxHeight = 1280.dp)
        assertTrue(state.isTwoPane)
        assertFalse(state.isCompactHeight)
        assertEquals(3, state.toolGridColumns)
    }

    @Test
    fun widthAndHeightBreakpoints_areExact() {
        val justBelowWidth = computeAdaptiveLayout(maxWidth = 599.dp, maxHeight = 480.dp)
        assertFalse(justBelowWidth.isTwoPane)
        assertFalse(justBelowWidth.isCompactHeight)
        assertEquals(2, justBelowWidth.toolGridColumns)

        val exactWidthBelowHeight = computeAdaptiveLayout(maxWidth = 600.dp, maxHeight = 479.dp)
        assertTrue(exactWidthBelowHeight.isTwoPane)
        assertTrue(exactWidthBelowHeight.isCompactHeight)
        assertEquals(3, exactWidthBelowHeight.toolGridColumns)
    }

    @Test
    fun defaultState_matchesCompactPortraitDefaults() {
        val defaults = AdaptiveLayoutState()
        assertFalse(defaults.isTwoPane)
        assertFalse(defaults.isCompactHeight)
        assertEquals(2, defaults.toolGridColumns)
        assertEquals(16.dp, defaults.screenHorizontalPadding)
        assertEquals(20.dp, defaults.categorySectionSpacing)
    }
}

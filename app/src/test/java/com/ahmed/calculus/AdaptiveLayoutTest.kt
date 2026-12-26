package com.ahmed.calculus

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.ui.screens.calculator.CalculatorLayoutMode
import com.ahmed.calculus.ui.screens.calculator.INLINE_HISTORY_MAX_HEIGHT
import com.ahmed.calculus.ui.screens.calculator.INLINE_HISTORY_MIN_HEIGHT
import com.ahmed.calculus.ui.screens.calculator.MIN_COMPACT_DISPLAY_CARD_HEIGHT
import com.ahmed.calculus.ui.screens.calculator.calculatorLayoutModeFor
import com.ahmed.calculus.ui.screens.calculator.computeInlineHistoryMaxHeight
import com.ahmed.calculus.ui.theme.AdaptiveLayoutState
import com.ahmed.calculus.ui.theme.computeAdaptiveLayout
import com.ahmed.calculus.ui.theme.shouldUseCompactTopBar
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

    @Test
    fun compactTopBarBreakpoint_triggersUnder400dp() {
        assertTrue(shouldUseCompactTopBar(360.dp))
        assertTrue(shouldUseCompactTopBar(399.dp))
        assertFalse(shouldUseCompactTopBar(400.dp))
        assertFalse(shouldUseCompactTopBar(412.dp))

        val portrait360 = computeAdaptiveLayout(maxWidth = 360.dp, maxHeight = 640.dp)
        assertTrue(portrait360.isCompactTopBar)

        val portrait412 = computeAdaptiveLayout(maxWidth = 412.dp, maxHeight = 915.dp)
        assertFalse(portrait412.isCompactTopBar)
    }

    @Test
    fun calculatorLayoutMode_selectsTwoPaneAndCompactHeightCorrectly() {
        val landscape720 = computeAdaptiveLayout(maxWidth = 720.dp, maxHeight = 360.dp)
        assertEquals(CalculatorLayoutMode.TWO_PANE, calculatorLayoutModeFor(landscape720))

        val landscape890 = computeAdaptiveLayout(maxWidth = 890.dp, maxHeight = 412.dp)
        assertEquals(CalculatorLayoutMode.TWO_PANE, calculatorLayoutModeFor(landscape890))

        val tablet800 = computeAdaptiveLayout(maxWidth = 800.dp, maxHeight = 1280.dp)
        assertEquals(CalculatorLayoutMode.TWO_PANE, calculatorLayoutModeFor(tablet800))

        val splitScreen360x400 = computeAdaptiveLayout(maxWidth = 360.dp, maxHeight = 400.dp)
        assertEquals(
            CalculatorLayoutMode.SINGLE_COLUMN_COMPACT_HEIGHT,
            calculatorLayoutModeFor(splitScreen360x400)
        )
        assertEquals(96.dp, MIN_COMPACT_DISPLAY_CARD_HEIGHT)

        val portrait360x640 = computeAdaptiveLayout(maxWidth = 360.dp, maxHeight = 640.dp)
        assertEquals(
            CalculatorLayoutMode.SINGLE_COLUMN_NORMAL,
            calculatorLayoutModeFor(portrait360x640)
        )
    }

    @Test
    fun inlineHistoryMaxHeight_scalesDynamicallyWithoutCrushingExpression() {
        // Tall display card (tablet) caps at 165dp
        assertEquals(INLINE_HISTORY_MAX_HEIGHT, computeInlineHistoryMaxHeight(600.dp))

        // Landscape display card (~280dp) caps proportionally so expression stays visible
        val landscapeHistory = computeInlineHistoryMaxHeight(280.dp)
        assertTrue(landscapeHistory >= INLINE_HISTORY_MIN_HEIGHT)
        assertTrue(landscapeHistory <= 126.dp)

        // Compact 360x640 portrait card (~150dp) stays bounded at minimum 72dp
        val compactPortraitHistory = computeInlineHistoryMaxHeight(150.dp)
        assertEquals(INLINE_HISTORY_MIN_HEIGHT, compactPortraitHistory)

        // Unbounded split-screen container returns a finite height so LazyColumn never throws
        val unboundedHistory = computeInlineHistoryMaxHeight(Dp.Infinity)
        assertTrue(unboundedHistory >= INLINE_HISTORY_MIN_HEIGHT)
        assertTrue(unboundedHistory <= INLINE_HISTORY_MAX_HEIGHT)
    }
}

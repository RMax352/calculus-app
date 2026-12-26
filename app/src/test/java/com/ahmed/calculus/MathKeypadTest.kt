package com.ahmed.calculus.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.expr.ExprBuffer
import com.ahmed.calculus.core.expr.MathKeyToken
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.settings.AppLanguage
import com.ahmed.calculus.core.settings.KeyShapeStyle
import com.ahmed.calculus.ui.theme.buildCalculusTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathKeypadTest {

    @Test
    fun allInteractiveControls_meetMinimum48dpHeightAcrossAllStyles() {
        val minTouchHeight = 48.dp
        for (style in KeyShapeStyle.entries) {
            for (isDrawerOpen in listOf(false, true)) {
                val metrics = keypadLayoutMetricsFor(style, isDrawerOpen)
                assertTrue(
                    "Primary key height must be >= 48dp for $style (drawerOpen=$isDrawerOpen), got ${metrics.primaryKeyHeight}",
                    metrics.primaryKeyHeight >= minTouchHeight
                )
                assertTrue(
                    "Drawer key height must be >= 48dp for $style, got ${metrics.drawerKeyHeight}",
                    metrics.drawerKeyHeight >= minTouchHeight
                )
                assertTrue(
                    "LayerControlBar height must be >= 48dp for $style, got ${metrics.layerControlBarHeight}",
                    metrics.layerControlBarHeight >= minTouchHeight
                )
                assertTrue(
                    "Tab button height must be >= 48dp for $style, got ${metrics.tabButtonHeight}",
                    metrics.tabButtonHeight >= minTouchHeight
                )
                assertTrue(
                    "ControlIconPill height must be >= 48dp for $style, got ${metrics.controlIconPillHeight}",
                    metrics.controlIconPillHeight >= minTouchHeight
                )
                assertTrue(
                    "Variant chip height must be >= 48dp for $style, got ${metrics.variantChipHeight}",
                    metrics.variantChipHeight >= minTouchHeight
                )
                assertTrue(
                    "Variant chip minWidth must be >= 48dp for $style, got ${metrics.variantChipMinWidth}",
                    metrics.variantChipMinWidth >= minTouchHeight
                )
            }
        }
    }

    @Test
    fun compactStyle_usesTighterGapsAnd10dpCornerRadiusWhileKeeping48dpTargets() {
        val compact = keypadLayoutMetricsFor(KeyShapeStyle.COMPACT, isDrawerOpen = true)
        val geometric = keypadLayoutMetricsFor(KeyShapeStyle.GEOMETRIC, isDrawerOpen = true)

        assertEquals(48.dp, compact.primaryKeyHeight)
        assertEquals(4.dp, compact.rowSpacing)
        assertEquals(4.dp, compact.colSpacing)
        assertEquals(4.dp, compact.drawerGap)
        assertTrue(compact.colSpacing < geometric.colSpacing)

        val expectedCompactShape = RoundedCornerShape(10.dp)
        assertEquals(
            "COMPACT drawer key corner radius should be 10.dp",
            expectedCompactShape,
            drawerKeyShapeFor(KeyShapeStyle.COMPACT)
        )
        for (role in KeyRole.entries) {
            assertEquals(
                "COMPACT key corner radius should be 10.dp for $role",
                expectedCompactShape,
                keyShapeFor(role, KeyShapeStyle.COMPACT)
            )
        }
    }

    @Test
    fun compactHeight_collapsesDrawerByDefaultAndUses4dpRowGapsWith48dpTargets() {
        assertFalse(defaultKeypadDrawerExpanded(isCompactHeight = true))
        assertTrue(defaultKeypadDrawerExpanded(isCompactHeight = false))

        val minTouchHeight = 48.dp
        for (style in KeyShapeStyle.entries) {
            for (isDrawerOpen in listOf(false, true)) {
                val metrics = keypadLayoutMetricsFor(
                    style = style,
                    isDrawerOpen = isDrawerOpen,
                    isCompactHeight = true
                )
                assertEquals(
                    "Compact-height rowSpacing must be 4dp for $style (drawerOpen=$isDrawerOpen)",
                    4.dp,
                    metrics.rowSpacing
                )
                assertEquals(
                    "Compact-height drawerGap must be 4dp for $style (drawerOpen=$isDrawerOpen)",
                    4.dp,
                    metrics.drawerGap
                )
                assertEquals(
                    "Compact-height primaryKeyHeight must be 48dp for $style (drawerOpen=$isDrawerOpen)",
                    48.dp,
                    metrics.primaryKeyHeight
                )
                assertTrue(metrics.drawerKeyHeight >= minTouchHeight)
                assertTrue(metrics.layerControlBarHeight >= minTouchHeight)
                assertTrue(metrics.tabButtonHeight >= minTouchHeight)
                assertTrue(metrics.controlIconPillWidth >= minTouchHeight)
                assertTrue(metrics.controlIconPillHeight >= minTouchHeight)
                assertTrue(metrics.variantChipMinWidth >= minTouchHeight)
                assertTrue(metrics.variantChipHeight >= minTouchHeight)
            }

            // Collapsed height in compact landscape: 48dp bar + 5*48dp primary rows + 5*4dp gaps = 308dp
            val collapsed = keypadLayoutMetricsFor(
                style = style,
                isDrawerOpen = false,
                isCompactHeight = true
            )
            val totalCollapsedHeight =
                collapsed.layerControlBarHeight +
                    collapsed.primaryKeyHeight * 5 +
                    collapsed.rowSpacing * 5
            assertEquals(308.dp, totalCollapsedHeight)
        }
    }

    @Test
    fun bilingualLanguageSwitching_updatesAllDrawerTabsAndAccessibilityDescriptions() {
        val pt = AppStrings.forLanguage(AppLanguage.PT_BR.code)
        val en = AppStrings.forLanguage(AppLanguage.EN.code)

        assertEquals(listOf("Álgebra", "Trig", "Cálculo"), CalcDrawerTab.entries.map { it.label(pt) })
        assertEquals(listOf("Algebra", "Trig", "Calculus"), CalcDrawerTab.entries.map { it.label(en) })

        assertEquals(listOf("Funções", "Trig & Const"), GraphDrawerTab.entries.map { it.label(pt) })
        assertEquals(listOf("Functions", "Trig & Const"), GraphDrawerTab.entries.map { it.label(en) })

        assertNotEquals(pt.keypadBackspaceDesc, en.keypadBackspaceDesc)
        assertNotEquals(pt.keypadCursorLeftDesc, en.keypadCursorLeftDesc)
        assertNotEquals(pt.keypadCursorRightDesc, en.keypadCursorRightDesc)
        assertNotEquals(pt.keypadCursorUpDesc, en.keypadCursorUpDesc)
        assertNotEquals(pt.keypadCursorDownDesc, en.keypadCursorDownDesc)
        assertNotEquals(pt.keypadCollapseDrawerDesc, en.keypadCollapseDrawerDesc)
        assertNotEquals(pt.keypadExpandDrawerDesc, en.keypadExpandDrawerDesc)

        val allStrings = listOf(
            pt.keypadTabAlgebra, pt.keypadTabTrig, pt.keypadTabCalculus,
            pt.keypadTabFunctions, pt.keypadTabTrigConst,
            pt.keypadBackspaceDesc, pt.keypadCursorLeftDesc, pt.keypadCursorRightDesc,
            pt.keypadCursorUpDesc, pt.keypadCursorDownDesc,
            pt.keypadCollapseDrawerDesc, pt.keypadExpandDrawerDesc,
            en.keypadTabAlgebra, en.keypadTabTrig, en.keypadTabCalculus,
            en.keypadTabFunctions, en.keypadTabTrigConst,
            en.keypadBackspaceDesc, en.keypadCursorLeftDesc, en.keypadCursorRightDesc,
            en.keypadCursorUpDesc, en.keypadCursorDownDesc,
            en.keypadCollapseDrawerDesc, en.keypadExpandDrawerDesc
        )
        for (value in allStrings) {
            assertTrue("Keypad string must not be blank", value.isNotBlank())
            assertFalse(
                "Zero Arabic leakage allowed in keypad strings: $value",
                value.any { ch -> ch in '\u0600'..'\u06FF' }
            )
        }
    }

    @Test
    fun numericKeypadTypography_enforcesTnumAndScalesFrom085To130() {
        val typoSmall = buildCalculusTypography(0.85f)
        val typoDefault = buildCalculusTypography(1.00f)
        val typoLarge = buildCalculusTypography(1.30f)

        val digitSmall = keypadButtonTextStyle(KeyRole.DIGIT, typoSmall)
        val digitDefault = keypadButtonTextStyle(KeyRole.DIGIT, typoDefault)
        val digitLarge = keypadButtonTextStyle(KeyRole.DIGIT, typoLarge)

        assertEquals("tnum", digitSmall.fontFeatureSettings)
        assertEquals("tnum", digitDefault.fontFeatureSettings)
        assertEquals("tnum", digitLarge.fontFeatureSettings)

        assertTrue(digitSmall.fontSize.value < digitDefault.fontSize.value)
        assertTrue(digitDefault.fontSize.value < digitLarge.fontSize.value)
        assertEquals(digitDefault.fontSize.value * 0.85f, digitSmall.fontSize.value, 0.01f)
        assertEquals(digitDefault.fontSize.value * 1.30f, digitLarge.fontSize.value, 0.01f)

        // Drawer, tab, and variant chip styles also scale dynamically via MaterialTheme.typography
        assertTrue(
            drawerKeyTextStyle("d/dx", isEmphasized = true, typography = typoLarge).fontSize.value >
                drawerKeyTextStyle("d/dx", isEmphasized = true, typography = typoSmall).fontSize.value
        )
        assertTrue(
            layerTabTextStyle(selected = true, typography = typoLarge).fontSize.value >
                layerTabTextStyle(selected = true, typography = typoSmall).fontSize.value
        )
        assertTrue(
            variantChipTextStyle(typoLarge).fontSize.value >
                variantChipTextStyle(typoSmall).fontSize.value
        )
    }

    @Test
    fun microLabelsAndCursorHints_exposePrimaryVariantsAt065Alpha() {
        assertEquals(0.65f, MICRO_LABEL_ALPHA, 0.0001f)
        assertEquals("▲", CURSOR_UP_MICRO_HINT)
        assertEquals("▼", CURSOR_DOWN_MICRO_HINT)

        val algebraActions = buildCalculusDrawerRows(
            tab = CalcDrawerTab.ALGEBRA,
            invActive = false,
            hypActive = false,
            onToggleInv = {},
            onToggleHyp = {}
        ).flatten().filterIsInstance<DrawerKeySpec.Action>()

        assertEquals("y", algebraActions.first { it.label == "x" }.variants.first().label)
        assertEquals("x³", algebraActions.first { it.label == "xʸ" }.variants.first().label)
        assertEquals("∛", algebraActions.first { it.label == "√" }.variants.first().label)

        val calcActions = buildCalculusDrawerRows(
            tab = CalcDrawerTab.CALCULUS,
            invActive = false,
            hypActive = false,
            onToggleInv = {},
            onToggleHyp = {}
        ).flatten().filterIsInstance<DrawerKeySpec.Action>()

        assertEquals("d/dt", calcActions.first { it.label == "d/dx" }.variants.first().label)
        assertEquals("∫ₐᵇ", calcActions.first { it.label == "∫" }.variants.first().label)
    }

    @Test
    fun calculusDrawer_hasNoDuplicateDefiniteIntegral_andAllTokensAcceptedByExprBuffer() {
        val calcActions = buildCalculusDrawerRows(
            tab = CalcDrawerTab.CALCULUS,
            invActive = false,
            hypActive = false,
            onToggleInv = {},
            onToggleHyp = {}
        ).flatten().filterIsInstance<DrawerKeySpec.Action>()

        assertEquals(0, calcActions.count { it.label == "∫ₐᵇ" })
        val integralKey = calcActions.first { it.label == "∫" }
        assertTrue(integralKey.variants.any { it.label == "∫ₐᵇ" })

        val nthRootKey = calcActions.first { it.label == "ⁿ√" }
        assertEquals(listOf(MathKeyToken.Sqrt(withIndex = true)), nthRootKey.tokens)

        val allCalcRows = CalcDrawerTab.entries.flatMap { tab ->
            buildCalculusDrawerRows(
                tab = tab,
                invActive = false,
                hypActive = false,
                onToggleInv = {},
                onToggleHyp = {}
            )
        }
        val allGraphRows = GraphDrawerTab.entries.flatMap { tab ->
            buildGraphDrawerRows(tab)
        }

        val allActions = (allCalcRows + allGraphRows).flatten().filterIsInstance<DrawerKeySpec.Action>()
        for (action in allActions) {
            val buf = ExprBuffer()
            action.tokens.forEach(buf::insertToken)
            assertFalse("Action ${action.label} should modify ExprBuffer", buf.isEmpty())

            for (variant in action.variants) {
                assertTrue("Variant label for ${action.label} must not be blank", variant.label.isNotBlank())
                val vBuf = ExprBuffer()
                variant.tokens.forEach(vBuf::insertToken)
                assertFalse("Variant ${variant.label} of ${action.label} should modify ExprBuffer", vBuf.isEmpty())
            }
        }
    }

    @Test
    fun symbolicDrawerKeys_andVariants_defineValidLatexWithoutEscapedPrimes() {
        val controlLabels = setOf("(", ")", ",", "=", "Ans")
        val allCalcActions = CalcDrawerTab.entries.flatMap { tab ->
            buildCalculusDrawerRows(tab, invActive = false, hypActive = false, onToggleInv = {}, onToggleHyp = {})
        }.flatten().filterIsInstance<DrawerKeySpec.Action>()
        val allGraphActions = GraphDrawerTab.entries.flatMap { tab ->
            buildGraphDrawerRows(tab)
        }.flatten().filterIsInstance<DrawerKeySpec.Action>()

        for (action in allCalcActions + allGraphActions) {
            if (action.label !in controlLabels) {
                assertTrue(
                    "Symbolic key '${action.label}' must define LaTeX",
                    !action.latex.isNullOrBlank()
                )
                assertFalse(
                    "Key '${action.label}' LaTeX must not contain escaped prime: ${action.latex}",
                    action.latex!!.contains("\\'")
                )
            }
            for (variant in action.variants) {
                assertTrue(
                    "Variant '${variant.label}' of '${action.label}' must define LaTeX",
                    !variant.latex.isNullOrBlank()
                )
                assertFalse(
                    "Variant '${variant.label}' LaTeX must not contain escaped prime: ${variant.latex}",
                    variant.latex!!.contains("\\'")
                )
            }
        }

        assertEquals("\\sin^{-1}", trigFuncLatex("sin", inv = true, hyp = false))
        assertEquals("\\cosh", trigFuncLatex("cos", inv = false, hyp = true))
        assertEquals("\\tanh^{-1}", trigFuncLatex("tan", inv = true, hyp = true))
    }
}

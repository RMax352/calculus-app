package com.ahmed.calculus.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.BaselineShift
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
        val metrics = keypadLayoutMetricsFor(KeyShapeStyle.GEOMETRIC, isDrawerOpen = true)
        assertEquals(
            LAYER_TAB_BAR_CORNER_RADIUS - LAYER_TAB_PILL_INSET,
            LAYER_TAB_PILL_CORNER_RADIUS
        )
        assertTrue(
            "Segmented tab pill inset must leave room for the 1dp outer border",
            LAYER_TAB_PILL_INSET >= 2.dp
        )
        assertTrue(
            "Visual pill height must sit strictly inside the outer bar height",
            metrics.layerControlBarHeight - LAYER_TAB_PILL_INSET * 2 < metrics.layerControlBarHeight
        )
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

    @Test
    fun defaultAlgebraTab_usesNativeKeycapsForAllFrame1SymbolsAndMountsZeroLatexViews() {
        val algebraActions = buildCalculusDrawerRows(
            tab = CalcDrawerTab.ALGEBRA,
            invActive = false,
            hypActive = false,
            onToggleInv = {},
            onToggleHyp = {}
        ).flatten().filterIsInstance<DrawerKeySpec.Action>()

        val primaryLatexMounts = algebraActions.filter(::actionUsesLatexViewOnMount)
        val microHintLatexMounts = algebraActions.filter(::microHintUsesLatexViewOnMount)
        assertTrue(
            "Default ALGEBRA tab must mount zero primary LatexViews, found: ${primaryLatexMounts.map { it.label }}",
            primaryLatexMounts.isEmpty()
        )
        assertTrue(
            "Default ALGEBRA tab must mount zero micro-hint LatexViews, found: ${microHintLatexMounts.map { it.label }}",
            microHintLatexMounts.isEmpty()
        )

        val nativePrimaryLabels = algebraActions
            .filter { it.nativeKeycap != null }
            .map { it.label }
        assertEquals(
            listOf("x", "a/b", "x²", "xʸ", "√", "π", "e"),
            nativePrimaryLabels
        )
        for (action in algebraActions.filter { it.nativeKeycap != null }) {
            assertFalse(
                "Native ALGEBRA key '${action.label}' must retain latex metadata",
                action.latex.isNullOrBlank()
            )
        }

        val nativeMicroHintLabels = algebraActions
            .mapNotNull { it.variants.firstOrNull() }
            .filter { it.nativeKeycap != null }
            .map { it.label }
        assertEquals(listOf("y", "x³", "∛"), nativeMicroHintLabels)
        for (variant in algebraActions.mapNotNull { it.variants.firstOrNull() }.filter { it.nativeKeycap != null }) {
            assertFalse(
                "Native ALGEBRA micro-hint '${variant.label}' must retain latex metadata",
                variant.latex.isNullOrBlank()
            )
        }
    }

    @Test
    fun trigCalculusAndGraphTabs_continueUsingLatexViewForSymbolicKeycaps() {
        val nonAlgebraCalcActions = listOf(CalcDrawerTab.TRIG, CalcDrawerTab.CALCULUS).flatMap { tab ->
            buildCalculusDrawerRows(
                tab = tab,
                invActive = false,
                hypActive = false,
                onToggleInv = {},
                onToggleHyp = {}
            )
        }.flatten().filterIsInstance<DrawerKeySpec.Action>()

        val graphActions = GraphDrawerTab.entries.flatMap { tab ->
            buildGraphDrawerRows(tab)
        }.flatten().filterIsInstance<DrawerKeySpec.Action>()

        for (action in nonAlgebraCalcActions + graphActions) {
            if (action.latex != null) {
                assertTrue(
                    "Symbolic key '${action.label}' outside ALGEBRA should continue using LatexView",
                    actionUsesLatexViewOnMount(action)
                )
            }
            val firstVariant = action.variants.firstOrNull()
            if (firstVariant?.latex != null) {
                assertTrue(
                    "Symbolic micro-hint '${firstVariant.label}' outside ALGEBRA should continue using LatexView",
                    microHintUsesLatexViewOnMount(action)
                )
            }
        }
    }

    @Test
    fun nativeMathKeycapBuilders_styleItalicVariablesAndSuperscriptsAndScaleDynamically() {
        val xText = buildNativeMathKeycapText(NativeMathKeycap.X, 16f)!!
        assertEquals("x", xText.text)
        assertEquals(FontStyle.Italic, xText.spanStyles.first().item.fontStyle)

        val yText = buildNativeMathKeycapText(NativeMathKeycap.Y, 10f)!!
        assertEquals("y", yText.text)
        assertEquals(FontStyle.Italic, yText.spanStyles.first().item.fontStyle)

        val eText = buildNativeMathKeycapText(NativeMathKeycap.E, 16f)!!
        assertEquals("e", eText.text)
        assertEquals(FontStyle.Italic, eText.spanStyles.first().item.fontStyle)

        val piText = buildNativeMathKeycapText(NativeMathKeycap.PI, 15f)!!
        assertEquals("π", piText.text)
        assertEquals(FontStyle.Normal, piText.spanStyles.first().item.fontStyle)

        val xSq = buildNativeMathKeycapText(NativeMathKeycap.X_SQUARED, 15f)!!
        assertEquals("x2", xSq.text)
        assertEquals(BaselineShift.Superscript, xSq.spanStyles[1].item.baselineShift)
        assertEquals(FontStyle.Normal, xSq.spanStyles[1].item.fontStyle)

        val xToY = buildNativeMathKeycapText(NativeMathKeycap.X_TO_Y, 15f)!!
        assertEquals("xy", xToY.text)
        assertEquals(BaselineShift.Superscript, xToY.spanStyles[1].item.baselineShift)
        assertEquals(FontStyle.Italic, xToY.spanStyles[1].item.fontStyle)

        val xCubed = buildNativeMathKeycapText(NativeMathKeycap.X_CUBED, 10f)!!
        assertEquals("x3", xCubed.text)
        assertEquals(BaselineShift.Superscript, xCubed.spanStyles[1].item.baselineShift)

        // Stacked fraction and Canvas radicals do not use AnnotatedString text rendering
        assertEquals(null, buildNativeMathKeycapText(NativeMathKeycap.FRACTION_A_OVER_B, 12f))
        assertEquals(null, buildNativeMathKeycapText(NativeMathKeycap.SQRT_BOX, 14f))
        assertEquals(null, buildNativeMathKeycapText(NativeMathKeycap.CBRT_BOX, 10f))

        val scaleSmall = nativeMathKeycapScale(buildCalculusTypography(0.85f))
        val scaleDefault = nativeMathKeycapScale(buildCalculusTypography(1.00f))
        val scaleLarge = nativeMathKeycapScale(buildCalculusTypography(1.30f))
        assertEquals(0.85f, scaleSmall, 0.001f)
        assertEquals(1.00f, scaleDefault, 0.001f)
        assertEquals(1.20f, scaleLarge, 0.001f)
        assertTrue(scaleSmall < scaleDefault && scaleDefault < scaleLarge)
    }

    @Test
    fun drawerKeyAndMicroHintLatexTextSizeSp_coverAllBranches() {
        // drawerKeyLatexTextSizeSp branches
        assertEquals(12.5f, drawerKeyLatexTextSizeSp("\\frac{\\square}{\\square}"), 0.001f)
        assertEquals(12.5f, drawerKeyLatexTextSizeSp("\\int"), 0.001f)
        assertEquals(12.5f, drawerKeyLatexTextSizeSp("\\sum"), 0.001f)
        assertEquals(13.5f, drawerKeyLatexTextSizeSp("\\sqrt{\\square}"), 0.001f)
        assertEquals(12.5f, drawerKeyLatexTextSizeSp("\\sin^{-1}"), 0.001f)
        assertEquals(16f, drawerKeyLatexTextSizeSp("x"), 0.001f)
        assertEquals(16f, drawerKeyLatexTextSizeSp("ln"), 0.001f)
        assertEquals(14.5f, drawerKeyLatexTextSizeSp("\\sin"), 0.001f)
        assertEquals(14.5f, drawerKeyLatexTextSizeSp("x^{2}"), 0.001f)

        // microHintLatexTextSizeSp branches
        assertEquals(8.5f, microHintLatexTextSizeSp("\\frac{d}{dt}"), 0.001f)
        assertEquals(8.5f, microHintLatexTextSizeSp("\\int_{a}^{b}"), 0.001f)
        assertEquals(9.5f, microHintLatexTextSizeSp("\\sqrt[3]{\\square}"), 0.001f)
        assertEquals(10f, microHintLatexTextSizeSp("y"), 0.001f)
        assertEquals(10f, microHintLatexTextSizeSp("x^{3}"), 0.001f)
    }

    @Test
    fun layerControlBar_stacksOnCompactWidthsAndElevatedFontScale() {
        // 360dp phone always stacks at 1.0x and 1.3x font scale
        assertTrue(shouldUseStackedLayerControlBar(maxWidth = 360.dp, fontScale = 1.0f))
        assertTrue(shouldUseStackedLayerControlBar(maxWidth = 360.dp, fontScale = 1.3f))

        // Boundary at 380dp
        assertTrue(shouldUseStackedLayerControlBar(maxWidth = 380.dp, fontScale = 1.0f))
        assertFalse(shouldUseStackedLayerControlBar(maxWidth = 381.dp, fontScale = 1.0f))
        assertFalse(shouldUseStackedLayerControlBar(maxWidth = 412.dp, fontScale = 1.15f))

        // Elevated font scale (> 1.15f) stacks even on wider phones
        assertTrue(shouldUseStackedLayerControlBar(maxWidth = 412.dp, fontScale = 1.16f))
        assertTrue(shouldUseStackedLayerControlBar(maxWidth = 412.dp, fontScale = 1.3f))
    }

    @Test
    fun algebraAndGraphPowerShortcuts_emitAtomicPowerWithExponentTokens() {
        val algebraActions = buildCalculusDrawerRows(
            tab = CalcDrawerTab.ALGEBRA,
            invActive = false,
            hypActive = false,
            onToggleInv = {},
            onToggleHyp = {}
        ).flatten().filterIsInstance<DrawerKeySpec.Action>()

        val algebraSq = algebraActions.first { it.label == "x²" }
        assertEquals(listOf(MathKeyToken.PowerWithExponent("2")), algebraSq.tokens)

        val algebraPow = algebraActions.first { it.label == "xʸ" }
        val algebraCube = algebraPow.variants.first { it.label == "x³" }
        assertEquals(listOf(MathKeyToken.PowerWithExponent("3")), algebraCube.tokens)

        val graphActions = buildGraphDrawerRows(GraphDrawerTab.FUNCTIONS)
            .flatten()
            .filterIsInstance<DrawerKeySpec.Action>()
        val graphFrac = graphActions.first { it.label == "a/b" }
        assertEquals(listOf(MathKeyToken.Fraction), graphFrac.tokens)
        val graphLParen = graphActions.first { it.label == "(" }
        assertEquals(
            listOf(MathKeyToken.Paren(open = false)),
            graphLParen.variants.first { it.label == ")" }.tokens
        )
        val graphPow = graphActions.first { it.label == "xʸ" }
        assertEquals(
            listOf(MathKeyToken.PowerWithExponent("2")),
            graphPow.variants.first { it.label == "x²" }.tokens
        )
        assertEquals(
            listOf(MathKeyToken.PowerWithExponent("3")),
            graphPow.variants.first { it.label == "x³" }.tokens
        )

        val trigLog = buildCalculusDrawerRows(
            tab = CalcDrawerTab.TRIG,
            invActive = false,
            hypActive = false,
            onToggleInv = {},
            onToggleHyp = {}
        ).flatten().filterIsInstance<DrawerKeySpec.Action>().first { it.label == "log" }
        assertEquals(
            listOf(MathKeyToken.LogBase),
            trigLog.variants.first { it.label == "log_□" }.tokens
        )
        assertEquals(
            listOf(MathKeyToken.Function("log2")),
            trigLog.variants.first { it.label == "log₂" }.tokens
        )

        val graphLog = buildGraphDrawerRows(GraphDrawerTab.TRIG_CONST)
            .flatten()
            .filterIsInstance<DrawerKeySpec.Action>()
            .first { it.label == "log" }
        assertEquals(
            listOf(MathKeyToken.LogBase),
            graphLog.variants.first { it.label == "log_□" }.tokens
        )
        assertEquals(
            listOf(MathKeyToken.Function("log2")),
            graphLog.variants.first { it.label == "log₂" }.tokens
        )
    }
}

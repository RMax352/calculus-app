package com.ahmed.calculus.ui.screens.graph

import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.i18n.AppStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class GraphParamTest {

    @Test
    fun paramConfig_clampsValuesToCustomBounds() {
        val cfg = ParamConfig(value = 5.0, min = 1.0, max = 25.0, step = 0.0)
        assertEquals(1.0, cfg.clamp(-10.0), 1e-12)
        assertEquals(25.0, cfg.clamp(99.0), 1e-12)
        assertEquals(12.5, cfg.clamp(12.5), 1e-12)
        assertEquals(5.0, cfg.clamp(Double.NaN), 1e-12)
        assertEquals(5.0, cfg.clamp(Double.POSITIVE_INFINITY), 1e-12)
    }

    @Test
    fun paramConfig_snapsManualValuesToStepAndClamps() {
        val intStep = ParamConfig(value = 1.0, min = 1.0, max = 25.0, step = 1.0)
        assertEquals(9.0, intStep.snapAndClamp(9.4), 1e-12)
        assertEquals(10.0, intStep.snapAndClamp(9.6), 1e-12)
        assertEquals(1.0, intStep.snapAndClamp(-3.0), 1e-12)
        assertEquals(25.0, intStep.snapAndClamp(30.0), 1e-12)

        val halfStep = ParamConfig(value = 0.0, min = 0.0, max = 25.0, step = 0.5)
        assertEquals(12.5, halfStep.snapAndClamp(12.3), 1e-12)
        assertEquals(0.5, halfStep.snapAndClamp(0.4), 1e-12)
        assertEquals(0.0, halfStep.snapAndClamp(0.1), 1e-12)

        // Non-divisible step still respects upper bound
        val coarseStep = ParamConfig(value = 0.0, min = 0.0, max = 5.0, step = 3.0)
        assertEquals(5.0, coarseStep.snapAndClamp(4.9), 1e-12)

        // Continuous when step == 0.0
        val continuous = ParamConfig(value = 0.0, min = -2.0, max = 2.0, step = 0.0)
        assertEquals(1.2345, continuous.snapAndClamp(1.2345), 1e-12)
    }

    @Test
    fun paramConfig_parseAndValidateHandlesScalarsAndRejectsInvalidBounds() {
        val valid = ParamConfig.parseAndValidate(
            minText = "0",
            maxText = "25",
            stepText = "0.5",
            valueText = "9"
        )
        assertTrue(valid is ParamBoundsValidation.Valid)
        val cfg = (valid as ParamBoundsValidation.Valid).config
        assertEquals(0.0, cfg.min, 1e-12)
        assertEquals(25.0, cfg.max, 1e-12)
        assertEquals(0.5, cfg.step, 1e-12)
        assertEquals(9.0, cfg.value, 1e-12)

        // Supports symbolic scalar expressions via GraphExprHelper.parseBoundScalar
        val piValid = ParamConfig.parseAndValidate(
            minText = "-pi",
            maxText = "pi",
            stepText = "pi/2",
            valueText = "10"
        )
        assertTrue(piValid is ParamBoundsValidation.Valid)
        val piCfg = (piValid as ParamBoundsValidation.Valid).config
        assertEquals(-PI, piCfg.min, 1e-9)
        assertEquals(PI, piCfg.max, 1e-9)
        assertEquals(PI / 2.0, piCfg.step, 1e-9)
        // Out-of-range exact value is clamped safely into [min, max]
        assertEquals(PI, piCfg.value, 1e-9)

        // Blank step defaults to 0.0 (continuous)
        val blankStep = ParamConfig.parseAndValidate("1", "10", "", "3")
        assertTrue(blankStep is ParamBoundsValidation.Valid)
        assertEquals(0.0, (blankStep as ParamBoundsValidation.Valid).config.step, 1e-12)

        // min >= max is rejected
        val eqBounds = ParamConfig.parseAndValidate("5", "5", "0.5", "5")
        assertEquals(ParamBoundsValidation.Invalid(ParamBoundsError.MIN_GE_MAX), eqBounds)

        val invertedBounds = ParamConfig.parseAndValidate("10", "2", "1", "5")
        assertEquals(ParamBoundsValidation.Invalid(ParamBoundsError.MIN_GE_MAX), invertedBounds)

        // Negative step is rejected
        val negStep = ParamConfig.parseAndValidate("0", "10", "-0.5", "5")
        assertEquals(ParamBoundsValidation.Invalid(ParamBoundsError.NEGATIVE_STEP), negStep)

        // Non-numeric input is rejected
        val badNum = ParamConfig.parseAndValidate("abc", "10", "1", "5")
        assertEquals(ParamBoundsValidation.Invalid(ParamBoundsError.INVALID_NUMBER), badNum)
    }

    @Test
    fun paramConfig_bounceAnimationScalesVelocityAndReflectsAtCustomBounds() {
        val defaultCfg = ParamConfig(value = 0.0, min = -5.0, max = 5.0)
        val wideCfg = ParamConfig(value = 1.0, min = 1.0, max = 25.0) // span = 24.0 (2.4x default)

        val dt = 0.05
        val (defaultNext, defaultDir) = defaultCfg.stepBounce(direction = 1.0, dtSec = dt)
        val (wideNext, wideDir) = wideCfg.stepBounce(direction = 1.0, dtSec = dt)

        assertEquals(1.0, defaultDir, 1e-12)
        assertEquals(1.0, wideDir, 1e-12)
        // Default speed: 0.22 * 10.0 * 0.05 = 0.11
        assertEquals(0.11, defaultNext - defaultCfg.value, 1e-12)
        // Wide speed: 0.22 * 24.0 * 0.05 = 0.264
        assertEquals(0.264, wideNext - wideCfg.value, 1e-12)

        // Reflects at upper bound
        val nearMax = wideCfg.copy(value = 24.9)
        val (hitMaxVal, hitMaxDir) = nearMax.stepBounce(direction = 1.0, dtSec = 0.05)
        assertEquals(25.0, hitMaxVal, 1e-12)
        assertEquals(-1.0, hitMaxDir, 1e-12)

        // Reflects at lower bound
        val nearMin = wideCfg.copy(value = 1.05)
        val (hitMinVal, hitMinDir) = nearMin.stepBounce(direction = -1.0, dtSec = 0.05)
        assertEquals(1.0, hitMinVal, 1e-12)
        assertEquals(1.0, hitMinDir, 1e-12)
    }

    @Test
    fun quickParamTokens_allExtractAsActiveParametersAndExcludeReservedZ() {
        assertEquals(listOf("a", "b", "k", "c", "m"), GraphExprHelper.QUICK_PARAM_TOKENS)
        assertFalse(GraphExprHelper.QUICK_PARAM_TOKENS.contains("z"))

        for (token in GraphExprHelper.QUICK_PARAM_TOKENS) {
            val extracted = GraphExprHelper.extractParameters(listOf("$token*x + 1"))
            assertEquals("Expected $token to produce a slider", listOf(token), extracted)
        }

        // Combined expression with all quick tokens extracts every one
        val allExtracted = GraphExprHelper.extractParameters(listOf("a*x^4 + b*x^3 + k*x^2 + c*x + m"))
        assertEquals(GraphExprHelper.QUICK_PARAM_TOKENS, allExtracted)

        // Reserved variable z still does not produce a slider
        assertTrue(GraphExprHelper.extractParameters(listOf("z + x")).isEmpty())
    }

    @Test
    fun paramBoundsStrings_localizedInPtBrAndEnWithoutArabicLeakage() {
        val arabicRegex = Regex("[\\u0600-\\u06FF]")
        val pt = AppStrings.PtBr
        val en = AppStrings.En

        val ptLabels = listOf(
            pt.paramBounds, pt.paramMin, pt.paramMax, pt.paramStep, pt.paramValue,
            pt.apply, pt.paramBoundsErrorRange, pt.paramBoundsErrorStep, pt.paramBoundsErrorNumber,
            pt.graph3dInvalidDomainError
        )
        val enLabels = listOf(
            en.paramBounds, en.paramMin, en.paramMax, en.paramStep, en.paramValue,
            en.apply, en.paramBoundsErrorRange, en.paramBoundsErrorStep, en.paramBoundsErrorNumber,
            en.graph3dInvalidDomainError
        )

        assertEquals("Limites", pt.paramBounds)
        assertEquals("Mín", pt.paramMin)
        assertEquals("Máx", pt.paramMax)
        assertEquals("Passo", pt.paramStep)

        assertEquals("Bounds", en.paramBounds)
        assertEquals("Min", en.paramMin)
        assertEquals("Max", en.paramMax)
        assertEquals("Step", en.paramStep)

        for (label in ptLabels + enLabels) {
            assertTrue(label.isNotBlank())
            assertFalse("Unexpected Arabic text in: $label", arabicRegex.containsMatchIn(label))
        }
    }

    @Test
    fun portraitPanelMaxHeight_preservesMinimumCanvasHeightWhenKeypadVisible() {
        for (heightDp in listOf(480, 600, 720, 840)) {
            val available = heightDp.dp
            val maxPanel = computePortraitPanelMaxHeight(availableHeight = available, keypadVisible = true)
            val remainingCanvas = available - maxPanel
            assertTrue(
                "Expected >= 140.dp canvas height for $available, got $remainingCanvas",
                remainingCanvas >= 140.dp
            )
            assertTrue(
                "Expected panel max <= available height",
                maxPanel < available
            )
        }
    }

    @Test
    fun inlineNumericPadKeyMapping_editsParamBoundsWithoutSystemKeyboard() {
        var minText = "-5"
        for (raw in listOf("DEL", "DEL", "-", "π")) {
            val key = mapRawInlineNumericKey(raw)!!
            minText = applyInlineNumericKey(minText, key)
        }
        assertEquals("-π", minText)

        var maxText = "5"
        for (raw in listOf("DEL", "π")) {
            val key = mapRawInlineNumericKey(raw)!!
            maxText = applyInlineNumericKey(maxText, key)
        }
        assertEquals("π", maxText)

        var stepText = "0"
        for (raw in listOf(",", "5")) {
            val key = mapRawInlineNumericKey(raw)!!
            stepText = applyInlineNumericKey(stepText, key)
        }
        assertEquals("0.5", stepText)

        assertNull(mapRawInlineNumericKey("UNKNOWN"))

        val validation = ParamConfig.parseAndValidate(
            minText = minText,
            maxText = maxText,
            stepText = stepText,
            valueText = "0"
        )
        assertTrue(validation is ParamBoundsValidation.Valid)
        val cfg = (validation as ParamBoundsValidation.Valid).config
        assertEquals(-PI, cfg.min, 1e-9)
        assertEquals(PI, cfg.max, 1e-9)
        assertEquals(0.5, cfg.step, 1e-9)
        assertEquals(0.0, cfg.value, 1e-9)
    }
}

package com.ahmed.calculus.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.BuildConfig
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.rust.RustBridge
import com.ahmed.calculus.core.settings.AngleMode
import com.ahmed.calculus.core.settings.AppLanguage
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.DecimalSeparator
import com.ahmed.calculus.core.settings.KeyShapeStyle
import com.ahmed.calculus.core.settings.OutputNotation
import com.ahmed.calculus.core.settings.SeedPalette
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.settings.ThemeMode
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.ui.UiTestTags
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.theme.LocalCalculusColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    sympyBridge: SympyBridge,
    onBack: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    val strings = AppStrings.forLanguage(settings.language.code)
    val scope = rememberCoroutineScope()
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val previewPair by produceState(
        initialValue = "0.7071067812" to "12345.6789",
        settings.angleMode,
        settings.outputNotation,
        settings.precision,
        settings.decimalSeparator
    ) {
        value = withContext(Dispatchers.Default) {
            val trigArg = when (settings.angleMode) {
                AngleMode.DEG -> "sin(45)"
                AngleMode.RAD -> "sin(pi/4)"
                AngleMode.GRAD -> "sin(50)"
            }
            val r1 = RustBridge.evalScalar(
                expr = trigArg,
                angleMode = settings.angleMode,
                notation = settings.outputNotation,
                precision = settings.precision,
                decimalSeparator = settings.decimalSeparator
            )
            val r2 = RustBridge.evalScalar(
                expr = "12345.67890123",
                angleMode = settings.angleMode,
                notation = settings.outputNotation,
                precision = settings.precision,
                decimalSeparator = settings.decimalSeparator
            )
            val f1 = if (r1.ok) r1.formatted else "—"
            val f2 = if (r2.ok) r2.formatted else "—"
            f1 to f2
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag(UiTestTags.SCREEN_SETTINGS),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.navigateBack
                    )
                }
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag(UiTestTags.NAV_DRAWER_BUTTON)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = strings.openNavigationDrawer
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Appearance
            item {
                SettingsSectionHeader(title = strings.settingsAppearance)
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCard {
                    Text(
                        text = strings.settingsThemeMode,
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val modes = listOf(
                            ThemeMode.SYSTEM to strings.themeSystem,
                            ThemeMode.LIGHT to strings.themeLight,
                            ThemeMode.DARK_EMERALD to strings.themeDarkEmerald,
                            ThemeMode.TRUE_OLED to strings.themeTrueOled
                        )
                        for ((mode, label) in modes) {
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { scope.launch { settingsRepository.setThemeMode(mode) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    val canUseDynamicColor = settings.themeMode.supportsDynamicColor
                    val canSelectSeedPalette = settings.themeMode.supportsSeedPalette
                    val dynamicColorActive = settings.isDynamicColorActive(dynamicSupported)
                    val seedPaletteActive = settings.isSeedPaletteActive(dynamicSupported)

                    if (!canUseDynamicColor || !canSelectSeedPalette) {
                        Text(
                            text = strings.settingsDarkEmeraldPaletteNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (dynamicSupported) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (canUseDynamicColor) 1f else 0.45f)
                                .sizeIn(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .toggleable(
                                    value = settings.useDynamicColor,
                                    enabled = canUseDynamicColor,
                                    role = Role.Switch,
                                    onValueChange = { enabled ->
                                        scope.launch { settingsRepository.setUseDynamicColor(enabled) }
                                    }
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settingsDynamicColor,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = strings.settingsDynamicColorDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = settings.useDynamicColor,
                                enabled = canUseDynamicColor,
                                onCheckedChange = null
                            )
                        }
                    }

                    Text(
                        text = strings.settingsPalette,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.alpha(if (seedPaletteActive) 1f else 0.45f)
                    )
                    if (dynamicColorActive) {
                        Text(
                            text = strings.settingsDynamicColorPaletteNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (seedPaletteActive) 1f else 0.45f)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val palettes = listOf(
                            SeedPalette.EMERALD to strings.paletteEmerald,
                            SeedPalette.COBALT to strings.paletteCobalt,
                            SeedPalette.VIOLET to strings.paletteViolet,
                            SeedPalette.AMBER to strings.paletteAmber
                        )
                        for ((palette, label) in palettes) {
                            val selected = seedPaletteActive && settings.seedPalette == palette
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .selectable(
                                        selected = selected,
                                        enabled = canSelectSeedPalette,
                                        role = Role.RadioButton,
                                        onClick = {
                                            scope.launch {
                                                settingsRepository.setSeedPalette(palette)
                                                if (settings.useDynamicColor) {
                                                    settingsRepository.setUseDynamicColor(false)
                                                }
                                            }
                                        }
                                    )
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(palette.seedHex))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                LocalCalculusColors.current.subtleBorder
                                            },
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Text(
                        text = strings.settingsKeyShape,
                        style = MaterialTheme.typography.titleSmall
                    )
                    val keyShapes = listOf(
                        KeyShapeStyle.GEOMETRIC to strings.keyShapeGeometric,
                        KeyShapeStyle.ROUNDED to strings.keyShapeRounded,
                        KeyShapeStyle.COMPACT to strings.keyShapeCompact
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        keyShapes.forEachIndexed { idx, (style, label) ->
                            SegmentedButton(
                                selected = settings.keyShapeStyle == style,
                                onClick = { scope.launch { settingsRepository.setKeyShapeStyle(style) } },
                                shape = SegmentedButtonDefaults.itemShape(idx, keyShapes.size),
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.settingsFontScale,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${(settings.fontScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.fontScale,
                        onValueChange = { scale ->
                            scope.launch { settingsRepository.setFontScale(scale) }
                        },
                        valueRange = AppSettings.MIN_FONT_SCALE..AppSettings.MAX_FONT_SCALE,
                        steps = 8
                    )
                }
            }

            // 2. Calculation
            item {
                SettingsSectionHeader(title = strings.settingsCalculation)
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCard {
                    Text(
                        text = strings.settingsAngleUnit,
                        style = MaterialTheme.typography.titleSmall
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AngleMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = settings.angleMode == mode,
                                onClick = {
                                    scope.launch {
                                        settingsRepository.setAngleMode(mode)
                                        sympyBridge.setAngle(mode.wireValue)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(idx, AngleMode.entries.size),
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.settingsPrecision,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = settings.precision.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.precision.toFloat(),
                        onValueChange = { v ->
                            val next = v.roundToInt().coerceIn(
                                AppSettings.MIN_PRECISION,
                                AppSettings.MAX_PRECISION
                            )
                            if (next != settings.precision) {
                                scope.launch { settingsRepository.setPrecision(next) }
                            }
                        },
                        valueRange = AppSettings.MIN_PRECISION.toFloat()..AppSettings.MAX_PRECISION.toFloat(),
                        steps = AppSettings.MAX_PRECISION - AppSettings.MIN_PRECISION - 1
                    )

                    Text(
                        text = strings.settingsNotation,
                        style = MaterialTheme.typography.titleSmall
                    )
                    val notations = listOf(
                        OutputNotation.NORMAL to strings.notationNormal,
                        OutputNotation.SCIENTIFIC to strings.notationScientific,
                        OutputNotation.ENGINEERING to strings.notationEngineering
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        notations.forEachIndexed { idx, (notation, label) ->
                            SegmentedButton(
                                selected = settings.outputNotation == notation,
                                onClick = {
                                    scope.launch { settingsRepository.setOutputNotation(notation) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(idx, notations.size),
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    Text(
                        text = strings.settingsDecimalSep,
                        style = MaterialTheme.typography.titleSmall
                    )
                    val seps = listOf(
                        DecimalSeparator.DOT to strings.decimalDot,
                        DecimalSeparator.COMMA to strings.decimalComma
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        seps.forEachIndexed { idx, (sep, label) ->
                            SegmentedButton(
                                selected = settings.decimalSeparator == sep,
                                onClick = {
                                    scope.launch { settingsRepository.setDecimalSeparator(sep) }
                                },
                                shape = SegmentedButtonDefaults.itemShape(idx, seps.size),
                                label = { Text(label) }
                            )
                        }
                    }

                    // Live Calculation Preview Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = strings.settingsLivePreview,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val (trigSample, trigSampleTex) = when (settings.angleMode) {
                                AngleMode.DEG -> "sin(45°)" to "\\sin(45^{\\circ})"
                                AngleMode.RAD -> "sin(π/4)" to "\\sin\\left(\\frac{\\pi}{4}\\right)"
                                AngleMode.GRAD -> "sin(50 grad)" to "\\sin(50\\,\\mathrm{grad})"
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LatexView(
                                    tex = trigSampleTex,
                                    textSizeSp = 15f,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    displayMode = false,
                                    paddingPx = 1,
                                    fallbackText = trigSample,
                                    scaleWithMathFont = false
                                )
                                Text(
                                    text = previewPair.first,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "12345${settings.decimalSeparator.char}6789",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = previewPair.second,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // 3. Experience & Offline About
            item {
                SettingsSectionHeader(title = strings.settingsExperience)
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = settings.hapticsEnabled,
                                role = Role.Switch,
                                onValueChange = {
                                    scope.launch { settingsRepository.setHapticsEnabled(it) }
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.settingsHaptics,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Switch(
                            checked = settings.hapticsEnabled,
                            onCheckedChange = null
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = settings.keepScreenOn,
                                role = Role.Switch,
                                onValueChange = {
                                    scope.launch { settingsRepository.setKeepScreenOn(it) }
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.settingsKeepScreenOn,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Switch(
                            checked = settings.keepScreenOn,
                            onCheckedChange = null
                        )
                    }

                    Text(
                        text = strings.settingsLanguage,
                        style = MaterialTheme.typography.titleSmall
                    )
                    val langs = listOf(
                        AppLanguage.PT_BR to strings.langPtBr,
                        AppLanguage.EN to strings.langEn
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        langs.forEachIndexed { idx, (lang, label) ->
                            SegmentedButton(
                                selected = settings.language == lang,
                                onClick = { scope.launch { settingsRepository.setLanguage(lang) } },
                                shape = SegmentedButtonDefaults.itemShape(idx, langs.size),
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionHeader(title = strings.settingsAbout)
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${strings.appName} • v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.settingsAboutOffline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

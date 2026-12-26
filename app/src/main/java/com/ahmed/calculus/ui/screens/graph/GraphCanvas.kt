package com.ahmed.calculus.ui.screens.graph

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.ahmed.calculus.ui.theme.withTabularNumerals
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.rust.BodeData
import com.ahmed.calculus.core.rust.ControlResult
import com.ahmed.calculus.core.rust.Eval3dResult
import com.ahmed.calculus.core.rust.NyquistData
import com.ahmed.calculus.core.rust.PhaseData
import com.ahmed.calculus.core.rust.Point2D
import com.ahmed.calculus.core.rust.Trace2dResult
import com.ahmed.calculus.ui.theme.LocalCalculusDesignTokens
import com.ahmed.calculus.ui.theme.LocalUiStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private val CANVAS_TWO_D_MODES = setOf(
    GraphMode.TWO_D,
    GraphMode.IMPLICIT,
    GraphMode.POLAR,
    GraphMode.PARAM
)

internal fun buildGraphSummary(
    mode: GraphMode,
    controlSubMode: ControlSubMode,
    curves: List<GraphCurveEntry>,
    viewport: GraphViewport,
    isPortuguese: Boolean
): String {
    val modeLabel = when (mode) {
        GraphMode.TWO_D -> "2D"
        GraphMode.IMPLICIT -> if (isPortuguese) "Implícita" else "Implicit"
        GraphMode.POLAR -> "Polar"
        GraphMode.PARAM -> if (isPortuguese) "Paramétrica" else "Parametric"
        GraphMode.THREE_D -> "3D"
        GraphMode.BODE -> when (controlSubMode) {
            ControlSubMode.BODE -> "Bode"
            ControlSubMode.NYQUIST -> "Nyquist"
            ControlSubMode.PHASE -> if (isPortuguese) "Retrato de Fase" else "Phase Portrait"
        }
    }
    val visibleCount = curves.count { it.visible && it.exprRaw.isNotBlank() }
    return if (isPortuguese) {
        val curveWord = if (visibleCount == 1) "curva visível" else "curvas visíveis"
        "Gráfico $modeLabel, $visibleCount $curveWord, x de ${fmtCompact(viewport.xMin)} até ${fmtCompact(viewport.xMax)}, y de ${fmtCompact(viewport.yMin)} até ${fmtCompact(viewport.yMax)}"
    } else {
        val curveWord = if (visibleCount == 1) "visible curve" else "visible curves"
        "$modeLabel graph, $visibleCount $curveWord, x from ${fmtCompact(viewport.xMin)} to ${fmtCompact(viewport.xMax)}, y from ${fmtCompact(viewport.yMin)} to ${fmtCompact(viewport.yMax)}"
    }
}

@Composable
fun GraphCanvas(
    state: GraphUiState,
    renderState: State<GraphRenderState>,
    settledViewport: State<GraphViewport>,
    isPortuguese: Boolean,
    modifier: Modifier = Modifier,
    onCanvasSizeChanged: (widthPx: Int, heightPx: Int) -> Unit = { _, _ -> },
    onZoomAtWorld: (worldX: Double, worldY: Double, zoomFactor: Double) -> Unit,
    onPanWorld: (dxWorld: Double, dyWorld: Double) -> Unit,
    onOrbit3d: (dYaw: Float, dPitch: Float, zoomFactor: Float) -> Unit,
    onTraceWorldX: (worldX: Double) -> Unit = {},
    onTraceScreen: (screenX: Float, screenY: Float, canvasWidthPx: Float, canvasHeightPx: Float, hitRadiusPx: Float) -> Unit = { sx, _, w, _, _ ->
        onTraceWorldX(GraphHitTest.screenXToWorld(sx, w, renderState.value.viewport))
    },
    onTap2d: (screenX: Float, screenY: Float, canvasWidthPx: Float, canvasHeightPx: Float, hitRadiusPx: Float) -> Unit = { _, _, _, _, _ -> }
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentState by rememberUpdatedState(state)
    val currentOnCanvasSizeChanged by rememberUpdatedState(onCanvasSizeChanged)
    val currentOnZoomAtWorld by rememberUpdatedState(onZoomAtWorld)
    val currentOnPanWorld by rememberUpdatedState(onPanWorld)
    val currentOnOrbit3d by rememberUpdatedState(onOrbit3d)
    val currentOnTraceScreen by rememberUpdatedState(onTraceScreen)
    val currentOnTap2d by rememberUpdatedState(onTap2d)

    val tokens = LocalCalculusDesignTokens.current
    val strings = LocalUiStrings.current
    val bgColor = tokens.graphBackdropContainer
    val gridMajorColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
    val gridMinorColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.18f)
    val axisColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val errorColor = MaterialTheme.colorScheme.error

    val reusablePath = remember { Path() }
    val derivDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }
    val nyquistConjDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val mainCurveStroke = remember(density) {
        with(density) { Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round) }
    }
    val derivCurveStroke = remember(density, derivDashEffect) {
        with(density) {
            Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = derivDashEffect
            )
        }
    }
    val phaseTrajStroke = remember(density) {
        with(density) { Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round) }
    }
    val nyquistConjStroke = remember(density, nyquistConjDashEffect) {
        with(density) {
            Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = nyquistConjDashEffect
            )
        }
    }
    val polarRingStroke = remember { Stroke(width = 1.1f) }
    val inspectedRingStroke = remember(density) {
        with(density) { Stroke(width = 2.2.dp.toPx()) }
    }
    val bodeFrameStroke = remember { Stroke(width = 1.4f) }
    val bodeCurveStroke = remember(density) {
        with(density) { Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round) }
    }
    val colorById = remember(state.curves) { state.curves.associate { it.id to Color(it.colorArgb) } }
    val gridLabelStyle = remember(labelColor, tokens.graphAxisLabelStyle) {
        tokens.graphAxisLabelStyle.copy(color = labelColor)
    }
    val tickLabelCache = remember(textMeasurer, gridLabelStyle, density) { BoundedTickLabelCache(128) }
    val axis3dLabelStyle = remember(labelColor, tokens.graph3dAxisLabelStyle) {
        tokens.graph3dAxisLabelStyle.copy(color = labelColor)
    }
    val axis3dLabels = remember(textMeasurer, axis3dLabelStyle, density) {
        Graph3dAxisLabels(
            x = textMeasurer.measure("X", axis3dLabelStyle),
            y = textMeasurer.measure("Y", axis3dLabelStyle),
            z = textMeasurer.measure("Z", axis3dLabelStyle)
        )
    }
    val bodeStaticLabels = remember(textMeasurer, gridLabelStyle, density, isPortuguese) {
        BodeStaticLabels(
            magTitle = textMeasurer.measure("Mag (dB)", gridLabelStyle),
            phaseTitle = textMeasurer.measure(if (isPortuguese) "Fase (°)" else "Phase (°)", gridLabelStyle),
            decadeLabels = Array(BODE_MAX_DECADE - BODE_MIN_DECADE + 1) { idx ->
                textMeasurer.measure("10^${BODE_MIN_DECADE + idx}", gridLabelStyle)
            }
        )
    }
    val nyquistCriticalLabelStyle = remember(errorColor, tokens.graphAxisLabelStyle) {
        tokens.graphAxisLabelStyle.copy(color = errorColor)
    }
    val nyquistCriticalLabel = remember(textMeasurer, nyquistCriticalLabelStyle, density) {
        textMeasurer.measure("(-1,0)", nyquistCriticalLabelStyle)
    }

    val canvasSizeHolder = remember { object { var size = IntSize.Zero } }
    val canvasSizeState = remember { mutableStateOf(IntSize.Zero) }
    val inertiaJobHolder = remember { object { var job: Job? = null } }
    val buffers3d = remember { Graph3dScratchBuffers() }

    val settledVp = settledViewport.value
    val summaryEval3d by remember(renderState) { derivedStateOf { renderState.value.eval3dResult } }
    val summaryControl by remember(renderState) { derivedStateOf { renderState.value.controlResult } }
    val graphSummary = remember(
        state.mode,
        state.controlSubMode,
        state.curves,
        settledVp,
        summaryEval3d,
        state.domain3dXMin,
        state.domain3dXMax,
        state.domain3dYMin,
        state.domain3dYMax,
        summaryControl,
        state.bodeNum,
        state.bodeDen,
        state.phaseDx,
        state.phaseDy,
        strings,
        isPortuguese
    ) {
        buildGraphContentDescription(
            state = state,
            viewport = settledVp,
            eval3dResult = summaryEval3d,
            controlResult = summaryControl,
            strings = strings,
            isPortuguese = isPortuguese
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .semantics { contentDescription = graphSummary }
            .onSizeChanged { newSize ->
                val prev = canvasSizeHolder.size
                canvasSizeHolder.size = newSize
                canvasSizeState.value = newSize
                if (newSize.width > 0 && newSize.height > 0 && newSize != prev) {
                    currentOnCanvasSizeChanged(newSize.width, newSize.height)
                }
            }
            .pointerInput(state.mode, state.controlSubMode) {
                val tapSlopPx = 8.dp.toPx()
                val hitRadiusPx = 24.dp.toPx()

                awaitEachGesture {
                    inertiaJobHolder.job?.cancel()
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val downPosition = firstDown.position
                    var lastPosition = downPosition
                    val tracker = VelocityTracker()
                    var hadMultiTouch = false
                    var totalPanDistance = 0f

                    if (currentState.traceMode && currentState.mode in CANVAS_TWO_D_MODES) {
                        val w = canvasSizeHolder.size.width.coerceAtLeast(1).toFloat()
                        val h = canvasSizeHolder.size.height.coerceAtLeast(1).toFloat()
                        currentOnTraceScreen(firstDown.position.x, firstDown.position.y, w, h, hitRadiusPx)
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            val upChange = event.changes.firstOrNull { it.id == firstDown.id }
                                ?: event.changes.firstOrNull()
                            if (upChange != null) {
                                totalPanDistance += hypot(
                                    upChange.position.x - lastPosition.x,
                                    upChange.position.y - lastPosition.y
                                )
                                lastPosition = upChange.position
                            }
                            break
                        }

                        val w = canvasSizeHolder.size.width.coerceAtLeast(1).toFloat()
                        val h = canvasSizeHolder.size.height.coerceAtLeast(1).toFloat()

                        if (pressed.size >= 2) {
                            hadMultiTouch = true
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            when (currentState.mode) {
                                GraphMode.THREE_D -> {
                                    currentOnOrbit3d(pan.x * 0.008f, pan.y * 0.008f, zoom)
                                }
                                GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM -> {
                                    val vp = renderState.value.viewport
                                    if (abs(zoom - 1f) > 0.001f && centroid != Offset.Unspecified) {
                                        val wx = GraphHitTest.screenXToWorld(centroid.x, w, vp)
                                        val wy = GraphHitTest.screenYToWorld(centroid.y, h, vp)
                                        currentOnZoomAtWorld(wx, wy, zoom.toDouble())
                                    }
                                    if (pan != Offset.Zero) {
                                        val dxW = -pan.x.toDouble() / w * vp.width
                                        val dyW = pan.y.toDouble() / h * vp.height
                                        currentOnPanWorld(dxW, dyW)
                                    }
                                }
                                GraphMode.BODE -> {
                                    if (currentState.controlSubMode == ControlSubMode.PHASE) {
                                        val vp = renderState.value.viewport
                                        if (abs(zoom - 1f) > 0.001f && centroid != Offset.Unspecified) {
                                            val wx = GraphHitTest.screenXToWorld(centroid.x, w, vp)
                                            val wy = GraphHitTest.screenYToWorld(centroid.y, h, vp)
                                            currentOnZoomAtWorld(wx, wy, zoom.toDouble())
                                        }
                                        if (pan != Offset.Zero) {
                                            val dxW = -pan.x.toDouble() / w * vp.width
                                            val dyW = pan.y.toDouble() / h * vp.height
                                            currentOnPanWorld(dxW, dyW)
                                        }
                                    }
                                }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else {
                            val change = pressed.first()
                            val pan = event.calculatePan()
                            totalPanDistance += hypot(pan.x, pan.y)
                            lastPosition = change.position

                            if (currentState.traceMode && currentState.mode in CANVAS_TWO_D_MODES) {
                                currentOnTraceScreen(change.position.x, change.position.y, w, h, hitRadiusPx)
                                if (change.positionChanged()) change.consume()
                            } else {
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (pan != Offset.Zero) {
                                    when (currentState.mode) {
                                        GraphMode.THREE_D -> {
                                            currentOnOrbit3d(pan.x * 0.01f, pan.y * 0.01f, 1f)
                                        }
                                        GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM -> {
                                            val vp = renderState.value.viewport
                                            val dxW = -pan.x.toDouble() / w * vp.width
                                            val dyW = pan.y.toDouble() / h * vp.height
                                            currentOnPanWorld(dxW, dyW)
                                        }
                                        GraphMode.BODE -> {
                                            if (currentState.controlSubMode == ControlSubMode.PHASE) {
                                                val vp = renderState.value.viewport
                                                val dxW = -pan.x.toDouble() / w * vp.width
                                                val dyW = pan.y.toDouble() / h * vp.height
                                                currentOnPanWorld(dxW, dyW)
                                            }
                                        }
                                    }
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    }

                    val netDisplacement = hypot(
                        lastPosition.x - downPosition.x,
                        lastPosition.y - downPosition.y
                    )
                    val maxTravel = max(totalPanDistance, netDisplacement)
                    val isTap = !hadMultiTouch && maxTravel <= tapSlopPx

                    if (isTap && !currentState.traceMode && currentState.mode in CANVAS_TWO_D_MODES) {
                        val w = canvasSizeHolder.size.width.coerceAtLeast(1).toFloat()
                        val h = canvasSizeHolder.size.height.coerceAtLeast(1).toFloat()
                        currentOnTap2d(lastPosition.x, lastPosition.y, w, h, hitRadiusPx)
                    }

                    // Drag inertia decay on single-finger release
                    val supportsPanInertia = currentState.mode in CANVAS_TWO_D_MODES ||
                        (currentState.mode == GraphMode.BODE && currentState.controlSubMode == ControlSubMode.PHASE)

                    if (!isTap && !hadMultiTouch && !currentState.traceMode && supportsPanInertia && totalPanDistance > 6f) {
                        val vel = tracker.calculateVelocity()
                        val speed = hypot(vel.x, vel.y)
                        if (speed > 120f) {
                            inertiaJobHolder.job = scope.launch {
                                val anim = Animatable(Offset.Zero, Offset.VectorConverter)
                                var prev = Offset.Zero
                                anim.animateDecay(
                                    initialVelocity = Offset(vel.x, vel.y),
                                    animationSpec = exponentialDecay(frictionMultiplier = 2.4f)
                                ) {
                                    val delta = value - prev
                                    prev = value
                                    val w = canvasSizeHolder.size.width.coerceAtLeast(1).toFloat()
                                    val h = canvasSizeHolder.size.height.coerceAtLeast(1).toFloat()
                                    val vp = renderState.value.viewport
                                    val dxW = -delta.x.toDouble() / w * vp.width
                                    val dyW = delta.y.toDouble() / h * vp.height
                                    currentOnPanWorld(dxW, dyW)
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val render = renderState.value
            when (state.mode) {
                GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM -> {
                    draw2dScene(
                        state = state,
                        render = render,
                        colorById = colorById,
                        textMeasurer = textMeasurer,
                        tickLabelCache = tickLabelCache,
                        gridLabelStyle = gridLabelStyle,
                        reusablePath = reusablePath,
                        mainCurveStroke = mainCurveStroke,
                        derivCurveStroke = derivCurveStroke,
                        crosshairDash = crosshairDashEffect,
                        polarRingStroke = polarRingStroke,
                        inspectedRingStroke = inspectedRingStroke,
                        gridMajor = gridMajorColor,
                        gridMinor = gridMinorColor,
                        axisColor = axisColor,
                        labelColor = labelColor,
                        axisLabelStyle = tokens.graphAxisLabelStyle,
                        snapAccent = tertiaryColor,
                        fallbackCurveColor = tokens.graphCurveFallback,
                        traceDotColor = tokens.graphTraceDot
                    )
                }
                GraphMode.THREE_D -> {
                    draw3dScene(
                        render = render,
                        axisColor = axisColor,
                        axisLabels = axis3dLabels,
                        lowColor = tokens.graph3dLow,
                        midColor = tokens.graph3dMid,
                        highColor = tokens.graph3dHigh,
                        buffers = buffers3d
                    )
                }
                GraphMode.BODE -> {
                    when (state.controlSubMode) {
                        ControlSubMode.BODE -> drawBodeScene(
                            bode = render.controlResult?.bode,
                            textMeasurer = textMeasurer,
                            tickLabelCache = tickLabelCache,
                            gridLabelStyle = gridLabelStyle,
                            staticLabels = bodeStaticLabels,
                            reusablePath = reusablePath,
                            frameStroke = bodeFrameStroke,
                            curveStroke = bodeCurveStroke,
                            gridColor = gridMajorColor,
                            axisColor = axisColor,
                            labelColor = labelColor,
                            magColor = primaryColor,
                            phaseColor = secondaryColor
                        )
                        ControlSubMode.NYQUIST -> drawNyquistScene(
                            nyquist = render.controlResult?.nyquist,
                            textMeasurer = textMeasurer,
                            tickLabelCache = tickLabelCache,
                            gridLabelStyle = gridLabelStyle,
                            criticalLabel = nyquistCriticalLabel,
                            reusablePath = reusablePath,
                            mainCurveStroke = mainCurveStroke,
                            conjCurveStroke = nyquistConjStroke,
                            polarRingStroke = polarRingStroke,
                            gridColor = gridMajorColor,
                            axisColor = axisColor,
                            labelColor = labelColor,
                            axisLabelStyle = tokens.graphAxisLabelStyle,
                            curveColor = primaryColor,
                            criticalColor = errorColor
                        )
                        ControlSubMode.PHASE -> drawPhaseScene(
                            viewport = render.viewport,
                            phase = render.controlResult?.phase,
                            textMeasurer = textMeasurer,
                            tickLabelCache = tickLabelCache,
                            gridLabelStyle = gridLabelStyle,
                            reusablePath = reusablePath,
                            trajStroke = phaseTrajStroke,
                            polarRingStroke = polarRingStroke,
                            gridMajor = gridMajorColor,
                            gridMinor = gridMinorColor,
                            axisColor = axisColor,
                            labelColor = labelColor,
                            axisLabelStyle = tokens.graphAxisLabelStyle,
                            vectorColor = secondaryColor.copy(alpha = 0.6f),
                            trajColor = primaryColor
                        )
                    }
                }
            }
        }

        // Trace coordinate readout badge (isolated child composable)
        if (state.traceMode && state.mode in CANVAS_TWO_D_MODES) {
            GraphTraceBadge(
                mode = state.mode,
                curves = state.curves,
                renderState = renderState,
                isPortuguese = isPortuguese,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            )
        }

        // Unobtrusive 3D evaluation error status badge or Z-range color legend
        if (state.mode == GraphMode.THREE_D && state.eval3dError != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.graph3dErrorBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        } else if (state.mode == GraphMode.THREE_D) {
            Graph3dZLegend(
                renderState = renderState,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            )
        }

        // Anchored M3E callout card for direct-tap inspected point (layout-phase positioning)
        if (!state.traceMode && state.mode in CANVAS_TWO_D_MODES) {
            InspectedPointCallout(
                renderState = renderState,
                canvasSizeState = canvasSizeState,
                isPortuguese = isPortuguese,
                tertiaryColor = tertiaryColor
            )
        }
    }
}

@Composable
private fun Graph3dZLegend(
    renderState: State<GraphRenderState>,
    modifier: Modifier = Modifier
) {
    val eval3d by remember(renderState) { derivedStateOf { renderState.value.eval3dResult } }
    val res = eval3d ?: return
    if (!res.ok || !res.zMin.isFinite() || !res.zMax.isFinite()) return
    val tokens = LocalCalculusDesignTokens.current
    val zLo = min(res.zMin, res.zMax)
    val zHi = max(res.zMin, res.zMax)
    val isFlat = abs(zHi - zLo) < 1e-12
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, tokens.subtleBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isFlat) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(tokens.graph3dMid)
                )
                Text(
                    text = "z = ${fmtCompact(zLo)}",
                    style = tokens.graph3dAxisLabelStyle.copy(color = MaterialTheme.colorScheme.onSurface)
                )
            } else {
                Text(
                    text = "z",
                    style = tokens.graph3dAxisLabelStyle.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = fmtCompact(zLo),
                    style = tokens.graph3dAxisLabelStyle.copy(color = MaterialTheme.colorScheme.onSurface)
                )
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    tokens.graph3dLow,
                                    tokens.graph3dMid,
                                    tokens.graph3dHigh
                                )
                            )
                        )
                )
                Text(
                    text = fmtCompact(zHi),
                    style = tokens.graph3dAxisLabelStyle.copy(color = MaterialTheme.colorScheme.onSurface)
                )
            }
        }
    }
}

@Composable
private fun GraphTraceBadge(
    mode: GraphMode,
    curves: List<GraphCurveEntry>,
    renderState: State<GraphRenderState>,
    isPortuguese: Boolean,
    modifier: Modifier = Modifier
) {
    val tracePair by remember(renderState) {
        derivedStateOf { renderState.value.traceResult to renderState.value.traceCurveId }
    }
    val currentTrace = tracePair.first ?: return
    val curveId = tracePair.second ?: return
    if (!currentTrace.ok) return
    val tracedCurve = curves.firstOrNull { it.id == curveId && it.visible } ?: return
    Surface(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        tonalElevation = 3.dp
    ) {
        Text(
            text = formatTraceReadout(
                mode = mode,
                tracedCurve = tracedCurve,
                trace = currentTrace,
                isPortuguese = isPortuguese
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun InspectedPointCallout(
    renderState: State<GraphRenderState>,
    canvasSizeState: State<IntSize>,
    isPortuguese: Boolean,
    tertiaryColor: Color
) {
    val inspected by remember(renderState) { derivedStateOf { renderState.value.inspectedPoint } }
    val point = inspected ?: return
    if (!point.x.isFinite() || !point.y.isFinite()) return

    val density = LocalDensity.current
    var calloutSize by remember { mutableStateOf(IntSize.Zero) }
    val accentColor = if (point.kind == "intersection") {
        tertiaryColor
    } else {
        Color(point.colorArgb)
    }
    val kindLabel = GraphHitTest.formatKindLabel(point.kind, isPortuguese)
    val defaultEstW = with(density) { 156.dp.toPx() }
    val defaultEstH = with(density) { 52.dp.toPx() }
    val marginPx = with(density) { 12.dp.toPx() }
    val anchorGapPx = with(density) { 16.dp.toPx() }
    val fabZoneWidthPx = with(density) { 72.dp.toPx() }
    val fabZoneHeightPx = with(density) { 232.dp.toPx() }

    Surface(
        modifier = Modifier
            .offset {
                val cSize = canvasSizeState.value
                if (cSize.width <= 0 || cSize.height <= 0) {
                    return@offset IntOffset(-100_000, -100_000)
                }
                val canvasW = cSize.width.toFloat()
                val canvasH = cSize.height.toFloat()
                val vp = renderState.value.viewport
                val anchorX = GraphHitTest.worldToScreenX(point.x, canvasW, vp)
                val anchorY = GraphHitTest.worldToScreenY(point.y, canvasH, vp)
                if (anchorX !in 0f..canvasW || anchorY !in 0f..canvasH) {
                    return@offset IntOffset(-100_000, -100_000)
                }
                val estW = if (calloutSize.width > 0) calloutSize.width.toFloat() else defaultEstW
                val estH = if (calloutSize.height > 0) calloutSize.height.toFloat() else defaultEstH
                val pos = GraphHitTest.computeClampedCalloutPosition(
                    anchorX = anchorX,
                    anchorY = anchorY,
                    calloutWidthPx = estW,
                    calloutHeightPx = estH,
                    canvasWidthPx = canvasW,
                    canvasHeightPx = canvasH,
                    marginPx = marginPx,
                    anchorGapPx = anchorGapPx,
                    fabZoneWidthPx = fabZoneWidthPx,
                    fabZoneHeightPx = fabZoneHeightPx
                )
                IntOffset(pos.xPx.roundToInt(), pos.yPx.roundToInt())
            }
            .graphicsLayer {
                val cSize = canvasSizeState.value
                if (cSize.width <= 0 || cSize.height <= 0) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val canvasW = cSize.width.toFloat()
                val canvasH = cSize.height.toFloat()
                val vp = renderState.value.viewport
                val anchorX = GraphHitTest.worldToScreenX(point.x, canvasW, vp)
                val anchorY = GraphHitTest.worldToScreenY(point.y, canvasH, vp)
                alpha = if (anchorX in 0f..canvasW && anchorY in 0f..canvasH) 1f else 0f
            }
            .onSizeChanged { calloutSize = it },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (kindLabel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(accentColor, CircleShape)
                    )
                    Text(
                        text = kindLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
            }
            Text(
                text = "(${fmtCompact(point.x)}, ${fmtCompact(point.y)})",
                style = MaterialTheme.typography.bodySmall.withTabularNumerals(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun niceStep(span: Double, targetTicks: Int = 6): Double {
    if (!span.isFinite() || span <= 0.0) return 1.0
    val raw = span / targetTicks.coerceAtLeast(2)
    val exp = floor(log10(raw))
    val base = 10.0.pow(exp)
    val frac = raw / base
    val nice = when {
        frac <= 1.5 -> 1.0
        frac <= 3.5 -> 2.0
        frac <= 7.5 -> 5.0
        else -> 10.0
    }
    return nice * base
}

internal fun activeTraceCurve(state: GraphUiState, render: GraphRenderState): GraphCurveEntry? {
    val trace = render.traceResult ?: return null
    val curveId = render.traceCurveId ?: return null
    if (!state.traceMode || !trace.ok) return null
    return state.curves.firstOrNull { it.id == curveId && it.visible }
}

internal fun formatTraceReadout(
    mode: GraphMode,
    tracedCurve: GraphCurveEntry,
    trace: Trace2dResult,
    isPortuguese: Boolean
): String {
    val snapTag = GraphHitTest.formatKindLabel(trace.snapped?.kind, isPortuguese)
    val prefix = if (snapTag != null) "[$snapTag] " else ""
    val isImplicitCurve = mode == GraphMode.IMPLICIT ||
        GraphExprHelper.toCurveSpec(tracedCurve, mode)?.mode == "implicit"

    return when {
        mode == GraphMode.POLAR -> {
            val thetaPart = trace.param?.let { "θ=${fmtCompact(it)}  " }.orEmpty()
            val rPart = trace.r?.let { "r=${fmtCompact(it)}  " }.orEmpty()
            "${prefix}${thetaPart}${rPart}x=${fmtCompact(trace.x)}  y=${fmtCompact(trace.y)}"
        }
        mode == GraphMode.PARAM -> {
            val tPart = trace.param?.let { "t=${fmtCompact(it)}  " }.orEmpty()
            val dyPart = trace.dy?.let { "  dy/dx=${fmtCompact(it)}" }.orEmpty()
            "${prefix}${tPart}x=${fmtCompact(trace.x)}  y=${fmtCompact(trace.y)}$dyPart"
        }
        isImplicitCurve -> {
            val dyPart = trace.dy?.let { "  dy/dx=${fmtCompact(it)}" }.orEmpty()
            "${prefix}x=${fmtCompact(trace.x)}  y=${fmtCompact(trace.y)}$dyPart"
        }
        else -> {
            val dyPart = trace.dy?.let { "  f'=${fmtCompact(it)}" }.orEmpty()
            "${prefix}x=${fmtCompact(trace.x)}  y=${fmtCompact(trace.y)}$dyPart"
        }
    }
}

private fun fmtCompact(v: Double): String {
    if (!v.isFinite()) return "—"
    if (abs(v) < 1e-12) return "0"
    val av = abs(v)
    return when {
        av >= 1e5 || av < 1e-3 -> String.format(java.util.Locale.US, "%.2e", v)
        abs(v - v.toLong()) < 1e-9 && av < 1e6 -> v.toLong().toString()
        else -> String.format(java.util.Locale.US, "%.3f", v).trimEnd('0').trimEnd('.')
    }
}

private val POLAR_ANGLE_DEGREES = intArrayOf(30, 45, 60, 120, 135, 150)
private const val BODE_MIN_DECADE = -2
private const val BODE_MAX_DECADE = 3

private class Graph3dAxisLabels(
    val x: TextLayoutResult,
    val y: TextLayoutResult,
    val z: TextLayoutResult
)

private class BodeStaticLabels(
    val magTitle: TextLayoutResult,
    val phaseTitle: TextLayoutResult,
    val decadeLabels: Array<TextLayoutResult>
) {
    fun decadeOrNull(decade: Int): TextLayoutResult? {
        val idx = decade - BODE_MIN_DECADE
        return if (idx in decadeLabels.indices) decadeLabels[idx] else null
    }
}

internal fun buildGraphContentDescription(
    state: GraphUiState,
    strings: UiStrings,
    isPortuguese: Boolean = strings === AppStrings.PtBr,
    viewport: GraphViewport = GraphViewport.Default,
    eval3dResult: Eval3dResult? = null,
    controlResult: ControlResult? = null
): String {
    return when (state.mode) {
        GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM -> {
            val modeLabel = when (state.mode) {
                GraphMode.TWO_D -> strings.graphMode2d
                GraphMode.IMPLICIT -> strings.graphModeImplicit
                GraphMode.POLAR -> strings.graphModePolar
                GraphMode.PARAM -> if (isPortuguese) "Paramétrica" else "Parametric"
                else -> strings.graphMode2d
            }
            val visibleCount = state.curves.count { it.visible && it.exprRaw.isNotBlank() }
            strings.graphSummary2d(
                modeLabel,
                visibleCount,
                fmtCompact(viewport.xMin),
                fmtCompact(viewport.xMax),
                fmtCompact(viewport.yMin),
                fmtCompact(viewport.yMax)
            )
        }
        GraphMode.THREE_D -> {
            val xMin = state.domain3dXMin.trim().ifEmpty { "-3" }
            val xMax = state.domain3dXMax.trim().ifEmpty { "3" }
            val yMin = state.domain3dYMin.trim().ifEmpty { "-3" }
            val yMax = state.domain3dYMax.trim().ifEmpty { "3" }
            val res = eval3dResult
            val zSummary = when {
                res == null -> null
                !res.ok -> strings.graph3dErrorBadge
                res.zMin.isFinite() && res.zMax.isFinite() -> {
                    val zLo = min(res.zMin, res.zMax)
                    val zHi = max(res.zMin, res.zMax)
                    if (abs(zHi - zLo) < 1e-12) {
                        strings.graphSummary3dZConstant(fmtCompact(zLo))
                    } else {
                        strings.graphSummary3dZRange(fmtCompact(zLo), fmtCompact(zHi))
                    }
                }
                else -> null
            }
            strings.graphSummary3d(xMin, xMax, yMin, yMax, zSummary)
        }
        GraphMode.BODE -> {
            val ctrl = controlResult
            when (state.controlSubMode) {
                ControlSubMode.BODE -> {
                    val num = state.bodeNum.trim().ifEmpty { "1" }
                    val den = state.bodeDen.trim().ifEmpty { "1" }
                    val detail = when {
                        ctrl != null && !ctrl.ok -> strings.graphSummaryControlError
                        ctrl?.bode != null -> {
                            val freqArr = ctrl.bode.freqArr
                            val freqs = if (freqArr != null) {
                                freqArr.map { it.toDouble() }.filter { it.isFinite() && it > 0.0 }
                            } else {
                                ctrl.bode.freq.filter { it.isFinite() && it > 0.0 }
                            }
                            if (freqs.isNotEmpty()) {
                                strings.graphSummaryBodeFreqRange(
                                    fmtCompact(freqs.min()),
                                    fmtCompact(freqs.max())
                                )
                            } else {
                                null
                            }
                        }
                        else -> null
                    }
                    strings.graphSummaryBode(num, den, detail)
                }
                ControlSubMode.NYQUIST -> {
                    val num = state.bodeNum.trim().ifEmpty { "1" }
                    val den = state.bodeDen.trim().ifEmpty { "1" }
                    if (ctrl != null && !ctrl.ok) {
                        "${strings.graphSummaryNyquist(num, den, null)}, ${strings.graphSummaryControlError}"
                    } else {
                        val packedCount = ctrl?.nyquist?.pointsArr?.size?.div(2)
                        val pointCount = packedCount ?: ctrl?.nyquist?.points?.size
                        strings.graphSummaryNyquist(num, den, pointCount)
                    }
                }
                ControlSubMode.PHASE -> {
                    val dx = state.phaseDx.trim().ifEmpty { "0" }
                    val dy = state.phaseDy.trim().ifEmpty { "0" }
                    val base = strings.graphSummaryPhase(
                        dx,
                        dy,
                        fmtCompact(viewport.xMin),
                        fmtCompact(viewport.xMax),
                        fmtCompact(viewport.yMin),
                        fmtCompact(viewport.yMax)
                    )
                    if (ctrl != null && !ctrl.ok) "$base, ${strings.graphSummaryControlError}" else base
                }
            }
        }
    }
}

private data class TickLabelKey(val text: String, val colorValue: ULong)

private class BoundedTickLabelCache(private val maxEntries: Int = 128) {
    private val map = object : LinkedHashMap<TickLabelKey, TextLayoutResult>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TickLabelKey, TextLayoutResult>?): Boolean =
            size > maxEntries
    }

    fun getOrMeasure(
        text: String,
        labelColor: Color,
        style: TextStyle,
        textMeasurer: TextMeasurer
    ): TextLayoutResult {
        val key = TickLabelKey(text, labelColor.value)
        return map[key] ?: textMeasurer.measure(text, style).also { map[key] = it }
    }
}

internal fun computeGridSteps(
    vp: GraphViewport,
    canvasWidthPx: Float,
    canvasHeightPx: Float
): Pair<Double, Double> {
    if (canvasWidthPx > 0f && canvasHeightPx > 0f) {
        val pxPerUnitX = canvasWidthPx / vp.width
        val pxPerUnitY = canvasHeightPx / vp.height
        val maxScale = max(pxPerUnitX, pxPerUnitY)
        if (maxScale > 0.0 && abs(pxPerUnitX - pxPerUnitY) / maxScale < 0.01) {
            val commonStep = niceStep(min(vp.width, vp.height), 6)
            return commonStep to commonStep
        }
    }
    return niceStep(vp.width, 6) to niceStep(vp.height, 6)
}

internal fun fitNyquistViewport(
    maxCoord: Double,
    canvasWidthPx: Float,
    canvasHeightPx: Float
): GraphViewport {
    val xHalf = if (canvasWidthPx > canvasHeightPx && canvasHeightPx > 0f) {
        maxCoord * (canvasWidthPx / canvasHeightPx)
    } else {
        maxCoord
    }
    return GraphViewport(-xHalf, xHalf, -maxCoord, maxCoord).fitAspect(canvasWidthPx, canvasHeightPx)
}

private fun DrawScope.drawCartesianGrid(
    vp: GraphViewport,
    textMeasurer: TextMeasurer,
    tickLabelCache: BoundedTickLabelCache,
    labelStyle: TextStyle,
    polarRingStroke: Stroke,
    gridMajor: Color,
    gridMinor: Color,
    axisColor: Color,
    labelColor: Color,
    axisLabelStyle: TextStyle,
    polarRings: Boolean = false
) {
    val (xStep, yStep) = computeGridSteps(vp, size.width, size.height)
    val xMinor = xStep / 4.0
    val yMinor = yStep / 4.0

    val xMinStart = ceil(vp.xMin / xMinor) * xMinor
    var xv = xMinStart
    var guard = 0
    while (xv <= vp.xMax && guard++ < 120) {
        val sx = ((xv - vp.xMin) / vp.width * size.width).toFloat()
        drawLine(gridMinor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1f)
        xv += xMinor
    }

    val yMinStart = ceil(vp.yMin / yMinor) * yMinor
    var yv = yMinStart
    guard = 0
    while (yv <= vp.yMax && guard++ < 120) {
        val sy = ((vp.yMax - yv) / vp.height * size.height).toFloat()
        drawLine(gridMinor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1f)
        yv += yMinor
    }

    // Axes
    val yAxisX = ((0.0 - vp.xMin) / vp.width * size.width).toFloat()
    val xAxisY = ((vp.yMax - 0.0) / vp.height * size.height).toFloat()
    val clampedXAxisY = xAxisY.coerceIn(14f, size.height - 22f)
    val clampedYAxisX = yAxisX.coerceIn(8f, size.width - 42f)

    // Major X lines + labels
    xv = ceil(vp.xMin / xStep) * xStep
    guard = 0
    while (xv <= vp.xMax && guard++ < 40) {
        val sx = ((xv - vp.xMin) / vp.width * size.width).toFloat()
        drawLine(gridMajor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.4f)
        if (abs(xv) > xStep * 0.05) {
            val lbl = tickLabelCache.getOrMeasure(fmtCompact(xv), labelColor, labelStyle, textMeasurer)
            val lx = (sx - lbl.size.width / 2f).coerceIn(2f, size.width - lbl.size.width - 2f)
            val ly = (clampedXAxisY + 4f).coerceIn(2f, size.height - lbl.size.height - 2f)
            drawText(lbl, topLeft = Offset(lx, ly))
        }
        xv += xStep
    }

    // Major Y lines + labels
    yv = ceil(vp.yMin / yStep) * yStep
    guard = 0
    while (yv <= vp.yMax && guard++ < 40) {
        val sy = ((vp.yMax - yv) / vp.height * size.height).toFloat()
        drawLine(gridMajor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1.4f)
        if (abs(yv) > yStep * 0.05) {
            val lbl = tickLabelCache.getOrMeasure(fmtCompact(yv), labelColor, labelStyle, textMeasurer)
            val lx = (clampedYAxisX + 5f).coerceIn(2f, size.width - lbl.size.width - 2f)
            val ly = (sy - lbl.size.height / 2f).coerceIn(2f, size.height - lbl.size.height - 2f)
            drawText(lbl, topLeft = Offset(lx, ly))
        }
        yv += yStep
    }

    if (polarRings) {
        val origin = GraphHitTest.worldToScreen(0.0, 0.0, size, vp)
        val pxPerUnitX = (size.width / vp.width).toFloat()
        val pxPerUnitY = (size.height / vp.height).toFloat()
        val maxR = max(
            hypot(vp.xMin, vp.yMin),
            max(hypot(vp.xMax, vp.yMax), max(hypot(vp.xMin, vp.yMax), hypot(vp.xMax, vp.yMin)))
        )
        var r = xStep
        var rGuard = 0
        while (r <= maxR && rGuard++ < 15) {
            val rx = (r * pxPerUnitX).toFloat()
            val ry = (r * pxPerUnitY).toFloat()
            drawOval(
                color = gridMajor.copy(alpha = 0.35f),
                topLeft = Offset(origin.x - rx, origin.y - ry),
                size = androidx.compose.ui.geometry.Size(rx * 2f, ry * 2f),
                style = polarRingStroke
            )
            r += xStep
        }
        for (deg in POLAR_ANGLE_DEGREES) {
            val rad = deg * PI / 180.0
            val p1 = GraphHitTest.worldToScreen(-maxR * cos(rad), -maxR * sin(rad), size, vp)
            val p2 = GraphHitTest.worldToScreen(maxR * cos(rad), maxR * sin(rad), size, vp)
            drawLine(gridMinor, p1, p2, strokeWidth = 1f)
        }
    }

    if (yAxisX in 0f..size.width) {
        drawLine(axisColor, Offset(yAxisX, 0f), Offset(yAxisX, size.height), strokeWidth = 2.2f)
    }
    if (xAxisY in 0f..size.height) {
        drawLine(axisColor, Offset(0f, xAxisY), Offset(size.width, xAxisY), strokeWidth = 2.2f)
    }
}

private fun DrawScope.draw2dScene(
    state: GraphUiState,
    render: GraphRenderState,
    colorById: Map<String, Color>,
    textMeasurer: TextMeasurer,
    tickLabelCache: BoundedTickLabelCache,
    gridLabelStyle: TextStyle,
    reusablePath: Path,
    mainCurveStroke: Stroke,
    derivCurveStroke: Stroke,
    crosshairDash: PathEffect,
    polarRingStroke: Stroke,
    inspectedRingStroke: Stroke,
    gridMajor: Color,
    gridMinor: Color,
    axisColor: Color,
    labelColor: Color,
    axisLabelStyle: TextStyle,
    snapAccent: Color,
    fallbackCurveColor: Color,
    traceDotColor: Color
) {
    val vp = render.viewport
    drawCartesianGrid(
        vp = vp,
        textMeasurer = textMeasurer,
        tickLabelCache = tickLabelCache,
        labelStyle = gridLabelStyle,
        polarRingStroke = polarRingStroke,
        gridMajor = gridMajor,
        gridMinor = gridMinor,
        axisColor = axisColor,
        labelColor = labelColor,
        axisLabelStyle = axisLabelStyle,
        polarRings = state.mode == GraphMode.POLAR
    )

    val eval = render.eval2dResult ?: return

    for (curve in eval.curves) {
        val color = colorById[curve.id] ?: fallbackCurveColor

        // Integral shaded polygon
        val packedPoly = curve.packedIntegralPoly
        if (packedPoly != null && packedPoly.size >= 6) {
            reusablePath.rewind()
            val x0 = GraphHitTest.worldToScreenX(packedPoly[0].toDouble(), size.width, vp)
            val y0 = GraphHitTest.worldToScreenY(packedPoly[1].toDouble(), size.height, vp)
            reusablePath.moveTo(x0, y0)
            var i = 2
            while (i + 1 < packedPoly.size) {
                val sx = GraphHitTest.worldToScreenX(packedPoly[i].toDouble(), size.width, vp)
                val sy = GraphHitTest.worldToScreenY(packedPoly[i + 1].toDouble(), size.height, vp)
                reusablePath.lineTo(sx, sy)
                i += 2
            }
            reusablePath.close()
            drawPath(reusablePath, color = color.copy(alpha = 0.22f))
        } else {
            val poly = curve.integralPoly
            if (poly != null && poly.size >= 3) {
                reusablePath.rewind()
                val first = GraphHitTest.worldToScreen(poly.first().x, poly.first().y, size, vp)
                reusablePath.moveTo(first.x, first.y)
                for (i in 1 until poly.size) {
                    val pt = GraphHitTest.worldToScreen(poly[i].x, poly[i].y, size, vp)
                    reusablePath.lineTo(pt.x, pt.y)
                }
                reusablePath.close()
                drawPath(reusablePath, color = color.copy(alpha = 0.22f))
            }
        }

        // Derivative dashed segments
        if (curve.packedDerivSegments.isNotEmpty()) {
            val derivColor = color.copy(alpha = 0.65f)
            for (seg in curve.packedDerivSegments) {
                drawPackedPolyline(seg, vp, derivColor, reusablePath, derivCurveStroke)
            }
        } else if (curve.derivSegments.isNotEmpty()) {
            val derivColor = color.copy(alpha = 0.65f)
            for (seg in curve.derivSegments) {
                drawPolyline(seg, vp, derivColor, reusablePath, derivCurveStroke)
            }
        }

        // Main curve segments
        if (curve.packedSegments.isNotEmpty()) {
            for (seg in curve.packedSegments) {
                drawPackedPolyline(seg, vp, color, reusablePath, mainCurveStroke)
            }
        } else {
            for (seg in curve.segments) {
                drawPolyline(seg, vp, color, reusablePath, mainCurveStroke)
            }
        }

        // Critical points (roots & extrema)
        for (cp in curve.criticalPoints) {
            val p = GraphHitTest.worldToScreen(cp.x, cp.y, size, vp)
            if (p.x in -10f..(size.width + 10f) && p.y in -10f..(size.height + 10f)) {
                drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = p)
                drawCircle(color = color, radius = 3.dp.toPx(), center = p)
            }
        }
    }

    // Intersections
    for (inter in eval.intersections) {
        val p = GraphHitTest.worldToScreen(inter.x, inter.y, size, vp)
        if (p.x in -10f..(size.width + 10f) && p.y in -10f..(size.height + 10f)) {
            drawCircle(color = snapAccent, radius = 5.dp.toPx(), center = p)
            drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = p)
        }
    }

    // Active highlight ring for direct-tap inspected point
    val inspected = render.inspectedPoint
    if (!state.traceMode && inspected != null && inspected.x.isFinite() && inspected.y.isFinite()) {
        val p = GraphHitTest.worldToScreen(inspected.x, inspected.y, size, vp)
        if (p.x in -10f..(size.width + 10f) && p.y in -10f..(size.height + 10f)) {
            val ringColor = if (inspected.kind == "intersection") snapAccent else Color(inspected.colorArgb)
            drawCircle(color = ringColor.copy(alpha = 0.22f), radius = 14.dp.toPx(), center = p)
            drawCircle(
                color = ringColor,
                radius = 9.dp.toPx(),
                center = p,
                style = inspectedRingStroke
            )
            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = p)
            drawCircle(color = ringColor, radius = 3.5.dp.toPx(), center = p)
        }
    }

    // Trace crosshair
    val trace = render.traceResult
    val tracedCurve = activeTraceCurve(state, render)
    if (trace != null && tracedCurve != null && trace.x.isFinite() && trace.y.isFinite()) {
        val tp = GraphHitTest.worldToScreen(trace.x, trace.y, size, vp)
        drawLine(
            color = axisColor.copy(alpha = 0.55f),
            start = Offset(tp.x, 0f),
            end = Offset(tp.x, size.height),
            strokeWidth = 1.5f,
            pathEffect = crosshairDash
        )
        drawLine(
            color = axisColor.copy(alpha = 0.55f),
            start = Offset(0f, tp.y),
            end = Offset(size.width, tp.y),
            strokeWidth = 1.5f,
            pathEffect = crosshairDash
        )
        val dotColor = if (trace.snapped != null) snapAccent else traceDotColor
        drawCircle(color = dotColor.copy(alpha = 0.28f), radius = 14.dp.toPx(), center = tp)
        drawCircle(color = dotColor, radius = 6.dp.toPx(), center = tp)
        drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = tp)
    }
}

private fun DrawScope.drawPackedPolyline(
    coords: FloatArray,
    vp: GraphViewport,
    color: Color,
    path: Path,
    stroke: Stroke,
    invertY: Boolean = false
) {
    if (coords.size < 4) return
    path.rewind()
    var started = false
    var drawn = false
    var i = 0
    val w = size.width
    val h = size.height
    while (i + 1 < coords.size) {
        val x = coords[i]
        val y = if (invertY) -coords[i + 1] else coords[i + 1]
        i += 2
        if (!x.isFinite() || !y.isFinite()) {
            started = false
            continue
        }
        val sx = GraphHitTest.worldToScreenX(x.toDouble(), w, vp)
        val sy = GraphHitTest.worldToScreenY(y.toDouble(), h, vp)
        if (!started) {
            path.moveTo(sx, sy)
            started = true
        } else {
            path.lineTo(sx, sy)
            drawn = true
        }
    }
    if (drawn) {
        drawPath(
            path = path,
            color = color,
            style = stroke
        )
    }
}

private fun DrawScope.drawPolyline(
    pts: List<Point2D>,
    vp: GraphViewport,
    color: Color,
    path: Path,
    stroke: Stroke,
    negateY: Boolean = false
) {
    if (pts.size < 2) return
    path.rewind()
    var started = false
    for (pt in pts) {
        if (!pt.x.isFinite() || !pt.y.isFinite()) {
            started = false
            continue
        }
        val py = if (negateY) -pt.y else pt.y
        val sp = GraphHitTest.worldToScreen(pt.x, py, size, vp)
        if (!started) {
            path.moveTo(sp.x, sp.y)
            started = true
        } else {
            path.lineTo(sp.x, sp.y)
        }
    }
    if (started) {
        drawPath(
            path = path,
            color = color,
            style = stroke
        )
    }
}

internal class Graph3dScratchBuffers {
    var projX: FloatArray = FloatArray(0)
    var projY: FloatArray = FloatArray(0)
    var projDepth: FloatArray = FloatArray(0)
    var valid: BooleanArray = BooleanArray(0)

    var quadTopLeft: IntArray = IntArray(0)
    var quadDepth: FloatArray = FloatArray(0)
    var quadZNorm: FloatArray = FloatArray(0)
    var quadOrder: IntArray = IntArray(0)
    var quadCount: Int = 0

    var cachedBoundsResult: Eval3dResult? = null
    var cachedXMin: Double = -3.0
    var cachedXMax: Double = 3.0
    var cachedYMin: Double = -3.0
    var cachedYMax: Double = 3.0

    val quadPath: Path by lazy(LazyThreadSafetyMode.NONE) { Path() }
    val wireStroke: Stroke = Stroke(width = 1f)

    fun ensureCapacity(vertexCount: Int, maxQuadCount: Int) {
        if (projX.size < vertexCount) {
            projX = FloatArray(vertexCount)
            projY = FloatArray(vertexCount)
            projDepth = FloatArray(vertexCount)
            valid = BooleanArray(vertexCount)
        }
        if (quadTopLeft.size < maxQuadCount) {
            quadTopLeft = IntArray(maxQuadCount)
            quadDepth = FloatArray(maxQuadCount)
            quadZNorm = FloatArray(maxQuadCount)
            quadOrder = IntArray(maxQuadCount)
        }
    }
}

internal inline fun project3dPoint(
    px: Float,
    py: Float,
    pz: Float,
    cosY: Float,
    sinY: Float,
    cosP: Float,
    sinP: Float,
    cx: Float,
    cy: Float,
    scale: Float,
    onProjected: (sx: Float, sy: Float, depth: Float) -> Unit
): Boolean {
    val rx = px * cosY - py * sinY
    val ry = px * sinY + py * cosY
    val y2 = pz * cosP + ry * sinP
    val z2 = pz * sinP - ry * cosP
    val denom = 3.2f - z2 * 0.65f
    if (abs(denom) < 1e-6f) return false
    val persp = 3.2f / denom
    val sx = cx + rx * scale * persp
    val sy = cy - y2 * scale * persp
    if (!sx.isFinite() || !sy.isFinite() || !z2.isFinite()) return false
    onProjected(sx, sy, z2)
    return true
}

internal fun project3dGridIntoBuffers(
    res: Eval3dResult,
    cx: Float,
    cy: Float,
    scale: Float,
    yawRad: Float,
    pitchRad: Float,
    buffers: Graph3dScratchBuffers
): Int {
    val zGrid = res.zGrid
    val usePackedGrid = res.ok && zGrid != null && res.nx >= 2 && res.ny >= 2 && zGrid.size >= res.nx * res.ny
    if (!usePackedGrid && (!res.ok || res.points.size < 2 || res.points[0].size < 2)) {
        buffers.quadCount = 0
        return 0
    }

    val ny = if (usePackedGrid) res.ny else res.points.size
    val nx = if (usePackedGrid) res.nx else res.points[0].size
    val vertexCount = ny * nx
    val maxQuadCount = (ny - 1) * (nx - 1)
    buffers.ensureCapacity(vertexCount, maxQuadCount)

    val zSpan = (res.zMax - res.zMin).takeIf { it.isFinite() && it > 1e-9 } ?: 1.0
    val zMid = (0.5 * (res.zMax + res.zMin)).takeIf { it.isFinite() } ?: 0.0
    val zMinSafe = if (res.zMin.isFinite()) res.zMin else 0.0
    val invHalfZSpan = 1.0 / (0.5 * zSpan)
    val invZSpan = 1.0 / zSpan

    val cosY = cos(yawRad)
    val sinY = sin(yawRad)
    val cosP = cos(pitchRad)
    val sinP = sin(pitchRad)

    val projX = buffers.projX
    val projY = buffers.projY
    val projDepth = buffers.projDepth
    val valid = buffers.valid

    if (usePackedGrid) {
        val packedZ = zGrid!!
        val resolvedXMin = if (res.xMin.isFinite() && res.xMax.isFinite() && res.xMax > res.xMin) res.xMin else -3.0
        val resolvedXMax = if (res.xMin.isFinite() && res.xMax.isFinite() && res.xMax > res.xMin) res.xMax else 3.0
        val resolvedYMin = if (res.yMin.isFinite() && res.yMax.isFinite() && res.yMax > res.yMin) res.yMin else -3.0
        val resolvedYMax = if (res.yMin.isFinite() && res.yMax.isFinite() && res.yMax > res.yMin) res.yMax else 3.0
        val dx = (resolvedXMax - resolvedXMin) / (nx - 1)
        val dy = (resolvedYMax - resolvedYMin) / (ny - 1)

        for (j in 0 until ny) {
            val y = resolvedYMin + j * dy
            val py = GraphExprHelper.normalize3dAxis(y, resolvedYMin, resolvedYMax)
            val rowBase = j * nx
            for (i in 0 until nx) {
                val idx = rowBase + i
                val zf = packedZ[idx]
                if (!zf.isFinite()) {
                    valid[idx] = false
                    continue
                }
                val x = resolvedXMin + i * dx
                val px = GraphExprHelper.normalize3dAxis(x, resolvedXMin, resolvedXMax)
                val pz = (((zf.toDouble() - zMid) * invHalfZSpan).coerceIn(-1.4, 1.4)).toFloat()

                valid[idx] = project3dPoint(
                    px = px,
                    py = py,
                    pz = pz,
                    cosY = cosY,
                    sinY = sinY,
                    cosP = cosP,
                    sinP = sinP,
                    cx = cx,
                    cy = cy,
                    scale = scale
                ) { sx, sy, depth ->
                    projX[idx] = sx
                    projY[idx] = sy
                    projDepth[idx] = depth
                }
            }
        }

        val quadTopLeft = buffers.quadTopLeft
        val quadDepth = buffers.quadDepth
        val quadZNorm = buffers.quadZNorm
        val quadOrder = buffers.quadOrder

        var qCount = 0
        for (j in 0 until ny - 1) {
            val rowBase = j * nx
            for (i in 0 until nx - 1) {
                val tl = rowBase + i
                val tr = tl + 1
                val bl = tl + nx
                val br = bl + 1
                if (!valid[tl] || !valid[tr] || !valid[br] || !valid[bl]) continue

                val avgDepth = (projDepth[tl] + projDepth[tr] + projDepth[br] + projDepth[bl]) * 0.25f
                val avgZ = ((packedZ[tl].toDouble() + packedZ[tr].toDouble() + packedZ[br].toDouble() + packedZ[bl].toDouble()) * 0.25 - zMinSafe) * invZSpan

                quadTopLeft[qCount] = tl
                quadDepth[qCount] = avgDepth
                quadZNorm[qCount] = avgZ.toFloat().coerceIn(0f, 1f)
                quadOrder[qCount] = qCount
                qCount++
            }
        }

        buffers.quadCount = qCount
        sortQuadOrderByDepth(quadOrder, quadDepth, qCount)
        return qCount
    }

    if (buffers.cachedBoundsResult !== res) {
        var xMin = Double.POSITIVE_INFINITY
        var xMax = Double.NEGATIVE_INFINITY
        var yMin = Double.POSITIVE_INFINITY
        var yMax = Double.NEGATIVE_INFINITY
        for (j in 0 until ny) {
            val row = res.points[j]
            for (i in 0 until row.size) {
                val pt = row[i]
                if (pt.x.isFinite()) {
                    if (pt.x < xMin) xMin = pt.x
                    if (pt.x > xMax) xMax = pt.x
                }
                if (pt.y.isFinite()) {
                    if (pt.y < yMin) yMin = pt.y
                    if (pt.y > yMax) yMax = pt.y
                }
            }
        }
        buffers.cachedXMin = if (xMin.isFinite() && xMax.isFinite() && xMax > xMin) xMin else -3.0
        buffers.cachedXMax = if (xMin.isFinite() && xMax.isFinite() && xMax > xMin) xMax else 3.0
        buffers.cachedYMin = if (yMin.isFinite() && yMax.isFinite() && yMax > yMin) yMin else -3.0
        buffers.cachedYMax = if (yMin.isFinite() && yMax.isFinite() && yMax > yMin) yMax else 3.0
        buffers.cachedBoundsResult = res
    }
    val resolvedXMin = buffers.cachedXMin
    val resolvedXMax = buffers.cachedXMax
    val resolvedYMin = buffers.cachedYMin
    val resolvedYMax = buffers.cachedYMax

    // Single pass over ny * nx vertices
    for (j in 0 until ny) {
        val row = res.points[j]
        val rowSize = row.size
        val rowBase = j * nx
        for (i in 0 until nx) {
            val idx = rowBase + i
            if (i >= rowSize) {
                valid[idx] = false
                continue
            }
            val pt = row[i]
            if (!pt.x.isFinite() || !pt.y.isFinite() || !pt.z.isFinite()) {
                valid[idx] = false
                continue
            }
            val px = GraphExprHelper.normalize3dAxis(pt.x, resolvedXMin, resolvedXMax)
            val py = GraphExprHelper.normalize3dAxis(pt.y, resolvedYMin, resolvedYMax)
            val pz = (((pt.z - zMid) * invHalfZSpan).coerceIn(-1.4, 1.4)).toFloat()

            valid[idx] = project3dPoint(
                px = px,
                py = py,
                pz = pz,
                cosY = cosY,
                sinY = sinY,
                cosP = cosP,
                sinP = sinP,
                cx = cx,
                cy = cy,
                scale = scale
            ) { sx, sy, depth ->
                projX[idx] = sx
                projY[idx] = sy
                projDepth[idx] = depth
            }
        }
    }

    val quadTopLeft = buffers.quadTopLeft
    val quadDepth = buffers.quadDepth
    val quadZNorm = buffers.quadZNorm
    val quadOrder = buffers.quadOrder

    var qCount = 0
    for (j in 0 until ny - 1) {
        val row0 = res.points[j]
        val row1 = res.points[j + 1]
        val rowBase = j * nx
        for (i in 0 until nx - 1) {
            val tl = rowBase + i
            val tr = tl + 1
            val bl = tl + nx
            val br = bl + 1
            if (!valid[tl] || !valid[tr] || !valid[br] || !valid[bl]) continue

            val avgDepth = (projDepth[tl] + projDepth[tr] + projDepth[br] + projDepth[bl]) * 0.25f
            val avgZ = ((row0[i].z + row0[i + 1].z + row1[i + 1].z + row1[i].z) * 0.25 - zMinSafe) * invZSpan

            quadTopLeft[qCount] = tl
            quadDepth[qCount] = avgDepth
            quadZNorm[qCount] = avgZ.toFloat().coerceIn(0f, 1f)
            quadOrder[qCount] = qCount
            qCount++
        }
    }

    buffers.quadCount = qCount
    sortQuadOrderByDepth(quadOrder, quadDepth, qCount)
    return qCount
}

internal fun sortQuadOrderByDepth(
    quadOrder: IntArray,
    quadDepth: FloatArray,
    count: Int
) {
    if (count <= 1) return

    // In-place iterative max-heapsort with deterministic tie-breaking by quad index.
    fun isLess(a: Int, b: Int): Boolean {
        val da = quadDepth[a]
        val db = quadDepth[b]
        return da < db || (da == db && a < b)
    }

    fun siftDown(start: Int, endExclusive: Int) {
        var root = start
        while (true) {
            val left = root * 2 + 1
            if (left >= endExclusive) break
            var largest = root
            if (isLess(quadOrder[largest], quadOrder[left])) {
                largest = left
            }
            val right = left + 1
            if (right < endExclusive && isLess(quadOrder[largest], quadOrder[right])) {
                largest = right
            }
            if (largest == root) break
            val tmp = quadOrder[root]
            quadOrder[root] = quadOrder[largest]
            quadOrder[largest] = tmp
            root = largest
        }
    }

    for (i in (count ushr 1) - 1 downTo 0) {
        siftDown(i, count)
    }
    for (end in count - 1 downTo 1) {
        val tmp = quadOrder[0]
        quadOrder[0] = quadOrder[end]
        quadOrder[end] = tmp
        siftDown(0, end)
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val c = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * c,
        green = a.green + (b.green - a.green) * c,
        blue = a.blue + (b.blue - a.blue) * c,
        alpha = a.alpha + (b.alpha - a.alpha) * c
    )
}

private fun DrawScope.draw3dScene(
    render: GraphRenderState,
    axisColor: Color,
    axisLabels: Graph3dAxisLabels,
    lowColor: Color,
    midColor: Color,
    highColor: Color,
    buffers: Graph3dScratchBuffers
) {
    val res = render.eval3dResult
    val cx = size.width / 2f
    val cy = size.height / 2f
    val scale = min(size.width, size.height) * 0.34f * render.zoom3d

    val cosY = cos(render.yawRad)
    val sinY = sin(render.yawRad)
    val cosP = cos(render.pitchRad)
    val sinP = sin(render.pitchRad)

    fun projectAxis(nx: Float, ny: Float, nz: Float): Offset? {
        var out: Offset? = null
        project3dPoint(
            px = nx,
            py = ny,
            pz = nz,
            cosY = cosY,
            sinY = sinY,
            cosP = cosP,
            sinP = sinP,
            cx = cx,
            cy = cy,
            scale = scale
        ) { sx, sy, _ ->
            out = Offset(sx, sy)
        }
        return out
    }

    // Project 3D reference axes using the exact same Z-up camera math as surface vertices
    val origin = projectAxis(0f, 0f, 0f)
    val xInner = projectAxis(1.0f, 0f, 0f)
    val yInner = projectAxis(0f, 1.0f, 0f)
    val zInner = projectAxis(0f, 0f, 1.0f)
    val xEnd = projectAxis(1.25f, 0f, 0f)
    val yEnd = projectAxis(0f, 1.25f, 0f)
    val zEnd = projectAxis(0f, 0f, 1.25f)

    // Draw subtle background reference axis lines before the surface quads
    val bgAxisColor = axisColor.copy(alpha = 0.35f)
    if (origin != null) {
        if (xEnd != null) drawLine(bgAxisColor, origin, xEnd, strokeWidth = 1.6f)
        if (yEnd != null) drawLine(bgAxisColor, origin, yEnd, strokeWidth = 1.6f)
        if (zEnd != null) drawLine(bgAxisColor, origin, zEnd, strokeWidth = 1.6f)
    }

    val hasPackedGrid = res != null && res.ok && res.zGrid != null && res.nx >= 2 && res.ny >= 2 && res.zGrid.size >= res.nx * res.ny
    val hasLegacyPoints = res != null && res.ok && res.points.size >= 2 && res.points[0].size >= 2
    if (hasPackedGrid || hasLegacyPoints) {
        val nx = if (hasPackedGrid) res!!.nx else res!!.points[0].size
        val quadCount = project3dGridIntoBuffers(
            res = res,
            cx = cx,
            cy = cy,
            scale = scale,
            yawRad = render.yawRad,
            pitchRad = render.pitchRad,
            buffers = buffers
        )
        if (quadCount > 0) {
            val path = buffers.quadPath
            val wireStroke = buffers.wireStroke
            val wireColor = Color.Black.copy(alpha = 0.26f)
            val lowFill = lowColor.copy(alpha = 0.88f)
            val midFill = midColor.copy(alpha = 0.88f)
            val highFill = highColor.copy(alpha = 0.88f)
            val projX = buffers.projX
            val projY = buffers.projY
            val quadTopLeft = buffers.quadTopLeft
            val quadZNorm = buffers.quadZNorm
            val quadOrder = buffers.quadOrder

            for (k in 0 until quadCount) {
                val q = quadOrder[k]
                val tl = quadTopLeft[q]
                val tr = tl + 1
                val bl = tl + nx
                val br = bl + 1

                path.rewind()
                path.moveTo(projX[tl], projY[tl])
                path.lineTo(projX[tr], projY[tr])
                path.lineTo(projX[br], projY[br])
                path.lineTo(projX[bl], projY[bl])
                path.close()

                val zNorm = quadZNorm[q]
                val fill = if (zNorm < 0.5f) {
                    lerpColor(lowFill, midFill, zNorm * 2f)
                } else {
                    lerpColor(midFill, highFill, (zNorm - 0.5f) * 2f)
                }
                drawPath(path, color = fill)
                drawPath(path, color = wireColor, style = wireStroke)
            }
        }
    }

    // Draw foreground protruding axis tips and clamped labels after the surface quads
    val fgAxisColor = axisColor.copy(alpha = 0.80f)
    val marginPx = 6.dp.toPx()
    val labelNudgePx = 8.dp.toPx()

    fun drawAxisTipAndLabel(inner: Offset?, end: Offset?, measured: TextLayoutResult) {
        if (end == null) return
        if (inner != null) {
            drawLine(
                color = fgAxisColor,
                start = inner,
                end = end,
                strokeWidth = 2.2f,
                cap = StrokeCap.Round
            )
        }
        val dx = if (origin != null) end.x - origin.x else 0f
        val dy = if (origin != null) end.y - origin.y else 0f
        val len = hypot(dx, dy)
        val ux = if (len > 1e-3f) dx / len else 0f
        val uy = if (len > 1e-3f) dy / len else 0f
        val rawX = end.x + ux * labelNudgePx - measured.size.width * 0.5f
        val rawY = end.y + uy * labelNudgePx - measured.size.height * 0.5f
        val maxX = (size.width - measured.size.width - marginPx).coerceAtLeast(0f)
        val maxY = (size.height - measured.size.height - marginPx).coerceAtLeast(0f)
        val minX = marginPx.coerceAtMost(maxX)
        val minY = marginPx.coerceAtMost(maxY)
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(rawX.coerceIn(minX, maxX), rawY.coerceIn(minY, maxY))
        )
    }

    drawAxisTipAndLabel(xInner, xEnd, axisLabels.x)
    drawAxisTipAndLabel(yInner, yEnd, axisLabels.y)
    drawAxisTipAndLabel(zInner, zEnd, axisLabels.z)
}

private fun DrawScope.drawBodeScene(
    bode: BodeData?,
    textMeasurer: TextMeasurer,
    tickLabelCache: BoundedTickLabelCache,
    gridLabelStyle: TextStyle,
    staticLabels: BodeStaticLabels,
    reusablePath: Path,
    frameStroke: Stroke,
    curveStroke: Stroke,
    gridColor: Color,
    axisColor: Color,
    labelColor: Color,
    magColor: Color,
    phaseColor: Color
) {
    val padL = 52.dp.toPx()
    val padR = 16.dp.toPx()
    val padT = 18.dp.toPx()
    val padB = 26.dp.toPx()
    val gap = 22.dp.toPx()

    val plotW = (size.width - padL - padR).coerceAtLeast(40f)
    val totalH = (size.height - padT - padB - gap).coerceAtLeast(80f)
    val magTop = padT
    val magH = totalH * 0.5f
    val phTop = padT + magH + gap
    val phH = totalH * 0.5f

    // Log frequency bounds 10^-2 to 10^3
    val freqArr = bode?.freqArr
    val magArr = bode?.magDbArr
    val phaseArr = bode?.phaseDegArr
    val usePackedBode = freqArr != null && magArr != null && phaseArr != null

    val freqCount = if (usePackedBode) freqArr!!.size else bode?.freq?.size ?: 0
    val firstFreq = if (usePackedBode && freqArr!!.isNotEmpty()) freqArr[0].toDouble() else bode?.freq?.firstOrNull() ?: 0.0
    val lastFreq = if (usePackedBode && freqArr!!.isNotEmpty()) freqArr[freqArr.size - 1].toDouble() else bode?.freq?.lastOrNull() ?: 0.0
    val logMin = if (freqCount > 0 && firstFreq > 0.0) log10(firstFreq) else -2.0
    val logMax = if (freqCount > 0 && lastFreq > 0.0) log10(lastFreq) else 3.0
    val logSpan = (logMax - logMin).coerceAtLeast(1.0)

    // Magnitude range (packed array fast path or single finite-value pass without filtered list allocation)
    var rawMagMin = Double.POSITIVE_INFINITY
    var rawMagMax = Double.NEGATIVE_INFINITY
    if (usePackedBode) {
        for (v in magArr!!) {
            val d = v.toDouble()
            if (d.isFinite()) {
                if (d < rawMagMin) rawMagMin = d
                if (d > rawMagMax) rawMagMax = d
            }
        }
    } else {
        val magList = bode?.magDb
        if (magList != null) {
            for (i in magList.indices) {
                val v = magList[i]
                if (v.isFinite()) {
                    if (v < rawMagMin) rawMagMin = v
                    if (v > rawMagMax) rawMagMax = v
                }
            }
        }
    }
    val magMin = (if (rawMagMin.isFinite()) rawMagMin else -60.0).coerceAtMost(-20.0) - 5.0
    val magMax = (if (rawMagMax.isFinite()) rawMagMax else 20.0).coerceAtLeast(10.0) + 5.0
    val magSpan = (magMax - magMin).coerceAtLeast(10.0)

    // Phase range (packed array fast path or single finite-value pass without filtered list allocation)
    var rawPhMin = Double.POSITIVE_INFINITY
    var rawPhMax = Double.NEGATIVE_INFINITY
    if (usePackedBode) {
        for (v in phaseArr!!) {
            val d = v.toDouble()
            if (d.isFinite()) {
                if (d < rawPhMin) rawPhMin = d
                if (d > rawPhMax) rawPhMax = d
            }
        }
    } else {
        val phList = bode?.phaseDeg
        if (phList != null) {
            for (i in phList.indices) {
                val v = phList[i]
                if (v.isFinite()) {
                    if (v < rawPhMin) rawPhMin = v
                    if (v > rawPhMax) rawPhMax = v
                }
            }
        }
    }
    val phMin = (if (rawPhMin.isFinite()) rawPhMin else -180.0).coerceAtMost(-180.0) - 10.0
    val phMax = (if (rawPhMax.isFinite()) rawPhMax else 0.0).coerceAtLeast(0.0) + 10.0
    val phSpan = (phMax - phMin).coerceAtLeast(30.0)

    // Draw log decade vertical lines
    val decStart = ceil(logMin).toInt()
    val decEnd = floor(logMax).toInt()
    for (d in decStart..decEnd) {
        val sx = padL + ((d - logMin) / logSpan * plotW).toFloat()
        drawLine(gridColor, Offset(sx, magTop), Offset(sx, magTop + magH), 1.2f)
        drawLine(gridColor, Offset(sx, phTop), Offset(sx, phTop + phH), 1.2f)
        val lbl = staticLabels.decadeOrNull(d)
            ?: tickLabelCache.getOrMeasure("10^$d", labelColor, gridLabelStyle, textMeasurer)
        drawText(lbl, topLeft = Offset(sx - lbl.size.width / 2f, phTop + phH + 4f))
    }

    // Plot frames
    val frameColor = axisColor.copy(alpha = 0.45f)
    drawRect(frameColor, Offset(padL, magTop), androidx.compose.ui.geometry.Size(plotW, magH), style = frameStroke)
    drawRect(frameColor, Offset(padL, phTop), androidx.compose.ui.geometry.Size(plotW, phH), style = frameStroke)

    // 0 dB line
    val refLineColor = axisColor.copy(alpha = 0.4f)
    if (0.0 in magMin..magMax) {
        val y0 = magTop + ((magMax - 0.0) / magSpan * magH).toFloat()
        drawLine(refLineColor, Offset(padL, y0), Offset(padL + plotW, y0), 1.2f)
    }
    // -180 deg line
    if (-180.0 in phMin..phMax) {
        val y180 = phTop + ((phMax - (-180.0)) / phSpan * phH).toFloat()
        drawLine(refLineColor, Offset(padL, y180), Offset(padL + plotW, y180), 1.2f)
    }

    drawText(
        staticLabels.magTitle,
        topLeft = Offset(padL + 8.dp.toPx(), magTop + 4.dp.toPx())
    )
    drawText(
        tickLabelCache.getOrMeasure(fmtCompact(magMax), labelColor, gridLabelStyle, textMeasurer),
        topLeft = Offset(6f, magTop)
    )
    drawText(
        tickLabelCache.getOrMeasure(fmtCompact(magMin), labelColor, gridLabelStyle, textMeasurer),
        topLeft = Offset(6f, magTop + magH - 14.dp.toPx())
    )

    drawText(
        staticLabels.phaseTitle,
        topLeft = Offset(padL + 8.dp.toPx(), phTop + 4.dp.toPx())
    )
    drawText(
        tickLabelCache.getOrMeasure(fmtCompact(phMax), labelColor, gridLabelStyle, textMeasurer),
        topLeft = Offset(6f, phTop)
    )
    drawText(
        tickLabelCache.getOrMeasure(fmtCompact(phMin), labelColor, gridLabelStyle, textMeasurer),
        topLeft = Offset(6f, phTop + phH - 14.dp.toPx())
    )

    if (bode == null || freqCount < 2) return

    // Magnitude curve (reusing shared Path and Stroke)
    reusablePath.rewind()
    var magStarted = false
    for (i in 0 until freqCount) {
        val w = if (usePackedBode) freqArr!![i].toDouble() else bode.freq[i]
        val m = if (usePackedBode) {
            if (i < magArr!!.size) magArr[i].toDouble() else continue
        } else {
            bode.magDb.getOrNull(i) ?: continue
        }
        if (w <= 0.0 || !m.isFinite()) {
            magStarted = false
            continue
        }
        val sx = padL + ((log10(w) - logMin) / logSpan * plotW).toFloat()
        val sy = magTop + ((magMax - m) / magSpan * magH).toFloat()
        if (!magStarted) {
            reusablePath.moveTo(sx, sy)
            magStarted = true
        } else {
            reusablePath.lineTo(sx, sy)
        }
    }
    if (magStarted) {
        drawPath(reusablePath, color = magColor, style = curveStroke)
    }

    // Phase curve (reusing shared Path and Stroke)
    reusablePath.rewind()
    var phStarted = false
    for (i in 0 until freqCount) {
        val w = if (usePackedBode) freqArr!![i].toDouble() else bode.freq[i]
        val p = if (usePackedBode) {
            if (i < phaseArr!!.size) phaseArr[i].toDouble() else continue
        } else {
            bode.phaseDeg.getOrNull(i) ?: continue
        }
        if (w <= 0.0 || !p.isFinite()) {
            phStarted = false
            continue
        }
        val sx = padL + ((log10(w) - logMin) / logSpan * plotW).toFloat()
        val sy = phTop + ((phMax - p) / phSpan * phH).toFloat()
        if (!phStarted) {
            reusablePath.moveTo(sx, sy)
            phStarted = true
        } else {
            reusablePath.lineTo(sx, sy)
        }
    }
    if (phStarted) {
        drawPath(reusablePath, color = phaseColor, style = curveStroke)
    }
}

private fun DrawScope.drawNyquistScene(
    nyquist: NyquistData?,
    textMeasurer: TextMeasurer,
    tickLabelCache: BoundedTickLabelCache,
    gridLabelStyle: TextStyle,
    criticalLabel: TextLayoutResult,
    reusablePath: Path,
    mainCurveStroke: Stroke,
    conjCurveStroke: Stroke,
    polarRingStroke: Stroke,
    gridColor: Color,
    axisColor: Color,
    labelColor: Color,
    axisLabelStyle: TextStyle,
    curveColor: Color,
    criticalColor: Color
) {
    val packedPts = nyquist?.pointsArr
    val rawPts = nyquist?.points.orEmpty()
    var finiteCount = 0
    val maxCoord = if (packedPts != null) {
        var acc = 1.5
        var i = 0
        while (i + 1 < packedPts.size) {
            val rx = packedPts[i].toDouble()
            val iy = packedPts[i + 1].toDouble()
            i += 2
            if (rx.isFinite() && iy.isFinite()) {
                acc = max(acc, max(abs(rx), abs(iy)))
            }
        }
        acc.coerceIn(1.5, 50.0) * 1.15
    } else {
        var maxCoordRaw = 1.5
        for (i in rawPts.indices) {
            val pt = rawPts[i]
            if (pt.x.isFinite() && pt.y.isFinite()) {
                finiteCount++
                val m = max(abs(pt.x), abs(pt.y))
                if (m > maxCoordRaw) maxCoordRaw = m
            }
        }
        maxCoordRaw.coerceIn(1.5, 50.0) * 1.15
    }
    val vp = fitNyquistViewport(maxCoord, size.width, size.height)
    drawCartesianGrid(
        vp = vp,
        textMeasurer = textMeasurer,
        tickLabelCache = tickLabelCache,
        labelStyle = gridLabelStyle,
        polarRingStroke = polarRingStroke,
        gridMajor = gridColor,
        gridMinor = gridColor.copy(alpha = 0.35f),
        axisColor = axisColor,
        labelColor = labelColor,
        axisLabelStyle = axisLabelStyle
    )

    // (-1, 0) Nyquist critical point
    val crit = GraphHitTest.worldToScreen(-1.0, 0.0, size, vp)
    val d = 6.dp.toPx()
    drawLine(criticalColor, Offset(crit.x - d, crit.y - d), Offset(crit.x + d, crit.y + d), strokeWidth = 2.5f)
    drawLine(criticalColor, Offset(crit.x - d, crit.y + d), Offset(crit.x + d, crit.y - d), strokeWidth = 2.5f)
    drawText(criticalLabel, topLeft = Offset(crit.x + 6f, crit.y + 4f))

    if (packedPts != null) {
        if (packedPts.size >= 4) {
            drawPackedPolyline(packedPts, vp, curveColor, reusablePath, mainCurveStroke)
            // Mirror conjugate branch in lighter tint without allocating Point2D objects
            drawPackedPolyline(
                packedPts,
                vp,
                curveColor.copy(alpha = 0.42f),
                reusablePath,
                conjCurveStroke,
                invertY = true
            )
        }
    } else if (finiteCount >= 2) {
        drawPolyline(rawPts, vp, curveColor, reusablePath, mainCurveStroke)
        // Mirror conjugate branch in lighter tint without allocating a mapped point list
        drawPolyline(
            rawPts,
            vp,
            curveColor.copy(alpha = 0.42f),
            reusablePath,
            conjCurveStroke,
            negateY = true
        )
    }
}

private fun DrawScope.drawPhaseScene(
    viewport: GraphViewport,
    phase: PhaseData?,
    textMeasurer: TextMeasurer,
    tickLabelCache: BoundedTickLabelCache,
    gridLabelStyle: TextStyle,
    reusablePath: Path,
    trajStroke: Stroke,
    polarRingStroke: Stroke,
    gridMajor: Color,
    gridMinor: Color,
    axisColor: Color,
    labelColor: Color,
    axisLabelStyle: TextStyle,
    vectorColor: Color,
    trajColor: Color
) {
    drawCartesianGrid(
        vp = viewport,
        textMeasurer = textMeasurer,
        tickLabelCache = tickLabelCache,
        labelStyle = gridLabelStyle,
        polarRingStroke = polarRingStroke,
        gridMajor = gridMajor,
        gridMinor = gridMinor,
        axisColor = axisColor,
        labelColor = labelColor,
        axisLabelStyle = axisLabelStyle
    )
    if (phase == null) return

    // Vector field arrows
    val arrowLen = min(size.width, size.height) / 28f
    val vecArr = phase.vectorsArr
    if (vecArr != null) {
        var i = 0
        while (i + 3 < vecArr.size) {
            val vx = vecArr[i + 2].toDouble()
            val vy = vecArr[i + 3].toDouble()
            val mag = hypot(vx, vy)
            if (mag.isFinite() && mag >= 1e-12) {
                val ux = (vx / mag).toFloat()
                val uy = (-vy / mag).toFloat() // y-inverted on screen
                val p0 = GraphHitTest.worldToScreen(vecArr[i].toDouble(), vecArr[i + 1].toDouble(), size, viewport)
                val p1 = Offset(p0.x + ux * arrowLen, p0.y + uy * arrowLen)
                drawLine(vectorColor, p0, p1, strokeWidth = 1.6f)
                val ang = atan2(uy, ux)
                val head = arrowLen * 0.34f
                val left = Offset(p1.x - head * cos(ang - 0.5f), p1.y - head * sin(ang - 0.5f))
                val right = Offset(p1.x - head * cos(ang + 0.5f), p1.y - head * sin(ang + 0.5f))
                drawLine(vectorColor, p1, left, strokeWidth = 1.6f)
                drawLine(vectorColor, p1, right, strokeWidth = 1.6f)
            }
            i += 4
        }
    } else {
        for (v in phase.vectors) {
            val mag = hypot(v.vx, v.vy)
            if (!mag.isFinite() || mag < 1e-12) continue
            val ux = (v.vx / mag).toFloat()
            val uy = (-v.vy / mag).toFloat() // y-inverted on screen
            val p0 = GraphHitTest.worldToScreen(v.x, v.y, size, viewport)
            val p1 = Offset(p0.x + ux * arrowLen, p0.y + uy * arrowLen)
            drawLine(vectorColor, p0, p1, strokeWidth = 1.6f)
            val ang = atan2(uy, ux)
            val head = arrowLen * 0.34f
            val left = Offset(p1.x - head * cos(ang - 0.5f), p1.y - head * sin(ang - 0.5f))
            val right = Offset(p1.x - head * cos(ang + 0.5f), p1.y - head * sin(ang + 0.5f))
            drawLine(vectorColor, p1, left, strokeWidth = 1.6f)
            drawLine(vectorColor, p1, right, strokeWidth = 1.6f)
        }
    }

    // RK4 trajectories
    if (phase.packedTrajectories.isNotEmpty()) {
        for (traj in phase.packedTrajectories) {
            drawPackedPolyline(traj, viewport, trajColor, reusablePath, trajStroke)
        }
    } else {
        for (traj in phase.trajectories) {
            drawPolyline(traj, viewport, trajColor, reusablePath, trajStroke)
        }
    }
}

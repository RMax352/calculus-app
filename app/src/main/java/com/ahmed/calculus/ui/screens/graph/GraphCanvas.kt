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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.calculus.core.rust.BodeData
import com.ahmed.calculus.core.rust.Eval3dResult
import com.ahmed.calculus.core.rust.NyquistData
import com.ahmed.calculus.core.rust.PhaseData
import com.ahmed.calculus.core.rust.Point2D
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

@Composable
fun GraphCanvas(
    state: GraphUiState,
    isPortuguese: Boolean,
    modifier: Modifier = Modifier,
    onCanvasSizeChanged: (widthPx: Int, heightPx: Int) -> Unit = { _, _ -> },
    onZoomAtWorld: (worldX: Double, worldY: Double, zoomFactor: Double) -> Unit,
    onPanWorld: (dxWorld: Double, dyWorld: Double) -> Unit,
    onOrbit3d: (dYaw: Float, dPitch: Float, zoomFactor: Float) -> Unit,
    onTraceWorldX: (worldX: Double) -> Unit = {},
    onTraceScreen: (screenX: Float, screenY: Float, canvasWidthPx: Float, canvasHeightPx: Float, hitRadiusPx: Float) -> Unit = { sx, _, w, _, _ ->
        onTraceWorldX(GraphHitTest.screenXToWorld(sx, w, state.viewport))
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
    val colorById = remember(state.curves) { state.curves.associate { it.id to Color(it.colorArgb) } }
    val gridLabelStyle = remember(labelColor, tokens.graphAxisLabelStyle) {
        tokens.graphAxisLabelStyle.copy(color = labelColor)
    }
    val tickLabelCache = remember(textMeasurer) { BoundedTickLabelCache(128) }

    val canvasSizeHolder = remember { object { var size = IntSize.Zero } }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var calloutSize by remember { mutableStateOf(IntSize.Zero) }
    val inertiaJobHolder = remember { object { var job: Job? = null } }
    val buffers3d = remember { Graph3dScratchBuffers() }

    val graphSummary = remember(state.mode, state.controlSubMode, state.curves, state.viewport, isPortuguese) {
        val modeLabel = when (state.mode) {
            GraphMode.TWO_D -> "2D"
            GraphMode.IMPLICIT -> if (isPortuguese) "Implícita" else "Implicit"
            GraphMode.POLAR -> "Polar"
            GraphMode.PARAM -> if (isPortuguese) "Paramétrica" else "Parametric"
            GraphMode.THREE_D -> "3D"
            GraphMode.BODE -> when (state.controlSubMode) {
                ControlSubMode.BODE -> "Bode"
                ControlSubMode.NYQUIST -> "Nyquist"
                ControlSubMode.PHASE -> if (isPortuguese) "Retrato de Fase" else "Phase Portrait"
            }
        }
        val visibleCount = state.curves.count { it.visible && it.exprRaw.isNotBlank() }
        val vp = state.viewport
        if (isPortuguese) {
            val curveWord = if (visibleCount == 1) "curva visível" else "curvas visíveis"
            "Gráfico $modeLabel, $visibleCount $curveWord, x de ${fmtCompact(vp.xMin)} até ${fmtCompact(vp.xMax)}, y de ${fmtCompact(vp.yMin)} até ${fmtCompact(vp.yMax)}"
        } else {
            val curveWord = if (visibleCount == 1) "visible curve" else "visible curves"
            "$modeLabel graph, $visibleCount $curveWord, x from ${fmtCompact(vp.xMin)} to ${fmtCompact(vp.xMax)}, y from ${fmtCompact(vp.yMin)} to ${fmtCompact(vp.yMax)}"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .semantics { contentDescription = graphSummary }
            .onSizeChanged { newSize ->
                val prev = canvasSizeHolder.size
                canvasSizeHolder.size = newSize
                canvasSize = newSize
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

                    if (currentState.traceMode &&
                        currentState.mode in setOf(GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM)
                    ) {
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
                                    val vp = currentState.viewport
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
                                        val vp = currentState.viewport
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

                            if (currentState.traceMode &&
                                currentState.mode in setOf(GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM)
                            ) {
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
                                            val vp = currentState.viewport
                                            val dxW = -pan.x.toDouble() / w * vp.width
                                            val dyW = pan.y.toDouble() / h * vp.height
                                            currentOnPanWorld(dxW, dyW)
                                        }
                                        GraphMode.BODE -> {
                                            if (currentState.controlSubMode == ControlSubMode.PHASE) {
                                                val vp = currentState.viewport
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

                    if (isTap && !currentState.traceMode &&
                        currentState.mode in setOf(
                            GraphMode.TWO_D,
                            GraphMode.IMPLICIT,
                            GraphMode.POLAR,
                            GraphMode.PARAM
                        )
                    ) {
                        val w = canvasSizeHolder.size.width.coerceAtLeast(1).toFloat()
                        val h = canvasSizeHolder.size.height.coerceAtLeast(1).toFloat()
                        currentOnTap2d(lastPosition.x, lastPosition.y, w, h, hitRadiusPx)
                    }

                    // Drag inertia decay on single-finger release
                    val supportsPanInertia = currentState.mode in setOf(
                        GraphMode.TWO_D,
                        GraphMode.IMPLICIT,
                        GraphMode.POLAR,
                        GraphMode.PARAM
                    ) || (currentState.mode == GraphMode.BODE && currentState.controlSubMode == ControlSubMode.PHASE)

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
                                    val vp = currentState.viewport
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
            when (state.mode) {
                GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM -> {
                    draw2dScene(
                        state = state,
                        colorById = colorById,
                        textMeasurer = textMeasurer,
                        tickLabelCache = tickLabelCache,
                        gridLabelStyle = gridLabelStyle,
                        reusablePath = reusablePath,
                        mainCurveStroke = mainCurveStroke,
                        derivCurveStroke = derivCurveStroke,
                        crosshairDash = crosshairDashEffect,
                        polarRingStroke = polarRingStroke,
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
                        state = state,
                        textMeasurer = textMeasurer,
                        axisColor = axisColor,
                        labelColor = labelColor,
                        axisLabelStyle = tokens.graph3dAxisLabelStyle,
                        lowColor = tokens.graph3dLow,
                        midColor = tokens.graph3dMid,
                        highColor = tokens.graph3dHigh,
                        buffers = buffers3d
                    )
                }
                GraphMode.BODE -> {
                    when (state.controlSubMode) {
                        ControlSubMode.BODE -> drawBodeScene(
                            bode = state.controlResult?.bode,
                            isPortuguese = isPortuguese,
                            textMeasurer = textMeasurer,
                            gridColor = gridMajorColor,
                            axisColor = axisColor,
                            labelColor = labelColor,
                            axisLabelStyle = tokens.graphAxisLabelStyle,
                            magColor = primaryColor,
                            phaseColor = secondaryColor
                        )
                        ControlSubMode.NYQUIST -> drawNyquistScene(
                            nyquist = state.controlResult?.nyquist,
                            textMeasurer = textMeasurer,
                            tickLabelCache = tickLabelCache,
                            gridLabelStyle = gridLabelStyle,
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
                            viewport = state.viewport,
                            phase = state.controlResult?.phase,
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

        // Trace coordinate readout badge
        val trace = state.traceResult
        if (state.traceMode && trace != null && trace.ok &&
            state.mode in setOf(GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM)
        ) {
            val snapTag = GraphHitTest.formatKindLabel(trace.snapped?.kind, isPortuguese)
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                tonalElevation = 3.dp
            ) {
                val dyStr = trace.dy?.let { "  f'=${fmtCompact(it)}" }.orEmpty()
                val prefix = if (snapTag != null) "[$snapTag] " else ""
                Text(
                    text = "${prefix}x=${fmtCompact(trace.x)}  y=${fmtCompact(trace.y)}$dyStr",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Unobtrusive 3D evaluation error status badge
        if (state.mode == GraphMode.THREE_D && state.eval3dResult?.ok == false) {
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
        }

        // Anchored M3E callout card for direct-tap inspected point
        val inspected = state.inspectedPoint
        if (!state.traceMode &&
            inspected != null &&
            inspected.x.isFinite() &&
            inspected.y.isFinite() &&
            canvasSize.width > 0 &&
            canvasSize.height > 0 &&
            state.mode in setOf(GraphMode.TWO_D, GraphMode.IMPLICIT, GraphMode.POLAR, GraphMode.PARAM)
        ) {
            val canvasW = canvasSize.width.toFloat()
            val canvasH = canvasSize.height.toFloat()
            val anchorX = GraphHitTest.worldToScreenX(inspected.x, canvasW, state.viewport)
            val anchorY = GraphHitTest.worldToScreenY(inspected.y, canvasH, state.viewport)

            if (anchorX in 0f..canvasW && anchorY in 0f..canvasH) {
                val accentColor = if (inspected.kind == "intersection") {
                    tertiaryColor
                } else {
                    Color(inspected.colorArgb)
                }
                val kindLabel = GraphHitTest.formatKindLabel(inspected.kind, isPortuguese)
                val pos = with(density) {
                    val estW = if (calloutSize.width > 0) calloutSize.width.toFloat() else 156.dp.toPx()
                    val estH = if (calloutSize.height > 0) calloutSize.height.toFloat() else 52.dp.toPx()
                    GraphHitTest.computeClampedCalloutPosition(
                        anchorX = anchorX,
                        anchorY = anchorY,
                        calloutWidthPx = estW,
                        calloutHeightPx = estH,
                        canvasWidthPx = canvasW,
                        canvasHeightPx = canvasH,
                        marginPx = 12.dp.toPx(),
                        anchorGapPx = 16.dp.toPx(),
                        fabZoneWidthPx = 72.dp.toPx(),
                        fabZoneHeightPx = 232.dp.toPx()
                    )
                }

                Surface(
                    modifier = Modifier
                        .offset { IntOffset(pos.xPx.roundToInt(), pos.yPx.roundToInt()) }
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
                            text = "(${fmtCompact(inspected.x)}, ${fmtCompact(inspected.y)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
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
        for (deg in listOf(30, 45, 60, 120, 135, 150)) {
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
    colorById: Map<String, Color>,
    textMeasurer: TextMeasurer,
    tickLabelCache: BoundedTickLabelCache,
    gridLabelStyle: TextStyle,
    reusablePath: Path,
    mainCurveStroke: Stroke,
    derivCurveStroke: Stroke,
    crosshairDash: PathEffect,
    polarRingStroke: Stroke,
    gridMajor: Color,
    gridMinor: Color,
    axisColor: Color,
    labelColor: Color,
    axisLabelStyle: TextStyle,
    snapAccent: Color,
    fallbackCurveColor: Color,
    traceDotColor: Color
) {
    val vp = state.viewport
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

    val eval = state.eval2dResult ?: return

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
    val inspected = state.inspectedPoint
    if (!state.traceMode && inspected != null && inspected.x.isFinite() && inspected.y.isFinite()) {
        val p = GraphHitTest.worldToScreen(inspected.x, inspected.y, size, vp)
        if (p.x in -10f..(size.width + 10f) && p.y in -10f..(size.height + 10f)) {
            val ringColor = if (inspected.kind == "intersection") snapAccent else Color(inspected.colorArgb)
            drawCircle(color = ringColor.copy(alpha = 0.22f), radius = 14.dp.toPx(), center = p)
            drawCircle(
                color = ringColor,
                radius = 9.dp.toPx(),
                center = p,
                style = Stroke(width = 2.2.dp.toPx())
            )
            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = p)
            drawCircle(color = ringColor, radius = 3.5.dp.toPx(), center = p)
        }
    }

    // Trace crosshair
    val trace = state.traceResult
    if (state.traceMode && trace != null && trace.ok && trace.x.isFinite() && trace.y.isFinite()) {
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
    stroke: Stroke
) {
    if (pts.size < 2) return
    path.rewind()
    var started = false
    for (pt in pts) {
        if (!pt.x.isFinite() || !pt.y.isFinite()) {
            started = false
            continue
        }
        val sp = GraphHitTest.worldToScreen(pt.x, pt.y, size, vp)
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

                val rx = px * cosY - py * sinY
                val ry = px * sinY + py * cosY
                val y2 = ry * cosP - pz * sinP
                val z2 = ry * sinP + pz * cosP
                val denom = 3.2f - z2 * 0.65f
                if (abs(denom) < 1e-6f) {
                    valid[idx] = false
                    continue
                }
                val persp = 3.2f / denom
                val sx = cx + rx * scale * persp
                val sy = cy - y2 * scale * persp
                if (sx.isFinite() && sy.isFinite() && z2.isFinite()) {
                    projX[idx] = sx
                    projY[idx] = sy
                    projDepth[idx] = z2
                    valid[idx] = true
                } else {
                    valid[idx] = false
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
    val resolvedXMin = if (xMin.isFinite() && xMax.isFinite() && xMax > xMin) xMin else -3.0
    val resolvedXMax = if (xMin.isFinite() && xMax.isFinite() && xMax > xMin) xMax else 3.0
    val resolvedYMin = if (yMin.isFinite() && yMax.isFinite() && yMax > yMin) yMin else -3.0
    val resolvedYMax = if (yMin.isFinite() && yMax.isFinite() && yMax > yMin) yMax else 3.0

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

            val rx = px * cosY - py * sinY
            val ry = px * sinY + py * cosY
            val y2 = ry * cosP - pz * sinP
            val z2 = ry * sinP + pz * cosP
            val denom = 3.2f - z2 * 0.65f
            if (abs(denom) < 1e-6f) {
                valid[idx] = false
                continue
            }
            val persp = 3.2f / denom
            val sx = cx + rx * scale * persp
            val sy = cy - y2 * scale * persp
            if (sx.isFinite() && sy.isFinite() && z2.isFinite()) {
                projX[idx] = sx
                projY[idx] = sy
                projDepth[idx] = z2
                valid[idx] = true
            } else {
                valid[idx] = false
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
    state: GraphUiState,
    textMeasurer: TextMeasurer,
    axisColor: Color,
    labelColor: Color,
    axisLabelStyle: TextStyle,
    lowColor: Color,
    midColor: Color,
    highColor: Color,
    buffers: Graph3dScratchBuffers
) {
    val res = state.eval3dResult
    val cx = size.width / 2f
    val cy = size.height / 2f
    val scale = min(size.width, size.height) * 0.34f * state.zoom3d

    val cosY = cos(state.yawRad)
    val sinY = sin(state.yawRad)
    val cosP = cos(state.pitchRad)
    val sinP = sin(state.pitchRad)

    fun projectAxis(nx: Float, ny: Float, nz: Float): Offset {
        val rx = nx * cosY - ny * sinY
        val ry = nx * sinY + ny * cosY
        val y2 = ry * cosP - nz * sinP
        val z2 = ry * sinP + nz * cosP
        val persp = 3.2f / (3.2f - z2 * 0.65f)
        return Offset(cx + rx * scale * persp, cy - y2 * scale * persp)
    }

    // Draw 3D reference axes
    val origin = projectAxis(0f, 0f, 0f)
    val xEnd = projectAxis(1.2f, 0f, 0f)
    val yEnd = projectAxis(0f, 1.2f, 0f)
    val zEnd = projectAxis(0f, 0f, 1.2f)
    val labelStyle = axisLabelStyle.copy(color = labelColor)

    drawLine(axisColor.copy(alpha = 0.55f), origin, xEnd, 2f)
    drawLine(axisColor.copy(alpha = 0.55f), origin, yEnd, 2f)
    drawLine(axisColor.copy(alpha = 0.55f), origin, zEnd, 2f)
    drawText(textMeasurer.measure("X", labelStyle), topLeft = xEnd)
    drawText(textMeasurer.measure("Y", labelStyle), topLeft = yEnd)
    drawText(textMeasurer.measure("Z", labelStyle), topLeft = zEnd)

    val hasPackedGrid = res != null && res.ok && res.zGrid != null && res.nx >= 2 && res.ny >= 2 && res.zGrid.size >= res.nx * res.ny
    val hasLegacyPoints = res != null && res.ok && res.points.size >= 2 && res.points[0].size >= 2
    if (!hasPackedGrid && !hasLegacyPoints) return

    val nx = if (hasPackedGrid) res!!.nx else res!!.points[0].size
    val quadCount = project3dGridIntoBuffers(
        res = res,
        cx = cx,
        cy = cy,
        scale = scale,
        yawRad = state.yawRad,
        pitchRad = state.pitchRad,
        buffers = buffers
    )
    if (quadCount == 0) return

    val path = buffers.quadPath
    val wireStroke = buffers.wireStroke
    val wireColor = Color.Black.copy(alpha = 0.26f)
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
            lerpColor(lowColor, midColor, zNorm * 2f)
        } else {
            lerpColor(midColor, highColor, (zNorm - 0.5f) * 2f)
        }
        drawPath(path, color = fill.copy(alpha = 0.88f))
        drawPath(path, color = wireColor, style = wireStroke)
    }
}

private fun DrawScope.drawBodeScene(
    bode: BodeData?,
    isPortuguese: Boolean,
    textMeasurer: TextMeasurer,
    gridColor: Color,
    axisColor: Color,
    labelColor: Color,
    axisLabelStyle: TextStyle,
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

    val labelStyle = axisLabelStyle.copy(color = labelColor)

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

    // Magnitude range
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
        bode?.magDb?.forEach { d ->
            if (d.isFinite()) {
                if (d < rawMagMin) rawMagMin = d
                if (d > rawMagMax) rawMagMax = d
            }
        }
    }
    val magMin = (if (rawMagMin.isFinite()) rawMagMin else -60.0).coerceAtMost(-20.0) - 5.0
    val magMax = (if (rawMagMax.isFinite()) rawMagMax else 20.0).coerceAtLeast(10.0) + 5.0
    val magSpan = (magMax - magMin).coerceAtLeast(10.0)

    // Phase range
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
        bode?.phaseDeg?.forEach { d ->
            if (d.isFinite()) {
                if (d < rawPhMin) rawPhMin = d
                if (d > rawPhMax) rawPhMax = d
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
        val lbl = textMeasurer.measure("10^$d", labelStyle)
        drawText(lbl, topLeft = Offset(sx - lbl.size.width / 2f, phTop + phH + 4f))
    }

    // Plot frames
    drawRect(axisColor.copy(alpha = 0.45f), Offset(padL, magTop), androidx.compose.ui.geometry.Size(plotW, magH), style = Stroke(1.4f))
    drawRect(axisColor.copy(alpha = 0.45f), Offset(padL, phTop), androidx.compose.ui.geometry.Size(plotW, phH), style = Stroke(1.4f))

    // 0 dB line
    if (0.0 in magMin..magMax) {
        val y0 = magTop + ((magMax - 0.0) / magSpan * magH).toFloat()
        drawLine(axisColor.copy(alpha = 0.4f), Offset(padL, y0), Offset(padL + plotW, y0), 1.2f)
    }
    // -180 deg line
    if (-180.0 in phMin..phMax) {
        val y180 = phTop + ((phMax - (-180.0)) / phSpan * phH).toFloat()
        drawLine(axisColor.copy(alpha = 0.4f), Offset(padL, y180), Offset(padL + plotW, y180), 1.2f)
    }

    drawText(
        textMeasurer.measure("Mag (dB)", labelStyle),
        topLeft = Offset(padL + 8.dp.toPx(), magTop + 4.dp.toPx())
    )
    drawText(textMeasurer.measure(fmtCompact(magMax), labelStyle), topLeft = Offset(6f, magTop))
    drawText(
        textMeasurer.measure(fmtCompact(magMin), labelStyle),
        topLeft = Offset(6f, magTop + magH - 14.dp.toPx())
    )

    drawText(
        textMeasurer.measure(if (isPortuguese) "Fase (°)" else "Phase (°)", labelStyle),
        topLeft = Offset(padL + 8.dp.toPx(), phTop + 4.dp.toPx())
    )
    drawText(textMeasurer.measure(fmtCompact(phMax), labelStyle), topLeft = Offset(6f, phTop))
    drawText(
        textMeasurer.measure(fmtCompact(phMin), labelStyle),
        topLeft = Offset(6f, phTop + phH - 14.dp.toPx())
    )

    if (bode == null || freqCount < 2) return

    // Magnitude curve
    val magPath = Path()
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
            magPath.moveTo(sx, sy)
            magStarted = true
        } else {
            magPath.lineTo(sx, sy)
        }
    }
    if (magStarted) {
        drawPath(magPath, color = magColor, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
    }

    // Phase curve
    val phPath = Path()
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
            phPath.moveTo(sx, sy)
            phStarted = true
        } else {
            phPath.lineTo(sx, sy)
        }
    }
    if (phStarted) {
        drawPath(phPath, color = phaseColor, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawNyquistScene(
    nyquist: NyquistData?,
    textMeasurer: TextMeasurer,
    tickLabelCache: BoundedTickLabelCache,
    gridLabelStyle: TextStyle,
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
        val pts = nyquist?.points?.filter { it.x.isFinite() && it.y.isFinite() }.orEmpty()
        pts.fold(1.5) { acc, pt ->
            max(acc, max(abs(pt.x), abs(pt.y)))
        }.coerceIn(1.5, 50.0) * 1.15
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
    drawText(
        textMeasurer.measure("(-1,0)", axisLabelStyle.copy(color = criticalColor)),
        topLeft = Offset(crit.x + 6f, crit.y + 4f)
    )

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
    } else {
        val pts = nyquist?.points?.filter { it.x.isFinite() && it.y.isFinite() }.orEmpty()
        if (pts.size >= 2) {
            drawPolyline(pts, vp, curveColor, reusablePath, mainCurveStroke)
            // Mirror conjugate branch in lighter tint
            val conj = pts.map { Point2D(it.x, -it.y) }
            drawPolyline(
                conj,
                vp,
                curveColor.copy(alpha = 0.42f),
                reusablePath,
                conjCurveStroke
            )
        }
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

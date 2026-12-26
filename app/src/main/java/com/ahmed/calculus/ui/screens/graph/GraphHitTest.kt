package com.ahmed.calculus.ui.screens.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.ahmed.calculus.core.rust.CriticalPoint
import com.ahmed.calculus.core.rust.Eval2dResult
import kotlin.math.abs
import kotlin.math.hypot

data class CalloutPosition(
    val xPx: Float,
    val yPx: Float
)

object GraphHitTest {

    fun worldToScreenX(wx: Double, canvasWidthPx: Float, viewport: GraphViewport): Float =
        ((wx - viewport.xMin) / viewport.width * canvasWidthPx.coerceAtLeast(1f)).toFloat()

    fun worldToScreenY(wy: Double, canvasHeightPx: Float, viewport: GraphViewport): Float =
        ((viewport.yMax - wy) / viewport.height * canvasHeightPx.coerceAtLeast(1f)).toFloat()

    fun worldToScreen(wx: Double, wy: Double, size: Size, viewport: GraphViewport): Offset =
        Offset(
            x = worldToScreenX(wx, size.width, viewport),
            y = worldToScreenY(wy, size.height, viewport)
        )

    fun screenXToWorld(sx: Float, canvasWidthPx: Float, viewport: GraphViewport): Double =
        viewport.xMin + (sx.toDouble() / canvasWidthPx.coerceAtLeast(1f)) * viewport.width

    fun screenYToWorld(sy: Float, canvasHeightPx: Float, viewport: GraphViewport): Double =
        viewport.yMax - (sy.toDouble() / canvasHeightPx.coerceAtLeast(1f)) * viewport.height

    fun formatKindLabel(kind: String?, isPortuguese: Boolean): String? = when (kind?.lowercase()) {
        "root" -> if (isPortuguese) "Raiz" else "Root"
        "max" -> if (isPortuguese) "Máx" else "Max"
        "min" -> if (isPortuguese) "Mín" else "Min"
        "inflection" -> if (isPortuguese) "Inflexão" else "Inflection"
        "intersection" -> if (isPortuguese) "Interseção" else "Intersection"
        else -> null
    }

    /**
     * Finds the nearest rendered critical point (across all visible curves) or intersection
     * within [hitRadiusPx] in 2D screen-space Euclidean distance.
     */
    fun findNearestPoint2d(
        tapX: Float,
        tapY: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        viewport: GraphViewport,
        curves: List<GraphCurveEntry>,
        eval2dResult: Eval2dResult?,
        hitRadiusPx: Float
    ): InspectedGraphPoint? {
        if (eval2dResult == null || !eval2dResult.ok || canvasWidthPx <= 0f || canvasHeightPx <= 0f || hitRadiusPx < 0f) {
            return null
        }

        val visibleById = curves.filter { it.visible }.associateBy { it.id }
        if (visibleById.isEmpty()) return null

        var bestPoint: InspectedGraphPoint? = null
        var bestDist = Double.POSITIVE_INFINITY
        val maxDist = hitRadiusPx.toDouble()

        fun consider(candidate: InspectedGraphPoint) {
            if (!candidate.x.isFinite() || !candidate.y.isFinite()) return
            val sx = worldToScreenX(candidate.x, canvasWidthPx, viewport)
            val sy = worldToScreenY(candidate.y, canvasHeightPx, viewport)
            // Match draw2dScene visibility bounds
            if (sx !in -10f..(canvasWidthPx + 10f) || sy !in -10f..(canvasHeightPx + 10f)) return

            val dist = hypot((sx - tapX).toDouble(), (sy - tapY).toDouble())
            if (dist > maxDist) return

            val isCloser = dist < bestDist - 1e-6
            val isExactTiePreferIntersection =
                abs(dist - bestDist) <= 1e-6 &&
                    candidate.kind == "intersection" &&
                    bestPoint?.kind != "intersection"

            if (isCloser || isExactTiePreferIntersection) {
                bestDist = dist
                bestPoint = candidate
            }
        }

        for (curveData in eval2dResult.curves) {
            val entry = visibleById[curveData.id] ?: continue
            for (cp in curveData.criticalPoints) {
                consider(
                    InspectedGraphPoint(
                        kind = cp.kind,
                        x = cp.x,
                        y = cp.y,
                        colorArgb = entry.colorArgb,
                        curveIds = listOf(curveData.id)
                    )
                )
            }
        }

        for (inter in eval2dResult.intersections) {
            val aVisible = inter.a.isBlank() || inter.a in visibleById
            val bVisible = inter.b.isBlank() || inter.b in visibleById
            if (!aVisible || !bVisible) continue
            val ids = listOf(inter.a, inter.b).filter { it.isNotBlank() }.distinct()
            val colorArgb = visibleById[inter.a]?.colorArgb
                ?: visibleById[inter.b]?.colorArgb
                ?: GraphPalette.CurveColors.first()
            consider(
                InspectedGraphPoint(
                    kind = "intersection",
                    x = inter.x,
                    y = inter.y,
                    colorArgb = colorArgb,
                    curveIds = ids
                )
            )
        }

        return bestPoint
    }

    /**
     * Projects a screen-space touch coordinate onto rendered curve polylines (e.g., Marching Squares
     * implicit contours) across visible curves within [hitRadiusPx] in 2D screen-space distance.
     */
    fun findNearestCurvePoint2d(
        tapX: Float,
        tapY: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        viewport: GraphViewport,
        curves: List<GraphCurveEntry>,
        eval2dResult: Eval2dResult?,
        hitRadiusPx: Float,
        allowedCurveIds: Set<String>? = null
    ): InspectedGraphPoint? {
        if (eval2dResult == null || !eval2dResult.ok || canvasWidthPx <= 0f || canvasHeightPx <= 0f || hitRadiusPx < 0f) {
            return null
        }

        val visibleById = curves
            .filter { it.visible && (allowedCurveIds == null || it.id in allowedCurveIds) }
            .associateBy { it.id }
        if (visibleById.isEmpty()) return null

        var bestPoint: InspectedGraphPoint? = null
        var bestDist = Double.POSITIVE_INFINITY
        val maxDist = hitRadiusPx.toDouble()

        fun considerSegment(axWorld: Double, ayWorld: Double, bxWorld: Double, byWorld: Double, entry: GraphCurveEntry, curveId: String) {
            if (!axWorld.isFinite() || !ayWorld.isFinite() || !bxWorld.isFinite() || !byWorld.isFinite()) {
                return
            }
            val ax = worldToScreenX(axWorld, canvasWidthPx, viewport)
            val ay = worldToScreenY(ayWorld, canvasHeightPx, viewport)
            val bx = worldToScreenX(bxWorld, canvasWidthPx, viewport)
            val by = worldToScreenY(byWorld, canvasHeightPx, viewport)

            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq > 1e-12f) {
                (((tapX - ax) * dx + (tapY - ay) * dy) / lenSq).coerceIn(0f, 1f)
            } else {
                0f
            }
            val px = ax + t * dx
            val py = ay + t * dy
            if (px !in -10f..(canvasWidthPx + 10f) || py !in -10f..(canvasHeightPx + 10f)) {
                return
            }

            val dist = hypot((px - tapX).toDouble(), (py - tapY).toDouble())
            if (dist <= maxDist && dist < bestDist - 1e-6) {
                val wx = axWorld + t.toDouble() * (bxWorld - axWorld)
                val wy = ayWorld + t.toDouble() * (byWorld - ayWorld)
                if (wx.isFinite() && wy.isFinite()) {
                    bestDist = dist
                    bestPoint = InspectedGraphPoint(
                        kind = "curve",
                        x = wx,
                        y = wy,
                        colorArgb = entry.colorArgb,
                        curveIds = listOf(curveId)
                    )
                }
            }
        }

        for (curveData in eval2dResult.curves) {
            val entry = visibleById[curveData.id] ?: continue
            if (curveData.packedSegments.isNotEmpty()) {
                for (seg in curveData.packedSegments) {
                    if (seg.size < 4) continue
                    var i = 0
                    while (i + 3 < seg.size) {
                        considerSegment(
                            seg[i].toDouble(),
                            seg[i + 1].toDouble(),
                            seg[i + 2].toDouble(),
                            seg[i + 3].toDouble(),
                            entry,
                            curveData.id
                        )
                        i += 2
                    }
                }
            } else {
                for (seg in curveData.segments) {
                    if (seg.size < 2) continue
                    for (i in 0 until seg.size - 1) {
                        val a = seg[i]
                        val b = seg[i + 1]
                        considerSegment(a.x, a.y, b.x, b.y, entry, curveData.id)
                    }
                }
            }
        }

        return bestPoint
    }

    /**
     * Collects all critical points from visible curves plus visible intersections for Trace Mode.
     */
    fun collectVisibleSnapPoints(
        curves: List<GraphCurveEntry>,
        eval2dResult: Eval2dResult?
    ): List<CriticalPoint> {
        if (eval2dResult == null || !eval2dResult.ok) return emptyList()
        val visibleIds = curves.asSequence().filter { it.visible }.map { it.id }.toSet()
        if (visibleIds.isEmpty()) return emptyList()

        return buildList {
            for (curveData in eval2dResult.curves) {
                if (curveData.id in visibleIds) {
                    addAll(curveData.criticalPoints)
                }
            }
            for (inter in eval2dResult.intersections) {
                val aVisible = inter.a.isBlank() || inter.a in visibleIds
                val bVisible = inter.b.isBlank() || inter.b in visibleIds
                if (aVisible && bVisible) {
                    add(CriticalPoint(kind = "intersection", x = inter.x, y = inter.y))
                }
            }
        }
    }

    /**
     * Resolves which visible curve should be traced when a 2D candidate is matched in Trace Mode.
     */
    fun resolveTraceCurve(
        hit: InspectedGraphPoint?,
        curves: List<GraphCurveEntry>,
        selectedCurveId: String?
    ): GraphCurveEntry? {
        val visibleCurves = curves.filter { it.visible }
        if (visibleCurves.isEmpty()) return null
        if (hit != null && hit.curveIds.isNotEmpty()) {
            // For intersections involving the currently selected curve, keep the selected curve.
            if (selectedCurveId != null && selectedCurveId in hit.curveIds) {
                visibleCurves.firstOrNull { it.id == selectedCurveId }?.let { return it }
            }
            for (id in hit.curveIds) {
                visibleCurves.firstOrNull { it.id == id }?.let { return it }
            }
        }
        return visibleCurves.firstOrNull { it.id == selectedCurveId } ?: visibleCurves.firstOrNull()
    }

    /**
     * Computes a top-left pixel offset for an anchored callout card, keeping it clamped inside
     * the canvas bounds and avoiding overlap with the bottom-right floating action buttons.
     */
    fun computeClampedCalloutPosition(
        anchorX: Float,
        anchorY: Float,
        calloutWidthPx: Float,
        calloutHeightPx: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        marginPx: Float,
        anchorGapPx: Float,
        fabZoneWidthPx: Float,
        fabZoneHeightPx: Float
    ): CalloutPosition {
        val safeW = calloutWidthPx.coerceAtLeast(1f)
        val safeH = calloutHeightPx.coerceAtLeast(1f)

        val preferredAboveY = anchorY - safeH - anchorGapPx
        val preferredBelowY = anchorY + anchorGapPx
        val rawY = if (preferredAboveY >= marginPx) preferredAboveY else preferredBelowY
        val maxY = (canvasHeightPx - safeH - marginPx).coerceAtLeast(marginPx)
        val clampedY = rawY.coerceIn(marginPx, maxY)

        val overlapsFabVertically = (clampedY + safeH) > (canvasHeightPx - fabZoneHeightPx)
        val rightExclusion = if (overlapsFabVertically) fabZoneWidthPx else 0f
        val maxX = (canvasWidthPx - rightExclusion - safeW - marginPx).coerceAtLeast(marginPx)

        val rawX = anchorX - safeW * 0.5f
        val clampedX = rawX.coerceIn(marginPx, maxX)

        return CalloutPosition(xPx = clampedX, yPx = clampedY)
    }
}

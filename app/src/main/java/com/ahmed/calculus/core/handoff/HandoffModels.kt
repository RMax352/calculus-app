package com.ahmed.calculus.core.handoff

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

enum class GraphHandoffMode {
    TWO_D,
    IMPLICIT,
    THREE_D
}

data class GraphIntegralBounds(
    val lower: String,
    val upper: String
) {
    init {
        require(lower.isNotBlank()) { "GraphIntegralBounds requires non-blank lower bound" }
        require(upper.isNotBlank()) { "GraphIntegralBounds requires non-blank upper bound" }
    }
}

data class GraphCurvePayload(
    val expression: String,
    val integralBounds: GraphIntegralBounds? = null
) {
    init {
        require(expression.isNotBlank()) { "GraphCurvePayload requires a non-blank expression" }
    }
}

data class GraphHandoffPayload(
    val mode: GraphHandoffMode,
    val curves: List<GraphCurvePayload>
) {
    init {
        require(curves.isNotEmpty()) { "GraphHandoffPayload requires at least one curve" }
    }

    val primaryExpression: String
        get() = curves.first().expression

    companion object {
        private const val TAG_TWO_D = "TWO_D"
        private const val TAG_IMPLICIT = "IMPLICIT"
        private const val TAG_THREE_D = "THREE_D"

        private fun encodeMode(mode: GraphHandoffMode): String = when (mode) {
            GraphHandoffMode.TWO_D -> TAG_TWO_D
            GraphHandoffMode.IMPLICIT -> TAG_IMPLICIT
            GraphHandoffMode.THREE_D -> TAG_THREE_D
        }

        private fun decodeMode(tag: String): GraphHandoffMode? = when (tag) {
            TAG_TWO_D -> GraphHandoffMode.TWO_D
            TAG_IMPLICIT -> GraphHandoffMode.IMPLICIT
            TAG_THREE_D -> GraphHandoffMode.THREE_D
            else -> null
        }

        val Saver: Saver<GraphHandoffPayload?, Any> = listSaver(
            save = { payload ->
                if (payload == null) {
                    emptyList<Any>()
                } else {
                    buildList<Any> {
                        add(encodeMode(payload.mode))
                        add(payload.curves.size)
                        for (curve in payload.curves) {
                            add(curve.expression)
                            val bounds = curve.integralBounds
                            add(bounds != null)
                            add(bounds?.lower.orEmpty())
                            add(bounds?.upper.orEmpty())
                        }
                    }
                }
            },
            restore = { saved ->
                if (saved.isEmpty()) {
                    null
                } else {
                    runCatching {
                        val mode = decodeMode(saved[0] as String) ?: return@runCatching null
                        val count = saved[1] as Int
                        var idx = 2
                        val curves = buildList {
                            repeat(count) {
                                val expr = saved[idx++] as String
                                val hasBounds = saved[idx++] as Boolean
                                val lo = saved[idx++] as String
                                val hi = saved[idx++] as String
                                if (expr.isNotBlank()) {
                                    val bounds = if (hasBounds && lo.isNotBlank() && hi.isNotBlank()) {
                                        GraphIntegralBounds(lo, hi)
                                    } else {
                                        null
                                    }
                                    add(GraphCurvePayload(expression = expr, integralBounds = bounds))
                                }
                            }
                        }
                        if (curves.isEmpty()) null else GraphHandoffPayload(mode = mode, curves = curves)
                    }.getOrNull()
                }
            }
        )
    }
}

data class CalculatorHandoffPayload(
    val expression: String
) {
    init {
        require(expression.isNotBlank()) { "CalculatorHandoffPayload requires a non-blank expression" }
    }

    companion object {
        val Saver: Saver<CalculatorHandoffPayload?, Any> = Saver(
            save = { it?.expression.orEmpty() },
            restore = { raw ->
                val text = raw as? String
                text?.takeIf { it.isNotBlank() }?.let { CalculatorHandoffPayload(it) }
            }
        )
    }
}

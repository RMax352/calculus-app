package com.ahmed.calculus.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val TwoPaneWidthBreakpoint: Dp = 600.dp
val CompactHeightBreakpoint: Dp = 480.dp

@Immutable
data class AdaptiveLayoutState(
    val isTwoPane: Boolean = false,
    val isCompactHeight: Boolean = false,
    val toolGridColumns: Int = 2,
    val screenHorizontalPadding: Dp = 16.dp,
    val categorySectionSpacing: Dp = 20.dp
)

fun computeAdaptiveLayout(
    maxWidth: Dp,
    maxHeight: Dp
): AdaptiveLayoutState {
    val isTwoPane = maxWidth >= TwoPaneWidthBreakpoint
    return AdaptiveLayoutState(
        isTwoPane = isTwoPane,
        isCompactHeight = maxHeight < CompactHeightBreakpoint,
        toolGridColumns = if (isTwoPane) 3 else 2,
        screenHorizontalPadding = 16.dp,
        categorySectionSpacing = 20.dp
    )
}

val LocalAdaptiveLayout = staticCompositionLocalOf { AdaptiveLayoutState() }

@Composable
fun ProvideAdaptiveLayout(
    modifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val layoutState = computeAdaptiveLayout(
            maxWidth = maxWidth,
            maxHeight = maxHeight
        )
        CompositionLocalProvider(LocalAdaptiveLayout provides layoutState) {
            content()
        }
    }
}

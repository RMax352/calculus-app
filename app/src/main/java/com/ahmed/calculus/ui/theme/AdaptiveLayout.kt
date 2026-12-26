package com.ahmed.calculus.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val TwoPaneWidthBreakpoint: Dp = 600.dp
val CompactHeightBreakpoint: Dp = 480.dp
val CompactTopBarWidthBreakpoint: Dp = 400.dp

@Immutable
data class AdaptiveLayoutState(
    val isTwoPane: Boolean = false,
    val isCompactHeight: Boolean = false,
    val isCompactTopBar: Boolean = false,
    val toolGridColumns: Int = 2,
    val screenHorizontalPadding: Dp = 16.dp,
    val categorySectionSpacing: Dp = 20.dp
)

fun shouldUseCompactTopBar(availableWidth: Dp): Boolean =
    availableWidth < CompactTopBarWidthBreakpoint

fun computeAdaptiveLayout(
    maxWidth: Dp,
    maxHeight: Dp
): AdaptiveLayoutState {
    val isTwoPane = maxWidth >= TwoPaneWidthBreakpoint
    return AdaptiveLayoutState(
        isTwoPane = isTwoPane,
        isCompactHeight = maxHeight < CompactHeightBreakpoint,
        isCompactTopBar = shouldUseCompactTopBar(maxWidth),
        toolGridColumns = if (isTwoPane) 3 else 2,
        screenHorizontalPadding = 16.dp,
        categorySectionSpacing = 20.dp
    )
}

val LocalAdaptiveLayout = staticCompositionLocalOf { AdaptiveLayoutState() }

@Composable
fun ProvideAdaptiveLayout(
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp
    val layoutState = remember(screenWidthDp, screenHeightDp) {
        computeAdaptiveLayout(
            maxWidth = screenWidthDp.dp,
            maxHeight = screenHeightDp.dp
        )
    }
    CompositionLocalProvider(
        LocalAdaptiveLayout provides layoutState,
        content = content
    )
}

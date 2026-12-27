package com.ahmed.calculus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ahmed.calculus.core.handoff.CalculatorHandoffPayload
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.Translator
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.core.settings.SettingsRepository
import com.ahmed.calculus.core.sympy.SympyBridge
import com.ahmed.calculus.ui.UiTestTags
import com.ahmed.calculus.ui.screens.calculator.CalculatorScreen
import com.ahmed.calculus.ui.screens.calculator.CalculatorViewModel
import com.ahmed.calculus.ui.screens.graph.GraphScreen
import com.ahmed.calculus.ui.screens.graph.GraphViewModel
import com.ahmed.calculus.ui.screens.guide.GuideScreen
import com.ahmed.calculus.ui.screens.library.LibraryScreen
import com.ahmed.calculus.ui.screens.settings.SettingsScreen
import com.ahmed.calculus.ui.screens.tools.ToolsScreen
import com.ahmed.calculus.ui.screens.tools.ToolsViewModel
import com.ahmed.calculus.ui.theme.CalculusTheme
import com.ahmed.calculus.ui.theme.LocalCalculusColors
import com.ahmed.calculus.ui.theme.ProvideAdaptiveLayout
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

internal object Routes {
    const val CALCULATOR = "calculator"
    const val GRAPH = "graph"
    const val TOOLS = "tools"
    const val LIBRARY = "library"
    const val GUIDE = "guide"
    const val SETTINGS = "settings"
}

internal interface CalculusNavigator {
    val currentRoute: String?
    fun popBackStack(route: String, inclusive: Boolean): Boolean
    fun navigateSingleTop(route: String)
    fun navigateTopLevel(
        route: String,
        popUpToRoute: String,
        saveState: Boolean,
        launchSingleTop: Boolean,
        restoreState: Boolean
    )
}

internal fun navigateTopLevelRoute(
    navigator: CalculusNavigator,
    target: String
) {
    val activeRoute = navigator.currentRoute ?: Routes.CALCULATOR
    if (target == activeRoute) return

    if (target == Routes.SETTINGS) {
        navigator.navigateSingleTop(Routes.SETTINGS)
        return
    }

    if (activeRoute == Routes.SETTINGS) {
        navigator.popBackStack(Routes.SETTINGS, inclusive = true)
        if (navigator.currentRoute == target) {
            return
        }
    }

    navigator.navigateTopLevel(
        route = target,
        popUpToRoute = Routes.CALCULATOR,
        saveState = true,
        launchSingleTop = true,
        restoreState = true
    )
}

private class NavControllerCalculusNavigator(
    private val navController: NavHostController
) : CalculusNavigator {
    override val currentRoute: String?
        get() = navController.currentDestination?.route

    override fun popBackStack(route: String, inclusive: Boolean): Boolean =
        navController.popBackStack(route, inclusive)

    override fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    override fun navigateTopLevel(
        route: String,
        popUpToRoute: String,
        saveState: Boolean,
        launchSingleTop: Boolean,
        restoreState: Boolean
    ) {
        navController.navigate(route) {
            popUpTo(popUpToRoute) {
                this.saveState = saveState
            }
            this.launchSingleTop = launchSingleTop
            this.restoreState = restoreState
        }
    }
}

private data class DrawerEntry(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private const val DRAWER_DRAG_EPSILON_PX = 0.5f

internal fun shouldComposeDrawerBody(
    isOpen: Boolean,
    isAnimationRunning: Boolean,
    targetValue: DrawerValue,
    currentOffset: Float,
    drawerWidthPx: Float
): Boolean {
    if (isOpen || isAnimationRunning || targetValue != DrawerValue.Closed) {
        return true
    }
    if (currentOffset.isNaN() || drawerWidthPx <= 0f) {
        return false
    }
    return abs(currentOffset) < drawerWidthPx - DRAWER_DRAG_EPSILON_PX
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CalculusApp(
    settings: AppSettings,
    settingsRepository: SettingsRepository,
    historyRepository: HistoryRepository,
    sympyBridge: SympyBridge,
    translatorDeferred: Deferred<Translator>
) {
    CalculusTheme(settings = settings) {
        ProvideAdaptiveLayout {
        val navController = rememberNavController()
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route ?: Routes.CALCULATOR

        var pendingGraphHandoff by rememberSaveable(stateSaver = GraphHandoffPayload.Saver) {
            mutableStateOf<GraphHandoffPayload?>(null)
        }
        var pendingCalcHandoff by rememberSaveable(stateSaver = CalculatorHandoffPayload.Saver) {
            mutableStateOf<CalculatorHandoffPayload?>(null)
        }

        val strings = AppStrings.forLanguage(settings.language.code)

        val navigator: CalculusNavigator = remember(navController) {
            NavControllerCalculusNavigator(navController)
        }

        val openDrawer: () -> Unit = remember(scope, drawerState) {
            {
                scope.launch { drawerState.open() }
            }
        }
        val openSettings: () -> Unit = remember(navigator) {
            {
                navigateTopLevelRoute(navigator, Routes.SETTINGS)
            }
        }

        val navigateToRoute: (String) -> Unit = remember(scope, drawerState, navigator) {
            { target ->
                scope.launch { drawerState.close() }
                navigateTopLevelRoute(navigator, target)
            }
        }

        val activityViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current) {
            "No ViewModelStoreOwner was provided via LocalViewModelStoreOwner"
        }

        val calculatorViewModel: CalculatorViewModel = viewModel(
            viewModelStoreOwner = activityViewModelStoreOwner,
            factory = CalculatorViewModel.Factory(
                sympyBridge = sympyBridge,
                settingsRepository = settingsRepository,
                historyRepository = historyRepository
            )
        )

        ModalNavigationDrawer(
            modifier = Modifier.semantics { testTagsAsResourceId = true },
            drawerState = drawerState,
            gesturesEnabled = currentRoute != Routes.GRAPH,
            drawerContent = {
                var drawerWidthPx by remember { mutableFloatStateOf(0f) }
                val composeDrawerBody by remember(drawerState) {
                    derivedStateOf {
                        shouldComposeDrawerBody(
                            isOpen = drawerState.isOpen,
                            isAnimationRunning = drawerState.isAnimationRunning,
                            targetValue = drawerState.targetValue,
                            currentOffset = drawerState.currentOffset,
                            drawerWidthPx = drawerWidthPx
                        )
                    }
                }
                ModalDrawerSheet(
                    modifier = Modifier.onSizeChanged { drawerWidthPx = it.width.toFloat() },
                    drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)
                ) {
                    if (composeDrawerBody) {
                        DeferredDrawerBody(
                            strings = strings,
                            currentRoute = currentRoute,
                            sympyBridge = sympyBridge,
                            onNavigateToRoute = navigateToRoute
                        )
                    } else {
                        Spacer(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.CALCULATOR
            ) {
                composable(Routes.CALCULATOR) {
                    CalculatorScreen(
                        viewModel = calculatorViewModel,
                        settings = settings,
                        pendingHandoff = pendingCalcHandoff,
                        onConsumePendingHandoff = { pendingCalcHandoff = null },
                        onOpenDrawer = openDrawer,
                        onOpenSettings = openSettings,
                        onPlotInGraph = { payload ->
                            pendingGraphHandoff = payload
                            navigateToRoute(Routes.GRAPH)
                        },
                        onOpenGraph = { navigateToRoute(Routes.GRAPH) },
                        onOpenTools = { navigateToRoute(Routes.TOOLS) }
                    )
                }

                composable(Routes.GRAPH) {
                    val graphViewModel: GraphViewModel = viewModel(
                        viewModelStoreOwner = activityViewModelStoreOwner
                    )
                    GraphScreen(
                        initialHandoff = pendingGraphHandoff,
                        onConsumeInitialHandoff = { pendingGraphHandoff = null },
                        settings = settings,
                        onOpenDrawer = openDrawer,
                        onOpenSettings = openSettings,
                        viewModel = graphViewModel
                    )
                }

                composable(Routes.TOOLS) {
                    val toolsViewModel: ToolsViewModel = viewModel(
                        viewModelStoreOwner = activityViewModelStoreOwner
                    )
                    ToolsScreen(
                        settings = settings,
                        sympyBridge = sympyBridge,
                        translatorDeferred = translatorDeferred,
                        onOpenDrawer = openDrawer,
                        onOpenSettings = openSettings,
                        onPlotInGraph = { payload ->
                            pendingGraphHandoff = payload
                            navigateToRoute(Routes.GRAPH)
                        },
                        onOpenInCalculator = { payload ->
                            pendingCalcHandoff = payload
                            navigateToRoute(Routes.CALCULATOR)
                        },
                        viewModel = toolsViewModel
                    )
                }

                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        settings = settings,
                        historyRepository = historyRepository,
                        onOpenDrawer = openDrawer,
                        onOpenSettings = openSettings,
                        onOpenInCalculator = { payload ->
                            pendingCalcHandoff = payload
                            navigateToRoute(Routes.CALCULATOR)
                        },
                        onOpenInGraph = { payload ->
                            pendingGraphHandoff = payload
                            navigateToRoute(Routes.GRAPH)
                        }
                    )
                }

                composable(Routes.GUIDE) {
                    GuideScreen(
                        settings = settings,
                        onOpenDrawer = openDrawer,
                        onOpenSettings = openSettings,
                        onTryInCalculator = { payload ->
                            pendingCalcHandoff = payload
                            navigateToRoute(Routes.CALCULATOR)
                        }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        settingsRepository = settingsRepository,
                        sympyBridge = sympyBridge,
                        onBack = { navController.popBackStack() },
                        onOpenDrawer = openDrawer
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun ColumnScope.DeferredDrawerBody(
    strings: UiStrings,
    currentRoute: String,
    sympyBridge: SympyBridge,
    onNavigateToRoute: (String) -> Unit
) {
    val calcColors = LocalCalculusColors.current
    val drawerEntries = remember(strings) {
        listOf(
            DrawerEntry(Routes.CALCULATOR, strings.navCalculator, Icons.Rounded.Calculate),
            DrawerEntry(Routes.GRAPH, strings.navGraph, Icons.AutoMirrored.Rounded.ShowChart),
            DrawerEntry(Routes.TOOLS, strings.navTools, Icons.Rounded.Build),
            DrawerEntry(Routes.LIBRARY, strings.navLibrary, Icons.Rounded.Bookmarks),
            DrawerEntry(Routes.GUIDE, strings.navGuide, Icons.AutoMirrored.Rounded.MenuBook),
            DrawerEntry(Routes.SETTINGS, strings.navSettings, Icons.Rounded.Settings)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    DrawerSympyReadinessRow(
                        isSympyReadyFlow = sympyBridge.isReady,
                        readyText = strings.sympyReady,
                        loadingText = strings.sympyLoading
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = calcColors.subtleBorder
                )
                Spacer(modifier = Modifier.height(10.dp))

                for (entry in drawerEntries) {
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = entry.icon,
                                contentDescription = entry.label
                            )
                        },
                        label = {
                            Text(
                                text = entry.label,
                                style = MaterialTheme.typography.titleSmall
                            )
                        },
                        selected = currentRoute == entry.route,
                        onClick = { onNavigateToRoute(entry.route) },
                        modifier = Modifier
                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                            .testTag(UiTestTags.drawerItem(entry.route))
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = "100% Offline • Rust + SymPy",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DrawerSympyReadinessRow(
    isSympyReadyFlow: StateFlow<Boolean>,
    readyText: String,
    loadingText: String
) {
    val sympyReady by isSympyReadyFlow.collectAsState()
    val calcColors = LocalCalculusColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(
                    if (sympyReady) calcColors.sympyReady else calcColors.sympyLoading
                )
        )
        Text(
            text = if (sympyReady) readyText else loadingText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

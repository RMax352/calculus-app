package com.ahmed.calculus.ui.screens.library

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.ahmed.calculus.ui.UiTestTags
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmed.calculus.core.handoff.CalculatorHandoffPayload
import com.ahmed.calculus.core.handoff.GraphHandoffPayload
import com.ahmed.calculus.core.handoff.HandoffSanitizer
import com.ahmed.calculus.core.history.FormulaCategory
import com.ahmed.calculus.core.history.FormulaItem
import com.ahmed.calculus.core.history.HistoryItem
import com.ahmed.calculus.core.history.HistoryRepository
import com.ahmed.calculus.core.i18n.AppStrings
import com.ahmed.calculus.core.i18n.UiStrings
import com.ahmed.calculus.core.settings.AppLanguage
import com.ahmed.calculus.core.settings.AppSettings
import com.ahmed.calculus.ui.components.LatexView
import com.ahmed.calculus.ui.theme.LocalCalculusColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    settings: AppSettings,
    historyRepository: HistoryRepository,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInCalculator: (CalculatorHandoffPayload) -> Unit,
    onOpenInGraph: (GraphHandoffPayload) -> Unit
) {
    val strings = AppStrings.forLanguage(settings.language.code)
    val isPt = settings.language == AppLanguage.PT_BR
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboard.current

    val historyList by historyRepository.history.collectAsState(initial = emptyList())
    val favoritesList = remember(historyList) { historyList.filter { it.isFavorite } }
    val nonFavoriteCount = remember(historyList) { historyList.count { !it.isFavorite } }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<FormulaCategory?>(null) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val filteredHistory = remember(historyList, searchQuery) {
        historyRepository.searchHistory(historyList, searchQuery)
    }
    val filteredFavorites = remember(favoritesList, searchQuery) {
        historyRepository.searchHistory(favoritesList, searchQuery)
    }
    val filteredFormulas = remember(searchQuery, selectedCategory) {
        historyRepository.searchFormulas(searchQuery, selectedCategory)
    }

    val resetSearchFilters: () -> Unit = {
        searchQuery = ""
        selectedCategory = null
    }

    val copyWithFeedback: (String) -> Unit = { textToCopy ->
        scope.launch {
            clipboard.setClipEntry(
                ClipEntry(ClipData.newPlainText("LaTeX", textToCopy))
            )
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = strings.copiedLatex,
                duration = SnackbarDuration.Short
            )
        }
    }

    val deleteEntryWithUndo: (HistoryItem) -> Unit = { item ->
        val originalIndex = historyList.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        scope.launch {
            historyRepository.deleteEntry(item.id)
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = strings.entryDeleted,
                actionLabel = strings.undo,
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                historyRepository.restoreEntry(item, originalIndex)
            }
        }
    }

    if (showClearHistoryDialog && nonFavoriteCount > 0) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = strings.clearHistoryConfirmTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = strings.clearHistoryConfirmBody(nonFavoriteCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val snapshot = historyList
                        val clearedCount = nonFavoriteCount
                        showClearHistoryDialog = false
                        scope.launch {
                            historyRepository.clearHistory(keepFavorites = true)
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = strings.historyCleared(clearedCount),
                                actionLabel = strings.undo,
                                withDismissAction = true,
                                duration = SnackbarDuration.Long
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                historyRepository.restoreHistory(snapshot)
                            }
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(text = strings.clear)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(text = strings.cancel)
                }
            }
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag(UiTestTags.SCREEN_LIBRARY),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(UiTestTags.NAV_DRAWER_BUTTON)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = strings.openNavigationDrawer
                    )
                }
                Text(
                    text = strings.libraryTitle,
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedTab == 0 && nonFavoriteCount > 0) {
                    IconButton(
                        onClick = { showClearHistoryDialog = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = strings.clearHistory
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.navSettings
                    )
                }
            }
        }

        // Search Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    text = strings.searchHint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = strings.clear)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp)
        )

        // Segmented Tabs: History, Favorites, Formulas
        val tabs = listOf(strings.tabHistory, strings.tabFavorites, strings.tabFormulas)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    label = {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        if (selectedTab == 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(if (isPt) "Todas" else "All") }
                )
                for (cat in FormulaCategory.entries) {
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = {
                            selectedCategory = if (selectedCategory == cat) null else cat
                        },
                        label = { Text(if (isPt) cat.labelPt else cat.labelEn) }
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> {
                if (filteredHistory.isEmpty()) {
                    val isFiltered = searchQuery.isNotBlank()
                    EmptyLibraryState(
                        message = if (isFiltered) strings.noSearchResults else strings.historyEmpty,
                        actionLabel = if (isFiltered) strings.clearSearchFilters else null,
                        onAction = if (isFiltered) resetSearchFilters else null
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredHistory, key = { it.id }) { item ->
                            val handoffs = remember(item.expression, item.result, item.graphableExpr) {
                                resolveHistoryCardHandoffs(item)
                            }
                            HistoryEntryCard(
                                item = item,
                                strings = strings,
                                onToggleFavorite = {
                                    scope.launch { historyRepository.toggleFavorite(item.id) }
                                },
                                onDelete = { deleteEntryWithUndo(item) },
                                onOpenInCalculator = handoffs.openInCalculator?.let { payload ->
                                    { onOpenInCalculator(payload) }
                                },
                                onUseResult = handoffs.useResult?.let { payload ->
                                    { onOpenInCalculator(payload) }
                                },
                                onCopy = { copyWithFeedback(historyCopyPayload(item)) },
                                onOpenInGraph = handoffs.openInGraph?.let { payload ->
                                    { onOpenInGraph(payload) }
                                }
                            )
                        }
                    }
                }
            }
            1 -> {
                if (filteredFavorites.isEmpty()) {
                    val isFiltered = searchQuery.isNotBlank()
                    EmptyLibraryState(
                        message = if (isFiltered) strings.noSearchResults else strings.noFavorites,
                        actionLabel = if (isFiltered) strings.clearSearchFilters else null,
                        onAction = if (isFiltered) resetSearchFilters else null
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredFavorites, key = { it.id }) { item ->
                            val handoffs = remember(item.expression, item.result, item.graphableExpr) {
                                resolveHistoryCardHandoffs(item)
                            }
                            HistoryEntryCard(
                                item = item,
                                strings = strings,
                                onToggleFavorite = {
                                    scope.launch { historyRepository.toggleFavorite(item.id) }
                                },
                                onDelete = { deleteEntryWithUndo(item) },
                                onOpenInCalculator = handoffs.openInCalculator?.let { payload ->
                                    { onOpenInCalculator(payload) }
                                },
                                onUseResult = handoffs.useResult?.let { payload ->
                                    { onOpenInCalculator(payload) }
                                },
                                onCopy = { copyWithFeedback(historyCopyPayload(item)) },
                                onOpenInGraph = handoffs.openInGraph?.let { payload ->
                                    { onOpenInGraph(payload) }
                                }
                            )
                        }
                    }
                }
            }
            else -> {
                if (filteredFormulas.isEmpty()) {
                    val isFiltered = searchQuery.isNotBlank() || selectedCategory != null
                    EmptyLibraryState(
                        message = strings.noSearchResults,
                        actionLabel = if (isFiltered) strings.clearSearchFilters else null,
                        onAction = if (isFiltered) resetSearchFilters else null
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredFormulas, key = { it.id }) { formula ->
                            val handoffs = remember(formula.expression, formula.graphableExpr) {
                                resolveFormulaCardHandoffs(formula)
                            }
                            FormulaCard(
                                formula = formula,
                                isPt = isPt,
                                strings = strings,
                                onOpenInCalculator = handoffs.openInCalculator?.let { payload ->
                                    { onOpenInCalculator(payload) }
                                },
                                onCopy = {
                                    copyWithFeedback(formula.latex.ifBlank { formula.expression })
                                },
                                onOpenInGraph = handoffs.openInGraph?.let { payload ->
                                    { onOpenInGraph(payload) }
                                }
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

internal data class HistoryCardHandoffs(
    val openInCalculator: CalculatorHandoffPayload?,
    val useResult: CalculatorHandoffPayload?,
    val openInGraph: GraphHandoffPayload?
)

internal data class FormulaCardHandoffs(
    val openInCalculator: CalculatorHandoffPayload?,
    val openInGraph: GraphHandoffPayload?
)

internal fun resolveHistoryCardHandoffs(item: HistoryItem): HistoryCardHandoffs =
    HistoryCardHandoffs(
        openInCalculator = HandoffSanitizer.sanitizeCalcPayload(item.expression),
        useResult = item.result.takeIf { it.isNotBlank() }?.let(HandoffSanitizer::sanitizeCalcPayload),
        openInGraph = item.graphableExpr?.let(HandoffSanitizer::sanitizeGraphPayload)
    )

internal fun resolveFormulaCardHandoffs(formula: FormulaItem): FormulaCardHandoffs =
    FormulaCardHandoffs(
        openInCalculator = HandoffSanitizer.sanitizeCalcPayload(formula.expression),
        openInGraph = formula.graphableExpr?.let(HandoffSanitizer::sanitizeGraphPayload)
    )

private fun historyCopyPayload(item: HistoryItem): String = when {
    item.latex.isNotBlank() && item.resultLatex.isNotBlank() -> "${item.latex} = ${item.resultLatex}"
    item.latex.isNotBlank() -> item.latex
    item.resultLatex.isNotBlank() -> item.resultLatex
    else -> item.expression
}

@Composable
private fun EmptyLibraryState(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                FilledTonalButton(
                    onClick = onAction,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(text = actionLabel)
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryCard(
    item: HistoryItem,
    strings: UiStrings,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onOpenInCalculator: (() -> Unit)?,
    onUseResult: (() -> Unit)?,
    onCopy: () -> Unit,
    onOpenInGraph: (() -> Unit)?
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState())
                ) {
                    if (item.latex.isNotBlank()) {
                        LatexView(
                            tex = item.latex,
                            textSizeSp = 18f,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Text(
                            text = item.expression,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (item.isFavorite) {
                                Icons.Rounded.Favorite
                            } else {
                                Icons.Rounded.FavoriteBorder
                            },
                            contentDescription = if (item.isFavorite) {
                                strings.removeFromFavorites
                            } else {
                                strings.addToFavorites
                            },
                            tint = if (item.isFavorite) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = strings.deleteHistoryEntry,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (item.resultLatex.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    LatexView(
                        tex = "= ${item.resultLatex}",
                        textSizeSp = 17f,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    text = "= ${item.result}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onOpenInCalculator != null || onOpenInGraph != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenInCalculator != null) {
                        FilledTonalButton(
                            onClick = onOpenInCalculator,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.openInCalculator,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (onOpenInGraph != null) {
                        OutlinedButton(
                            onClick = onOpenInGraph,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.openInGraph,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onUseResult != null) {
                    OutlinedButton(
                        onClick = onUseResult,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.useResult,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.copyLatex,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FormulaCard(
    formula: FormulaItem,
    isPt: Boolean,
    strings: UiStrings,
    onOpenInCalculator: (() -> Unit)?,
    onCopy: () -> Unit,
    onOpenInGraph: (() -> Unit)?
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalCalculusColors.current.subtleBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isPt) formula.titlePt else formula.titleEn,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = if (isPt) formula.category.labelPt else formula.category.labelEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                LatexView(
                    tex = formula.latex,
                    textSizeSp = 18f,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val desc = if (isPt) formula.descriptionPt else formula.descriptionEn
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (onOpenInCalculator != null && onOpenInGraph != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onOpenInCalculator,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Calculate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.openInCalculator,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenInGraph,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.openInGraph,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.copyLatex,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenInCalculator != null) {
                        FilledTonalButton(
                            onClick = onOpenInCalculator,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Calculate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.openInCalculator,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (onOpenInGraph != null) {
                        OutlinedButton(
                            onClick = onOpenInGraph,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.openInGraph,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onCopy,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.copyLatex,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

package com.ahmed.calculus.core.history

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createRepo(scope: TestScope, name: String): HistoryRepository {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope.backgroundScope,
            produceFile = { File(tempFolder.root, "$name.preferences_pb") }
        )
        return HistoryRepository(dataStore)
    }

    @Test
    fun addEntry_preservesFavoritesWhenExceedingMaxHistoryItems() = runTest {
        val repo = createRepo(this, "fav_preserve")

        // Add two important entries and favorite them
        repo.addEntry("d/dx (x^3)", "\\frac{d}{dx}(x^3)", "3*x^2", "3x^2", "x^3")
        repo.addEntry("integral sin(x) dx", "\\int \\sin(x)dx", "-cos(x)", "-\\cos(x)", "sin(x)")

        val initial = repo.history.first()
        assertEquals(2, initial.size)
        initial.forEach { repo.toggleFavorite(it.id) }

        val favsAfterStar = repo.favorites.first()
        assertEquals(2, favsAfterStar.size)

        // Add 130 non-favorite entries (> MAX_HISTORY_ITEMS = 120)
        for (i in 1..130) {
            repo.addEntry("x + $i", "x + $i", "$i")
        }

        val finalHistory = repo.history.first()
        assertEquals(120, finalHistory.size)

        val finalFavorites = repo.favorites.first()
        assertEquals(2, finalFavorites.size)
        assertTrue(finalFavorites.any { it.expression == "d/dx (x^3)" })
        assertTrue(finalFavorites.any { it.expression == "integral sin(x) dx" })

        // Newest non-favorite should be kept, oldest non-favorites should be evicted
        assertTrue(finalHistory.any { it.expression == "x + 130" })
        assertFalse(finalHistory.any { it.expression == "x + 1" })
    }

    @Test
    fun addEntry_deduplicatesAndPreservesFavoriteStatus() = runTest {
        val repo = createRepo(this, "dedup")
        repo.addEntry("2+2", "2+2", "4")
        val id = repo.history.first().first().id
        repo.toggleFavorite(id)

        repo.addEntry("3+3", "3+3", "6")
        repo.addEntry("2+2", "2+2", "4")

        val items = repo.history.first()
        assertEquals(2, items.size)
        assertEquals("2+2", items.first().expression)
        assertTrue(items.first().isFavorite)
    }

    @Test
    fun deleteAndClearHistory_respectKeepFavoritesFlag() = runTest {
        val repo = createRepo(this, "clear_delete")
        repo.addEntry("a", "a", "1")
        repo.addEntry("b", "b", "2")
        repo.addEntry("c", "c", "3")

        val items = repo.history.first()
        val favTarget = items.first { it.expression == "a" }
        val delTarget = items.first { it.expression == "b" }

        repo.toggleFavorite(favTarget.id)
        repo.deleteEntry(delTarget.id)
        assertEquals(2, repo.history.first().size)

        repo.clearHistory(keepFavorites = true)
        val afterKeep = repo.history.first()
        assertEquals(1, afterKeep.size)
        assertEquals("a", afterKeep.first().expression)

        repo.clearHistory(keepFavorites = false)
        assertTrue(repo.history.first().isEmpty())
    }

    @Test
    fun searchHistoryAndSearchFormulas_filterCorrectly() = runTest(UnconfinedTestDispatcher()) {
        val repo = createRepo(this, "search")
        val items = listOf(
            HistoryItem(expression = "sin(x)", result = "cos(x)"),
            HistoryItem(expression = "x^2 + 1", result = "2*x")
        )
        assertEquals(1, repo.searchHistory(items, "SIN").size)
        assertEquals(1, repo.searchHistory(items, "2*x").size)
        assertEquals(2, repo.searchHistory(items, "   ").size)

        val odeFormulas = repo.searchFormulas("", FormulaCategory.ODE)
        assertTrue(odeFormulas.isNotEmpty())
        assertTrue(odeFormulas.all { it.category == FormulaCategory.ODE })

        val laplace = repo.searchFormulas("Laplace")
        assertTrue(laplace.isNotEmpty())
    }

    @Test
    fun searchFormulas_matchesAccentedPortugueseQueriesWithoutAccentsAndMultiToken() = runTest(UnconfinedTestDispatcher()) {
        val repo = createRepo(this, "search_formulas_nfd")

        assertTrue(repo.searchFormulas("integracao").any { it.id == "calc_ibp" })
        assertTrue(repo.searchFormulas("potencia").any { it.id == "calc_power_deriv" })
        assertTrue(repo.searchFormulas("serie").any { it.id == "calc_p_series" })
        assertTrue(repo.searchFormulas("formula").any { it.id == "alg_quadratic" })
        assertTrue(repo.searchFormulas("quadratica").any { it.id == "alg_quadratic" })

        val multiToken = repo.searchFormulas("integracao partes")
        assertEquals(listOf("calc_ibp"), multiToken.map { it.id })

        val bhaskaraMulti = repo.searchFormulas("bhaskara quadratica")
        assertEquals(listOf("alg_quadratic"), bhaskaraMulti.map { it.id })

        assertTrue(repo.searchFormulas("integracao inexistente").isEmpty())
    }

    @Test
    fun searchHistory_matchesAccentedEntriesAndMultiTokenQueries() = runTest(UnconfinedTestDispatcher()) {
        val repo = createRepo(this, "search_history_nfd")
        val items = listOf(
            HistoryItem(expression = "Derivada da Potência", result = "Solução única"),
            HistoryItem(expression = "sin(x)", result = "cos(x)"),
            HistoryItem(expression = "x^2 + 1", result = "2*x")
        )

        assertEquals(1, repo.searchHistory(items, "potencia").size)
        assertEquals(1, repo.searchHistory(items, "solucao unica").size)
        assertEquals(1, repo.searchHistory(items, "potencia solucao").size)
        assertEquals(1, repo.searchHistory(items, "sin cos").size)
        assertEquals(1, repo.searchHistory(items, "x^2 2*x").size)
        assertTrue(repo.searchHistory(items, "sin 2*x").isEmpty())
    }

    @Test
    fun restoreEntry_restoresOriginalOrderAndFavoriteState() = runTest {
        val repo = createRepo(this, "restore_entry")
        repo.addEntry("first", "first", "1")
        repo.addEntry("second", "second", "2")
        repo.addEntry("third", "third", "3")

        val initial = repo.history.first()
        val middle = initial[1]
        repo.toggleFavorite(middle.id)

        val beforeDelete = repo.history.first()
        val deletedItem = beforeDelete[1]
        assertTrue(deletedItem.isFavorite)

        repo.deleteEntry(deletedItem.id)
        assertEquals(listOf("third", "first"), repo.history.first().map { it.expression })

        repo.restoreEntry(deletedItem, index = 1)
        val restored = repo.history.first()
        assertEquals(listOf("third", "second", "first"), restored.map { it.expression })
        assertEquals(deletedItem.id, restored[1].id)
        assertTrue(restored[1].isFavorite)
    }

    @Test
    fun restoreEntry_enforcesMaxHistoryItemsLimit() = runTest {
        val repo = createRepo(this, "restore_entry_limit")
        for (i in 1..120) {
            repo.addEntry("expr_$i", "expr_$i", "$i")
        }
        assertEquals(120, repo.history.first().size)

        val restoredFavorite = HistoryItem(
            id = "restored-fav",
            expression = "fav_expr",
            result = "42",
            isFavorite = true
        )
        repo.restoreEntry(restoredFavorite, index = 0)

        val afterRestore = repo.history.first()
        assertEquals(120, afterRestore.size)
        assertEquals("restored-fav", afterRestore.first().id)
        assertTrue(afterRestore.first().isFavorite)
    }

    @Test
    fun restoreHistory_restoresSnapshotOrderFavoritesAndMaxLimit() = runTest {
        val repo = createRepo(this, "restore_history")
        repo.addEntry("a", "a", "1")
        repo.addEntry("b", "b", "2")
        repo.addEntry("c", "c", "3")

        val favId = repo.history.first().first { it.expression == "b" }.id
        repo.toggleFavorite(favId)

        val snapshot = repo.history.first()
        repo.clearHistory(keepFavorites = true)
        assertEquals(listOf("b"), repo.history.first().map { it.expression })

        repo.restoreHistory(snapshot)
        val restored = repo.history.first()
        assertEquals(snapshot.map { it.id }, restored.map { it.id })
        assertEquals(snapshot.map { it.expression }, restored.map { it.expression })
        assertEquals(snapshot.map { it.isFavorite }, restored.map { it.isFavorite })

        // Verify MAX_HISTORY_ITEMS (120) enforcement with favorite preservation
        val oversizedSnapshot = buildList {
            for (i in 1..128) {
                add(
                    HistoryItem(
                        id = "snap-$i",
                        expression = "snap_$i",
                        result = "$i",
                        isFavorite = i == 127 || i == 128
                    )
                )
            }
        }
        repo.restoreHistory(oversizedSnapshot)
        val trimmed = repo.history.first()
        assertEquals(120, trimmed.size)
        assertTrue(trimmed.any { it.id == "snap-127" && it.isFavorite })
        assertTrue(trimmed.any { it.id == "snap-128" && it.isFavorite })
        assertEquals("snap-1", trimmed.first().id)
    }
}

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
}

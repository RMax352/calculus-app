package com.ahmed.calculus.core.history

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class HistoryRepositoryFlowTest {

    private val historyKey = stringPreferencesKey("history_items_json")

    private fun fakeDataStore(
        emitBlock: suspend () -> Preferences
    ): DataStore<Preferences> = object : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow {
            emit(emitBlock())
        }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            return transform(emitBlock())
        }
    }

    @Test
    fun history_decodesOnDispatchersDefaultAndParsesItems() = runBlocking {
        val callerThread = Thread.currentThread().name
        var upstreamThread = ""
        val sampleJson = """
            [
              {
                "id": "1",
                "expression": "d/dx (x^2)",
                "latex": "\\frac{d}{dx}(x^2)",
                "result": "2*x",
                "resultLatex": "2x",
                "timestampMs": 1000,
                "isFavorite": true,
                "graphableExpr": "2*x"
              },
              {
                "id": "2",
                "expression": "sin(0)",
                "latex": "\\sin(0)",
                "result": "0",
                "resultLatex": "0",
                "timestampMs": 2000,
                "isFavorite": false
              }
            ]
        """.trimIndent()

        val repo = HistoryRepository(
            fakeDataStore {
                upstreamThread = Thread.currentThread().name
                preferencesOf(historyKey to sampleJson)
            }
        )

        val items = repo.history.first()

        assertEquals(2, items.size)
        assertEquals("1", items[0].id)
        assertTrue(items[0].isFavorite)
        assertEquals("2*x", items[0].graphableExpr)
        assertEquals("2", items[1].id)
        assertEquals(null, items[1].graphableExpr)

        assertNotEquals(
            "History decoding must not run on the caller thread",
            callerThread,
            upstreamThread
        )
        assertTrue(
            "Expected Dispatchers.Default worker thread, got: $upstreamThread",
            upstreamThread.contains("DefaultDispatcher-worker")
        )
    }

    @Test
    fun history_emptyAndCorruptJson_returnsEmptyListSafely() = runBlocking {
        val emptyRepo = HistoryRepository(fakeDataStore { emptyPreferences() })
        assertEquals(emptyList<HistoryItem>(), emptyRepo.history.first())

        val corruptRepo = HistoryRepository(
            fakeDataStore { preferencesOf(historyKey to "{not valid json!!!") }
        )
        assertEquals(emptyList<HistoryItem>(), corruptRepo.history.first())
    }

    @Test
    fun history_ioException_fallsBackToEmptyList() = runBlocking {
        val failingRepo = HistoryRepository(
            fakeDataStore { throw IOException("Disk read failed") }
        )
        assertEquals(emptyList<HistoryItem>(), failingRepo.history.first())
    }
}

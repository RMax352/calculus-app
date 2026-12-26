package com.ahmed.calculus.core.text

import java.text.Normalizer
import java.util.Locale

/**
 * Pure-Kotlin accent-folding and multi-token search normalizer shared by
 * Library search (`HistoryRepository`) and Tools search (`ToolsCatalog`).
 */
object SearchNormalizer {
    private val COMBINING_DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(COMBINING_DIACRITICS_REGEX, "")
    }

    fun tokenize(query: String): List<String> {
        val normalized = normalize(query)
        if (normalized.isEmpty()) return emptyList()
        return normalized.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
    }

    fun matchesAllTokens(tokens: List<String>, fields: Iterable<String>): Boolean {
        if (tokens.isEmpty()) return true
        val haystack = buildString {
            for (field in fields) {
                if (field.isNotBlank()) {
                    append(normalize(field)).append(' ')
                }
            }
        }
        return tokens.all { token -> haystack.contains(token) }
    }

    fun matchesAllTokens(tokens: List<String>, vararg fields: String): Boolean =
        matchesAllTokens(tokens, fields.asList())
}

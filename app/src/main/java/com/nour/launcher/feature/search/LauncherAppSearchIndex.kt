package com.nour.launcher.feature.search

import com.nour.launcher.core.model.AppInfo
import java.text.Normalizer
import java.util.Locale

internal class LauncherAppSearchIndex(val apps: List<AppInfo>) {
    private val entries = apps.map { app ->
        val label = normalize(app.label)
        val words = label.split(' ').filter(String::isNotEmpty)
        Entry(app, label, words, words.joinToString("") { it.take(1) }, normalize(app.category.displayName))
    }

    fun search(query: String): List<AppInfo> {
        val phrase = normalize(query)
        if (phrase.isEmpty()) return if (query.isBlank()) apps else emptyList()

        val terms = phrase.split(' ')
        val matches = Array(Match.entries.size) { mutableListOf<AppInfo>() }
        for (entry in entries) {
            val match = when {
                entry.label == phrase -> Match.EXACT
                entry.label.startsWith(phrase) -> Match.PREFIX
                terms.all { term -> entry.words.any { it.startsWith(term) } } -> Match.WORD_PREFIX
                terms.size == 1 && phrase.length >= 2 && entry.initials.startsWith(phrase) -> Match.INITIALS
                terms.all { entry.label.contains(it) } -> Match.LABEL
                terms.all { entry.category.contains(it) } -> Match.CATEGORY
                else -> continue
            }
            matches[match.ordinal].add(entry.app)
        }
        return matches.flatMap { it }
    }

    private data class Entry(
        val app: AppInfo,
        val label: String,
        val words: List<String>,
        val initials: String,
        val category: String
    )

    private enum class Match { EXACT, PREFIX, WORD_PREFIX, INITIALS, LABEL, CATEGORY }

    private fun normalize(text: String): String =
        separators.replace(
            accents.replace(Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD), ""),
            " "
        ).trim()

    private companion object {
        val accents = Regex("\\p{M}+")
        val separators = Regex("[^\\p{L}\\p{N}]+")
    }
}

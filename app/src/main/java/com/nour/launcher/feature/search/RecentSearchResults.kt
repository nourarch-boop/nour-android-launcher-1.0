package com.nour.launcher.feature.search

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONException

internal sealed interface SearchHistoryItem {
    data class App(val key: String) : SearchHistoryItem
    data class Contact(val uri: Uri) : SearchHistoryItem
}

internal class RecentSearchResults(context: Context) {
    private val preferences = context.getSharedPreferences("nour_search_history", Context.MODE_PRIVATE)
    var items by mutableStateOf(readItems())
        private set

    fun record(item: SearchHistoryItem) {
        val updated = (listOf(item) + items.filterNot { it == item }).take(LIMIT)
        if (updated == items) return
        items = updated
        val json = JSONArray()
        updated.forEach {
            json.put(when (it) {
                is SearchHistoryItem.App -> "app:${it.key}"
                is SearchHistoryItem.Contact -> "contact:${it.uri}"
            })
        }
        preferences.edit().putString(RESULTS_KEY, json.toString()).apply()
    }

    private fun readItems(): List<SearchHistoryItem> = try {
        val json = JSONArray(preferences.getString(RESULTS_KEY, "[]"))
        (0 until minOf(json.length(), LIMIT)).mapNotNull { index ->
            val value = json.getString(index)
            when {
                value.startsWith("app:") -> SearchHistoryItem.App(value.removePrefix("app:"))
                value.startsWith("contact:") -> {
                    val uri = Uri.parse(value.removePrefix("contact:"))
                    if (uri.scheme == "content" && uri.authority == ContactsContract.AUTHORITY) {
                        SearchHistoryItem.Contact(uri)
                    } else null
                }
                else -> null
            }
        }.distinct()
    } catch (_: JSONException) {
        emptyList()
    }

    companion object {
        const val LIMIT = 4
        private const val RESULTS_KEY = "items"
    }
}

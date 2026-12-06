package com.nour.launcher.feature.search

import android.content.ContentResolver
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class SearchContact(val name: String, val lookupUri: Uri)

internal class LauncherContactSearch(private val resolver: ContentResolver) {
    suspend fun search(query: String): List<SearchContact> = withContext(Dispatchers.IO) {
        val term = query.trim()
        if (term.isEmpty()) return@withContext emptyList()

        val isPhoneQuery = term.any(Char::isDigit) && term.all {
            it.isDigit() || it.isWhitespace() || it in "+-()."
        }
        val uri = if (isPhoneQuery) Phone.CONTENT_URI else Contacts.CONTENT_FILTER_URI.buildUpon().appendPath(term).build()
        val idColumn = if (isPhoneQuery) Phone.CONTACT_ID else Contacts._ID
        val projection = arrayOf(idColumn, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY)
        val digits = if (isPhoneQuery) phoneDigits(term) else null
        val selection = if (digits != null) {
            "(${Phone.NORMALIZED_NUMBER} LIKE ? OR ${Phone.NORMALIZED_NUMBER} IS NULL)"
        } else null

        try {
            resolver.query(
                uri,
                if (isPhoneQuery) projection + Phone.NUMBER else projection,
                selection,
                digits?.let { arrayOf("%$it%") },
                "${Contacts.SORT_KEY_PRIMARY} ASC"
            )?.use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        ensureActive()
                        if (digits != null && !phoneDigits(cursor.getString(3).orEmpty()).contains(digits)) continue
                        val lookup = Contacts.getLookupUri(cursor.getLong(0), cursor.getString(1)) ?: continue
                        val name = cursor.getString(2)?.takeIf(String::isNotBlank) ?: continue
                        putIfAbsent(lookup, SearchContact(name, lookup))
                    }
                }.values.toList()
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun phoneDigits(number: String): String = buildString(number.length) {
        for (character in number) {
            val digit = character.digitToIntOrNull() ?: continue
            append(digit)
        }
    }
}

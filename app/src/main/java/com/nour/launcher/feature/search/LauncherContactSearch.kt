package com.nour.launcher.feature.search

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class SearchContact(val name: String, val lookupUri: Uri, val thumbnailUri: Uri?)

internal class LauncherContactSearch(private val resolver: ContentResolver) {
    suspend fun search(query: String): List<SearchContact> = withContext(Dispatchers.IO) {
        val term = query.trim()
        if (term.isEmpty()) return@withContext emptyList()

        val isPhoneQuery = term.any(Char::isDigit) && term.all {
            it.isDigit() || it.isWhitespace() || it in "+-()."
        }
        val uri = if (isPhoneQuery) Phone.CONTENT_URI else Contacts.CONTENT_FILTER_URI.buildUpon().appendPath(term).build()
        val idColumn = if (isPhoneQuery) Phone.CONTACT_ID else Contacts._ID
        val projection = arrayOf(idColumn, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI)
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
                val idIndex = cursor.getColumnIndexOrThrow(idColumn)
                val lookupIndex = cursor.getColumnIndexOrThrow(Contacts.LOOKUP_KEY)
                val nameIndex = cursor.getColumnIndexOrThrow(Contacts.DISPLAY_NAME_PRIMARY)
                val photoIndex = cursor.getColumnIndexOrThrow(Contacts.PHOTO_THUMBNAIL_URI)
                val numberIndex = if (isPhoneQuery) cursor.getColumnIndexOrThrow(Phone.NUMBER) else -1
                buildMap {
                    while (cursor.moveToNext()) {
                        ensureActive()
                        if (digits != null && !phoneDigits(cursor.getString(numberIndex).orEmpty()).contains(digits)) continue
                        val lookup = Contacts.getLookupUri(cursor.getLong(idIndex), cursor.getString(lookupIndex)) ?: continue
                        val name = cursor.getString(nameIndex)?.takeIf(String::isNotBlank) ?: continue
                        val photo = cursor.getString(photoIndex)?.let(Uri::parse)?.takeIf { it.scheme == "content" }
                        putIfAbsent(lookup, SearchContact(name, lookup, photo))
                    }
                }.values.toList()
            }.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    suspend fun resolveRecentContacts(uris: List<Uri>): Map<Uri, SearchContact> = withContext(Dispatchers.IO) {
        val projection = arrayOf(Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_THUMBNAIL_URI)
        try {
            buildMap {
                for (uri in uris) {
                    ensureActive()
                    resolver.query(uri, projection, null, null, null)?.use { cursor ->
                        if (!cursor.moveToFirst()) return@use
                        val name = cursor.getString(0)?.takeIf(String::isNotBlank) ?: return@use
                        val photo = cursor.getString(1)?.let(Uri::parse)?.takeIf { it.scheme == "content" }
                        put(uri, SearchContact(name, uri, photo))
                    }
                }
            }
        } catch (_: SecurityException) {
            emptyMap()
        }
    }

    suspend fun loadPhoto(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val largestSide = maxOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize((largestSide / 144).coerceAtLeast(1))
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun phoneDigits(number: String): String = buildString(number.length) {
        for (character in number) {
            val digit = character.digitToIntOrNull() ?: continue
            append(digit)
        }
    }
}

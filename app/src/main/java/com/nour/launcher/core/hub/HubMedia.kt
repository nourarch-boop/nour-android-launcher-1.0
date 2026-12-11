package com.nour.launcher.core.hub

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Icon
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

const val HUB_MEDIA_IMAGE = "image"
const val HUB_MEDIA_STICKER = "sticker"

/** A picture an app attached to a notification: a file the system lends the Hub, a bitmap, or an icon. */
internal class HubMediaSource(
    val uri: Uri? = null,
    val bitmap: Bitmap? = null,
    val icon: Icon? = null
)

internal data class HubSavedMedia(val name: String, val kind: String, val width: Int, val height: Int)

/**
 * Keeps the photos and stickers apps attach to their notifications.
 *
 * Android lends a notification's pictures to the Hub only while the notification is showing,
 * so each one is copied the moment it arrives. Stickers and GIFs are kept as they are (with
 * their animation); large photos are shrunk. Files live in the no-backup folder and are
 * deleted with their messages.
 */
class HubMediaStore internal constructor(private val context: Context) {
    private val directory = File(context.noBackupFilesDir, "hub_media")

    /** Saved pictures by message, read from the file names once (name = id.kind.width.height). */
    private val known: MutableMap<String, HubSavedMedia> by lazy {
        ConcurrentHashMap<String, HubSavedMedia>().also { map ->
            directory.listFiles()?.forEach { file -> parse(file.name)?.let { map[file.name.substringBefore('.')] = it } }
        }
    }

    fun file(name: String): File = File(directory, name)

    /** Copies the picture for one message; returns null when the app's file can't be read or isn't a picture. */
    internal fun save(dedupeKey: String, source: HubMediaSource): HubSavedMedia? {
        val id = sha1(dedupeKey)
        known[id]?.let { if (file(it.name).exists()) return it }
        directory.mkdirs()
        return try {
            when {
                source.uri != null -> saveUri(id, source.uri)
                source.bitmap != null -> saveBitmap(id, source.bitmap)
                source.icon != null -> saveIcon(id, source.icon)
                else -> null
            }
        } catch (e: Exception) {
            // Any app's file can be missing, unreadable or malformed: the message is kept without its picture.
            Log.w(TAG, "Couldn't keep a picture", e)
            null
        }
    }

    /** Deletes pictures whose messages are gone. Skips files from the last few minutes, still being stored. */
    internal fun sweep(inUse: Set<String>) {
        val cutoff = System.currentTimeMillis() - SWEEP_GRACE_MS
        directory.listFiles()?.forEach { file ->
            if (file.name !in inUse && file.lastModified() < cutoff) {
                file.delete()
                known.remove(file.name.substringBefore('.'))
            }
        }
    }

    private fun saveUri(id: String, uri: Uri): HubSavedMedia? {
        val bytes = context.contentResolver.openInputStream(uri)?.use(::readCapped) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null // a video, voice note or document
        val mime = bounds.outMimeType.orEmpty()
        var width = bounds.outWidth
        var height = bounds.outHeight
        if (mime == "image/jpeg" || mime == "image/heif" || mime == "image/heic") {
            // Phone photos are often stored sideways with a rotation tag; the Hub shows them upright.
            val orientation = runCatching {
                ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            if (orientation in sidewaysOrientations) width = height.also { height = width }
        }
        val longEdge = max(width, height)
        val animatedOrSticker = mime == "image/webp" || mime == "image/gif"
        val kind = if (mime == "image/webp" && longEdge <= STICKER_MAX_EDGE) HUB_MEDIA_STICKER else HUB_MEDIA_IMAGE
        Log.d(TAG, "Keeping a $kind ($mime ${width}x$height) from ${uri.authority}")
        if (animatedOrSticker || (bytes.size <= MAX_RAW_BYTES && longEdge <= MAX_EDGE)) {
            return write(id, kind, width, height) { it.write(bytes) }
        }
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = MAX_EDGE.toFloat() / max(info.size.width, info.size.height)
            if (scale < 1f) {
                decoder.setTargetSize((info.size.width * scale).roundToInt(), (info.size.height * scale).roundToInt())
            }
        }
        return saveBitmap(id, bitmap)
    }

    private fun saveIcon(id: String, icon: Icon): HubSavedMedia? {
        if (icon.type == Icon.TYPE_URI || icon.type == Icon.TYPE_URI_ADAPTIVE_BITMAP) return saveUri(id, icon.uri)
        val bitmap = icon.loadDrawable(context)?.toBitmap() ?: return null
        return saveBitmap(id, bitmap)
    }

    private fun saveBitmap(id: String, source: Bitmap): HubSavedMedia? {
        if (source.width <= 0 || source.height <= 0) return null
        var bitmap = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
        val scale = MAX_EDGE.toFloat() / max(bitmap.width, bitmap.height)
        if (scale < 1f) {
            bitmap = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).roundToInt(), (bitmap.height * scale).roundToInt(), true)
        }
        val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG
        val encoded = ByteArrayOutputStream().also { bitmap.compress(format, 85, it) }.toByteArray()
        return write(id, HUB_MEDIA_IMAGE, bitmap.width, bitmap.height) { it.write(encoded) }
    }

    private inline fun write(id: String, kind: String, width: Int, height: Int, body: (OutputStream) -> Unit): HubSavedMedia {
        val saved = HubSavedMedia("$id.$kind.$width.$height", kind, width, height)
        val temp = File(directory, "$id.${Thread.currentThread().id}.tmp")
        temp.outputStream().use(body)
        if (!temp.renameTo(file(saved.name))) {
            temp.delete()
            throw IOException("Couldn't store ${saved.name}")
        }
        known[id] = saved
        return saved
    }

    private fun readCapped(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_READ_BYTES) return null
        }
        return out.toByteArray()
    }

    private fun parse(name: String): HubSavedMedia? {
        val parts = name.split('.')
        if (parts.size != 4) return null
        val width = parts[2].toIntOrNull() ?: return null
        val height = parts[3].toIntOrNull() ?: return null
        return HubSavedMedia(name, parts[1], width, height)
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "NourHubMedia"
        const val MAX_EDGE = 1600
        const val STICKER_MAX_EDGE = 1024
        const val MAX_RAW_BYTES = 1_500_000
        const val MAX_READ_BYTES = 25 * 1024 * 1024
        const val SWEEP_GRACE_MS = 10L * 60 * 1000
        val sidewaysOrientations = setOf(
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE
        )
    }
}

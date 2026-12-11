package com.nour.launcher.feature.settings

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.ImageDecoder
import android.net.Uri
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.input.pointer.pointerInput
import com.nour.launcher.core.model.LauncherSettingsState
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun wallpaperImage(s: LauncherSettingsState): ImageBitmap? {
    val ctx = LocalContext.current
    val original by key(s.wallpaperUri) { produceState<Bitmap?>(null) {
        value = null
        if (s.wallpaperUri.isNotEmpty()) value = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, Uri.parse(s.wallpaperUri))) { decoder, info, _ ->
                val scale = minOf(1f, 2400f / maxOf(info.size.width,info.size.height))
                decoder.setTargetSize((info.size.width*scale).roundToInt().coerceAtLeast(1),(info.size.height*scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            } }.getOrNull()
        }
    } }
    val bitmap = original ?: return null
    val blurred by key(bitmap, s.wallpaperBlur) { produceState<Bitmap?>(null) {
        value = if (s.wallpaperBlur == 0f) bitmap else withContext(Dispatchers.Default) {
            val scale = minOf(1f, 720f / maxOf(bitmap.width, bitmap.height))
            val scaled = android.graphics.Bitmap.createScaledBitmap(bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1), true)
            val result = android.graphics.Bitmap.createBitmap(scaled.width, scaled.height, android.graphics.Bitmap.Config.ARGB_8888)
            val rs = android.renderscript.RenderScript.create(ctx.applicationContext)
            try {
                val input = android.renderscript.Allocation.createFromBitmap(rs, scaled)
                val output = android.renderscript.Allocation.createTyped(rs, input.type)
                val blur = android.renderscript.ScriptIntrinsicBlur.create(rs, android.renderscript.Element.U8_4(rs))
                try {
                    blur.setRadius((25f * s.wallpaperBlur).coerceIn(.1f, 25f))
                    blur.setInput(input)
                    blur.forEach(output)
                    output.copyTo(result)
                } finally {
                    blur.destroy()
                    output.destroy()
                    input.destroy()
                }
            } finally {
                rs.destroy()
            }
            result
        }
    } }
    return remember(blurred) { blurred?.asImageBitmap() }
}

private fun wallpaperBounds(photo: ImageBitmap, width: Int, height: Int, s: LauncherSettingsState): Rect {
    val scale = maxOf(width.toFloat() / photo.width, height.toFloat() / photo.height)
    val zoom = 1f + 2f * s.wallpaperZoom
    val w = (if (s.wallpaperStretch) width.toFloat() else photo.width * scale) * zoom
    val h = (if (s.wallpaperStretch) height.toFloat() else photo.height * scale) * zoom
    val x = ((width - w) * s.wallpaperX).roundToInt()
    val y = ((height - h) * s.wallpaperY).roundToInt()
    return Rect(x, y, x + w.roundToInt().coerceAtLeast(1), y + h.roundToInt().coerceAtLeast(1))
}

@Composable
internal fun WallpaperPhoto(photo: ImageBitmap, s: LauncherSettingsState) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val bounds = wallpaperBounds(photo, size.width.roundToInt(), size.height.roundToInt(), s)
        clipRect {
            drawImage(photo, dstOffset = IntOffset(bounds.left, bounds.top),
                dstSize = IntSize(bounds.width(), bounds.height()))
        }
    }
}

private val wallpaperWrite = Mutex()

private suspend fun applyHomeWallpaper(ctx: android.content.Context, photo: ImageBitmap, s: LauncherSettingsState) {
    val window = ctx.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
    val width = window.width()
    val height = window.height()
    withContext(Dispatchers.IO) {
        wallpaperWrite.withLock {
            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                android.graphics.Canvas(output).drawBitmap(photo.asAndroidBitmap(), null,
                    wallpaperBounds(photo, width, height, s),
                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                val id = WallpaperManager.getInstance(ctx).setBitmap(output, null, false, WallpaperManager.FLAG_SYSTEM)
                if (id <= 0) throw java.io.IOException("Android declined the wallpaper update")
            } finally { output.recycle() }
        }
    }
}

@Composable
internal fun WallpaperPreview(photo: ImageBitmap?, s: LauncherSettingsState, focus: (Float, Float, Float) -> Unit) {
    val config = LocalConfiguration.current
    var x by remember(s.wallpaperUri, s.wallpaperX) { mutableFloatStateOf(s.wallpaperX) }
    var y by remember(s.wallpaperUri, s.wallpaperY) { mutableFloatStateOf(s.wallpaperY) }
    var zoom by remember(s.wallpaperUri, s.wallpaperZoom) { mutableFloatStateOf(s.wallpaperZoom) }
    val save by rememberUpdatedState(focus)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.height((config.screenHeightDp * (if (config.screenHeightDp >= 600) .54f else .36f)).dp)
            .aspectRatio(config.screenWidthDp.toFloat() / config.screenHeightDp)
            .background(Color.DarkGray).pointerInput(photo, s.wallpaperStretch, s.wallpaperZoom, s.wallpaperX, s.wallpaperY) {
                val image = photo ?: return@pointerInput
                val scale = maxOf(size.width.toFloat()/image.width, size.height.toFloat()/image.height)
                val baseW = if (s.wallpaperStretch) size.width.toFloat() else image.width * scale
                val baseH = if (s.wallpaperStretch) size.height.toFloat() else image.height * scale
                awaitEachGesture {
                    awaitFirstDown()
                    var changed = false
                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        val pinch = event.calculateZoom()
                        if (pan != androidx.compose.ui.geometry.Offset.Zero || pinch != 1f) {
                            val center = event.calculateCentroid(useCurrent = false)
                            val oldScale = 1f + 2f * zoom
                            val newScale = (oldScale * pinch).coerceIn(1f, 3f)
                            fun anchor(old: Float, base: Float, viewport: Int, pivot: Float, delta: Float): Float {
                                val overflow = base * newScale - viewport
                                if (overflow < .01f) return old
                                val coordinate = pivot + old * (base * oldScale - viewport)
                                return ((coordinate * newScale / oldScale - pivot - delta) / overflow).coerceIn(0f, 1f)
                            }
                            x = anchor(x, baseW, size.width, center.x, pan.x)
                            y = anchor(y, baseH, size.height, center.y, pan.y)
                            zoom = (newScale - 1f) / 2f
                            event.changes.forEach { it.consume() }
                            changed = true
                        }
                    } while (event.changes.any { it.pressed })
                    if (changed) save(x, y, zoom)
                }
            }, contentAlignment = Alignment.Center) {
            if (photo != null) WallpaperPhoto(photo, s.copy(wallpaperX=x, wallpaperY=y, wallpaperZoom=zoom)) else Text(if(s.wallpaperUri.isEmpty()) "System wallpaper" else "Loading photo", color=Color.White)
        }
    }
}

@Composable
internal fun WallpaperOptions(s: LauncherSettingsState, photo: ImageBitmap?, update: ((LauncherSettingsState)->LauncherSettingsState)->Unit) {
    val ctx=LocalContext.current
    val scope = rememberCoroutineScope()
    var applying by remember { mutableStateOf(false) }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            update { it.copy(wallpaperUri=uri.toString(),wallpaperZoom=0f,wallpaperX=.5f,wallpaperY=.5f) }
        }.onFailure { Toast.makeText(ctx,"Could not open this photo",Toast.LENGTH_SHORT).show() }
    }
    SettingsCard("Wallpaper") {
        Text("Home follows your Android wallpaper, including photos set in Nour Photos.", color = Color.White)
        TextButton(onClick={ pick.launch(arrayOf("image/*")) }) { Text("Choose photo") }
        if(s.wallpaperUri.isNotEmpty()) {
            Button(enabled = photo != null && !applying, onClick = {
                val selected = photo ?: return@Button
                if (applying) return@Button
                applying = true
                scope.launch {
                    try {
                        applyHomeWallpaper(ctx, selected, s)
                        Toast.makeText(ctx, "Home wallpaper set", Toast.LENGTH_SHORT).show()
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        android.util.Log.w("HomeWallpaper", "Could not apply Home wallpaper", error)
                        Toast.makeText(ctx, "Could not set the Home wallpaper", Toast.LENGTH_SHORT).show()
                    } finally { applying = false }
                }
            }) { Text(if (applying) "Setting wallpaper…" else "Set Home wallpaper") }
            Row {
                TextButton(onClick={ update { it.copy(wallpaperStretch=false) } }) { Text(if(!s.wallpaperStretch) "✓ Crop" else "Crop") }
                TextButton(onClick={ update { it.copy(wallpaperStretch=true) } }) { Text(if(s.wallpaperStretch) "✓ Stretch" else "Stretch") }
            }
            Text("Pinch to zoom. Drag the photo to frame your wallpaper.", color=Color.White)
            KnobControlRow("Zoom","%.1f×".format(1+2*s.wallpaperZoom),s.wallpaperZoom) { v -> update { it.copy(wallpaperZoom=v) } }
            KnobControlRow("Blur","${(100*s.wallpaperBlur).roundToInt()}%",s.wallpaperBlur) { v -> update { it.copy(wallpaperBlur=v) } }
            TextButton(onClick={ update { it.copy(wallpaperUri="",wallpaperBlur=0f) } }) { Text("Clear photo selection") }
        }
    }
}

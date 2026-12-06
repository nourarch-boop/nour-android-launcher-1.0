package com.nour.launcher.feature.settings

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.input.pointer.pointerInput
import com.nour.launcher.core.model.LauncherSettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun wallpaperImage(s: LauncherSettingsState): ImageBitmap? {
    val ctx = LocalContext.current
    val original by produceState<android.graphics.Bitmap?>(null,s.wallpaperUri) {
        value = null
        if (s.wallpaperUri.isNotEmpty()) value = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, Uri.parse(s.wallpaperUri))) { decoder, info, _ ->
                val scale = minOf(1f, 2400f / maxOf(info.size.width,info.size.height))
                decoder.setTargetSize((info.size.width*scale).roundToInt().coerceAtLeast(1),(info.size.height*scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            } }.getOrNull()
        }
    }
    val bitmap = original ?: return null
    val blurred by produceState(bitmap, bitmap, s.wallpaperBlur) {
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
    }
    return remember(blurred) { blurred.asImageBitmap() }
}

@Composable
internal fun WallpaperPhoto(photo: ImageBitmap, s: LauncherSettingsState) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val zoom = 1f + 2f * s.wallpaperZoom
        val scale = maxOf(size.width / photo.width, size.height / photo.height)
        val width = (if (s.wallpaperStretch) size.width else photo.width * scale) * zoom
        val height = (if (s.wallpaperStretch) size.height else photo.height * scale) * zoom
        drawContext.canvas.save()
        try {
            drawContext.canvas.clipRect(0f, 0f, size.width, size.height)
            drawImage(photo, dstOffset = IntOffset(((size.width-width)*s.wallpaperX).roundToInt(),
                ((size.height-height)*s.wallpaperY).roundToInt()),
                dstSize = IntSize(width.roundToInt().coerceAtLeast(1), height.roundToInt().coerceAtLeast(1)))
        } finally { drawContext.canvas.restore() }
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
internal fun WallpaperOptions(s: LauncherSettingsState, update: ((LauncherSettingsState)->LauncherSettingsState)->Unit) {
    val ctx=LocalContext.current
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            update { it.copy(wallpaperUri=uri.toString(),wallpaperZoom=0f,wallpaperX=.5f,wallpaperY=.5f) }
        }.onFailure { Toast.makeText(ctx,"Could not open this photo",Toast.LENGTH_SHORT).show() }
    }
    SettingsCard("Wallpaper") {
        TextButton(onClick={ pick.launch(arrayOf("image/*")) }) { Text("Choose photo") }
        if(s.wallpaperUri.isNotEmpty()) {
            Row {
                TextButton(onClick={ update { it.copy(wallpaperStretch=false) } }) { Text(if(!s.wallpaperStretch) "✓ Crop" else "Crop") }
                TextButton(onClick={ update { it.copy(wallpaperStretch=true) } }) { Text(if(s.wallpaperStretch) "✓ Stretch" else "Stretch") }
            }
            Text("Pinch to zoom. Drag the photo to frame your wallpaper.", color=Color.White)
            KnobControlRow("Zoom","%.1f×".format(1+2*s.wallpaperZoom),s.wallpaperZoom) { v -> update { it.copy(wallpaperZoom=v) } }
            KnobControlRow("Blur","${(100*s.wallpaperBlur).roundToInt()}%",s.wallpaperBlur) { v -> update { it.copy(wallpaperBlur=v) } }
            TextButton(onClick={ update { it.copy(wallpaperUri="",wallpaperBlur=0f) } }) { Text("Use system wallpaper") }
        }
    }
}

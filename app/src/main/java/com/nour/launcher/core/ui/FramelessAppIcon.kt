package com.nour.launcher.core.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nour.launcher.core.model.HomeStylePreset
import com.nour.launcher.core.model.IconShape
import kotlin.math.roundToInt

private val satinIconShape = GenericShape { size, _ ->
    // A continuous corner meets each straight edge tangentially.
    val w = size.width
    val h = size.height
    moveTo(w * 0.27f, 0f)
    lineTo(w * 0.73f, 0f)
    cubicTo(w * 0.94f, 0f, w, h * 0.06f, w, h * 0.27f)
    lineTo(w, h * 0.73f)
    cubicTo(w, h * 0.94f, w * 0.94f, h, w * 0.73f, h)
    lineTo(w * 0.27f, h)
    cubicTo(w * 0.06f, h, 0f, h * 0.94f, 0f, h * 0.73f)
    lineTo(0f, h * 0.27f)
    cubicTo(0f, h * 0.06f, w * 0.06f, 0f, w * 0.27f, 0f)
    close()
}

@Composable
fun FramelessAppIcon(
    drawable: Drawable?,
    contentDescription: String,
    widthPx: Int,
    heightPx: Int,
    iconShape: IconShape,
    homeStyle: HomeStylePreset,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val cleanClassic = homeStyle == HomeStylePreset.CLEAN_CLASSIC
    val squareSize = minOf(widthPx, heightPx)
    val renderWidth = if (cleanClassic) squareSize else widthPx
    val renderHeight = if (cleanClassic) squareSize else heightPx
    val widthDp = with(density) { renderWidth.toDp() }
    val heightDp = with(density) { renderHeight.toDp() }

    val shape = remember(iconShape, homeStyle) {
        when {
            cleanClassic -> satinIconShape
            iconShape == IconShape.ROUNDED_CIRCLE -> CircleShape
            else -> RoundedCornerShape(percent = 23)
        }
    }

    val bitmap: ImageBitmap? = remember(drawable, renderWidth, renderHeight, homeStyle) {
        drawable?.cachedIcon(
            w = renderWidth.coerceIn(64, 256),
            h = renderHeight.coerceIn(64, 256),
            style = homeStyle
        )
    }

    val tintFilter = remember(homeStyle, accentColor) {
        if (homeStyle == HomeStylePreset.COLOR_PLATE_MINIMAL) {
            ColorFilter.tint(accentColor)
        } else {
            null
        }
    }

    val boxMod = modifier
        .size(width = widthDp, height = heightDp)
        .then(if (cleanClassic && bitmap != null) Modifier.shadow(2.dp, shape, clip = false) else Modifier)
        .clip(shape)

    Box(
        modifier = boxMod,
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                colorFilter = tintFilter,
                modifier = Modifier.size(width = widthDp, height = heightDp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = contentDescription,
                tint = accentColor,
                modifier = Modifier.size(widthDp * 0.72f)
            )
        }
    }
}

private data class IconBitmapKey(
    val drawable: Drawable,
    val width: Int,
    val height: Int,
    val cleanClassic: Boolean
)

// Share rendered icons between the workspace, the drawer, and repeated drawer openings.
private val iconBitmaps = object : LruCache<IconBitmapKey, ImageBitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: IconBitmapKey, value: ImageBitmap): Int =
        value.width * value.height * 4
}

internal fun clearIconBitmapCache() {
    iconBitmaps.evictAll()
}

private fun Drawable.cachedIcon(w: Int, h: Int, style: HomeStylePreset): ImageBitmap {
    val key = IconBitmapKey(
        drawable = this,
        width = w,
        height = h,
        cleanClassic = style == HomeStylePreset.CLEAN_CLASSIC
    )
    return iconBitmaps[key] ?: renderForStyle(w, h, style).also { iconBitmaps.put(key, it) }
}

private fun Drawable.renderForStyle(w: Int, h: Int, style: HomeStylePreset): ImageBitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)

    val cleanClassic = style == HomeStylePreset.CLEAN_CLASSIC
    if (this is AdaptiveIconDrawable) {
        // Draw unmasked adaptive layers at their normal viewport scale.
        val padW = (w * 0.25f).toInt()
        val padH = (h * 0.25f).toInt()
        val layerBounds = Rect(-padW, -padH, w + padW, h + padH)
        if (cleanClassic) {
            canvas.drawColor(0xFF283548.toInt())
            background?.drawWithin(canvas, layerBounds)
            canvas.applySatinLighting(w, h)
        }
        val artwork = foreground
        if (artwork != null) artwork.drawWithin(canvas, layerBounds)
        else drawWithin(canvas, Rect(0, 0, w, h))
    } else if (cleanClassic) {
        canvas.drawColor(0xFF283548.toInt())
        canvas.applySatinLighting(w, h)
        val artWidth = intrinsicWidth.takeIf { it > 0 } ?: w
        val artHeight = intrinsicHeight.takeIf { it > 0 } ?: h
        val scale = 0.76f * minOf(w.toFloat() / artWidth, h.toFloat() / artHeight)
        val width = (artWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (artHeight * scale).roundToInt().coerceAtLeast(1)
        val left = (w - width) / 2
        val top = (h - height) / 2
        drawWithin(canvas, Rect(left, top, left + width, top + height))
    } else {
        drawWithin(canvas, Rect(0, 0, w, h))
    }

    return bmp.asImageBitmap()
}

private fun Drawable.drawWithin(canvas: AndroidCanvas, target: Rect) {
    val previous = copyBounds()
    try {
        bounds = target
        draw(canvas)
    } finally {
        bounds = previous
    }
}

private fun AndroidCanvas.applySatinLighting(width: Int, height: Int) {
    val paint = Paint().apply {
        shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            0x18FFFFFF, 0x16000000, Shader.TileMode.CLAMP
        )
    }
    drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
}

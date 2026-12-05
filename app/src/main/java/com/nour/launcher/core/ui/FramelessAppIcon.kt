package com.nour.launcher.core.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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

/**
 * Adaptive Icon Renderer tailored per Home Style Preset:
 * - Option 1 (CLEAN_CLASSIC): True full-bleed iPhone-style squircle icons (renders AdaptiveIcon
 *   background + foreground scaled 1.5x to eliminate OEM circular cutouts, clipped to ~22.5% squircle).
 * - Option 2 (COLOR_PLATE_MINIMAL): Frameless foreground glyph tinted in the active Color Plate.
 * - Option 3 (GOOGLE_NATIVE_FRAMELESS): Frameless full-color foreground artwork (strips backing plate).
 */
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
    val widthDp = with(density) { widthPx.toDp() }
    val heightDp = with(density) { heightPx.toDp() }

    val shape = remember(iconShape, homeStyle) {
        when {
            homeStyle == HomeStylePreset.CLEAN_CLASSIC && iconShape == IconShape.ROUNDED_SQUARE ->
                RoundedCornerShape(percent = 23)
            iconShape == IconShape.ROUNDED_CIRCLE -> CircleShape
            else -> RoundedCornerShape(percent = 23)
        }
    }

    val bitmap: ImageBitmap? = remember(drawable, widthPx, heightPx, homeStyle) {
        drawable?.cachedIcon(
            w = widthPx.coerceIn(64, 256),
            h = heightPx.coerceIn(64, 256),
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

    val boxMod = if (homeStyle == HomeStylePreset.CLEAN_CLASSIC) {
        modifier
            .size(width = widthDp, height = heightDp)
            .shadow(elevation = 6.dp, shape = shape, clip = false)
            .clip(shape)
    } else {
        modifier
            .size(width = widthDp, height = heightDp)
            .clip(shape)
    }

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
    val drawBackground: Boolean
)

// Share rendered icons between the workspace, the drawer, and repeated drawer openings.
private val iconBitmaps = object : LruCache<IconBitmapKey, ImageBitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: IconBitmapKey, value: ImageBitmap): Int =
        value.width * value.height * 4
}

private fun Drawable.cachedIcon(w: Int, h: Int, style: HomeStylePreset): ImageBitmap {
    val key = IconBitmapKey(
        drawable = this,
        width = w,
        height = h,
        drawBackground = this is AdaptiveIconDrawable && style == HomeStylePreset.CLEAN_CLASSIC
    )
    return iconBitmaps[key] ?: renderForStyle(w, h, style).also { iconBitmaps.put(key, it) }
}

private fun Drawable.renderForStyle(w: Int, h: Int, style: HomeStylePreset): ImageBitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)

    if (this is AdaptiveIconDrawable) {
        // Android AdaptiveIcon safe zone is 72/108 -> scale 1.5x around center to fill full iPhone squircle cleanly
        val padW = (w * 0.25f).toInt()
        val padH = (h * 0.25f).toInt()
        val left = -padW
        val top = -padH
        val right = w + padW
        val bottom = h + padH

        when (style) {
            HomeStylePreset.CLEAN_CLASSIC -> {
                // Full-bleed iPhone squircle: draw both background and foreground without OEM circle mask
                background?.let { bg ->
                    bg.setBounds(left, top, right, bottom)
                    bg.draw(canvas)
                }
                foreground?.let { fg ->
                    fg.setBounds(left, top, right, bottom)
                    fg.draw(canvas)
                }
            }

            HomeStylePreset.COLOR_PLATE_MINIMAL,
            HomeStylePreset.GOOGLE_NATIVE_FRAMELESS -> {
                // Frameless: render only foreground artwork on transparent background (no white/colored box)
                val fg = foreground
                if (fg != null) {
                    fg.setBounds(left, top, right, bottom)
                    fg.draw(canvas)
                } else {
                    setBounds(0, 0, w, h)
                    draw(canvas)
                }
            }
        }
    } else {
        setBounds(0, 0, w, h)
        draw(canvas)
    }

    return bmp.asImageBitmap()
}

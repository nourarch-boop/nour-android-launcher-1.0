package com.nour.launcher.feature.prehome

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.drawToBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal data class WidgetThumbnail(val image: ImageBitmap?, val isPreview: Boolean)

@Composable
internal fun WidgetPickerThumbnail(
    provider: AppWidgetProviderInfo,
    label: String,
    cache: MutableMap<String, WidgetThumbnail>
) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { 100.dp.roundToPx() }
    val key = provider.provider.flattenToString()
    val thumbnail by produceState(cache[key], key, pixels) {
        if (value == null) {
            val layoutPreview = loadLayoutThumbnail(context, provider, pixels)
            val loaded = if (layoutPreview != null) {
                WidgetThumbnail(layoutPreview, isPreview = true)
            } else {
                withContext(Dispatchers.IO) { loadImageThumbnail(context, provider, pixels) }
            }
            cache[key] = loaded
            value = loaded
        }
    }

    Box(
        Modifier.size(width = 94.dp, height = 64.dp)
            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        val image = thumbnail?.image
        if (image != null) {
            val isPreview = thumbnail?.isPreview == true
            Image(
                image,
                contentDescription = if (isPreview) "Preview of $label" else null,
                modifier = if (isPreview) Modifier.fillMaxSize() else Modifier.size(32.dp)
            )
        } else {
            Icon(Icons.Rounded.Widgets, contentDescription = null, tint = Color.White.copy(alpha = 0.56f))
        }
    }
}

private fun loadLayoutThumbnail(
    context: Context,
    provider: AppWidgetProviderInfo,
    pixels: Int
): ImageBitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || provider.previewLayout == 0) return null
    return runCatching {
        val parent = FrameLayout(context)
        val view = RemoteViews(provider.provider.packageName, provider.previewLayout).apply(context, parent)
        val width = provider.minWidth.coerceIn(pixels, pixels * 3)
        val height = provider.minHeight.coerceIn(pixels / 2, pixels * 2)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        view.drawToBitmap().asImageBitmap()
    }.getOrNull()
}

private fun loadImageThumbnail(
    context: Context,
    provider: AppWidgetProviderInfo,
    pixels: Int
): WidgetThumbnail {
    val preview = runCatching { provider.loadPreviewImage(context, 0) }.getOrNull()
    val drawable = preview ?: runCatching { provider.loadIcon(context, 0) }.getOrNull()
    val bitmap = drawable?.let {
        runCatching {
            val width = it.intrinsicWidth.coerceAtLeast(1)
            val height = it.intrinsicHeight.coerceAtLeast(1)
            val scale = pixels.toFloat() / maxOf(width, height)
            it.toBitmap(
                (width * scale).roundToInt().coerceAtLeast(1),
                (height * scale).roundToInt().coerceAtLeast(1)
            ).asImageBitmap()
        }.getOrNull()
    }
    return WidgetThumbnail(bitmap, isPreview = preview != null)
}

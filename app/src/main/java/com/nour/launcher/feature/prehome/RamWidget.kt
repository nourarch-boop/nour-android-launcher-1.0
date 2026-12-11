package com.nour.launcher.feature.prehome

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.feature.settings.SeedColorPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.util.Locale
import kotlin.math.*

private data class DeviceLevels(val battery: Int? = null, val ram: Int? = null, val power: String = "BATTERY")

private fun deviceLevels(context: Context) = flow {
    val manager = context.getSystemService(ActivityManager::class.java)
    val mem = ActivityManager.MemoryInfo()
    val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    while (true) {
        val battery = context.registerReceiver(null, filter)
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 0) ?: 0
        val present = battery?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true
        val percent = if (present && scale > 0 && level in 0..scale) (100.0 * level / scale).roundToInt() else null
        val power = when {
            !present -> "NO BATTERY"
            battery?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING -> "CHARGING"
            (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0 -> "PLUGGED IN"
            else -> "BATTERY"
        }
        manager?.getMemoryInfo(mem)
        val ram = if (mem.totalMem > 0) ((1.0 - mem.availMem.toDouble() / mem.totalMem) * 100).roundToInt().coerceIn(0, 100) else null
        emit(DeviceLevels(percent, ram, power))
        delay(5000)
    }
}.flowOn(Dispatchers.IO)

private val colorParts = listOf("Battery ring", "Download", "Upload", "RAM meter", "Background")
private val themes = mapOf(
    "Violet" to listOf(0xffc5a1ff, 0xff9de2c7, 0xff91c2ff, 0xffb5dbf6, 0xff2b2937),
    "Lagoon" to listOf(0xff6ae2d1, 0xffa3edaf, 0xff8dd6ff, 0xff95dadb, 0xff17343c),
    "Ember" to listOf(0xffffb974, 0xffe3d591, 0xffff9d90, 0xfff7c897, 0xff392d2b),
    "Rose" to listOf(0xfff2a8d2, 0xfface3cc, 0xffccb7ff, 0xffdfb7de, 0xff392a3a)
).mapValues { (_, values) -> values.map(Long::toInt) }

@Composable
internal fun RamWidget(id: Long, speed: NetworkSpeedSample, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val prefs = remember(id) { context.getSharedPreferences("ram_widget_$id", Context.MODE_PRIVATE) }
    var palette by remember(prefs) { mutableStateOf(themes.getValue("Violet").mapIndexed { i, color -> prefs.getInt("color$i", color) }) }
    var transparency by remember(prefs) { mutableIntStateOf(prefs.getInt("transparency", 0).coerceIn(0, 65)) }
    var edit by rememberSaveable(id) { mutableStateOf(false) }
    var editingColor by rememberSaveable(id) { mutableIntStateOf(-1) }
    val levels by remember(context) { deviceLevels(context) }.collectAsStateWithLifecycle(DeviceLevels())
    val face = remember(palette) { RamWidgetFace(palette) }
    val download = String.format(Locale.getDefault(), "%.2f MB/s", speed.downloadBytesPerSec / 1e6)
    val upload = String.format(Locale.getDefault(), "%.2f MB/s", speed.uploadBytesPerSec / 1e6)
    val battery = levels.battery?.let { "$it%" } ?: "—"
    val ram = levels.ram?.let { "$it%" } ?: "—"
    ComposeCanvas(modifier.clickable(onClickLabel = "Change widget appearance") { edit = true }
        .semantics { contentDescription = "Nour RAM Widget. Battery $battery, ${levels.power}. Download $download. Upload $upload. RAM $ram." }
        .alpha(1f - transparency / 100f)) {
        face.draw(drawContext.canvas.nativeCanvas, size.width, size.height, battery, ram, levels, download, upload)
    }
    fun setColors(newColors: List<Int>) {
        palette = newColors
        prefs.edit().apply { newColors.forEachIndexed { i, color -> putInt("color$i", color) } }.apply()
    }
    if (edit && editingColor == -1) {
        AlertDialog(onDismissRequest = { edit = false }, title = { Text("Nour RAM Widget") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Transparency · $transparency%")
                    Slider(value = transparency.toFloat(), valueRange = 0f..65f,
                        onValueChange = { transparency = it.roundToInt() },
                        onValueChangeFinished = { prefs.edit().putInt("transparency", transparency).apply() })
                    Text("Color theme", style = MaterialTheme.typography.titleSmall)
                    themes.entries.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (name, colors) ->
                                FilterChip(selected = colors == palette, onClick = { setColors(colors) }, label = { Text(name) })
                            }
                        }
                    }
                    colorParts.forEachIndexed { i, label ->
                        Row(Modifier.fillMaxWidth().clickable { editingColor = i }.heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).background(Color(palette[i]), CircleShape))
                            Spacer(Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { edit = false }) { Text("Done") } })
    }
    if (edit && editingColor in palette.indices) {
        val i = editingColor
        SeedColorPickerDialog(initialArgb = palette[i].toLong() and 0xffffffffL, title = colorParts[i],
            onApply = { value -> setColors(palette.toMutableList().apply { set(i, value.toInt()) }); editingColor = -1 },
            onDismiss = { editingColor = -1 })
    }
}

private class RamWidgetFace(private val colors: List<Int>) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val surface = colors[4]
    private val ink = if (ColorUtils.calculateLuminance(surface) > .42) 0xff161420.toInt() else 0xfffaf6ff.toInt()
    private val muted = ColorUtils.blendARGB(ink, surface, .25f)
    private val track = ColorUtils.blendARGB(surface, ink, .17f)
    private val gradient = LinearGradient(0f, 0f, 431f, 194f,
        ColorUtils.blendARGB(surface, -1, .045f), ColorUtils.blendARGB(surface, android.graphics.Color.BLACK, .23f), Shader.TileMode.CLAMP)

    fun draw(c: Canvas, width: Float, height: Float, battery: String, ram: String, levels: DeviceLevels, down: String, up: String) {
        val factor = min(width / 431f, height / 194f)
        c.save()
        c.translate((width - 431 * factor) / 2, (height - 194 * factor) / 2)
        c.scale(factor, factor)
        fun fill(color: Int) { paint.style = Paint.Style.FILL; paint.color = color }
        fun stroke(color: Int, weight: Float) { paint.style = Paint.Style.STROKE; paint.color = color; paint.strokeWidth = weight; paint.strokeCap = Paint.Cap.ROUND }
        fun label(value: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT) {
            fill(color); paint.typeface = medium; paint.textSize = size; paint.textAlign = align
            c.drawText(value, x, y, paint)
        }
        fill(surface); paint.shader = gradient
        c.drawRoundRect(1f, 1f, 430f, 193f, 96f, 96f, paint)
        paint.shader = null
        stroke(track, 1.2f); c.drawRoundRect(1f, 1f, 430f, 193f, 96f, 96f, paint)
        fill(ColorUtils.blendARGB(surface, android.graphics.Color.BLACK, .13f)); c.drawCircle(100f, 97f, 82f, paint)
        stroke(track, 1f); c.drawCircle(100f, 97f, 82f, paint)
        stroke(ColorUtils.blendARGB(surface, ink, .5f), 1f)
        for (i in 0..54) {
            val angle = Math.toRadians(135.0 + i * 5.0)
            val x = cos(angle).toFloat(); val y = sin(angle).toFloat()
            val start = if (i % 5 == 0) 73 else 76
            c.drawLine(100 + start*x, 97 + start*y, 100 + 79*x, 97 + 79*y, paint)
        }
        stroke(track, 10f); c.drawArc(38f, 35f, 162f, 159f, 135f, 270f, false, paint)
        levels.battery?.takeIf { it > 0 }?.let {
            stroke(colors[0], 10f); c.drawArc(38f, 35f, 162f, 159f, 135f, it*2.7f, false, paint)
        }
        label(battery, 100f, 109f, 38f, ink, Paint.Align.CENTER)
        label(levels.power, 100f, 130f, 11f, muted, Paint.Align.CENTER)
        label("↓", 195f, 58f, 19f, colors[1]); label("↑", 195f, 101f, 19f, colors[2])
        label("DOWNLOAD", 215f, 46f, 11f, muted); label(down, 215f, 69f, 20f, ink)
        label("UPLOAD", 215f, 89f, 11f, muted); label(up, 215f, 112f, 20f, ink)
        stroke(track, 1f); c.drawLine(198f, 124f, 384f, 124f, paint)
        label("RAM", 198f, 148f, 13f, muted); label(ram, 384f, 148f, 17f, colors[3], Paint.Align.RIGHT)
        fill(track); c.drawRoundRect(198f, 158f, 384f, 163f, 2.5f, 2.5f, paint)
        levels.ram?.takeIf { it > 0 }?.let {
            fill(colors[3]); c.drawRoundRect(198f, 158f, 198 + it*1.86f, 163f, 2.5f, 2.5f, paint)
        }
        c.restore()
    }
}

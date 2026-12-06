package com.nour.launcher.feature.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.nour.launcher.core.ui.NourRotaryKnob
import java.util.Locale
import kotlin.math.roundToInt

internal fun seedHex(argb: Long): String =
    (argb and 0xFFFFFF).toString(16).padStart(6, '0').uppercase(Locale.ROOT)

private fun parseSeedArgb(text: String): Long? {
    if (text.length != 6 || text.any { it !in "0123456789abcdefABCDEF" }) return null
    return text.toLongOrNull(16)?.let { 0xFF000000L or it }
}

@Composable
internal fun SeedColorPickerDialog(
    initialArgb: Long,
    onApply: (Long) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Color Plate Seed"
) {
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialArgb.toInt(), it) }
    }
    var hue by rememberSaveable(initialArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by rememberSaveable(initialArgb) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by rememberSaveable(initialArgb) { mutableFloatStateOf(initialHsv[2]) }
    var hex by rememberSaveable(initialArgb) { mutableStateOf(seedHex(initialArgb)) }

    fun updateColor(h: Float, s: Float, v: Float) {
        hue = h
        saturation = s
        brightness = v
        hex = seedHex(AndroidColor.HSVToColor(floatArrayOf(h, s, v)).toLong())
    }

    val selectedArgb = parseSeedArgb(hex)
    val preview = selectedArgb?.let { Color(it) } ?: Color.hsv(hue, saturation, brightness)
    val actionColor = MaterialTheme.colorScheme.onSurface

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SaturationBrightnessField(
                    hue, saturation, brightness,
                    onSelect = { s, v -> updateColor(hue, s, v) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(preview)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                        )
                        Column {
                            Text("Hue")
                            Text("${hue.roundToInt()}°")
                        }
                    }
                    NourRotaryKnob(
                        value = hue / 360f,
                        onValueChange = { updateColor(it * 360f, saturation, brightness) },
                        size = 58.dp,
                        accentColor = Color.hsv(hue, 1f, 1f),
                        modifier = Modifier.semantics {
                            contentDescription = "Hue"
                            progressBarRangeInfo = ProgressBarRangeInfo(hue, 0f..360f)
                            setProgress { value ->
                                updateColor(value.coerceIn(0f, 360f), saturation, brightness)
                                true
                            }
                        }
                    )
                }

                OutlinedTextField(
                    value = hex,
                    onValueChange = { input ->
                        val digits = input.trim().removePrefix("#")
                        if (digits.length <= 6) {
                            hex = digits
                            parseSeedArgb(digits)?.let { argb ->
                                val hsv = FloatArray(3)
                                AndroidColor.colorToHSV(argb.toInt(), hsv)
                                if (hsv[1] > 0f) hue = hsv[0]
                                saturation = hsv[1]
                                brightness = hsv[2]
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Hex color") },
                    prefix = { Text("#") },
                    singleLine = true,
                    isError = hex.length == 6 && selectedArgb == null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = selectedArgb != null,
                onClick = { selectedArgb?.let(onApply) }
            ) {
                Text("Apply", color = if (selectedArgb != null) actionColor else actionColor.copy(alpha = 0.38f))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = actionColor) }
        }
    )
}

@Composable
private fun SaturationBrightnessField(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onSelect: (Float, Float) -> Unit
) {
    val select by rememberUpdatedState(onSelect)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(155.dp)
            .clip(RoundedCornerShape(14.dp))
            .semantics { contentDescription = "Saturation and brightness. You can also enter a hex color." }
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun selectPosition(position: Offset) {
                        if (size.width > 0 && size.height > 0) {
                            select(
                                (position.x / size.width).coerceIn(0f, 1f),
                                1f - (position.y / size.height).coerceIn(0f, 1f)
                            )
                        }
                    }

                    val down = awaitFirstDown()
                    down.consume()
                    selectPosition(down.position)
                    drag(down.id) { change ->
                        change.consume()
                        selectPosition(change.position)
                    }
                }
            }
    ) {
        drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        val radius = 8.dp.toPx()
        val position = Offset(
            (size.width * saturation).coerceIn(radius, (size.width - radius).coerceAtLeast(radius)),
            (size.height * (1f - brightness)).coerceIn(radius, (size.height - radius).coerceAtLeast(radius))
        )
        drawCircle(Color.Black, radius, position, style = Stroke(4.dp.toPx()))
        drawCircle(Color.White, radius, position, style = Stroke(2.dp.toPx()))
    }
}

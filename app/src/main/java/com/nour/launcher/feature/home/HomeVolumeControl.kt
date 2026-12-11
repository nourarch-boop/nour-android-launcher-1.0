package com.nour.launcher.feature.home

import android.media.audiofx.Visualizer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.model.VolumeControlOption.*
import com.nour.launcher.core.model.VolumeControlSettings
import com.nour.launcher.core.model.VolumeKnobTheme
import com.nour.launcher.core.system.HardwareControlState
import com.nour.launcher.core.ui.NourRotaryKnob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun HomeVolumeControl(
    settings: VolumeControlSettings,
    hardware: HardwareControlState,
    soundBarsAllowed: Boolean,
    visualizerActive: Boolean,
    onRequestSoundBars: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onKnobBounds: (Rect) -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    val theme = VolumeKnobTheme.entries[settings[THEME]]
    val accent = rgb(if (theme == VolumeKnobTheme.CUSTOM) settings[CUSTOM_COLOR] else theme.glow)
    val track = rgb(theme.track)
    val volume = if (hardware.isMuted) 0f else hardware.volumeFraction.coerceIn(0f, 1f)
    val percent = (volume * 100).roundToInt()
    val compact = settings.enabled(COMPACT)
    val showBars = settings.enabled(SHOW_BARS)
    val placement = if (compact) 0 else settings[BARS_PLACEMENT]
    val ink = TextStyle(shadow = Shadow(Color.Black.copy(alpha = .9f), Offset(0f, 1.6f), 5f))
    val barColor = when (settings[BARS_COLOR_MODE]) {
        1 -> accent
        2 -> rgb(settings[BARS_CUSTOM_COLOR])
        else -> Color.White
    }

    @Composable
    fun Bars(modifier: Modifier) {
        PlaybackSoundBars(
            settings, barColor, visualizerActive && soundBarsAllowed, hardware.isMuted, modifier
        )
    }

    Column(
        Modifier.width(if (compact) 83.dp else 170.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF10151D).copy(alpha = settings[CARD_OPACITY] / 100f))
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (settings.enabled(SHOW_HEADER) && !compact) {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SOUND VOLUME", color = Color.White, fontSize = 9.sp, letterSpacing = .8.sp, style = ink)
                Text(
                    if (hardware.popupMuteActive) "Unmute all" else "Mute all",
                    color = Color.White, fontSize = 10.sp, style = ink,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = .23f))
                        .clickable(role = Role.Button, onClick = onToggleMute)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                )
            }
        }

        Box {
            if (showBars && placement == 2) Bars(Modifier.align(Alignment.BottomCenter).fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val dialStyle = settings[DIAL_STYLE]
                NourRotaryKnob(
                    value = volume,
                    onValueChange = onVolumeChange,
                    modifier = Modifier.onGloballyPositioned { onKnobBounds(it.boundsInWindow()) }
                        .semantics {
                            contentDescription = "Overall volume"
                            stateDescription = if (hardware.isMuted) "Muted" else "$percent percent"
                            progressBarRangeInfo = ProgressBarRangeInfo(volume, 0f..1f)
                            setProgress {
                                onVolumeChange(it.coerceIn(0f, 1f))
                                true
                            }
                        },
                    size = if (compact) 64.dp else 68.dp,
                    showTicks = dialStyle != 4,
                    accentColor = accent,
                    onPress = onOpenSettings ?: (if (compact || !settings.enabled(SHOW_HEADER)) onToggleMute else null),
                    dragRange = 152.dp,
                    dialTrackColor = track,
                    dialLabelStyle = dialStyle,
                    haloColor = if (settings.enabled(HALO)) accent else null,
                    wheelStep = settings[WHEEL_STEP] / 100f
                )
                if (!compact) {
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        Text(
                            "$percent%", color = Color.White, fontSize = 26.sp, fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Medium, style = ink
                        )
                        if (settings.enabled(SHOW_HINT)) {
                            Text("Drag the knob to adjust", color = Color.White, fontSize = 9.sp, style = ink)
                        }
                        if (showBars && placement == 1) Bars(Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (showBars && placement == 0) Bars(Modifier.fillMaxWidth())
        if (showBars && !soundBarsAllowed) {
            Text(
                "Enable live bars", color = Color.White, fontSize = 10.sp, style = ink,
                modifier = Modifier.clickable(role = Role.Button, onClick = onRequestSoundBars).padding(vertical = 3.dp)
            )
        }
    }
}

private data class BarLevels(val levels: FloatArray, val peaks: FloatArray)

@Composable
private fun PlaybackSoundBars(
    settings: VolumeControlSettings,
    color: Color,
    active: Boolean,
    muted: Boolean,
    modifier: Modifier
) {
    val count = settings[BARS_COUNT]
    val frame by produceState(BarLevels(FloatArray(count), FloatArray(count)), active, settings, muted) {
        value = BarLevels(FloatArray(count), FloatArray(count))
        if (!active || muted) return@produceState
        val visualizer = runCatching { Visualizer(0) }.getOrNull() ?: return@produceState
        try {
            val captureSize = Visualizer.getCaptureSizeRange().let { 1024.coerceIn(it[0], it[1]) }
            if (visualizer.setCaptureSize(captureSize) != Visualizer.SUCCESS ||
                visualizer.setEnabled(true) != Visualizer.SUCCESS
            ) return@produceState
            val fft = ByteArray(captureSize)
            val lastBin = captureSize / 2 - 1
            val bins = IntArray(count + 1) { index ->
                lastBin.toDouble().pow(index.toDouble() / count).roundToInt().coerceIn(1, lastBin)
            }
            val smoothing = settings[SMOOTHING] / 100f
            val gain = settings[SENSITIVITY] / 100f
            var phase = 0.0
            while (isActive) {
                if (visualizer.getFft(fft) != Visualizer.SUCCESS) break
                val magnitudes = FloatArray(count) { index ->
                    val start = bins[index]
                    val end = max(start, bins[index + 1] - 1)
                    var peak = 0.0
                    for (bin in start..end) {
                        peak = max(peak, hypot(fft[2 * bin].toDouble(), fft[2 * bin + 1].toDouble()))
                    }
                    (peak.toFloat() * gain / 64f).coerceIn(0f, 1f)
                }
                if (settings.enabled(IDLE_WAVE) && magnitudes.all { it < .02f }) {
                    phase += settings[IDLE_WAVE_SPEED] / 256.0
                    for (index in magnitudes.indices) {
                        magnitudes[index] = (sin(phase + index * .42).toFloat() + 1f) *
                            (settings[IDLE_WAVE_HEIGHT] / 280f)
                    }
                }
                val previous = value
                val levels = FloatArray(count) { i -> previous.levels[i] * smoothing + magnitudes[i] * (1f - smoothing) }
                val peaks = FloatArray(count) { i -> maxOf(levels[i], previous.peaks[i] - settings[PEAK_FALL_SPEED] / 1100f) }
                value = BarLevels(levels, peaks)
                delay(50)
            }
        } catch (_: RuntimeException) {
            value = BarLevels(FloatArray(count), FloatArray(count))
        } finally {
            visualizer.release()
        }
    }

    Canvas(modifier.height((settings[BARS_HEIGHT] / 3f).dp)) {
        val spacing = size.width / count
        val width = spacing * (1f - settings[BARS_SPACING] / 100f)
        val radius = minOf(width / 2f, (settings[BARS_RADIUS] / 3f).dp.toPx())
        val minimum = (settings[BARS_MIN_HEIGHT] / 3f).dp.toPx().coerceAtMost(size.height)
        val capSize = minOf(width, (settings[PEAK_HEIGHT] / 3f).dp.toPx())
        val capGap = (settings[PEAK_GAP] / 3f).dp.toPx()
        val peaks = settings.enabled(PEAK_CAPS)
        val room = (size.height - minimum - if (peaks) capSize + capGap else 0f).coerceAtLeast(0f)
        val outline = (settings[BARS_BORDER_WIDTH] / 3f).dp.toPx().coerceAtMost(width / 2f)
        val fill = color.copy(alpha = settings[BARS_FILL] / 100f)
        val border = color.copy(alpha = settings[BARS_BORDER_OPACITY] / 100f)
        for (index in 0 until count) {
            val x = index * spacing + (spacing - width) / 2f
            val height = minimum + frame.levels.getOrElse(index) { 0f } * room
            val position = Offset(x, size.height - height)
            val barSize = Size(width, height)
            val corners = CornerRadius(radius)
            if (settings.enabled(BARS_GRADIENT)) {
                drawRoundRect(Brush.verticalGradient(listOf(fill.copy(alpha = fill.alpha * .35f), fill),
                    startY = position.y, endY = size.height), position, barSize, corners)
            } else {
                drawRoundRect(fill, position, barSize, corners)
            }
            if (outline > 0f) drawRoundRect(border, position, barSize, corners, style = Stroke(outline))
            if (peaks) {
                val y = (size.height - minimum - frame.peaks.getOrElse(index) { 0f } * room - capGap - capSize / 2f)
                    .coerceAtLeast(capSize / 2f)
                drawCircle(border, capSize / 2f, Offset(x + width / 2f, y))
            }
        }
    }
}

private fun rgb(value: Int) = Color(0xFF000000L or value.toLong())

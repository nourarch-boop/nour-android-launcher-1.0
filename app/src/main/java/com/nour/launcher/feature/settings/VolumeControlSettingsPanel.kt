package com.nour.launcher.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.model.VolumeControlOption
import com.nour.launcher.core.model.VolumeControlOption.*
import com.nour.launcher.core.model.VolumeControlSettings
import com.nour.launcher.core.model.VolumeKnobTheme
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.core.ui.NourToggleKnob
import kotlin.math.roundToInt

@Composable
internal fun VolumeControlSettingsPanel(
    settings: VolumeControlSettings,
    soundBarsAllowed: Boolean,
    onRequestSoundBars: () -> Unit,
    onUpdate: ((VolumeControlSettings) -> VolumeControlSettings) -> Unit
) {
    var colorOption by remember { mutableStateOf<VolumeControlOption?>(null) }
    val change: (VolumeControlOption, Int) -> Unit = { option, value -> onUpdate { it.with(option, value) } }
    colorOption?.let { option ->
        SeedColorPickerDialog(
            initialArgb = 0xFF000000L or settings[option].toLong(),
            onApply = {
                change(option, (it and 0xFFFFFF).toInt())
                colorOption = null
            },
            onDismiss = { colorOption = null },
            title = option.title
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard("Volume knob") {
            VolumeSwitch(SHOW_CONTROL, settings, change)
            VolumeChoice(THEME, VolumeKnobTheme.entries.map { it.title }, settings, change)
            if (settings[THEME] == VolumeKnobTheme.CUSTOM.ordinal) {
                TextButton(onClick = { colorOption = CUSTOM_COLOR }) { Text(CUSTOM_COLOR.title) }
            }
            VolumeNumber(CARD_OPACITY, settings, change, "%")
            VolumeChoice(
                DIAL_STYLE, listOf("Watch dial", "Outer numbers", "Hi-fi amp", "Curved bezel", "Minimal"),
                settings, change
            )
            for (option in listOf(HALO, SHOW_HEADER, SHOW_HINT, COMPACT)) VolumeSwitch(option, settings, change)
            VolumeNumber(WHEEL_STEP, settings, change, "%")
        }
        SettingsCard("Sound bars") {
            VolumeSwitch(SHOW_BARS, settings, change)
            if (!soundBarsAllowed) {
                TextButton(onClick = onRequestSoundBars) { Text("Enable live sound bars") }
            }
            VolumeChoice(BARS_PLACEMENT, listOf("Below the knob", "Under the readout", "Behind the knob"), settings, change)
            VolumeNumber(BARS_HEIGHT, settings, change)
            VolumeNumber(BARS_COUNT, settings, change)
            VolumeNumber(BARS_SPACING, settings, change, "%")
            VolumeNumber(BARS_RADIUS, settings, change)
            VolumeNumber(BARS_MIN_HEIGHT, settings, change)
        }
        SettingsCard("Sound bars appearance") {
            VolumeChoice(BARS_COLOR_MODE, listOf("Glass white", "Match knob", "Custom"), settings, change)
            if (settings[BARS_COLOR_MODE] == 2) {
                TextButton(onClick = { colorOption = BARS_CUSTOM_COLOR }) { Text(BARS_CUSTOM_COLOR.title) }
            }
            VolumeNumber(BARS_FILL, settings, change, "%")
            VolumeNumber(BARS_BORDER_OPACITY, settings, change, "%")
            VolumeNumber(BARS_BORDER_WIDTH, settings, change)
            VolumeSwitch(BARS_GRADIENT, settings, change)
            VolumeSwitch(PEAK_CAPS, settings, change)
            VolumeNumber(PEAK_HEIGHT, settings, change)
            VolumeNumber(PEAK_GAP, settings, change)
            VolumeNumber(PEAK_FALL_SPEED, settings, change, "%")
        }
        SettingsCard("Sound bars motion") {
            VolumeNumber(SENSITIVITY, settings, change, "%")
            VolumeNumber(SMOOTHING, settings, change, "%")
            VolumeSwitch(IDLE_WAVE, settings, change)
            VolumeNumber(IDLE_WAVE_HEIGHT, settings, change, "%")
            VolumeNumber(IDLE_WAVE_SPEED, settings, change, "%")
            TextButton(onClick = { onUpdate { VolumeControlSettings() } }) { Text("Reset volume control settings") }
        }
    }
}

@Composable
private fun VolumeSwitch(
    option: VolumeControlOption,
    settings: VolumeControlSettings,
    change: (VolumeControlOption, Int) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(option.title, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        NourToggleKnob(checked = settings.enabled(option), onCheckedChange = { change(option, if (it) 1 else 0) }, size = 40.dp)
    }
}

@Composable
private fun VolumeNumber(
    option: VolumeControlOption,
    settings: VolumeControlSettings,
    change: (VolumeControlOption, Int) -> Unit,
    unit: String = ""
) {
    val range = option.max - option.min
    KnobControlRow(
        title = option.title,
        valueLabel = "${settings[option]}$unit",
        fraction = (settings[option] - option.min) / range.toFloat(),
        steps = range,
        onFractionChange = { change(option, option.min + (it * range).roundToInt()) }
    )
}

@Composable
private fun VolumeChoice(
    option: VolumeControlOption,
    labels: List<String>,
    settings: VolumeControlSettings,
    change: (VolumeControlOption, Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val accent = LocalNourColorPlate.current.seed
    Box {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = true }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(option.title, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(labels[settings[option]], color = accent, fontSize = 12.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            labels.forEachIndexed { index, label ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    change(option, index)
                    expanded = false
                })
            }
        }
    }
}

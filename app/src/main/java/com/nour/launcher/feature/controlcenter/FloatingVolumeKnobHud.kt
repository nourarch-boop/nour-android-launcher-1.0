package com.nour.launcher.feature.controlcenter

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.system.HardwareControlState
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.core.ui.NourRotaryKnob
import kotlin.math.roundToInt

/**
 * Floating Hardware Volume Knob HUD:
 * - Triggered by pressing physical Volume Up / Volume Down buttons
 * - Auto-dismisses after 2.0 seconds of inactivity (pauses while user drags the knob)
 * - Displays Mute (On/Off) and Vibrate (On/Off) toggle pills directly below the knob
 */
@Composable
fun FloatingVolumeKnobHud(
    visible: Boolean,
    hwState: HardwareControlState,
    onVolumeChange: (Float) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onToggleMute: () -> Unit,
    onToggleVibrate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f),
        exit = fadeOut() + scaleOut(targetScale = 0.92f),
        modifier = modifier
    ) {
        DisposableEffect(Unit) {
            onDispose { onBoundsChanged(Rect.Zero) }
        }
        Column(
            modifier = Modifier
                .width(236.dp)
                .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) }
                .clip(RoundedCornerShape(28.dp))
                .background(plate.smokedSurfaceHigh)
                .border(1.dp, plate.cardBorder, RoundedCornerShape(28.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Overall volume", color = plate.onSmokedMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = if (hwState.isMuted) "Muted" else "${(hwState.volumeFraction * 100).roundToInt()}%",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            NourRotaryKnob(
                value = if (hwState.isMuted) 0f else hwState.volumeFraction,
                onValueChange = onVolumeChange,
                onDragStateChange = onDragStateChange,
                size = 128.dp
            )

            // Two Options Below Knob: Mute (On/Off) & Vibrate (On/Off)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HudTogglePill(
                    label = if (hwState.popupMuteActive) "Unmute all" else "Mute all",
                    active = hwState.popupMuteActive,
                    onClick = onToggleMute,
                    modifier = Modifier.weight(1f)
                )
                HudTogglePill(
                    label = "Vibrate",
                    active = hwState.isVibrate,
                    onClick = onToggleVibrate,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HudTogglePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) plate.seed else Color.White.copy(alpha = 0.10f))
            .border(1.dp, if (active) plate.seed else plate.cardBorder, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF06130E) else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

package com.nour.launcher.feature.controlcenter

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.R
import com.nour.launcher.core.model.MediaPlaybackState
import com.nour.launcher.core.system.HardwareControlBridge
import com.nour.launcher.core.system.HardwareControlState
import com.nour.launcher.core.system.LauncherNotificationListener
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.core.ui.NourColourBadge
import com.nour.launcher.core.ui.NourRotaryKnob
import com.nour.launcher.core.ui.NourToggleKnob
import kotlin.math.roundToInt

/**
 * Approved Final Control Center (Concept C + Concept A Playback Bar):
 * - Top: Two large Nour Sketch Rotary Knobs (Brightness & Volume) with radial ticks & percentage
 * - Middle: 2x3 Labeled Hardware Knob Pills (Wi-Fi, Bluetooth, Mobile Data, Flashlight, DND, Auto-Rotate)
 * - Bottom: Compact Media Playback Pill + Nour Sketch Rainbow Color Plate Badge
 */
@Composable
fun ControlCenterOverlay(
    visible: Boolean,
    screenRecording: Boolean,
    onToggleScreenRecording: () -> Unit,
    hwState: HardwareControlState,
    mediaState: MediaPlaybackState,
    bridge: HardwareControlBridge,
    onRefreshHwState: () -> Unit,
    onCycleColorPlate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(140)) + slideInVertically(
            animationSpec = tween(140, easing = FastOutSlowInEasing),
            initialOffsetY = { -it / 8 }
        ),
        exit = fadeOut(tween(110)) + slideOutVertically(
            animationSpec = tween(110),
            targetOffsetY = { -it / 8 }
        ),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable { onDismiss() }
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(32.dp))
                    .background(plate.smokedSurfaceHigh)
                    .border(1.dp, plate.cardBorder, RoundedCornerShape(32.dp))
                    .clickable(enabled = false) {}
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Top Section: Dual Precision Rotary Knobs (Brightness & Volume)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        NourRotaryKnob(
                            value = hwState.brightnessFraction,
                            onValueChange = {
                                bridge.setBrightness(it)
                                onRefreshHwState()
                            },
                            size = 116.dp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Brightness", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            "${(hwState.brightnessFraction * 100).roundToInt()}%",
                            color = plate.onSmokedMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val ringMode = when {
                            hwState.isSilent -> "Silent"
                            hwState.isVibrate -> "Vibrate"
                            else -> "Ring"
                        }
                        NourRotaryKnob(
                            value = hwState.volumeFraction,
                            onValueChange = {
                                bridge.setLinkedVolume(it)
                                onRefreshHwState()
                            },
                            onPress = {
                                bridge.cycleRingerMode()
                                onRefreshHwState()
                            },
                            modifier = Modifier.semantics {
                                contentDescription = "Volume"
                                stateDescription = ringMode
                            },
                            size = 116.dp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Volume", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            "$ringMode · ${(hwState.volumeFraction * 100).roundToInt()}%",
                            color = plate.onSmokedMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }

                // 2. Hardware controls
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KnobStatusPill(
                            title = "Wi-Fi",
                            subtitle = hwState.wifiLabel,
                            checked = hwState.wifiEnabled,
                            onToggle = { bridge.openInternetPanel() },
                            modifier = Modifier.weight(1f)
                        )
                        KnobStatusPill(
                            title = "Bluetooth",
                            subtitle = hwState.bluetoothLabel,
                            checked = hwState.bluetoothEnabled,
                            onToggle = { bridge.openBluetoothSettings() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KnobStatusPill(
                            title = "Mobile Data",
                            subtitle = hwState.mobileLabel,
                            checked = hwState.mobileDataEnabled,
                            onToggle = { bridge.openInternetPanel() },
                            modifier = Modifier.weight(1f)
                        )
                        KnobStatusPill(
                            title = "Flashlight",
                            subtitle = if (hwState.flashlightOn) "On" else "Off",
                            checked = hwState.flashlightOn,
                            onToggle = {
                                bridge.toggleFlashlight()
                                onRefreshHwState()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KnobStatusPill(
                            title = "Do Not Disturb",
                            subtitle = if (hwState.dndOn) "Active" else "Off",
                            checked = hwState.dndOn,
                            onToggle = {
                                bridge.toggleDnd()
                                onRefreshHwState()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        KnobStatusPill(
                            title = "Auto-Rotate",
                            subtitle = if (hwState.autoRotateOn) "On" else "Locked",
                            checked = hwState.autoRotateOn,
                            onToggle = {
                                bridge.toggleAutoRotate()
                                onRefreshHwState()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KnobStatusPill(
                            title = "Location",
                            subtitle = if (hwState.locationEnabled) "On" else "Off",
                            checked = hwState.locationEnabled,
                            onToggle = bridge::openLocationSettings,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            modifier = Modifier.weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(1.dp, plate.cardBorder, RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClick = onToggleScreenRecording)
                                .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val recordColor = if (screenRecording) Color(0xFFFB7185) else Color.White
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_screen_record), null, tint = recordColor)
                            }
                            Column {
                                Text("Screen Record", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (screenRecording) "Recording · Tap to stop" else "Tap to start",
                                    color = if (screenRecording) recordColor else plate.onSmokedMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // 3. Bottom Section: Concept A Playback Pill + Rainbow Color Plate Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, plate.cardBorder, RoundedCornerShape(26.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Matte Felt Album Disc
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF14181B))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (mediaState.artist.isNotBlank()) "${mediaState.title} — ${mediaState.artist}" else mediaState.title,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { LauncherNotificationListener.skipPrevious() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                            }
                            IconButton(
                                onClick = { LauncherNotificationListener.togglePlayPause() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = { LauncherNotificationListener.skipNext() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
                            }
                        }
                    }

                    NourColourBadge(
                        selectedColor = plate.seed,
                        onClick = onCycleColorPlate,
                        size = 40.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun KnobStatusPill(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, plate.cardBorder, RoundedCornerShape(50))
            .clickable { onToggle() }
            .padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        NourToggleKnob(
            checked = checked,
            onCheckedChange = { onToggle() },
            size = 44.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = plate.onSmokedMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

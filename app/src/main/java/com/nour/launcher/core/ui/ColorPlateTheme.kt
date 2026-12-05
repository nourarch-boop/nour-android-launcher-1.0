package com.nour.launcher.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

@Immutable
data class NourColorPlate(
    val seed: Color,
    val accentGlow: Color,
    val smokedSurface: Color,
    val smokedSurfaceHigh: Color,
    val cardBorder: Color,
    val onSmoked: Color,
    val onSmokedMuted: Color
)

val LocalNourColorPlate = staticCompositionLocalOf {
    buildColorPlate(Color(0xFF2EE59D), darkMode = true)
}

fun buildColorPlate(seed: Color, darkMode: Boolean): NourColorPlate {
    val smoked = if (darkMode) lerp(Color(0xFF0E1418), seed, 0.05f).copy(alpha = 0.78f)
    else lerp(Color(0xFFF4F7F9), seed, 0.06f).copy(alpha = 0.86f)
    val smokedHigh = if (darkMode) lerp(Color(0xFF172026), seed, 0.08f).copy(alpha = 0.88f)
    else lerp(Color(0xFFFFFFFF), seed, 0.08f).copy(alpha = 0.92f)
    return NourColorPlate(
        seed = seed,
        accentGlow = seed.copy(alpha = 0.55f),
        smokedSurface = smoked,
        smokedSurfaceHigh = smokedHigh,
        cardBorder = if (darkMode) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f),
        onSmoked = if (darkMode) Color(0xFFF2F6F8) else Color(0xFF10181C),
        onSmokedMuted = if (darkMode) Color(0xFFA7B4BC) else Color(0xFF4A5A64)
    )
}

@Composable
fun NourLauncherTheme(
    seedColorArgb: Long,
    darkMode: Boolean = true,
    content: @Composable () -> Unit
) {
    val chosenSeed = remember(seedColorArgb) { Color(seedColorArgb) }
    val seed = remember(chosenSeed, darkMode) { readableSeed(chosenSeed, darkMode) }
    val plate = remember(chosenSeed, seed, darkMode) {
        buildColorPlate(chosenSeed, darkMode).copy(seed = seed, accentGlow = seed.copy(alpha = 0.55f))
    }
    val colorScheme = if (darkMode) {
        darkColorScheme(
            primary = seed,
            onPrimary = Color(0xFF06130E),
            primaryContainer = lerp(Color(0xFF10241D), seed, 0.25f),
            onPrimaryContainer = lerp(Color.White, seed, 0.25f),
            secondary = lerp(seed, Color(0xFF60A5FA), 0.35f),
            background = Color(0xFF0A1014),
            surface = Color(0xFF11191E),
            onSurface = Color(0xFFF2F6F8),
            onSurfaceVariant = Color(0xFFA2B0B8)
        )
    } else {
        lightColorScheme(
            primary = lerp(seed, Color.Black, 0.28f),
            onPrimary = Color.White,
            primaryContainer = lerp(Color.White, seed, 0.28f),
            onPrimaryContainer = Color(0xFF091712),
            background = Color(0xFFF4F8F6),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF10181C),
            onSurfaceVariant = Color(0xFF4B5B63)
        )
    }

    CompositionLocalProvider(LocalNourColorPlate provides plate) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

// Keep very dark and very pale custom seeds visible against their theme surfaces.
private fun readableSeed(color: Color, darkMode: Boolean): Color {
    val targetLuminance = if (darkMode) 0.20f else 0.65f
    fun readable(candidate: Color): Boolean =
        if (darkMode) candidate.luminance() >= targetLuminance else candidate.luminance() <= targetLuminance

    if (readable(color)) return color

    val target = if (darkMode) Color.White else Color.Black
    var lower = 0f
    var upper = 1f
    repeat(8) {
        val middle = (lower + upper) / 2f
        if (readable(lerp(color, target, middle))) upper = middle else lower = middle
    }
    return lerp(color, target, upper)
}

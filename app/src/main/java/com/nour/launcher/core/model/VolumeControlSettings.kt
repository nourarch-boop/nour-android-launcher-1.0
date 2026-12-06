package com.nour.launcher.core.model

import androidx.compose.runtime.Immutable

enum class VolumeControlOption(val title: String, val default: Int, val min: Int = 0, val max: Int = 1) {
    SHOW_CONTROL("Show built-in volume control", 1),
    THEME("Knob colour theme", 0, max = 13),
    CUSTOM_COLOR("Custom knob colour", 0xFF7A59, max = 0xFFFFFF),
    CARD_OPACITY("Card background opacity", 0, max = 100),
    HALO("Outer backlight glow", 0),
    DIAL_STYLE("Volume ruler scale", 0, max = 4),
    SHOW_HEADER("Show title and Mute", 1),
    SHOW_HINT("Show volume adjustment hint", 1),
    COMPACT("Compact knob only", 0),
    WHEEL_STEP("Scroll step", 4, 1, 15),
    SHOW_BARS("Show sound bars", 1),
    BARS_PLACEMENT("Sound bars placement", 0, max = 2),
    BARS_HEIGHT("Bar height", 102, 28, 180),
    BARS_COUNT("Bar count", 40, 12, 96),
    BARS_SPACING("Bar spacing", 22, 10, 60),
    BARS_RADIUS("Bar corner radius", 10, 0, 16),
    BARS_MIN_HEIGHT("Minimum bar height", 20, 2, 28),
    BARS_COLOR_MODE("Bar colour", 2, max = 2),
    BARS_CUSTOM_COLOR("Custom bar colour", 0xFFFFFF, max = 0xFFFFFF),
    BARS_FILL("Bar fill opacity", 8, max = 100),
    BARS_BORDER_OPACITY("Bar border opacity", 42, max = 100),
    BARS_BORDER_WIDTH("Bar border width", 2, max = 4),
    BARS_GRADIENT("Glass gradient fill", 1),
    PEAK_CAPS("Floating peak caps", 1),
    PEAK_HEIGHT("Peak cap height", 8, 2, 12),
    PEAK_GAP("Peak cap gap", 4, 1, 16),
    PEAK_FALL_SPEED("Peak cap fall speed", 30, 10, 100),
    SENSITIVITY("Audio sensitivity", 100, 30, 250),
    SMOOTHING("Bar smoothing", 42, max = 85),
    IDLE_WAVE("Idle wave when silent", 1),
    IDLE_WAVE_HEIGHT("Idle wave height", 26, 8, 60),
    IDLE_WAVE_SPEED("Idle wave speed", 45, 10, 100)
}

@Immutable
data class VolumeControlSettings(private val values: Map<VolumeControlOption, Int> = emptyMap()) {
    operator fun get(option: VolumeControlOption): Int =
        (values[option] ?: option.default).coerceIn(option.min, option.max)

    fun enabled(option: VolumeControlOption): Boolean = this[option] != 0

    fun with(option: VolumeControlOption, value: Int): VolumeControlSettings {
        val clamped = value.coerceIn(option.min, option.max)
        return VolumeControlSettings(if (clamped == option.default) values - option else values + (option to clamped))
    }
}

enum class VolumeKnobTheme(val title: String, val glow: Int, val track: Int) {
    COPPER("Copper", 0xFF7A59, 0xFFDED6),
    NOUR_PINK("Nour Pink", 0xF45A8F, 0xFFC1D6),
    SUNSET("Sunset", 0xFF7A59, 0xFFE0C2),
    OCEAN("Ocean", 0x3A9BF0, 0xD4F3FF),
    AURORA("Aurora", 0x41C9C9, 0xDCFFF0),
    GOLD("Gold", 0xE8B04A, 0xFFF1CF),
    MOONLIGHT("Moonlight", 0xC9C3D6, 0xFFFFFF),
    RUBY("Ruby", 0xE0334F, 0xFFD0D6),
    CORAL("Coral", 0xFF7A66, 0xFFE3DA),
    MINT("Mint", 0x4FD6A5, 0xE2FFF3),
    LAVENDER("Lavender", 0xA98BFF, 0xEFE6FF),
    ICE("Ice", 0x9FDCFF, 0xFFFFFF),
    EMBER("Ember", 0xFF8A3D, 0xFFF0CC),
    CUSTOM("Custom", 0xFF7A59, 0xFFDED6)
}

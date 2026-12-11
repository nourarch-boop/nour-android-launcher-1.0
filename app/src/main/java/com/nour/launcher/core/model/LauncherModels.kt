package com.nour.launcher.core.model

import android.content.ComponentName
import android.graphics.drawable.Drawable
import android.os.UserHandle
import androidx.compose.runtime.Immutable

/** All 3 Home Screen visual styles selectable in Settings -> Appearance. */
enum class HomeStylePreset(val label: String) {
    CLEAN_CLASSIC("Clean Classic"),
    COLOR_PLATE_MINIMAL("Color Plate Minimal"),
    GOOGLE_NATIVE_FRAMELESS("Google Native Frameless")
}

/** 2 adaptive icon shape masks (NO forced background boxes system-wide). */
enum class IconShape(val label: String) {
    ROUNDED_SQUARE("Rounded Square (Default)"),
    ROUNDED_CIRCLE("Rounded (Circle)")
}

/** Background treatment for the fixed Dock shelf. */
enum class DockStyle(val label: String) {
    TRANSPARENT("Translucent Shelf"),
    FROSTED_GLASS("Frosted Glass"),
    PILL("Pill"),
    SOLID("Solid")
}

/** 5 selectable page-to-page transitions in Settings -> Page Control. */
enum class PageTransitionEffect(val label: String, val description: String) {
    SIMPLE_SLIDE("Simple Slide", "Crisp 120Hz horizontal slide with parallax"),
    CARD_STACK("Card Stack", "Incoming page layers over receding depth card"),
    CUBE_3D("3D Cube", "Pages hinge cleanly around a 3D cube edge"),
    ZOOM_FADE("Zoom & Fade", "Smooth scale-out and alpha cross-fade"),
    ACCORDION("Accordion", "Edge-anchored horizontal fold & unfold")
}

enum class PaletteMood(val label: String) {
    TONAL_SPOT("Tonal Spot"),
    VIBRANT("Vibrant"),
    EXPRESSIVE("Expressive"),
    MONOCHROME("Monochrome")
}

/** Global & per-item gesture triggers (100% user-customizable). */
enum class GestureTrigger(val label: String) {
    SWIPE_UP("Swipe Up"),
    SWIPE_DOWN("Pull Down (Home)"),
    TOP_LEFT_SWIPE_DOWN("Top-Left Pull Down"),
    TOP_RIGHT_SWIPE_DOWN("Top-Right Pull Down"),
    TWO_FINGER_UP("2-Finger Swipe Up"),
    TWO_FINGER_DOWN("2-Finger Swipe Down"),
    THREE_FINGER_DOWN("3-Finger Pull Down"),
    DOUBLE_TAP("Double Tap"),
    PINCH_IN("Pinch In"),
    HOME_PRESS("Home Button Press")
}

/** Extensible gesture actions. */
enum class GestureAction(val label: String) {
    NONE("None (Disabled)"),
    OPEN_SEARCH("Open Universal Search"),
    OPEN_CONTROL_CENTER("Open Control Center"),
    OPEN_END_PAGE("Open End Page (EP)"),
    OPEN_PRE_HOME("Open 00 Page (Widgets)"),
    OPEN_MULTI_CENTER("Open Multi Center"),
    OPEN_HUB("Open Nour Hub"),
    OPEN_SETTINGS("Open Launcher Settings"),
    TAKE_SCREENSHOT("Take Screenshot"),
    LOCK_SCREEN("Lock Screen"),
    EXPAND_NOTIFICATIONS("Expand Notifications"),
    TOGGLE_FLASHLIGHT("Toggle Flashlight")
}

@Immutable
data class LauncherSettingsState(
    val onboardingCompleted: Boolean = false,
    // Appearance
    val homeStylePreset: HomeStylePreset = HomeStylePreset.CLEAN_CLASSIC,
    val iconShape: IconShape = IconShape.ROUNDED_SQUARE,
    val seedColorArgb: Long = 0xFF2EE59D,
    val paletteMood: PaletteMood = PaletteMood.TONAL_SPOT,
    val darkMode: Boolean = true,
    val podGlassOpacity: Float = 0.66f,
    // Grid & Exact Pixel Icon Sizing (X * Y px)
    val gridColumns: Int = 4,
    val gridRows: Int = 5,
    val dockCount: Int = 5,
    val dockStyle: DockStyle = DockStyle.TRANSPARENT,
    val iconWidthPx: Int = 144,
    val iconHeightPx: Int = 144,
    val lockIconAspectRatio: Boolean = true,
    // Page Control
    val homePageCount: Int = 1,
    val dateRowWidgetId: Long = 0L,
    val pageTransition: PageTransitionEffect = PageTransitionEffect.CUBE_3D,
    val transitionDurationMs: Int = 150,
    val multiCenterTiltDeg: Float = -15f,
    // Monthly Data Cycle (1-30)
    val monthlyDataCapGb: Float = 30f,
    val cycleStartDay: Int = 1,
    // Floated Top-Bar Speed Overlay Location (dp)
    val speedOverlayXdp: Int = 10,
    val speedOverlayYdp: Int = 6,
    val speedOverlayDraggable: Boolean = false,
    // Fully customizable gesture bindings
    val gestureBindings: Map<GestureTrigger, GestureAction> = defaultGestureBindings(),
    val wallpaperUri: String = "",
    val wallpaperBlur: Float = 0f,
    val wallpaperZoom: Float = 0f,
    val wallpaperX: Float = .5f,
    val wallpaperY: Float = .5f,
    val wallpaperStretch: Boolean = false,
    val volumeControl: VolumeControlSettings = VolumeControlSettings()
)

fun defaultGestureBindings(): Map<GestureTrigger, GestureAction> = mapOf(
    GestureTrigger.SWIPE_DOWN to GestureAction.OPEN_SEARCH,
    GestureTrigger.TOP_LEFT_SWIPE_DOWN to GestureAction.EXPAND_NOTIFICATIONS,
    GestureTrigger.TOP_RIGHT_SWIPE_DOWN to GestureAction.OPEN_CONTROL_CENTER,
    GestureTrigger.SWIPE_UP to GestureAction.OPEN_END_PAGE,
    GestureTrigger.THREE_FINGER_DOWN to GestureAction.TAKE_SCREENSHOT,
    GestureTrigger.DOUBLE_TAP to GestureAction.LOCK_SCREEN,
    GestureTrigger.TWO_FINGER_DOWN to GestureAction.OPEN_CONTROL_CENTER,
    GestureTrigger.PINCH_IN to GestureAction.OPEN_SETTINGS,
    GestureTrigger.HOME_PRESS to GestureAction.NONE,
    GestureTrigger.TWO_FINGER_UP to GestureAction.OPEN_MULTI_CENTER
)

@Immutable
data class AppInfo(
    val packageName: String,
    val className: String,
    val label: String,
    val category: AppFunctionalCategory,
    val userHandle: UserHandle,
    val icon: Drawable?,
    val firstInstallTime: Long = 0L
) {
    val componentName: ComponentName get() = ComponentName(packageName, className)
    val key: String get() = "$packageName/$className"
}

enum class AppFunctionalCategory(val displayName: String) {
    SUGGESTIONS("Suggestions"),
    SOCIAL("Social & Chat"),
    PRODUCTIVITY("Productivity"),
    MEDIA("Media & Music"),
    UTILITIES("Utilities & Tools"),
    PHOTOGRAPHY("Photography"),
    FINANCE("Finance & Shopping"),
    GAMES("Games"),
    OTHER("Other")
}

@Immutable
data class NetworkSpeedSample(
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L
) {
    fun formatSpeed(bytesPerSec: Long): String = when {
        bytesPerSec >= 1_000_000L -> String.format("%.1f MB/s", bytesPerSec / 1_000_000.0)
        bytesPerSec >= 1_000L -> String.format("%.0f KB/s", bytesPerSec / 1_000.0)
        else -> "$bytesPerSec B/s"
    }
    val formattedDownload: String get() = "↓ ${formatSpeed(downloadBytesPerSec)}"
    val formattedUpload: String get() = "↑ ${formatSpeed(uploadBytesPerSec)}"
}

@Immutable
data class MonthlyDataUsage(
    val mobileBytes: Long = 0L,
    val wifiBytes: Long = 0L,
    val cycleDay: Int = 1,
    val cycleTotalDays: Int = 30,
    val cycleRangeLabel: String = "Day 1 – 30",
    val hasUsagePermission: Boolean = false
) {
    val mobileGb: Float get() = mobileBytes / 1_000_000_000f
    val wifiGb: Float get() = wifiBytes / 1_000_000_000f
}

@Immutable
data class RecentAppCard(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val lastUsedMillis: Long,
    val notificationSnippet: String? = null
)

@Immutable
data class MediaPlaybackState(
    val title: String = "Nothing Playing",
    val artist: String = "Tap to open music",
    val isPlaying: Boolean = false
)

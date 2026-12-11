package com.nour.launcher.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nour.launcher.core.model.DockStyle
import com.nour.launcher.core.model.GestureAction
import com.nour.launcher.core.model.GestureTrigger
import com.nour.launcher.core.model.HomeStylePreset
import com.nour.launcher.core.model.IconShape
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.VolumeControlOption
import com.nour.launcher.core.model.VolumeControlSettings
import com.nour.launcher.core.model.PageTransitionEffect
import com.nour.launcher.core.model.PaletteMood
import com.nour.launcher.core.model.defaultGestureBindings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.launcherDataStore by preferencesDataStore(name = "nour_launcher_prefs")

class LauncherPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val wpUri = stringPreferencesKey("wallpaper_uri")
        val wpBlur = floatPreferencesKey("wallpaper_blur")
        val wpZoom = floatPreferencesKey("wallpaper_zoom")
        val wpX = floatPreferencesKey("wallpaper_x")
        val wpY = floatPreferencesKey("wallpaper_y")
        val wpStretch = booleanPreferencesKey("wallpaper_stretch")
        val HOME_STYLE = stringPreferencesKey("home_style")
        val ICON_SHAPE = stringPreferencesKey("icon_shape")
        val SEED_COLOR = longPreferencesKey("seed_color_argb")
        val PALETTE_MOOD = stringPreferencesKey("palette_mood")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val POD_GLASS_OPACITY = floatPreferencesKey("pod_glass_opacity")
        val GRID_COLS = intPreferencesKey("grid_cols")
        val GRID_ROWS = intPreferencesKey("grid_rows")
        val DOCK_COUNT = intPreferencesKey("dock_count")
        val DOCK_STYLE = stringPreferencesKey("dock_style")
        val ICON_W_PX = intPreferencesKey("icon_w_px")
        val ICON_H_PX = intPreferencesKey("icon_h_px")
        val LOCK_ASPECT = booleanPreferencesKey("lock_aspect")
        val PAGE_TRANSITION = stringPreferencesKey("page_transition")
        val HOME_PAGE_COUNT = intPreferencesKey("home_page_count")
        val DATE_ROW_WIDGET = longPreferencesKey("date_row_widget_id")
        val TRANSITION_MS = intPreferencesKey("transition_ms")
        val MULTI_CENTER_TILT = floatPreferencesKey("multi_center_tilt")
        val DATA_CAP_GB = floatPreferencesKey("monthly_data_cap_gb")
        val CYCLE_START_DAY = intPreferencesKey("cycle_start_day")
        val SPEED_X_DP = intPreferencesKey("speed_overlay_x_dp")
        val SPEED_Y_DP = intPreferencesKey("speed_overlay_y_dp")
        val SPEED_DRAGGABLE = booleanPreferencesKey("speed_overlay_draggable")
        fun gestureKey(trigger: GestureTrigger) = stringPreferencesKey("gesture_${trigger.name}")
        fun volumeKey(option: VolumeControlOption) = intPreferencesKey("volume_control_${option.name}")
    }

    private fun readVolumeControl(prefs: androidx.datastore.preferences.core.Preferences): VolumeControlSettings =
        VolumeControlSettings(VolumeControlOption.entries.mapNotNull { option ->
            prefs[Keys.volumeKey(option)]?.takeIf { it != option.default }?.let { option to it }
        }.toMap())

    val settingsFlow: Flow<LauncherSettingsState> = context.launcherDataStore.data.map { p ->
        val defaults = defaultGestureBindings()
        val bindings = GestureTrigger.entries.associateWith { trigger ->
            val raw = p[Keys.gestureKey(trigger)]
            raw?.let { runCatching { GestureAction.valueOf(it) }.getOrNull() }
                ?: defaults[trigger]
                ?: GestureAction.NONE
        }
        LauncherSettingsState(
            onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
            homeStylePreset = p[Keys.HOME_STYLE]?.let { runCatching { HomeStylePreset.valueOf(it) }.getOrNull() }
                ?: HomeStylePreset.CLEAN_CLASSIC,
            iconShape = p[Keys.ICON_SHAPE]?.let { runCatching { IconShape.valueOf(it) }.getOrNull() }
                ?: IconShape.ROUNDED_SQUARE,
            seedColorArgb = p[Keys.SEED_COLOR] ?: 0xFF2EE59D,
            paletteMood = p[Keys.PALETTE_MOOD]?.let { runCatching { PaletteMood.valueOf(it) }.getOrNull() }
                ?: PaletteMood.TONAL_SPOT,
            darkMode = p[Keys.DARK_MODE] ?: true,
            podGlassOpacity = p[Keys.POD_GLASS_OPACITY] ?: 0.66f,
            gridColumns = p[Keys.GRID_COLS] ?: 4,
            gridRows = p[Keys.GRID_ROWS] ?: 5,
            dockCount = p[Keys.DOCK_COUNT] ?: 5,
            dockStyle = p[Keys.DOCK_STYLE]?.let { runCatching { DockStyle.valueOf(it) }.getOrNull() }
                ?: DockStyle.TRANSPARENT,
            iconWidthPx = p[Keys.ICON_W_PX] ?: 144,
            iconHeightPx = p[Keys.ICON_H_PX] ?: 144,
            lockIconAspectRatio = p[Keys.LOCK_ASPECT] ?: true,
            homePageCount = (p[Keys.HOME_PAGE_COUNT] ?: 1).coerceIn(1, 9),
            dateRowWidgetId = p[Keys.DATE_ROW_WIDGET] ?: 0L,
            pageTransition = p[Keys.PAGE_TRANSITION]?.let { runCatching { PageTransitionEffect.valueOf(it) }.getOrNull() }
                ?: PageTransitionEffect.CUBE_3D,
            transitionDurationMs = (p[Keys.TRANSITION_MS] ?: 150).coerceIn(90, 400),
            multiCenterTiltDeg = p[Keys.MULTI_CENTER_TILT] ?: -15f,
            monthlyDataCapGb = p[Keys.DATA_CAP_GB] ?: 30f,
            cycleStartDay = p[Keys.CYCLE_START_DAY] ?: 1,
            speedOverlayXdp = (p[Keys.SPEED_X_DP] ?: 10).coerceIn(0, 320),
            speedOverlayYdp = (p[Keys.SPEED_Y_DP] ?: 6).coerceIn(0, 140),
            speedOverlayDraggable = p[Keys.SPEED_DRAGGABLE] ?: false,
            gestureBindings = bindings,
            wallpaperUri = p[Keys.wpUri] ?: "",
                wallpaperBlur = p[Keys.wpBlur] ?: 0f,
                wallpaperZoom = p[Keys.wpZoom] ?: 0f,
                wallpaperX = p[Keys.wpX] ?: .5f,
                wallpaperY = p[Keys.wpY] ?: .5f,
                wallpaperStretch = p[Keys.wpStretch] ?: false,
                volumeControl = readVolumeControl(p)
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.launcherDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun updateSettings(transform: (LauncherSettingsState) -> LauncherSettingsState) {
        context.launcherDataStore.edit { p ->
            val current = LauncherSettingsState(
                onboardingCompleted = p[Keys.ONBOARDING_DONE] ?: false,
                homeStylePreset = p[Keys.HOME_STYLE]?.let { runCatching { HomeStylePreset.valueOf(it) }.getOrNull() } ?: HomeStylePreset.CLEAN_CLASSIC,
                iconShape = p[Keys.ICON_SHAPE]?.let { runCatching { IconShape.valueOf(it) }.getOrNull() } ?: IconShape.ROUNDED_SQUARE,
                seedColorArgb = p[Keys.SEED_COLOR] ?: 0xFF2EE59D,
                paletteMood = p[Keys.PALETTE_MOOD]?.let { runCatching { PaletteMood.valueOf(it) }.getOrNull() } ?: PaletteMood.TONAL_SPOT,
                darkMode = p[Keys.DARK_MODE] ?: true,
                podGlassOpacity = p[Keys.POD_GLASS_OPACITY] ?: 0.66f,
                gridColumns = p[Keys.GRID_COLS] ?: 4,
                gridRows = p[Keys.GRID_ROWS] ?: 5,
                dockCount = p[Keys.DOCK_COUNT] ?: 5,
                dockStyle = p[Keys.DOCK_STYLE]?.let { runCatching { DockStyle.valueOf(it) }.getOrNull() } ?: DockStyle.TRANSPARENT,
                iconWidthPx = p[Keys.ICON_W_PX] ?: 144,
                iconHeightPx = p[Keys.ICON_H_PX] ?: 144,
                lockIconAspectRatio = p[Keys.LOCK_ASPECT] ?: true,
                homePageCount = (p[Keys.HOME_PAGE_COUNT] ?: 1).coerceIn(1, 9),
                dateRowWidgetId = p[Keys.DATE_ROW_WIDGET] ?: 0L,
                pageTransition = p[Keys.PAGE_TRANSITION]?.let { runCatching { PageTransitionEffect.valueOf(it) }.getOrNull() } ?: PageTransitionEffect.CUBE_3D,
                transitionDurationMs = (p[Keys.TRANSITION_MS] ?: 150).coerceIn(90, 400),
                multiCenterTiltDeg = p[Keys.MULTI_CENTER_TILT] ?: -15f,
                monthlyDataCapGb = p[Keys.DATA_CAP_GB] ?: 30f,
                cycleStartDay = p[Keys.CYCLE_START_DAY] ?: 1,
                speedOverlayXdp = (p[Keys.SPEED_X_DP] ?: 10).coerceIn(0, 320),
                speedOverlayYdp = (p[Keys.SPEED_Y_DP] ?: 6).coerceIn(0, 140),
                speedOverlayDraggable = p[Keys.SPEED_DRAGGABLE] ?: false,
                wallpaperUri = p[Keys.wpUri] ?: "",
                wallpaperBlur = p[Keys.wpBlur] ?: 0f,
                wallpaperZoom = p[Keys.wpZoom] ?: 0f,
                wallpaperX = p[Keys.wpX] ?: .5f,
                wallpaperY = p[Keys.wpY] ?: .5f,
                wallpaperStretch = p[Keys.wpStretch] ?: false,
                volumeControl = readVolumeControl(p)
            )
            val next = transform(current)
            p[Keys.ONBOARDING_DONE] = next.onboardingCompleted
            p[Keys.HOME_STYLE] = next.homeStylePreset.name
            p[Keys.ICON_SHAPE] = next.iconShape.name
            p[Keys.SEED_COLOR] = next.seedColorArgb
            p[Keys.PALETTE_MOOD] = next.paletteMood.name
            p[Keys.DARK_MODE] = next.darkMode
            p[Keys.POD_GLASS_OPACITY] = next.podGlassOpacity
            p[Keys.GRID_COLS] = next.gridColumns.coerceIn(3, 7)
            p[Keys.GRID_ROWS] = next.gridRows.coerceIn(3, 8)
            p[Keys.DOCK_COUNT] = next.dockCount.coerceIn(1, 7)
            p[Keys.DOCK_STYLE] = next.dockStyle.name
            p[Keys.ICON_W_PX] = next.iconWidthPx.coerceIn(72, 240)
            p[Keys.ICON_H_PX] = next.iconHeightPx.coerceIn(72, 240)
            p[Keys.LOCK_ASPECT] = next.lockIconAspectRatio
            p[Keys.HOME_PAGE_COUNT] = next.homePageCount.coerceIn(1, 9)
            p[Keys.DATE_ROW_WIDGET] = next.dateRowWidgetId
            p[Keys.PAGE_TRANSITION] = next.pageTransition.name
            p[Keys.TRANSITION_MS] = next.transitionDurationMs.coerceIn(90, 400)
            p[Keys.MULTI_CENTER_TILT] = next.multiCenterTiltDeg.coerceIn(-30f, 0f)
            p[Keys.DATA_CAP_GB] = next.monthlyDataCapGb.coerceIn(1f, 500f)
            p[Keys.CYCLE_START_DAY] = next.cycleStartDay.coerceIn(1, 28)
            p[Keys.SPEED_X_DP] = next.speedOverlayXdp.coerceIn(0, 320)
            p[Keys.SPEED_Y_DP] = next.speedOverlayYdp.coerceIn(0, 140)
            p[Keys.SPEED_DRAGGABLE] = next.speedOverlayDraggable
            if (next.wallpaperUri != current.wallpaperUri) p[Keys.wpUri] = next.wallpaperUri
            if (next.wallpaperBlur != current.wallpaperBlur) p[Keys.wpBlur] = next.wallpaperBlur
            if (next.wallpaperZoom != current.wallpaperZoom) p[Keys.wpZoom] = next.wallpaperZoom
            if (next.wallpaperX != current.wallpaperX) p[Keys.wpX] = next.wallpaperX
            if (next.wallpaperY != current.wallpaperY) p[Keys.wpY] = next.wallpaperY
            if (next.wallpaperStretch != current.wallpaperStretch) p[Keys.wpStretch] = next.wallpaperStretch
            if (next.volumeControl != current.volumeControl) {
                VolumeControlOption.entries.forEach { option ->
                    val value = next.volumeControl[option]
                    if (value == option.default) p.remove(Keys.volumeKey(option)) else p[Keys.volumeKey(option)] = value
                }
            }
        }
    }

    suspend fun setGestureBinding(trigger: GestureTrigger, action: GestureAction) {
        context.launcherDataStore.edit { it[Keys.gestureKey(trigger)] = action.name }
    }
}

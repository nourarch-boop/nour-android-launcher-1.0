package com.nour.launcher.core.system

import android.app.KeyguardManager
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nour.launcher.NourLauncherApp
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.ui.NourLauncherTheme
import com.nour.launcher.feature.controlcenter.FloatingVolumeKnobHud
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal class VolumeKnobOverlay(private val app: NourLauncherApp) {
    private val bridge = app.hardwareBridge
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { dismiss() }
    private var window: ComposeView? = null
    private var manager: WindowManager? = null
    private var owner: WindowOwner? = null
    private var dragging = false

    private fun unlocked() = app.getSystemService(PowerManager::class.java).isInteractive &&
        !app.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    fun show(): Boolean {
        if (!unlocked() || !Settings.canDrawOverlays(app)) {
            dismiss()
            return false
        }
        if (window == null) {
            val display = app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return false
            val context = app.createDisplayContext(display).createWindowContext(LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            val wm = context.getSystemService(WindowManager::class.java)
            val session = WindowOwner()
            val view = ComposeView(context)
            view.setViewTreeLifecycleOwner(session)
            view.setViewTreeSavedStateRegistryOwner(session)
            view.setContent {
                val settings by app.preferences.settingsFlow.collectAsState(initial = LauncherSettingsState())
                var sound by remember { mutableStateOf(bridge.readVolumeState()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(150)
                        if (bridge.launcherHasFocus || !unlocked()) {
                            handler.post(timeout)
                            break
                        }
                        sound = bridge.readVolumeState()
                    }
                }
                NourLauncherTheme(settings.seedColorArgb, settings.darkMode) {
                    FloatingVolumeKnobHud(
                        visible = true, hwState = sound,
                        onVolumeChange = {
                            bridge.setLinkedVolume(it)
                            sound = bridge.readVolumeState()
                        },
                        onDragStateChange = { held -> dragging = held; resetTimeout() },
                        onBoundsChanged = {},
                        onToggleMute = { bridge.togglePopupMute(); resetTimeout() },
                        onToggleVibrate = { bridge.toggleVibrate(); resetTimeout() }
                    )
                }
            }
            val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                LayoutParams.TYPE_APPLICATION_OVERLAY, LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = (56 * context.resources.displayMetrics.density).roundToInt()
                title = "Nour volume knob"
            }
            window = view
            owner = session
            try {
                wm.addView(view, params)
                manager = wm
            } catch (failure: RuntimeException) {
                Log.w("NourVolume", "Could not display the volume knob", failure)
                dismiss()
                return false
            }
        }
        resetTimeout()
        return true
    }

    private fun resetTimeout() {
        handler.removeCallbacks(timeout)
        if (window != null && !dragging) handler.postDelayed(timeout, 2000L)
    }

    fun dismiss() {
        handler.removeCallbacks(timeout)
        val view = window ?: return
        window = null
        dragging = false
        try {
            manager?.removeViewImmediate(view)
        } catch (_: IllegalArgumentException) {
            // Android may already have removed the window when overlay access changed.
        }
        view.disposeComposition()
        owner?.registry?.currentState = Lifecycle.State.DESTROYED
        manager = null
        owner = null
    }

    private class WindowOwner : SavedStateRegistryOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
        private val controller = SavedStateRegistryController.create(this)
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

        init {
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }
    }
}

package com.nour.launcher.core.system

import android.Manifest
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

data class HardwareControlState(
    val wifiEnabled: Boolean = false,
    val wifiLabel: String = "Off",
    val bluetoothEnabled: Boolean = false,
    val bluetoothLabel: String = "Off",
    val mobileDataEnabled: Boolean = false,
    val mobileLabel: String = "Off",
    val flashlightOn: Boolean = false,
    val dndOn: Boolean = false,
    val autoRotateOn: Boolean = false,
    val brightnessFraction: Float = 0.7f,
    val volumeFraction: Float = 0.65f,
    val isMuted: Boolean = false,
    val popupMuteActive: Boolean = false,
    val isVibrate: Boolean = false,
    val isSilent: Boolean = false,
    val locationEnabled: Boolean = false
)

class HardwareControlBridge(private val context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private var flashlightState = false
    var launcherHasFocus = false
    var onLinkedVolumeChanged: (() -> Unit)? = null
    private val volumeHandler = Handler(Looper.getMainLooper())
    private var pendingVolume: Int? = null
    private var pendingShowUi = false
    private val linkedStreams = intArrayOf(AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM, AudioManager.STREAM_SYSTEM)

    fun readState(): HardwareControlState {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val wifiMgr = context.applicationContext.getSystemService(WifiManager::class.java)
        val wifiOn = wifiMgr?.isWifiEnabled == true
        val hasWifiTransport = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val hasCell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        val btAdapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val btOn = btAdapter?.isEnabled == true
        val btLabel = if (!btOn) "Off" else readConnectedBtName(btAdapter) ?: "On"

        val autoRotate = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }.getOrDefault(false)

        val brightness = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 180) / 255f
        }.getOrDefault(0.7f).coerceIn(0f, 1f)

        return readVolumeState().copy(
            wifiEnabled = wifiOn,
            wifiLabel = when {
                !wifiOn -> "Off"
                hasWifiTransport -> "Connected"
                else -> "On"
            },
            bluetoothEnabled = btOn,
            bluetoothLabel = btLabel,
            mobileDataEnabled = hasCell,
            mobileLabel = if (hasCell) "5G / LTE" else "Off",
            flashlightOn = flashlightState,
            autoRotateOn = autoRotate,
            brightnessFraction = brightness,
            locationEnabled = context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
        )
    }

    fun readVolumeState(): HardwareControlState {
        val filter = notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 10
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        return HardwareControlState(
            dndOn = filter != NotificationManager.INTERRUPTION_FILTER_ALL,
            volumeFraction = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f),
            isMuted = curVol == 0 || audioManager?.isStreamMute(AudioManager.STREAM_MUSIC) == true,
            popupMuteActive = filter == NotificationManager.INTERRUPTION_FILTER_NONE &&
                runCatching { notificationManager?.let { popupMuteRule(it)?.value?.isEnabled } }.getOrNull() == true,
            isVibrate = ringerMode == AudioManager.RINGER_MODE_VIBRATE,
            isSilent = ringerMode == AudioManager.RINGER_MODE_SILENT
        )
    }

    private fun readConnectedBtName(adapter: android.bluetooth.BluetoothAdapter): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return runCatching { adapter.bondedDevices?.firstOrNull()?.name }.getOrNull()
    }

    fun toggleFlashlight(): Boolean {
        val cm = cameraManager ?: return false
        val camId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        flashlightState = !flashlightState
        runCatching { cm.setTorchMode(camId, flashlightState) }
        return flashlightState
    }

    fun toggleDnd() {
        val nm = notificationManager ?: return
        if (!nm.isNotificationPolicyAccessGranted) {
            openSystemSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            return
        }
        val next = if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        nm.setInterruptionFilter(next)
    }

    fun toggleAutoRotate() {
        if (!Settings.System.canWrite(context)) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val cur = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
        Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (cur == 1) 0 else 1)
    }

    fun setBrightness(fraction: Float) {
        if (!Settings.System.canWrite(context)) return
        val value = (fraction.coerceIn(0.02f, 1f) * 255f).toInt()
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
    }

    fun setLinkedVolume(fraction: Float) {
        val am = audioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        changeLinkedVolume((fraction.coerceIn(0f, 1f) * max).roundToInt(), false)
    }

    fun handleVolumeKey(event: KeyEvent, showExternalOverlay: (() -> Boolean)? = null): Boolean {
        val delta = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 1
            KeyEvent.KEYCODE_VOLUME_DOWN -> -1
            else -> return false
        }
        val am = audioManager ?: return false
        if (am.mode != AudioManager.MODE_NORMAL || am.isVolumeFixed) return false
        if (event.action == KeyEvent.ACTION_DOWN) {
            val current = pendingVolume ?: am.getStreamVolume(AudioManager.STREAM_MUSIC)
            // Home draws its own HUD. Outside Home, fall back to Android's panel if the overlay cannot open.
            val useSystemPanel = showExternalOverlay?.invoke() == false
            changeLinkedVolume((current + delta).coerceIn(0, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)),
                useSystemPanel, promptForAccess = showExternalOverlay == null)
        }
        return true
    }

    private fun changeLinkedVolume(index: Int, showSystemUi: Boolean, promptForAccess: Boolean = true) {
        val manager = notificationManager ?: return
        if (index == 0) {
            pendingVolume = null
            if (manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_NONE) {
                setPopupMuted(true, promptForAccess = promptForAccess)
            }
            return
        }
        if (pendingVolume != null) {
            pendingVolume = index
            pendingShowUi = showSystemUi
            return
        }
        if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) {
            if (!setPopupMuted(false, promptForAccess = false)) return
            pendingVolume = index
            pendingShowUi = showSystemUi
            finishUnmuting(12)
        } else applyLinkedVolume(index, showSystemUi)
    }

    // Android releases the rule's stream mutes asynchronously.
    private fun finishUnmuting(attemptsLeft: Int) {
        val index = pendingVolume ?: return
        if (notificationManager?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) {
            if (attemptsLeft > 0) volumeHandler.postDelayed({ finishUnmuting(attemptsLeft - 1) }, 50L)
            else pendingVolume = null
            return
        }
        pendingVolume = null
        applyLinkedVolume(index, pendingShowUi)
        onLinkedVolumeChanged?.invoke()
    }

    private fun applyLinkedVolume(index: Int, showSystemUi: Boolean) {
        val am = audioManager ?: return
        if (am.isVolumeFixed) return
        val music = AudioManager.STREAM_MUSIC
        try {
            if (am.getStreamVolume(music) != index || showSystemUi) {
                am.setStreamVolume(music, index, if (showSystemUi) AudioManager.FLAG_SHOW_UI else 0)
            }
            val fraction = am.getStreamVolume(music).toFloat() / am.getStreamMaxVolume(music).coerceAtLeast(1)
            if (fraction <= 0f) return
            for (stream in linkedStreams) {
                val max = am.getStreamMaxVolume(stream)
                if (max < 1) continue
                val level = (fraction * max).roundToInt().coerceIn(maxOf(1, am.getStreamMinVolume(stream)), max)
                if (am.getStreamVolume(stream) != level) am.setStreamVolume(stream, level, 0)
            }
        } catch (error: SecurityException) {
            android.util.Log.w("NourVolume", "Android restricted the volume change", error)
            Toast.makeText(context, "Android restricted the volume change. Check Do Not Disturb access.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun popupMuteRule(manager: NotificationManager) = manager.automaticZenRules.entries
        .firstOrNull { it.value.conditionId == VolumeMuteConditionService.id(context) }

    fun togglePopupMute() {
        pendingVolume = null
        setPopupMuted(!readVolumeState().popupMuteActive, promptForAccess = true)
    }

    private fun setPopupMuted(muted: Boolean, promptForAccess: Boolean): Boolean {
        val manager = notificationManager ?: return false
        if (!manager.isNotificationPolicyAccessGranted) {
            Toast.makeText(context, "Allow Do Not Disturb access for Nour Launcher, then tap Mute all.", Toast.LENGTH_LONG).show()
            if (promptForAccess) openSystemSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            return false
        }
        try {
            val existing = popupMuteRule(manager)
            if (existing != null) {
                val wasActive = existing.value.isEnabled &&
                    manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
                if (muted && wasActive) return true
                check(manager.removeAutomaticZenRule(existing.key))
            }
            if (!muted) return existing != null
            val conditionId = VolumeMuteConditionService.id(context)
            val owner = ComponentName(context, VolumeMuteConditionService::class.java)
            val rule = AutomaticZenRule("Nour Launcher mute", owner, null, conditionId,
                null, NotificationManager.INTERRUPTION_FILTER_NONE, true)
            val ruleId = checkNotNull(manager.addAutomaticZenRule(rule))
            manager.setAutomaticZenRuleState(ruleId, VolumeMuteConditionService.activeCondition(conditionId))
            return true
        } catch (error: RuntimeException) {
            android.util.Log.w("NourVolume", "Could not change the volume popup's mute rule", error)
            Toast.makeText(context, "Android couldn't change Mute all. Check Do Not Disturb access.", Toast.LENGTH_LONG).show()
            return false
        }
    }

    fun toggleVibrate() {
        val am = audioManager ?: return
        val next = if (am.ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
            AudioManager.RINGER_MODE_NORMAL
        } else {
            AudioManager.RINGER_MODE_VIBRATE
        }
        runCatching { am.ringerMode = next }
    }

    fun cycleRingerMode() {
        val am = audioManager ?: return
        val nextMode = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        try {
            am.ringerMode = nextMode
        } catch (_: SecurityException) {
            if (notificationManager?.isNotificationPolicyAccessGranted == false) {
                openSystemSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }
        }
    }

    fun openLocationSettings() {
        openSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    }

    private fun openSystemSettings(action: String) {
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Sanctioned Android 10+ inline Settings Panels for OS-restricted connectivity toggles. */
    fun openInternetPanel() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openBluetoothSettings() {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

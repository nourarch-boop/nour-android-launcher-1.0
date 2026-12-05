package com.nour.launcher.core.system

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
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
import android.provider.Settings
import androidx.core.content.ContextCompat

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
    val isVibrate: Boolean = false,
    val isSilent: Boolean = false,
    val locationEnabled: Boolean = false
)

class HardwareControlBridge(private val context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private var flashlightState = false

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

        val dndOn = (notificationManager?.currentInterruptionFilter
            ?: NotificationManager.INTERRUPTION_FILTER_ALL) != NotificationManager.INTERRUPTION_FILTER_ALL

        val autoRotate = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
        }.getOrDefault(false)

        val brightness = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 180) / 255f
        }.getOrDefault(0.7f).coerceIn(0f, 1f)

        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 10
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

        return HardwareControlState(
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
            dndOn = dndOn,
            autoRotateOn = autoRotate,
            brightnessFraction = brightness,
            volumeFraction = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f),
            isMuted = curVol == 0 || audioManager?.isStreamMute(AudioManager.STREAM_MUSIC) == true,
            isVibrate = ringerMode == AudioManager.RINGER_MODE_VIBRATE,
            isSilent = ringerMode == AudioManager.RINGER_MODE_SILENT,
            locationEnabled = context.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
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

    fun setMusicVolume(fraction: Float) {
        val am = audioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, (fraction.coerceIn(0f, 1f) * max).toInt(), 0)
    }

    fun stepMusicVolume(direction: Int) {
        audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
    }

    fun toggleMute() {
        audioManager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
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

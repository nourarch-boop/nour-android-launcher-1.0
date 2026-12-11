package com.nour.launcher.core.system

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionChecklistItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val isGranted: Boolean,
    val isRequired: Boolean = false
)

class PermissionOrchestrator(private val context: Context) {

    fun evaluateAll(): List<PermissionChecklistItem> = listOf(
        PermissionChecklistItem(
            id = "role_home",
            title = "Default Home Launcher",
            subtitle = "Set Nour Launcher as your primary home screen",
            isGranted = isDefaultHome(),
            isRequired = true
        ),
        PermissionChecklistItem(
            id = "write_settings",
            title = "Modify System Settings",
            subtitle = "Control Center Brightness & Auto-Rotate knobs",
            isGranted = Settings.System.canWrite(context)
        ),
        PermissionChecklistItem(
            id = "dnd_policy",
            title = "Do Not Disturb Access",
            subtitle = "Control Center DND knob & Volume HUD Mute/Silent",
            isGranted = isDndGranted()
        ),
        PermissionChecklistItem(
            id = "usage_stats",
            title = "Usage Access",
            subtitle = "00 Page Monthly 1–30 Data Tracker & Multi Center recent apps",
            isGranted = isUsageAccessGranted()
        ),
        PermissionChecklistItem(
            id = "notification_listener",
            title = "Notification & Media Access",
            subtitle = "Control Center playback bar, app badges & Multi Center previews",
            isGranted = isNotificationListenerEnabled()
        ),
        PermissionChecklistItem(
            id = "accessibility",
            title = "Accessibility Gestures Service",
            subtitle = "Linked volume buttons outside Home, screenshots, lock screen and notification shade",
            isGranted = isAccessibilityEnabled()
        ),
        PermissionChecklistItem(
            id = "overlay",
            title = "Display Over Other Apps",
            subtitle = "System-wide Floating Volume Knob HUD outside the launcher",
            isGranted = Settings.canDrawOverlays(context)
        ),
        PermissionChecklistItem(
            id = "runtime",
            title = "Bluetooth & Contacts",
            subtitle = "Live Bluetooth device names on Control Center pills & Search",
            isGranted = areRuntimePermissionsGranted()
        )
    )

    fun isDefaultHome(): Boolean {
        val rm = context.getSystemService(RoleManager::class.java)
        return rm?.isRoleHeld(RoleManager.ROLE_HOME) == true
    }

    fun isDndGranted(): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        return nm?.isNotificationPolicyAccessGranted == true
    }

    fun isUsageAccessGranted(): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isNotificationListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val expected = ComponentName(context, LauncherNotificationListener::class.java).flattenToString()
        return flat.split(":").any { it.equals(expected, ignoreCase = true) }
    }

    fun isAccessibilityEnabled(): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val expected = ComponentName(context, LauncherAccessibilityService::class.java).flattenToString()
        return flat.split(":").any { it.equals(expected, ignoreCase = true) }
    }

    fun areRuntimePermissionsGranted(): Boolean {
        return requiredRuntimePermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredRuntimePermissions(): Array<String> = buildList {
        add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    fun intentFor(id: String): Intent? = when (id) {
        "role_home" -> context.getSystemService(RoleManager::class.java)
            ?.createRequestRoleIntent(RoleManager.ROLE_HOME)
        "write_settings" -> Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        "dnd_policy" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        "usage_stats" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        "notification_listener" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        "overlay" -> Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        else -> null
    }
}

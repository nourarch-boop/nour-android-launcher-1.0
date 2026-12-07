package com.nour.launcher.feature.home

import android.app.ActivityOptions
import android.os.Build
import android.app.Notification
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.nour.launcher.core.system.LauncherNotificationListener

@Composable
internal fun NotificationPopupButton(accent: Color) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Rounded.Notifications, "Notifications", tint = accent, modifier = Modifier.size(21.dp))
    }
    if (!open) return
    val entries by LauncherNotificationListener.notifications.collectAsState()
    val context = LocalContext.current
    Dialog(onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .5f), RoundedCornerShape(20.dp)).padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Notifications", color = Color.White, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { LauncherNotificationListener.clearNotifications() },
                    enabled = entries.orEmpty().any { it.isClearable }) {
                    Text("Clear all", color = if (entries.orEmpty().any { it.isClearable }) accent else Color.LightGray)
                }
            }
            if (entries == null) {
                Text("Notification access is needed to show your notifications.", color = Color.White)
                TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
                    Text("Notification access", color = accent)
                }
            } else if (entries.isNullOrEmpty()) {
                Text("No notifications", color = Color.White)
            } else LazyColumn(Modifier.heightIn(max = 440.dp)) {
                items(entries.orEmpty(), key = { it.key }) { entry ->
                    val n = entry.notification
                    val pm = context.packageManager
                    val label = remember(entry.packageName) { runCatching {
                        pm.getApplicationLabel(pm.getApplicationInfo(entry.packageName, 0)).toString()
                    }.getOrDefault(entry.packageName) }
                    val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                    val body = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                        ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
                    val iconSize = with(LocalDensity.current) { 36.dp.roundToPx() }
                    val appIcon = remember(entry.packageName, entry.user, iconSize) {
                        val drawable = runCatching { pm.getApplicationIcon(entry.packageName) }
                            .getOrElse { pm.defaultActivityIcon }
                        drawable.toBitmap(iconSize, iconSize).asImageBitmap()
                    }
                    Row(Modifier.fillMaxWidth().clickable {
                        val launched = runCatching {
                            val target = n.contentIntent
                            if (target != null) {
                                val options = if (Build.VERSION.SDK_INT >= 34) ActivityOptions.makeBasic().apply {
                                    setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                                }.toBundle() else null
                                target.send(context, 0, null, null, null, null, options)
                            } else {
                                val appIntent = pm.getLaunchIntentForPackage(entry.packageName) ?: return@runCatching false
                                context.startActivity(appIntent)
                                Toast.makeText(context, "Opened app. This notification has no direct link.", Toast.LENGTH_SHORT).show()
                            }
                            true
                        }.getOrDefault(false)
                        if (launched) {
                            if (n.flags and Notification.FLAG_AUTO_CANCEL != 0) LauncherNotificationListener.dismissNotification(entry.key)
                            open = false
                        } else Toast.makeText(context, "This notification has no available destination.", Toast.LENGTH_SHORT).show()
                    }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Image(appIcon, contentDescription = null, modifier = Modifier.size(36.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label, color = accent, style = MaterialTheme.typography.labelMedium)
                            if (title.isNotBlank()) Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall)
                            if (body.isNotBlank()) Text(body, color = Color.White)
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = .2f))
                }
            }
        }
    }
}

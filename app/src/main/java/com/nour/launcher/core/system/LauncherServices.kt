package com.nour.launcher.core.system

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import android.view.KeyEvent
import com.nour.launcher.NourLauncherApp
import com.nour.launcher.LauncherActivity
import com.nour.launcher.core.hub.NourHub
import com.nour.launcher.core.model.MediaPlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Accessibility Service powering:
 * - 3-Finger Pull Down -> Take Screenshot (GLOBAL_ACTION_TAKE_SCREENSHOT)
 * - Double-Tap -> Lock Screen (GLOBAL_ACTION_LOCK_SCREEN)
 * - Expand Notifications / Quick Settings / Recents
 * Never reads or collects screen content.
 */
class LauncherAccessibilityService : AccessibilityService() {
    private val volumeOverlay by lazy { VolumeKnobOverlay(application as NourLauncherApp) }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        val bridge = (application as NourLauncherApp).hardwareBridge
        if (bridge.launcherHasFocus) return false
        return bridge.handleVolumeKey(event, volumeOverlay::show)
    }

    private var ignoreOverviewUntil = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val windowPackage = event.packageName?.toString()
        val windowClass = event.className?.toString() ?: return
        if (windowPackage !in overviewPackages ||
            !(windowClass.endsWith(".RecentsActivity") || windowClass.endsWith(".OverviewActivity"))
        ) return

        // Gesture navigation also shows Overview during an ordinary swipe to Home.
        // Only replace Overview when Android is using its three-button navigation bar.
        if (android.provider.Settings.Secure.getInt(contentResolver, "navigation_mode", -1) != 0) return

        val now = SystemClock.elapsedRealtime()
        if (now < ignoreOverviewUntil || getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return

        ignoreOverviewUntil = now + 750L
        startActivity(
            Intent(this, LauncherActivity::class.java)
                .setAction(ACTION_OPEN_MULTI_CENTER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        )
    }

    override fun onInterrupt() = volumeOverlay.dismiss()

    override fun onDestroy() {
        volumeOverlay.dismiss()
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_OPEN_MULTI_CENTER = "com.nour.launcher.ACTION_OPEN_MULTI_CENTER"
        private val overviewPackages = setOf("com.android.launcher3", "com.google.android.apps.nexuslauncher", "com.android.systemui")
        @Volatile private var instance: LauncherAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        fun takeScreenshot(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) == true

        fun lockScreen(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true

        fun expandNotifications(context: Context): Boolean {
            if (instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true) return true

            // Some Android builds expose panel expansion through the existing EXPAND_STATUS_BAR permission.
            val statusBar = context.getSystemService("statusbar") ?: return false
            return runCatching {
                statusBar.javaClass.getMethod("expandNotificationsPanel").invoke(statusBar)
            }.isSuccess
        }

        fun openSystemRecents(): Boolean {
            val service = instance ?: return false
            // Preserve the stock overview when an explicit system shortcut requests it.
            service.ignoreOverviewUntil = SystemClock.elapsedRealtime() + 1_500L
            return service.performGlobalAction(GLOBAL_ACTION_RECENTS)
        }
    }
}

/**
 * Notification Listener powering:
 * - Control Center bottom Playback Bar (MediaSessionManager)
 * - App notification badges
 * - Multi Center live notification previews
 */
class LauncherNotificationListener : NotificationListenerService() {

    private val popupPreferences by lazy { getSharedPreferences("notification_popup", MODE_PRIVATE) }
    private val hiddenKeys by lazy {
        popupPreferences.getStringSet("hidden_keys", emptySet()).orEmpty().toMutableSet()
    }

    private fun saveHiddenKeys() {
        popupPreferences.edit().putStringSet("hidden_keys", hiddenKeys.toSet()).apply()
    }

    private fun clearPopup(entries: List<StatusBarNotification>) {
        val keys = entries.map { it.key }
        // Keep ongoing services running, but remove their rows from this popup.
        if (hiddenKeys.addAll(keys)) saveHiddenKeys()
        _notifications.value = _notifications.value?.filterNot { it.key in hiddenKeys }
        val dismissible = entries.filter { it.isClearable }.map { it.key }
        if (dismissible.isNotEmpty()) cancelNotifications(dismissible.toTypedArray())
    }

    private val hub by lazy { NourHub.get(this) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        refreshNotifications()
        refreshMediaSession()
        runCatching { activeNotifications?.toList() }.getOrNull()?.let { hub.onSnapshot(it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
        refreshMediaSession()
        if (sbn != null) hub.onPosted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?, rankingMap: RankingMap?, reason: Int) {
        if (sbn != null && hiddenKeys.remove(sbn.key)) saveHiddenKeys()
        refreshNotifications()
        refreshMediaSession()
        if (sbn != null) hub.onRemoved(sbn, reason)
    }

    private fun disconnect() {
        if (instance === this) {
            instance = null
            _notifications.value = null
            _snippets.value = emptyMap()
        }
    }

    override fun onListenerDisconnected() {
        disconnect()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun refreshNotifications() {
        val list = runCatching { activeNotifications?.toList() }.getOrNull() ?: return
        if (hiddenKeys.retainAll(list.map { it.key }.toSet())) saveHiddenKeys()
        val map = mutableMapOf<String, String>()
        for (n in list) {
            val text = n.notification.extras?.getCharSequence("android.text")?.toString()
                ?: n.notification.extras?.getCharSequence("android.title")?.toString()
            if (!text.isNullOrBlank()) {
                map[n.packageName] = text
            }
        }
        _notifications.value = list.filterNot { it.key in hiddenKeys }.sortedByDescending { it.postTime }
        _snippets.value = map
    }

    private fun refreshMediaSession() {
        val msm = getSystemService(MediaSessionManager::class.java) ?: return
        val sessions = runCatching {
            msm.getActiveSessions(ComponentName(this, LauncherNotificationListener::class.java))
        }.getOrDefault(emptyList())
        activeController = sessions.firstOrNull()
        val ctrl = activeController
        if (ctrl == null) {
            _mediaState.value = MediaPlaybackState()
        } else {
            val meta = ctrl.metadata
            val title = meta?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: "Active Media"
            val artist = meta?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            _mediaState.value = MediaPlaybackState(title = title, artist = artist, isPlaying = playing)
        }
    }

    companion object {
        @Volatile private var instance: LauncherNotificationListener? = null
        @Volatile private var activeController: MediaController? = null

        private val _mediaState = MutableStateFlow(MediaPlaybackState())
        val mediaState: StateFlow<MediaPlaybackState> = _mediaState.asStateFlow()

        private val _notifications = MutableStateFlow<List<StatusBarNotification>?>(null)
        val notifications = _notifications.asStateFlow()

        fun clearNotifications(entries: List<StatusBarNotification>) { instance?.clearPopup(entries) }
        fun dismissNotification(key: String) { instance?.cancelNotification(key) }
        fun snooze(key: String, durationMs: Long) {
            if (durationMs > 0) runCatching { instance?.snoozeNotification(key, durationMs) }
        }

        private val _snippets = MutableStateFlow<Map<String, String>>(emptyMap())
        val notificationSnippets: StateFlow<Map<String, String>> = _snippets.asStateFlow()

        fun togglePlayPause() {
            val ctrl = activeController ?: return
            val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            if (playing) ctrl.transportControls.pause() else ctrl.transportControls.play()
            instance?.refreshMediaSession()
        }

        fun skipNext() {
            activeController?.transportControls?.skipToNext()
            instance?.refreshMediaSession()
        }

        fun skipPrevious() {
            activeController?.transportControls?.skipToPrevious()
            instance?.refreshMediaSession()
        }
    }
}

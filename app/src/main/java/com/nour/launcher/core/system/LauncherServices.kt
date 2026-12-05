package com.nour.launcher.core.system

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.nour.launcher.LauncherActivity
import com.nour.launcher.core.model.MediaPlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Accessibility Service powering:
 * - 3-Finger Pull Down -> Take Screenshot (GLOBAL_ACTION_TAKE_SCREENSHOT)
 * - Double-Tap -> Lock Screen (GLOBAL_ACTION_LOCK_SCREEN)
 * - Expand Notifications / Quick Settings / Recents
 * - Square Recents button intercept -> launches Nour Multi Center
 * Never reads or collects screen content.
 */
class LauncherAccessibilityService : AccessibilityService() {

    private var lastTriggerMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event?.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_APP_SWITCH) {
            launchMultiCenter()
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString().orEmpty().lowercase()
        val cls = event.className?.toString().orEmpty().lowercase()
        val isRecentsWindow = cls.contains("recents") ||
            cls.contains("overview") ||
            (pkg.contains("launcher3") && cls.contains("quickstep")) ||
            (pkg == "com.android.systemui" && cls.contains("recents"))

        if (isRecentsWindow) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerMs > 600L) {
                lastTriggerMs = now
                launchMultiCenter()
            }
        }
    }

    override fun onInterrupt() = Unit

    private fun launchMultiCenter() {
        val intent = Intent(this, LauncherActivity::class.java).apply {
            action = ACTION_OPEN_MULTI_CENTER
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        runCatching { startActivity(intent) }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_OPEN_MULTI_CENTER = "com.nour.launcher.ACTION_OPEN_MULTI_CENTER"
        @Volatile private var instance: LauncherAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        fun takeScreenshot(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) == true

        fun lockScreen(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true

        fun expandNotifications(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true

        fun openSystemRecents(): Boolean =
            instance?.performGlobalAction(GLOBAL_ACTION_RECENTS) == true
    }
}

/**
 * Notification Listener powering:
 * - Control Center bottom Playback Bar (MediaSessionManager)
 * - App notification badges
 * - Multi Center live notification previews
 */
class LauncherNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        refreshNotifications()
        refreshMediaSession()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
        refreshMediaSession()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
        refreshMediaSession()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun refreshNotifications() {
        val list = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val map = mutableMapOf<String, String>()
        for (n in list) {
            val text = n.notification.extras?.getCharSequence("android.text")?.toString()
                ?: n.notification.extras?.getCharSequence("android.title")?.toString()
            if (!text.isNullOrBlank()) {
                map[n.packageName] = text
            }
        }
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

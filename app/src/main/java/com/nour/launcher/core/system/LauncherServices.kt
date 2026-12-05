package com.nour.launcher.core.system

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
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

package com.nour.launcher.core.system

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.RequiresApi
import com.nour.launcher.NourLauncherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/** Optional, RAM-only previews for the launcher's own Multi Center cards. */
class MultiCenterPreviewService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var request = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        enabledState.value = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!enabledState.value || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val appPackage = event?.packageName?.toString() ?: return
        val windowId = event.windowId
        val apps = (application as NourLauncherApp).appRepository.apps.value
        if (appPackage == packageName || apps.none { it.packageName == appPackage }) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) cancelPending()
            return
        }
        if (windowId < 0) return

        cancelPending()
        val currentRequest = request
        // Wait for navigation, a tap, or scrolling to settle before copying a frame.
        main.postDelayed({ capture(appPackage, windowId, currentRequest) }, 650)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun capture(appPackage: String, windowId: Int, currentRequest: Int) {
        val activeApp = windows.any {
            it.id == windowId && it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive
        }
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (!activeApp || locked || !enabledState.value || currentRequest != request) return

        takeScreenshotOfWindow(windowId, Dispatchers.Default.asExecutor(), object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val thumbnail = runCatching {
                    screenshot.hardwareBuffer.use { buffer ->
                        val bitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace) ?: return
                        val scale = minOf(1f, 720f / maxOf(bitmap.width, bitmap.height))
                        Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                            true
                        )
                    }
                }.getOrNull() ?: return
                main.post {
                    if (currentRequest == request && enabledState.value) {
                        previews.put(appPackage, thumbnail)
                    }
                }
            }

            override fun onFailure(errorCode: Int) {
                if (errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) {
                    main.post {
                        if (currentRequest == request) previews.remove(appPackage)
                    }
                }
            }
        })
    }

    private fun cancelPending() {
        request++
        main.removeCallbacksAndMessages(null)
    }

    override fun onInterrupt() {
        cancelPending()
    }

    override fun onDestroy() {
        cancelPending()
        enabledState.value = false
        clearPreviews()
        super.onDestroy()
    }

    companion object {
        private val previews = LruCache<String, Bitmap>(10)
        private val enabledState = MutableStateFlow(false)
        val enabled = enabledState.asStateFlow()

        fun previewOf(packageName: String): Bitmap? = previews[packageName]

        fun clearPreviews() = previews.evictAll()
    }
}

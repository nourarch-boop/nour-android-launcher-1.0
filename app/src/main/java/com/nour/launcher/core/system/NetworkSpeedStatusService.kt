package com.nour.launcher.core.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.TrafficStats
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs
import com.nour.launcher.LauncherActivity
import com.nour.launcher.NourLauncherApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Displays real-time internet download speed on the TOP-LEFT of the status bar
 * ON TOP OF ALL APPLICATIONS (replacing the top-left watch position while keeping
 * Android's right-side battery & network icons visible), using SYSTEM_ALERT_WINDOW.
 * Falls back to a status-bar notification icon if Overlay permission is not granted.
 */
class NetworkSpeedStatusService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var notificationManager: NotificationManager
    private var windowManager: WindowManager? = null
    private var overlayView: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var leftPullStrip: View? = null
    private var rightPullStrip: View? = null
    private var currentXdp: Int = 10
    private var currentYdp: Int = 6
    private var isDraggable: Boolean = false
    @Volatile private var isScreenOn = true

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenOn = false
                Intent.ACTION_SCREEN_ON -> isScreenOn = true
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(NotificationManager::class.java)
        windowManager = getSystemService(WindowManager::class.java)
        isScreenOn = getSystemService(PowerManager::class.java)?.isInteractive != false

        // Remove any previous speed notification from Android's Notification Center
        runCatching {
            notificationManager.cancel(NOTIFICATION_ID)
            notificationManager.deleteNotificationChannel(CHANNEL_ID)
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(screenReceiver, filter)

        mainHandler.post {
            attachTopLeftOverlayIfAllowed()
            attachGlobalTopPullStripsIfAllowed()
        }
        observeOverlaySettings()
        startSpeedLoop()
    }

    /**
     * Global top-edge pull-down strips working over ALL applications:
     * - Top-Left pull down -> System Notifications
     * - Top-Right pull down -> Nour Control Center
     */
    private fun attachGlobalTopPullStripsIfAllowed() {
        if (!Settings.canDrawOverlays(this)) return
        val wm = windowManager ?: return
        val dm = resources.displayMetrics
        fun dp(f: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, f, dm).toInt()
        val stripWidth = (dm.widthPixels * 0.34f).toInt()
        val stripHeight = dp(30f)
        val swipeTriggerPx = dp(24f).toFloat()

        fun createStrip(gravity: Int, onPullDown: () -> Unit): View {
            val v = View(this).apply { setBackgroundColor(Color.TRANSPARENT) }
            var downX = 0f
            var downY = 0f
            var fired = false
            v.setOnTouchListener { _, ev ->
                when (ev.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = ev.rawX
                        downY = ev.rawY
                        fired = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!fired) {
                            val dy = ev.rawY - downY
                            val dx = ev.rawX - downX
                            if (dy > swipeTriggerPx && dy > abs(dx)) {
                                fired = true
                                onPullDown()
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
            val lp = WindowManager.LayoutParams(
                stripWidth,
                stripHeight,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                this.gravity = gravity
                x = 0
                y = 0
            }
            runCatching { wm.addView(v, lp) }
            return v
        }

        if (leftPullStrip == null) {
            leftPullStrip = createStrip(Gravity.TOP or Gravity.START) {
                LauncherAccessibilityService.expandNotifications(this)
            }
        }
        if (rightPullStrip == null) {
            rightPullStrip = createStrip(Gravity.TOP or Gravity.END) {
                val intent = Intent(this, LauncherActivity::class.java).apply {
                    action = LauncherActivity.ACTION_OPEN_CONTROL_CENTER
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
                }
                runCatching { startActivity(intent) }
            }
        }
    }

    private fun observeOverlaySettings() {
        val prefs = (application as? NourLauncherApp)?.preferences ?: return
        serviceScope.launch {
            prefs.settingsFlow.collect { s ->
                currentXdp = s.speedOverlayXdp
                currentYdp = s.speedOverlayYdp
                isDraggable = s.speedOverlayDraggable
                mainHandler.post { applyOverlayPositionAndDrag() }
            }
        }
    }

    private fun applyOverlayPositionAndDrag() {
        val v = overlayView ?: return
        val params = overlayParams ?: return
        val dm = resources.displayMetrics
        fun dp(f: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, f, dm).toInt()
        params.x = dp(currentXdp.toFloat())
        params.y = dp(currentYdp.toFloat())
        params.flags = if (isDraggable) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        runCatching { windowManager?.updateViewLayout(v, params) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        mainHandler.post { attachTopLeftOverlayIfAllowed() }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        mainHandler.post { removeTopLeftOverlay() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun attachTopLeftOverlayIfAllowed() {
        if (overlayView != null || !Settings.canDrawOverlays(this)) return
        val dm = resources.displayMetrics
        fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, dm).toInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10f).toFloat()
            setColor(Color.parseColor("#E60B1014"))
        }

        val tv = TextView(this).apply {
            text = "↓ 0 KB/s"
            setTextColor(Color.parseColor("#2EE59D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            background = bg
            setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(currentXdp.toFloat())
            y = dp(currentYdp.toFloat())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        // Direct finger drag when unlocked in Settings -> Appearance
        var initX = 0
        var initY = 0
        var downX = 0f
        var downY = 0f
        tv.setOnTouchListener { _, event ->
            if (!isDraggable) return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    downX = event.rawX
                    downY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (initX + (event.rawX - downX).toInt()).coerceAtLeast(0)
                    params.y = (initY + (event.rawY - downY).toInt()).coerceAtLeast(0)
                    runCatching { windowManager?.updateViewLayout(tv, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val xDp = (params.x / dm.density).toInt().coerceIn(0, 320)
                    val yDp = (params.y / dm.density).toInt().coerceIn(0, 140)
                    val prefs = (application as? NourLauncherApp)?.preferences
                    serviceScope.launch {
                        prefs?.updateSettings { it.copy(speedOverlayXdp = xDp, speedOverlayYdp = yDp) }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager?.addView(tv, params)
            overlayView = tv
            overlayParams = params
            applyOverlayPositionAndDrag()
        }
    }

    private fun removeTopLeftOverlay() {
        overlayView?.let { v -> runCatching { windowManager?.removeView(v) } }
        overlayView = null
        leftPullStrip?.let { v -> runCatching { windowManager?.removeView(v) } }
        leftPullStrip = null
        rightPullStrip?.let { v -> runCatching { windowManager?.removeView(v) } }
        rightPullStrip = null
    }

    private fun startSpeedLoop() {
        serviceScope.launch {
            var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var lastTime = System.currentTimeMillis()

            while (isActive) {
                delay(1000L)
                if (!isScreenOn) {
                    lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                    lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                    lastTime = System.currentTimeMillis()
                    continue
                }
                val now = System.currentTimeMillis()
                val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val sec = ((now - lastTime).coerceAtLeast(1L)) / 1000.0
                val dl = ((rx - lastRx).coerceAtLeast(0L) / sec).toLong()
                val ul = ((tx - lastTx).coerceAtLeast(0L) / sec).toLong()
                lastRx = rx
                lastTx = tx
                lastTime = now

                val label = "↓ ${formatFull(dl)}"
                mainHandler.post {
                    if (overlayView == null) attachTopLeftOverlayIfAllowed()
                    overlayView?.text = label
                }
            }
        }
    }

    private fun splitSpeed(bytesPerSec: Long): Pair<String, String> = when {
        bytesPerSec >= 100_000_000L -> String.format("%.0f", bytesPerSec / 1_000_000.0) to "MB/s"
        bytesPerSec >= 1_000_000L -> String.format("%.1f", bytesPerSec / 1_000_000.0) to "MB/s"
        bytesPerSec >= 1_000L -> String.format("%.0f", bytesPerSec / 1_000.0) to "KB/s"
        else -> "0" to "KB/s"
    }

    private fun formatFull(bytesPerSec: Long): String {
        val (n, u) = splitSpeed(bytesPerSec)
        return "$n $u"
    }

    companion object {
        private const val CHANNEL_ID = "nour_top_bar_speed"
        private const val NOTIFICATION_ID = 4091

        fun start(context: Context) {
            val intent = Intent(context, NetworkSpeedStatusService::class.java)
            runCatching { context.startService(intent) }
        }
    }
}

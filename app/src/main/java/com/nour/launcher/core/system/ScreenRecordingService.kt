package com.nour.launcher.core.system

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.IntentCompat
import com.nour.launcher.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal class ScreenRecordingService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var output: Uri? = null
    private var started = false
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() = finishRecording()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (!started) {
                val consent = IntentCompat.getParcelableExtra(intent, EXTRA_CONSENT, Intent::class.java)
                try {
                    checkNotNull(consent)
                    startForeground(NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                    startRecording(
                        consent,
                        intent.getIntExtra(EXTRA_WIDTH, 0),
                        intent.getIntExtra(EXTRA_HEIGHT, 0),
                        intent.getIntExtra(EXTRA_DENSITY, 0)
                    )
                } catch (error: Exception) {
                    android.util.Log.e("NourScreenRecord", "Couldn't start recording", error)
                    releaseRecording()
                    showMessage("Couldn't start screen recording")
                    stopSelf()
                }
            }
            ACTION_STOP -> finishRecording()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRecording(consent: Intent, width: Int, height: Int, density: Int) {
        require(width > 0 && height > 0 && density > 0)
        val manager = getSystemService(MediaProjectionManager::class.java)
        val capture = checkNotNull(manager.getMediaProjection(Activity.RESULT_OK, consent))
        projection = capture
        capture.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        val name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"))
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Screen recording $name.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Nour Launcher")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        output = uri

        @Suppress("DEPRECATION")
        val video = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
        recorder = video
        checkNotNull(contentResolver.openFileDescriptor(uri, "w")).use { file ->
            video.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            video.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            video.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            video.setVideoSize(width, height)
            video.setVideoFrameRate(30)
            video.setVideoEncodingBitRate(6_000_000)
            video.setOutputFile(file.fileDescriptor)
            video.prepare()
        }
        display = checkNotNull(capture.createVirtualDisplay(
            "Nour Screen Record", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, video.surface, null, null
        ))
        video.start()
        started = true
        active.value = true
    }

    private fun finishRecording() {
        val wasStarted = started
        val saved = releaseRecording()
        if (wasStarted) {
            showMessage(if (saved) "Screen recording saved" else "Screen recording couldn't be saved")
        }
        stopSelf()
    }

    private fun releaseRecording(): Boolean {
        val file = output
        val video = recorder
        val captured = started && video != null && runCatching { video.stop() }.isSuccess
        started = false
        active.value = false
        runCatching { display?.release() }
        display = null
        runCatching { video?.release() }
        recorder = null
        projection?.let { capture ->
            capture.unregisterCallback(projectionCallback)
            runCatching { capture.stop() }
        }
        projection = null
        output = null

        if (file == null) return false
        val published = captured && runCatching {
            val values = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            contentResolver.update(file, values, null, null) == 1
        }.getOrDefault(false)
        if (!published) runCatching { contentResolver.delete(file, null, null) }
        return published
    }

    override fun onDestroy() {
        releaseRecording()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Screen recording", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, ScreenRecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_screen_record)
            .setContentTitle("Screen recording")
            .setContentText("Tap Stop to save the recording")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(true)
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                }
            }
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
    }

    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        private const val ACTION_START = "com.nour.launcher.START_SCREEN_RECORDING"
        private const val ACTION_STOP = "com.nour.launcher.STOP_SCREEN_RECORDING"
        private const val EXTRA_CONSENT = "capture_consent"
        private const val EXTRA_WIDTH = "capture_width"
        private const val EXTRA_HEIGHT = "capture_height"
        private const val EXTRA_DENSITY = "capture_density"
        private const val CHANNEL = "screen_recording"
        private const val NOTIFICATION_ID = 241
        private val active = MutableStateFlow(false)
        val isRecording = active.asStateFlow()

        fun start(activity: Activity, consent: Intent) {
            val bounds = activity.windowManager.maximumWindowMetrics.bounds
            val scale = (1920f / maxOf(bounds.width(), bounds.height())).coerceAtMost(1f)
            val width = (bounds.width() * scale / 2).roundToInt() * 2
            val height = (bounds.height() * scale / 2).roundToInt() * 2
            activity.startForegroundService(
                Intent(activity, ScreenRecordingService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_CONSENT, consent)
                    .putExtra(EXTRA_WIDTH, width)
                    .putExtra(EXTRA_HEIGHT, height)
                    .putExtra(EXTRA_DENSITY, activity.resources.displayMetrics.densityDpi)
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ScreenRecordingService::class.java).setAction(ACTION_STOP))
        }
    }
}

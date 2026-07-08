package com.autoplayer.fnf.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import com.autoplayer.fnf.Prefs
import com.autoplayer.fnf.R
import com.autoplayer.fnf.detect.NoteDetector

/**
 * Foreground service that captures the screen via MediaProjection, runs the note
 * detector on each frame and asks [AutoTapService] to tap lanes that light up.
 */
class ScreenCaptureService : Service() {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    private lateinit var detector: NoteDetector
    private lateinit var lanes: List<IntArray>
    private lateinit var lastTapAt: LongArray
    private var debounceMs: Long = 80L

    private var width = 0
    private var height = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }

        startForeground(NOTIF_ID, buildNotification())

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data: Intent? = intent.getParcelableExtra(EXTRA_DATA)
        if (data == null) {
            stopEverything()
            return START_NOT_STICKY
        }

        val size = realDisplaySize()
        width = size[0]
        height = size[1]

        lanes = Prefs.loadLanes(this, width, height)
        lastTapAt = LongArray(lanes.size)
        debounceMs = Prefs.debounceMs(this)
        detector = NoteDetector(
            lanes = lanes,
            sensitivity = Prefs.sensitivity(this),
            minSaturation = Prefs.minSaturation(this),
        )

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(resultCode, data).also {
            it.registerCallback(projectionCallback, handlerOnThread())
        }
        startCapture()
        running = true
        return START_STICKY
    }

    private fun handlerOnThread(): Handler {
        if (thread == null) {
            thread = HandlerThread("fnf-capture").apply { start() }
            handler = Handler(thread!!.looper)
        }
        return handler!!
    }

    private fun startCapture() {
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        virtualDisplay = projection?.createVirtualDisplay(
            "fnf-vd",
            width,
            height,
            resources.displayMetrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handlerOnThread(),
        )

        reader.setOnImageAvailableListener({ r ->
            val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val results = detector.detect(
                    buffer = buffer,
                    rowStride = plane.rowStride,
                    pixelStride = plane.pixelStride,
                    width = width,
                    height = height,
                )
                dispatchTaps(results)
            } catch (t: Throwable) {
                Log.w(TAG, "frame error", t)
            } finally {
                image.close()
            }
        }, handlerOnThread())
    }

    private fun dispatchTaps(results: BooleanArray) {
        val service = AutoTapService.instance ?: return
        val now = System.currentTimeMillis()
        for (i in results.indices) {
            if (!results[i]) continue
            if (now - lastTapAt[i] < debounceMs) continue
            lastTapAt[i] = now
            service.tap(lanes[i][0].toFloat(), lanes[i][1].toFloat())
        }
    }

    private fun stopEverything() {
        running = false
        try {
            virtualDisplay?.release()
            imageReader?.close()
            projection?.unregisterCallback(projectionCallback)
            projection?.stop()
        } catch (_: Throwable) {
        }
        virtualDisplay = null
        imageReader = null
        projection = null
        thread?.quitSafely()
        thread = null
        handler = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopEverything()
        super.onDestroy()
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopEverything()
        }
    }

    private fun realDisplaySize(): IntArray {
        val wm = getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            intArrayOf(b.width(), b.height())
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(m)
            intArrayOf(m.widthPixels, m.heightPixels)
        }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FNF AutoPlayer",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Auto-juego activo")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "ScreenCaptureService"
        private const val CHANNEL_ID = "fnf_autoplayer"
        private const val NOTIF_ID = 42

        const val ACTION_STOP = "com.autoplayer.fnf.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"

        @Volatile
        var running: Boolean = false
            private set
    }
}

package com.example.services

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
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
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream

/**
 * Foreground MediaProjection service that captures downscaled JPEG snapshots of the live screen
 * (~1 frame every 1.5s, max width 768px) so Tasfiya Ai can see and control what is on screen in real time.
 */
class ScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var lastCaptureMs = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system/user.")
            stopSelfCleanly()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            Log.w(TAG, "Invalid MediaProjection permission result; stopping ScreenShareService.")
            stopSelf()
            return START_NOT_STICKY
        }

        // Android 14+ requires startForeground with MEDIA_PROJECTION type BEFORE calling getMediaProjection().
        val notification = buildNotification()
        val fgStarted = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            Log.e(TAG, "startForeground(mediaProjection) failed: ${err.message}")
        }.isSuccess

        if (!fgStarted) {
            stopSelf()
            return START_NOT_STICKY
        }

        stopProjectionResources()

        val projManager = getSystemService(MediaProjectionManager::class.java)
        val projection = runCatching {
            projManager?.getMediaProjection(resultCode, resultData)
        }.onFailure { err ->
            Log.e(TAG, "getMediaProjection failed: ${err.message}")
        }.getOrNull()

        if (projection == null) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        mediaProjection = projection
        startCapturePipeline(projection)
        _isSharing.value = true
        return START_NOT_STICKY
    }

    private fun startCapturePipeline(projection: MediaProjection) {
        val thread = HandlerThread("tasfiya_screen_share").apply { start() }
        val handler = Handler(thread.looper)
        captureThread = thread
        captureHandler = handler

        // Android 14+ requires registering MediaProjection.Callback BEFORE createVirtualDisplay().
        projection.registerCallback(projectionCallback, handler)

        val (captureW, captureH, densityDpi) = resolveCaptureDimensions()
        val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ ir ->
            val image = runCatching { ir.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastCaptureMs < FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                val planes = image.planes
                if (planes.isEmpty()) return@setOnImageAvailableListener
                val plane = planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width
                val bitmapWidth = image.width + (if (pixelStride > 0) rowPadding / pixelStride else 0)

                val rawBitmap = Bitmap.createBitmap(bitmapWidth, image.height, Bitmap.Config.ARGB_8888)
                rawBitmap.copyPixelsFromBuffer(buffer)

                val cropped = if (bitmapWidth != image.width) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height).also {
                        rawBitmap.recycle()
                    }
                } else {
                    rawBitmap
                }

                val scaled = if (cropped.width > MAX_JPEG_WIDTH) {
                    val targetH = ((cropped.height.toFloat() / cropped.width.toFloat()) * MAX_JPEG_WIDTH)
                        .toInt()
                        .coerceAtLeast(1)
                    Bitmap.createScaledBitmap(cropped, MAX_JPEG_WIDTH, targetH, true).also {
                        if (it !== cropped) cropped.recycle()
                    }
                } else {
                    cropped
                }

                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                scaled.recycle()

                val bytes = out.toByteArray()
                if (bytes.isNotEmpty()) {
                    lastCaptureMs = now
                    _latestFrameJpeg.value = bytes
                }
            } catch (e: Exception) {
                Log.w(TAG, "Screen frame capture skipped: ${e.message}")
            } finally {
                runCatching { image.close() }
            }
        }, handler)

        virtualDisplay = runCatching {
            projection.createVirtualDisplay(
                "TasfiyaScreenShare",
                captureW,
                captureH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
        }.onFailure { err ->
            Log.e(TAG, "createVirtualDisplay failed: ${err.message}")
            stopSelfCleanly()
        }.getOrNull()
    }

    private fun resolveCaptureDimensions(): Triple<Int, Int, Int> {
        val dm = getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display?.getRealMetrics(metrics)

        val realW = metrics.widthPixels.takeIf { it > 0 } ?: 720
        val realH = metrics.heightPixels.takeIf { it > 0 } ?: 1600
        val dpi = metrics.densityDpi.takeIf { it > 0 } ?: DisplayMetrics.DENSITY_DEFAULT

        return if (realW > MAX_JPEG_WIDTH) {
            val scale = MAX_JPEG_WIDTH.toFloat() / realW.toFloat()
            val w = MAX_JPEG_WIDTH and 1.inv()
            val h = ((realH * scale).toInt().coerceAtLeast(2)) and 1.inv()
            Triple(w, h, dpi)
        } else {
            Triple(realW and 1.inv(), realH and 1.inv(), dpi)
        }
    }

    private fun stopProjectionResources() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { imageReader?.close() }
        imageReader = null

        val proj = mediaProjection
        mediaProjection = null
        if (proj != null) {
            runCatching { proj.unregisterCallback(projectionCallback) }
            runCatching { proj.stop() }
        }

        val thread = captureThread
        captureThread = null
        captureHandler = null
        runCatching { thread?.quitSafely() }
    }

    private fun stopSelfCleanly() {
        stopProjectionResources()
        _isSharing.value = false
        _latestFrameJpeg.value = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        stopProjectionResources()
        _isSharing.value = false
        _latestFrameJpeg.value = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tasfiya Ai Screen Share",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while Tasfiya Ai is viewing your live screen."
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            2,
            Intent(this, ScreenShareService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Tasfiya Ai • লাইভ স্ক্রিন শেয়ার চালু")
            .setContentText("স্ক্রিন দেখা ও কন্ট্রোল করা হচ্ছে • বন্ধ করতে Stop চাপুন")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val TAG = "ScreenShareService"
        private const val CHANNEL_ID = "tasfiya_screen_share"
        private const val NOTIFICATION_ID = 4208
        private const val FRAME_INTERVAL_MS = 1500L
        private const val MAX_JPEG_WIDTH = 768
        private const val JPEG_QUALITY = 65

        const val ACTION_START = "com.example.action.START_SCREEN_SHARE"
        const val ACTION_STOP = "com.example.action.STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private val _isSharing = MutableStateFlow(false)
        val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

        private val _latestFrameJpeg = MutableStateFlow<ByteArray?>(null)
        val latestFrameJpeg: StateFlow<ByteArray?> = _latestFrameJpeg.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, ScreenShareService::class.java))
            }
            _isSharing.value = false
            _latestFrameJpeg.value = null
        }
    }
}

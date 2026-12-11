package com.example.services

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenCaptureState(
    val isCapturing: Boolean = false,
    val capturedBitmap: Bitmap? = null,
    val capturedAtMs: Long = 0L,
    val errorMessage: String? = null
)

object ScreenCaptureBus {
    private val _state = MutableStateFlow(ScreenCaptureState())
    val state: StateFlow<ScreenCaptureState> = _state.asStateFlow()

    fun setCapturing(active: Boolean) {
        _state.value = _state.value.copy(isCapturing = active, errorMessage = null)
    }

    fun publishBitmap(bitmap: Bitmap) {
        _state.value = ScreenCaptureState(
            isCapturing = false,
            capturedBitmap = bitmap,
            capturedAtMs = System.currentTimeMillis(),
            errorMessage = null
        )
    }

    fun publishError(msg: String) {
        _state.value = _state.value.copy(isCapturing = false, errorMessage = msg)
    }

    fun clearBitmap() {
        _state.value = ScreenCaptureState()
    }
}

class JarvisScreenCaptureService : Service() {

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }

        if (resultCode != Activity.RESULT_OK || data == null) {
            ScreenCaptureBus.publishError("Screen capture permission was not granted.")
            finishCapture()
            return START_NOT_STICKY
        }

        ScreenCaptureBus.setCapturing(true)
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val proj = mgr.getMediaProjection(resultCode, data)
        if (proj == null) {
            ScreenCaptureBus.publishError("Unable to initialize MediaProjection session.")
            finishCapture()
            return START_NOT_STICKY
        }
        projection = proj

        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels / 2).coerceAtLeast(360)
        val height = (metrics.heightPixels / 2).coerceAtLeast(640)
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        val handler = Handler(Looper.getMainLooper())
        proj.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                finishCapture()
            }
        }, handler)

        virtualDisplay = proj.createVirtualDisplay(
            "JarvisScreenRead",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )

        handler.postDelayed({
            runCatching {
                val img = reader.acquireLatestImage()
                if (img != null) {
                    img.use { image ->
                        val plane = image.planes[0]
                        val buffer = plane.buffer
                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val rowPadding = rowStride - pixelStride * width
                        val rawBmp = Bitmap.createBitmap(
                            width + rowPadding / pixelStride,
                            height,
                            Bitmap.Config.ARGB_8888
                        )
                        rawBmp.copyPixelsFromBuffer(buffer)
                        val cropped = Bitmap.createBitmap(rawBmp, 0, 0, width, height)
                        if (cropped != rawBmp) rawBmp.recycle()
                        ScreenCaptureBus.publishBitmap(cropped)
                    }
                } else {
                    ScreenCaptureBus.publishError("No frame captured. Try again.")
                }
            }.onFailure { e ->
                ScreenCaptureBus.publishError(e.message ?: "Screen capture failed.")
            }
            finishCapture()
        }, 420L)

        return START_NOT_STICKY
    }

    private fun finishCapture() {
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }
        virtualDisplay = null
        imageReader = null
        projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS Screen Understanding Active")
            .setContentText("Capturing a single consented frame for AI vision analysis.")
            .setOngoing(true)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Screen Capture",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    companion object {
        private const val CHANNEL_ID = "jarvis_screen_capture_ch"
        private const val NOTIFICATION_ID = 4109
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "result_data"

        fun startSingleCapture(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, JarvisScreenCaptureService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}

package com.gemini.desktop.mobile.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Captures exactly one user-authorized screen frame.
 * The service stops immediately after it saves that frame.
 */
class OneShotScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private val completed = AtomicBoolean(false)
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (completed.compareAndSet(false, true)) {
                broadcastError("A captura de tela foi interrompida pelo Android.")
            }
            finishCaptureResourcesOnly()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode == 0 || resultData == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        try {
            createNotificationChannel()
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            workerThread = HandlerThread("GeminiOneShotScreenCapture").also { it.start() }
            workerHandler = Handler(workerThread!!.looper)

            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("O Android não forneceu uma sessão de captura.")

            projection?.registerCallback(projectionCallback, workerHandler)

            val displayMetrics = getDisplayMetrics()
            val width = displayMetrics.widthPixels.coerceAtLeast(1)
            val height = displayMetrics.heightPixels.coerceAtLeast(1)
            val densityDpi = displayMetrics.densityDpi.coerceAtLeast(1)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            imageReader = reader
            reader.setOnImageAvailableListener({ source ->
                val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
                captureImage(image, width, height)
            }, workerHandler)

            virtualDisplay = projection?.createVirtualDisplay(
                "GeminiDesktopContextCapture",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                workerHandler
            ) ?: throw IllegalStateException("O Android não conseguiu criar a superfície de captura.")
        } catch (exception: Exception) {
            broadcastError(exception.message ?: "Falha ao iniciar a captura.")
            finishCapture()
        }

        return START_NOT_STICKY
    }

    private fun getDisplayMetrics(): DisplayMetrics {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        val display = (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        return metrics
    }

    private fun captureImage(image: Image, width: Int, height: Int) {
        if (completed.get()) {
            image.close()
            return
        }

        try {
            val plane = image.planes.firstOrNull()
                ?: throw IllegalStateException("A imagem de captura veio vazia.")
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = (rowStride - pixelStride * width).coerceAtLeast(0)
            val paddedWidth = width + rowPadding / pixelStride
            val buffer = plane.buffer

            val paddedBitmap = Bitmap.createBitmap(
                paddedWidth,
                height,
                Bitmap.Config.ARGB_8888
            )
            paddedBitmap.copyPixelsFromBuffer(buffer)
            val croppedBitmap = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
            if (croppedBitmap !== paddedBitmap) paddedBitmap.recycle()

            val scale = min(1f, MAX_IMAGE_EDGE.toFloat() / maxOf(width, height).toFloat())
            val outputBitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    croppedBitmap,
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== croppedBitmap) croppedBitmap.recycle() }
            } else {
                croppedBitmap
            }

            val directory = getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)
                ?: cacheDir
            if (!directory.exists() && !directory.mkdirs()) {
                throw IllegalStateException("Não foi possível criar a pasta local da captura.")
            }
            val output = File(directory, "gemini-screen-" + System.currentTimeMillis() + ".jpg")
            FileOutputStream(output).use { stream ->
                if (!outputBitmap.compress(Bitmap.CompressFormat.JPEG, 86, stream)) {
                    throw IllegalStateException("Não foi possível salvar a imagem da tela.")
                }
                stream.flush()
            }
            outputBitmap.recycle()

            if (completed.compareAndSet(false, true)) {
                sendBroadcast(
                    Intent(ACTION_CAPTURE_READY)
                        .setPackage(packageName)
                        .putExtra(EXTRA_CAPTURE_PATH, output.absolutePath)
                )
            }
        } catch (exception: Exception) {
            if (completed.compareAndSet(false, true)) {
                broadcastError(exception.message ?: "Não foi possível processar a captura.")
            }
        } finally {
            image.close()
            finishCapture()
        }
    }

    private fun broadcastError(message: String) {
        sendBroadcast(
            Intent(ACTION_CAPTURE_ERROR)
                .setPackage(packageName)
                .putExtra(EXTRA_ERROR, message)
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Captura de tela Gemini",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mostra quando o Gemini está capturando uma tela autorizada."
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Gemini Desktop")
            .setContentText("Capturando uma imagem da tela autorizada…")
            .setOngoing(true)
            .build()
    }

    private fun finishCapture() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null
        projection?.let { activeProjection ->
            runCatching { activeProjection.unregisterCallback(projectionCallback) }
            runCatching { activeProjection.stop() }
        }
        projection = null
        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        finishCaptureResourcesOnly()
        super.onDestroy()
    }

    private fun finishCaptureResourcesOnly() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null
        projection = null
        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
    }

    companion object {
        const val ACTION_CAPTURE_READY = "com.gemini.desktop.mobile.CAPTURE_READY"
        const val ACTION_CAPTURE_ERROR = "com.gemini.desktop.mobile.CAPTURE_ERROR"
        const val EXTRA_RESULT_CODE = "screen_capture_result_code"
        const val EXTRA_RESULT_DATA = "screen_capture_result_data"
        const val EXTRA_CAPTURE_PATH = "screen_capture_file_path"
        const val EXTRA_ERROR = "screen_capture_error"

        private const val CHANNEL_ID = "gemini_screen_capture"
        private const val NOTIFICATION_ID = 3702
        private const val MAX_IMAGE_EDGE = 2048
    }
}

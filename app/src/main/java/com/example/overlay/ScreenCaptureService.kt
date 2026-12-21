package com.example.overlay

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
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.example.LayarAiApplication
import com.example.MainActivity
import com.example.R
import com.example.data.TranslationOrigin
import com.example.ocr.PipelineProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScreenCaptureService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private val mainHandler = Handler(Looper.getMainLooper())

  private var mediaProjection: MediaProjection? = null
  private var virtualDisplay: VirtualDisplay? = null
  private var imageReader: ImageReader? = null
  private var overlayController: FloatingOverlayController? = null
  private var isCapturing = false

  private val app get() = application as LayarAiApplication

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopSelf()
      return START_NOT_STICKY
    }

    val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
      ?: Activity.RESULT_CANCELED
    val dataIntent =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent?.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent?.getParcelableExtra(EXTRA_DATA_INTENT)
      }

    if (resultCode != Activity.RESULT_OK || dataIntent == null) {
      stopSelf()
      return START_NOT_STICKY
    }

    startForegroundCompat()
    setupMediaProjection(resultCode, dataIntent)
    setupOverlay()
    OverlayStateHolder.update(isRunning = true, isBusy = false, lastMessage = "Tombol melayang aktif")
    return START_NOT_STICKY
  }

  private fun startForegroundCompat() {
    val notification = buildNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun setupMediaProjection(resultCode: Int, data: Intent) {
    cleanupProjection()
    val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    val projection = manager.getMediaProjection(resultCode, data) ?: run {
      stopSelf()
      return
    }
    projection.registerCallback(
      object : MediaProjection.Callback() {
        override fun onStop() {
          super.onStop()
          stopSelf()
        }
      },
      mainHandler,
    )
    mediaProjection = projection

    val metrics = resources.displayMetrics
    val width = metrics.widthPixels.coerceAtLeast(320)
    val height = metrics.heightPixels.coerceAtLeast(320)
    val density = metrics.densityDpi

    val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
    imageReader = reader
    virtualDisplay =
      projection.createVirtualDisplay(
        "LayarAiCapture",
        width,
        height,
        density,
        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
        reader.surface,
        null,
        mainHandler,
      )
  }

  private fun setupOverlay() {
    if (overlayController != null) return
    val controller =
      FloatingOverlayController(
        context = this,
        onCaptureRequested = { captureAndTranslate() },
        onModeChanged = { mode ->
          serviceScope.launch { app.preferencesRepository.updateDisplayMode(mode) }
        },
        onScriptChanged = { script ->
          serviceScope.launch { app.preferencesRepository.updateSourceScript(script) }
        },
        onStopRequested = { stopSelf() },
      )
    overlayController = controller
    serviceScope.launch {
      app.preferencesRepository.configFlow.collect { config ->
        controller.updatePreferences(config.displayMode, config.sourceScript)
      }
    }
    controller.showBubble()
  }

  private fun captureAndTranslate() {
    if (isCapturing) return
    val reader = imageReader ?: run {
      overlayController?.showError("Sesi tangkap layar tidak tersedia. Mulai ulang layanan.")
      return
    }
    isCapturing = true
    OverlayStateHolder.update(isRunning = true, isBusy = true, lastMessage = "Menangkap layar...")

    serviceScope.launch {
      try {
        overlayController?.setAllOverlaysHiddenForCapture(true)
        delay(160)
        val bitmap = withContext(Dispatchers.IO) { acquireLatestBitmap(reader) }
        overlayController?.setAllOverlaysHiddenForCapture(false)

        if (bitmap == null) {
          overlayController?.showError("Gagal mengambil frame layar. Coba ketuk tombol sekali lagi.")
          return@launch
        }

        val config = app.preferencesRepository.getCurrentConfig()
        overlayController?.showBusy("Membaca teks (${config.sourceScript.shortLabel})...")

        val result =
          app.translationPipeline.processBitmap(
            bitmap = bitmap,
            origin = TranslationOrigin.OVERLAY,
            onProgress = { progress ->
              val msg =
                when (progress) {
                  PipelineProgress.ReadingOcr -> "Membaca teks OCR..."
                  is PipelineProgress.Translating ->
                    if (progress.usedVision) "Membaca & menerjemahkan via Vision AI..."
                    else "Menerjemahkan dengan AI..."
                }
              overlayController?.showBusy(msg)
            },
          )
        bitmap.recycle()

        result.onSuccess { translation ->
          overlayController?.showResult(translation, config.displayMode)
          OverlayStateHolder.update(
            isRunning = true,
            isBusy = false,
            lastMessage = "Terjemahan selesai (${translation.blocks.size} blok)",
          )
        }.onFailure { err ->
          overlayController?.showError(err.message ?: "Terjadi kesalahan saat menerjemahkan.")
          OverlayStateHolder.update(
            isRunning = true,
            isBusy = false,
            lastMessage = err.message,
          )
        }
      } finally {
        overlayController?.setAllOverlaysHiddenForCapture(false)
        isCapturing = false
      }
    }
  }

  private fun acquireLatestBitmap(reader: ImageReader): Bitmap? {
    val image: Image = reader.acquireLatestImage() ?: return null
    return try {
      val planes = image.planes
      val buffer = planes[0].buffer
      val pixelStride = planes[0].pixelStride
      val rowStride = planes[0].rowStride
      val rowPadding = rowStride - pixelStride * image.width
      val rawBitmap =
        Bitmap.createBitmap(
          image.width + rowPadding / pixelStride,
          image.height,
          Bitmap.Config.ARGB_8888,
        )
      rawBitmap.copyPixelsFromBuffer(buffer)
      val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
      if (cropped !== rawBitmap) rawBitmap.recycle()
      cropped
    } catch (_: Throwable) {
      null
    } finally {
      image.close()
    }
  }

  private fun buildNotification(): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, ScreenCaptureService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(getString(R.string.overlay_notif_title))
      .setContentText(getString(R.string.overlay_notif_text))
      .setContentIntent(openIntent)
      .setOngoing(true)
      .addAction(0, getString(R.string.overlay_notif_stop), stopIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java)
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.overlay_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = getString(R.string.overlay_channel_desc) }
      manager.createNotificationChannel(channel)
    }
  }

  private fun cleanupProjection() {
    virtualDisplay?.release()
    virtualDisplay = null
    imageReader?.close()
    imageReader = null
    mediaProjection?.stop()
    mediaProjection = null
  }

  override fun onDestroy() {
    OverlayStateHolder.update(isRunning = false, isBusy = false, lastMessage = null)
    overlayController?.destroy()
    overlayController = null
    cleanupProjection()
    serviceScope.cancel()
    super.onDestroy()
  }

  companion object {
    const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
    const val EXTRA_RESULT_CODE = "extra_result_code"
    const val EXTRA_DATA_INTENT = "extra_data_intent"
    private const val CHANNEL_ID = "layarai_overlay_channel"
    private const val NOTIFICATION_ID = 4102

    fun start(context: Context, resultCode: Int, data: Intent) {
      val intent =
        Intent(context, ScreenCaptureService::class.java).apply {
          putExtra(EXTRA_RESULT_CODE, resultCode)
          putExtra(EXTRA_DATA_INTENT, data)
        }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, ScreenCaptureService::class.java))
    }
  }
}

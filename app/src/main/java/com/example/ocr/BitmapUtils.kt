package com.example.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BitmapUtils {
  suspend fun decodeSampledBitmap(
    context: Context,
    uri: Uri,
    maxDimension: Int = 1600,
  ): Bitmap? =
    withContext(Dispatchers.IO) {
      runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        if (width <= 0 || height <= 0) return@runCatching null

        var sampleSize = 1
        while (max(width, height) / sampleSize > maxDimension) {
          sampleSize *= 2
        }
        val decodeOpts =
          BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
          }
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
      }.getOrNull()
    }

  fun downscaleIfNeeded(source: Bitmap, maxDimension: Int = 1440): Bitmap {
    val maxSide = max(source.width, source.height)
    if (maxSide <= maxDimension) return source
    val scale = maxDimension.toFloat() / maxSide.toFloat()
    val newWidth = (source.width * scale).roundToInt().coerceAtLeast(1)
    val newHeight = (source.height * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, newWidth, newHeight, true)
  }

  fun encodeJpegBase64(source: Bitmap, quality: Int = 82, maxDimension: Int = 1280): String {
    val resized = downscaleIfNeeded(source, maxDimension)
    val out = ByteArrayOutputStream()
    resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
    if (resized !== source) {
      resized.recycle()
    }
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
  }

  /**
   * Samples border pixels around a bounding box to estimate whether the underlying background
   * is dark or light so in-place translation pills pick a high-contrast scrim automatically.
   */
  fun estimateIsDarkBackground(
    bitmap: Bitmap,
    leftPx: Int,
    topPx: Int,
    rightPx: Int,
    bottomPx: Int,
  ): Boolean {
    if (bitmap.isRecycled || bitmap.width < 4 || bitmap.height < 4) return true
    val l = leftPx.coerceIn(0, bitmap.width - 1)
    val r = rightPx.coerceIn(l, bitmap.width - 1)
    val t = topPx.coerceIn(0, bitmap.height - 1)
    val b = bottomPx.coerceIn(t, bitmap.height - 1)
    val midX = ((l + r) / 2).coerceIn(0, bitmap.width - 1)
    val midY = ((t + b) / 2).coerceIn(0, bitmap.height - 1)
    val samples =
      listOf(
        bitmap.getPixel(l, t),
        bitmap.getPixel(r, t),
        bitmap.getPixel(l, b),
        bitmap.getPixel(r, b),
        bitmap.getPixel(midX, t),
        bitmap.getPixel(midX, b),
        bitmap.getPixel(l, midY),
        bitmap.getPixel(r, midY),
      )
    val avgLuminance =
      samples.map { color ->
        val red = Color.red(color) * 0.299
        val green = Color.green(color) * 0.587
        val blue = Color.blue(color) * 0.114
        red + green + blue
      }.average()
    return avgLuminance < 145.0
  }
}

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
   * Potong chrome sistem (status bar di atas, navigation bar di bawah) sebelum
   * gambar dikirim. Selain menghemat ~10% piksel, ini membuat hash cache
   * stabil: jam di status bar yang berubah tiap menit tidak lagi
   * menggagalkan cache. Potongan konservatif (4% atas, 6% bawah); gambar
   * kecil (< 800px) tidak dipotong sama sekali.
   */
  fun cropSystemChrome(source: Bitmap): Bitmap {
    if (source.height < 800) return source
    val top = (source.height * 0.04f).roundToInt().coerceIn(0, source.height / 4)
    val bottomCut = (source.height * 0.06f).roundToInt().coerceIn(0, source.height / 4)
    val height = source.height - top - bottomCut
    if (height <= 0) return source
    return Bitmap.createBitmap(source, 0, top, source.width, height)
  }

  /**
   * Encode optimal untuk dikirim ke Vision: WebP lossy (API 30+) yang
   * ~25-30% lebih kecil dari JPEG pada kualitas setara, fallback JPEG
   * di API lama. Mengembalikan pasangan (base64, mimeType).
   */
  fun encodeOptimizedBase64(
    source: Bitmap,
    quality: Int = 80,
    maxDimension: Int = 1280,
  ): Pair<String, String> {
    val resized = downscaleIfNeeded(source, maxDimension)
    val out = ByteArrayOutputStream()
    val (format, mime) =
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        Bitmap.CompressFormat.WEBP_LOSSY to "image/webp"
      } else {
        Bitmap.CompressFormat.JPEG to "image/jpeg"
      }
    resized.compress(format, quality, out)
    if (resized !== source) {
      resized.recycle()
    }
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP) to mime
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

package com.example.ocr

import android.graphics.Bitmap
import com.example.data.NormalizedBox
import com.example.data.OcrTextBlock
import com.example.data.SourceScript
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class OcrEngine {
  private val recognizers = mutableMapOf<SourceScript, TextRecognizer>()

  suspend fun recognizeOnDevice(
    bitmap: Bitmap,
    script: SourceScript,
  ): Result<List<OcrTextBlock>> =
    withContext(Dispatchers.Default) {
      runCatching {
        val recognizer = getRecognizer(script)
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val visionText = awaitTask(recognizer, inputImage)
        extractBlocks(visionText, bitmap, script)
      }
    }

  private fun getRecognizer(script: SourceScript): TextRecognizer {
    return recognizers.getOrPut(script) {
      when (script) {
        SourceScript.CHINESE ->
          TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        SourceScript.JAPANESE ->
          TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        SourceScript.KOREAN ->
          TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        SourceScript.LATIN,
        SourceScript.ARABIC ->
          TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
      }
    }
  }

  private suspend fun awaitTask(recognizer: TextRecognizer, image: InputImage): Text =
    suspendCancellableCoroutine { continuation ->
      recognizer
        .process(image)
        .addOnSuccessListener { result ->
          if (continuation.isActive) continuation.resume(result)
        }
        .addOnFailureListener { error ->
          if (continuation.isActive) continuation.resumeWithException(error)
        }
    }

  private fun extractBlocks(
    visionText: Text,
    bitmap: Bitmap,
    script: SourceScript,
  ): List<OcrTextBlock> {
    val imgW = bitmap.width.toFloat().coerceAtLeast(1f)
    val imgH = bitmap.height.toFloat().coerceAtLeast(1f)
    val rawBlocks = visionText.textBlocks
    val results = mutableListOf<OcrTextBlock>()
    var nextId = 0

    for (block in rawBlocks) {
      val cleanedText = block.text.trim().replace(Regex("\\s+\\n"), "\n")
      if (cleanedText.isBlank()) continue
      val rect = block.boundingBox ?: continue
      if (rect.width() < 8 || rect.height() < 8) continue
      val left = (rect.left / imgW).coerceIn(0f, 0.98f)
      val top = (rect.top / imgH).coerceIn(0f, 0.98f)
      val right = (rect.right / imgW).coerceIn(left + 0.02f, 1f)
      val bottom = (rect.bottom / imgH).coerceIn(top + 0.02f, 1f)
      val isDark =
        BitmapUtils.estimateIsDarkBackground(bitmap, rect.left, rect.top, rect.right, rect.bottom)
      results.add(
        OcrTextBlock(
          id = nextId++,
          text = cleanedText,
          box = NormalizedBox(left = left, top = top, right = right, bottom = bottom),
          isRtl = script.isRtl,
          darkBackgroundHint = isDark,
        )
      )
    }

    return results.sortedWith(compareBy({ it.box.top }, { it.box.left }))
      .mapIndexed { index, item -> item.copy(id = index) }
  }

  fun close() {
    recognizers.values.forEach { runCatching { it.close() } }
    recognizers.clear()
  }
}

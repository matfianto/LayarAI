package com.example.ocr

import android.graphics.Bitmap
import com.example.data.ProviderConfig
import com.example.data.SourceScript
import com.example.data.TranslationOrigin
import com.example.data.TranslationResult
import com.example.data.local.PreferencesRepository
import com.example.data.local.TranslatorRepository
import com.example.network.OpenAiCompatibleClient
import com.example.network.OpenAiCompatibleException

sealed interface PipelineProgress {
  data object ReadingOcr : PipelineProgress
  data class Translating(val usedVision: Boolean) : PipelineProgress
}

class TranslationPipeline(
  private val ocrEngine: OcrEngine,
  private val aiClient: OpenAiCompatibleClient,
  private val preferencesRepository: PreferencesRepository,
  private val repository: TranslatorRepository,
) {
  suspend fun processBitmap(
    bitmap: Bitmap,
    origin: TranslationOrigin,
    scriptOverride: SourceScript? = null,
    onProgress: (PipelineProgress) -> Unit = {},
  ): Result<TranslationResult> {
    val config: ProviderConfig = preferencesRepository.getCurrentConfig()
    val script = scriptOverride ?: config.sourceScript
    val useVision = script.usesVisionByDefault || config.useVisionForAll
    val glossary = runCatching { repository.getEnabledGlossary() }.getOrDefault(emptyList())

    val outputResult =
      if (useVision) {
        onProgress(PipelineProgress.Translating(usedVision = true))
        val jpegBase64 = BitmapUtils.encodeJpegBase64(bitmap)
        aiClient.translateWithVision(config, jpegBase64, glossary, script)
      } else {
        onProgress(PipelineProgress.ReadingOcr)
        val ocrResult = ocrEngine.recognizeOnDevice(bitmap, script)
        val blocks =
          ocrResult.getOrElse { err ->
            return Result.failure(
              OpenAiCompatibleException("Gagal membaca teks OCR (${script.shortLabel}): ${err.message}")
            )
          }
        if (blocks.isEmpty()) {
          return Result.failure(
            OpenAiCompatibleException(
              "Tidak ditemukan teks ${script.shortLabel} yang terbaca pada gambar ini."
            )
          )
        }
        onProgress(PipelineProgress.Translating(usedVision = false))
        aiClient.translateBlocks(config, blocks, glossary, script)
      }

    val output = outputResult.getOrElse { return Result.failure(it) }
    val sourceCombined = output.blocks.joinToString("\n\n") { it.originalText }.trim()
    val translatedCombined = output.blocks.joinToString("\n\n") { it.translatedText }.trim()

    val translationResult =
      TranslationResult(
        blocks = output.blocks,
        summary = output.summary.ifBlank { translatedCombined },
        sourceTextCombined = sourceCombined,
        translatedTextCombined = translatedCombined,
        sourceScript = script,
        targetLanguage = config.targetLanguage,
        modelUsed = output.modelUsed,
        providerLabel = config.preset.label,
        usedVisionOcr = useVision,
        imageWidth = bitmap.width,
        imageHeight = bitmap.height,
      )

    val savedId = runCatching { repository.saveTranslation(translationResult, origin) }.getOrNull()
    return Result.success(translationResult.copy(historyId = savedId))
  }
}

package com.example.ocr

import android.graphics.Bitmap
import com.example.data.DisplayMode
import com.example.data.NormalizedBox
import com.example.data.ProviderConfig
import com.example.data.SourceScript
import com.example.data.TranslationOrigin
import com.example.data.TranslationResult
import com.example.data.local.PreferencesRepository
import com.example.data.local.TranslatorRepository
import com.example.network.AiBlockTranslationOutput
import com.example.network.OpenAiCompatibleClient
import com.example.network.OpenAiCompatibleException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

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
  // Cache hasil terjemahan (saran No. 1): ketuk ulang di layar yang sama
  // persis -> ~0 detik, tanpa panggilan API lagi. LRU 5 entri, kunci =
  // hash konten + model + aksara + bahasa + mode tampilan (mode ikut
  // kunci karena Mode Kartu tidak butuh box, In-Place butuh).
  private val resultCache =
    object : LinkedHashMap<String, TranslationResult>(8, 0.75f, true) {
      override fun removeEldestEntry(
        eldest: MutableMap.MutableEntry<String, TranslationResult>
      ): Boolean = size > 5
    }

  // Scope untuk menyimpan histori di latar belakang (saran No. 7):
  // hasil tampil tanpa menunggu insert Room.
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }
  }

  private fun cacheKey(
    contentHash: String,
    model: String,
    config: ProviderConfig,
    script: SourceScript,
  ): String =
    "$contentHash|$model|${script.name}|${config.targetLanguage}|${config.displayMode.name}"

  private fun cachedResult(key: String): TranslationResult? =
    synchronized(resultCache) { resultCache[key] }

  private fun cacheAndSaveInBackground(
    result: TranslationResult,
    key: String,
    origin: TranslationOrigin,
  ): TranslationResult {
    synchronized(resultCache) { resultCache[key] = result }
    // Fire-and-forget: histori tetap tersimpan, tapi UI tidak menunggu.
    // historyId sengaja null di hasil yang langsung dikembalikan.
    ioScope.launch {
      runCatching { repository.saveTranslation(result, origin) }
    }
    return result
  }

  private fun buildTranslationResult(
    output: AiBlockTranslationOutput,
    config: ProviderConfig,
    script: SourceScript,
    useVision: Boolean,
    bitmap: Bitmap,
    // Koordinat box dari model/OCR dihitung terhadap gambar yang
    // DIPOTONG (cropSystemChrome: 4% atas, 6% bawah), sedangkan overlay
    // In-Place menempelkannya ke layar PENUH. Tanpa pemetaan ulang,
    // semua pil In-Place meleset ~4% ke atas dan terkompresi vertikal
    // ~10% — persis bug yang dilaporkan 21 Des 16:28. Petakan kembali:
    // top' = 0.04 + top * 0.90, bottom' = 0.04 + bottom * 0.90.
    cropTopFraction: Float = 0f,
    heightScale: Float = 1f,
  ): TranslationResult {
    val remappedBlocks =
      output.blocks.map { block ->
        val b = block.box
        block.copy(
          box =
            NormalizedBox(
              left = b.left,
              top = (cropTopFraction + b.top * heightScale).coerceIn(0f, 1f),
              right = b.right,
              bottom = (cropTopFraction + b.bottom * heightScale).coerceIn(0f, 1f),
            )
        )
      }
    val sourceCombined = remappedBlocks.joinToString("\n\n") { it.originalText }.trim()
    val translatedCombined = remappedBlocks.joinToString("\n\n") { it.translatedText }.trim()
    return TranslationResult(
      blocks = remappedBlocks,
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
  }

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

    // Potong status bar / navigation bar dulu (saran No. 9): menghemat
    // piksel yang dikirim DAN membuat hash cache stabil (jam yang berubah
    // tiap menit tidak lagi menggagalkan cache).
    val workingBitmap = BitmapUtils.cropSystemChrome(bitmap)
    // Fraksi crop untuk pemetaan ulang koordinat box ke layar penuh
    // (lihat buildTranslationResult). 0.04 atas / 0.06 bawah hanya
    // bila gambar memang dipotong (tinggi >= 800px).
    val isCropped = workingBitmap !== bitmap
    val cropTopFraction = if (isCropped) 0.04f else 0f
    val heightScale =
      if (isCropped) workingBitmap.height.toFloat() / bitmap.height.toFloat() else 1f
    try {
      if (useVision) {
        onProgress(PipelineProgress.Translating(usedVision = true))
        val (imageBase64, imageMime) = BitmapUtils.encodeOptimizedBase64(workingBitmap)
        val key =
          cacheKey(
            sha256Hex(imageBase64),
            config.effectiveVisionModel,
            config,
            script,
          )
        cachedResult(key)?.let { return Result.success(it) }

        val outputResult =
          aiClient.translateWithVision(
            config,
            imageBase64,
            glossary,
            script,
            needsBoxes = config.displayMode == DisplayMode.IN_PLACE,
            imageMime = imageMime,
          )
        val output = outputResult.getOrElse { return Result.failure(it) }
        val result =
          buildTranslationResult(
            output,
            config,
            script,
            true,
            bitmap,
            cropTopFraction,
            heightScale,
          )
        return Result.success(cacheAndSaveInBackground(result, key, origin))
      } else {
        onProgress(PipelineProgress.ReadingOcr)
        val ocrResult = ocrEngine.recognizeOnDevice(workingBitmap, script)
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
        // Cache jalur teks: kunci dari teks OCR gabungan (bukan gambar).
        val key =
          cacheKey(
            sha256Hex(blocks.joinToString("\n") { it.text }),
            config.effectiveTextModel,
            config,
            script,
          )
        cachedResult(key)?.let { return Result.success(it) }

        onProgress(PipelineProgress.Translating(usedVision = false))
        val outputResult = aiClient.translateBlocks(config, blocks, glossary, script)
        val output = outputResult.getOrElse { return Result.failure(it) }
        val result =
          buildTranslationResult(
            output,
            config,
            script,
            false,
            bitmap,
            cropTopFraction,
            heightScale,
          )
        return Result.success(cacheAndSaveInBackground(result, key, origin))
      }
    } finally {
      if (workingBitmap !== bitmap) {
        workingBitmap.recycle()
      }
    }
  }
}

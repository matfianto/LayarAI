package com.example.network

import com.example.data.NormalizedBox
import com.example.data.OcrTextBlock
import com.example.data.ProviderConfig
import com.example.data.ProviderPreset
import com.example.data.SourceScript
import com.example.data.TranslatedBlock
import com.example.data.local.GlossaryTermEntity
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class AiBlockTranslationOutput(
  val blocks: List<TranslatedBlock>,
  val summary: String,
  val modelUsed: String,
)

class OpenAiCompatibleException(message: String, val code: Int? = null) : IOException(message)

class OpenAiCompatibleClient {
  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
  // Batas output terjemahan: cukup untuk layar padat, mencegah model
  // thinking "merambat" dan ekor latensi panjang (saran No. 3).
  // Vision butuh lebih besar (4096): JSON layar padat + banyak blok
  // bisa terpotong di 2048, lalu parser gagal total dan aplikasi
  // menampilkan JSON mentah sebagai fallback (bug 21 Des 16:28,
  // model lite di postingan Arab yang sama).
  private val maxTranslationTokens = 2048
  private val maxVisionTokens = 4096
  private val httpClient =
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()

  suspend fun fetchModels(config: ProviderConfig): Result<List<String>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val baseUrl = normalizeBaseUrl(config.effectiveBaseUrl)
        validateAuth(config, baseUrl)

        val requestBuilder = Request.Builder().url("$baseUrl/models").get()
        applyHeaders(requestBuilder, config)

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
          val body = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            throw OpenAiCompatibleException(formatHttpError(response.code, body), response.code)
          }
          val root = JSONObject(body)
          val data = root.optJSONArray("data") ?: JSONArray()
          val models = buildList {
            for (i in 0 until data.length()) {
              val item = data.optJSONObject(i) ?: continue
              val id = item.optString("id").trim()
              if (id.isNotEmpty()) add(id)
            }
          }
          models.distinct().sorted()
        }
      }
    }

  suspend fun testConnection(config: ProviderConfig): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val baseUrl = normalizeBaseUrl(config.effectiveBaseUrl)
        validateAuth(config, baseUrl)

        val modelResult = fetchModels(config)
        if (modelResult.isSuccess) {
          val count = modelResult.getOrDefault(emptyList()).size
          return@runCatching if (count > 0) {
            "Terhubung ke ${config.preset.label} ($count model tersedia)."
          } else {
            "Terhubung ke endpoint ${config.preset.label}."
          }
        }

        val err = modelResult.exceptionOrNull()
        val code = (err as? OpenAiCompatibleException)?.code
        if (code == 401 || code == 403) {
          throw err
        }

        val payload =
          JSONObject().apply {
            put("model", config.effectiveTextModel)
            put("max_tokens", 12)
            put("temperature", 0)
            put(
              "messages",
              JSONArray().apply {
                put(
                  JSONObject().apply {
                    put("role", "user")
                    put("content", "Balas hanya dengan: OK")
                  }
                )
              },
            )
          }
        val content = executeChatCompletion(config, baseUrl, payload)
        "Terhubung (${config.effectiveTextModel}): ${content.take(40)}"
      }
    }

  suspend fun translateBlocks(
    config: ProviderConfig,
    blocks: List<OcrTextBlock>,
    glossary: List<GlossaryTermEntity>,
    script: SourceScript,
  ): Result<AiBlockTranslationOutput> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (blocks.isEmpty()) {
          throw OpenAiCompatibleException("Tidak ada blok teks yang terdeteksi untuk diterjemahkan.")
        }
        val baseUrl = normalizeBaseUrl(config.effectiveBaseUrl)
        validateAuth(config, baseUrl)
        val model = config.effectiveTextModel
        if (model.isBlank()) {
          throw OpenAiCompatibleException("Nama model teks belum diisi di Pengaturan.")
        }

        val inputArray = JSONArray()
        blocks.forEach { block ->
          inputArray.put(
            JSONObject().apply {
              put("id", block.id)
              put("text", block.text)
            }
          )
        }

        val systemPrompt = buildSystemPrompt(config, script, glossary, isVision = false)
        val userPrompt =
          buildString {
            append("Terjemahkan setiap blok berikut ke ")
            append(config.targetLanguage)
            append(".\n")
            append(
              "Kembalikan HANYA objek JSON valid tanpa markdown dengan format persis:\n" +
                """{"summary":"ringkasan singkat 1-2 kalimat","translations":[{"id":0,"text":"hasil terjemahan"}]}""" +
                "\nDaftar blok input:\n"
            )
            append(inputArray.toString())
          }

        val payload =
          JSONObject().apply {
            put("model", model)
            put("max_tokens", maxTranslationTokens)
            put("temperature", config.temperature.toDouble())
            put(
              "messages",
              JSONArray().apply {
                put(
                  JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                  }
                )
                put(
                  JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                  }
                )
              },
            )
          }

        val rawResponse = executeChatCompletion(config, baseUrl, payload)
        parseTextBlockResponse(rawResponse, blocks, model)
      }
    }

  suspend fun translateWithVision(
    config: ProviderConfig,
    jpegBase64: String,
    glossary: List<GlossaryTermEntity>,
    script: SourceScript,
    needsBoxes: Boolean = true,
    imageMime: String = "image/jpeg",
  ): Result<AiBlockTranslationOutput> =
    withContext(Dispatchers.IO) {
      runCatching {
        val baseUrl = normalizeBaseUrl(config.effectiveBaseUrl)
        validateAuth(config, baseUrl)
        val model = config.effectiveVisionModel
        if (model.isBlank()) {
          throw OpenAiCompatibleException("Model Vision belum diisi di Pengaturan.")
        }

        val systemPrompt = buildSystemPrompt(config, script, glossary, isVision = true)
        // Mode Kartu tidak pernah memakai box, jadi jangan minta model
        // menghitung koordinat: hemat ~15-25% token output dan lewati
        // penalaran spasial (saran No. 2). Mode In-Place tetap minta box.
        val blockFormat =
          if (needsBoxes) {
            """{"original":"teks asli","translated":"terjemahan","box":[top,left,bottom,right]}"""
          } else {
            """{"original":"teks asli","translated":"terjemahan"}"""
          }
        val instruction =
          buildString {
            append("Baca seluruh teks penting di gambar ini (fokus aksara: ${script.label}), ")
            append("lalu terjemahkan ke ${config.targetLanguage}.\n")
            append(
              "Kembalikan HANYA objek JSON valid tanpa markdown dengan format persis:\n" +
                """{"summary":"ringkasan keseluruhan terjemahan","blocks":[$blockFormat]}""" +
                "\n"
            )
            if (needsBoxes) {
              append(
                "Nilai box adalah koordinat ternormalisasi 0 sampai 1000. "
              )
            } else {
              append("Jangan sertakan koordinat box. ")
            }
            append(
              "Jika teks berupa aksara Arab, pastikan dibaca dari kanan ke kiri (RTL)."
            )
          }

        val userContent =
          JSONArray().apply {
            put(
              JSONObject().apply {
                put("type", "text")
                put("text", instruction)
              }
            )
            put(
              JSONObject().apply {
                put("type", "image_url")
                put(
                  "image_url",
                  JSONObject().apply {
                    put("url", "data:$imageMime;base64,$jpegBase64")
                  },
                )
              }
            )
          }

        val payload =
          JSONObject().apply {
            put("model", model)
            put("max_tokens", maxVisionTokens)
            put("temperature", config.temperature.toDouble())
            put(
              "messages",
              JSONArray().apply {
                put(
                  JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                  }
                )
                put(
                  JSONObject().apply {
                    put("role", "user")
                    put("content", userContent)
                  }
                )
              },
            )
          }

        val rawResponse = executeChatCompletion(config, baseUrl, payload)
        parseVisionResponse(rawResponse, script, model)
      }
    }

  // Retry sekali untuk error transient (429 / 5xx / 400 sesaat dari
  // provider — pernah terlihat 2x HTTP 400 body kosong yang hilang saat
  // di-retry). Tanpa retry, satu gagal transient memaksa pengguna mengetuk
  // ulang dan membayar satu terjemahan penuh lagi (saran No. 4).
  private suspend fun executeChatCompletion(
    config: ProviderConfig,
    baseUrl: String,
    payload: JSONObject,
  ): String {
    val retryableCodes = setOf(400, 429, 500, 502, 503, 504)
    var lastError: OpenAiCompatibleException? = null
    for (attempt in 0..1) {
      try {
        return executeChatCompletionOnce(config, baseUrl, payload)
      } catch (e: OpenAiCompatibleException) {
        lastError = e
        if (e.code !in retryableCodes || attempt == 1) throw e
        delay(1000)
      }
    }
    throw lastError ?: OpenAiCompatibleException("Permintaan AI gagal.")
  }

  private fun executeChatCompletionOnce(
    config: ProviderConfig,
    baseUrl: String,
    payload: JSONObject,
  ): String {
    val requestBuilder =
      Request.Builder()
        .url("$baseUrl/chat/completions")
        .post(payload.toString().toRequestBody(jsonMediaType))
    applyHeaders(requestBuilder, config)

    httpClient.newCall(requestBuilder.build()).execute().use { response ->
      val body = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        throw OpenAiCompatibleException(formatHttpError(response.code, body), response.code)
      }
      val root = JSONObject(body)
      val choices = root.optJSONArray("choices")
      if (choices == null || choices.length() == 0) {
        throw OpenAiCompatibleException("Respons AI tidak memiliki pilihan hasil (choices kosong).")
      }
      val message = choices.optJSONObject(0)?.optJSONObject("message")
      val contentAny = message?.opt("content")
      return when (contentAny) {
        is String -> contentAny.trim()
        is JSONArray -> {
          buildString {
            for (i in 0 until contentAny.length()) {
              val part = contentAny.optJSONObject(i)
              if (part?.optString("type") == "text") {
                append(part.optString("text"))
              }
            }
          }.trim()
        }
        else -> throw OpenAiCompatibleException("Format konten respons AI tidak dikenali.")
      }
    }
  }

  private fun applyHeaders(builder: Request.Builder, config: ProviderConfig) {
    if (config.apiKey.isNotBlank()) {
      builder.header("Authorization", "Bearer ${config.apiKey.trim()}")
    }
    builder.header("Content-Type", "application/json")
    if (config.preset == ProviderPreset.OPENROUTER || config.effectiveBaseUrl.contains("openrouter.ai")) {
      builder.header("HTTP-Referer", "https://layarai.app")
      builder.header("X-Title", "LayarAI Android")
    }
  }

  private fun validateAuth(config: ProviderConfig, baseUrl: String) {
    if (baseUrl.isBlank()) {
      throw OpenAiCompatibleException("Base URL belum diisi. Atur terlebih dahulu di Pengaturan.")
    }
    if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
      throw OpenAiCompatibleException("Base URL harus diawali dengan https:// atau http://.")
    }
    if (config.apiKey.isBlank() && !config.isLocalEndpoint) {
      throw OpenAiCompatibleException(
        "API Key belum diisi. Masukkan kunci API ${config.preset.label} di tab Pengaturan."
      )
    }
  }

  private fun normalizeBaseUrl(raw: String): String {
    var trimmed = raw.trim().trimEnd('/')
    if (trimmed.endsWith("/chat/completions")) {
      trimmed = trimmed.removeSuffix("/chat/completions").trimEnd('/')
    }
    if (trimmed.endsWith("/models")) {
      trimmed = trimmed.removeSuffix("/models").trimEnd('/')
    }
    return trimmed
  }

  private fun buildSystemPrompt(
    config: ProviderConfig,
    script: SourceScript,
    glossary: List<GlossaryTermEntity>,
    isVision: Boolean,
  ): String {
    return buildString {
      append("Anda adalah mesin penerjemah layar Android presisi tinggi (LayarAI). ")
      append("Target bahasa: ${config.targetLanguage}. ")
      append("Aksara sumber utama: ${script.label}. ")
      append("Gaya terjemahan: ${config.translationStyle.instruction} ")
      if (isVision) {
        append(
          "Abaikan ikon status bar, jam, baterai, dan teks tombol navigasi Android jika tidak relevan. "
        )
      }
      if (glossary.isNotEmpty()) {
        append("\nGunakan glosarium istilah wajib berikut secara konsisten:\n")
        glossary.take(40).forEach { term ->
          append("- \"${term.sourceTerm}\" => \"${term.targetTerm}\"")
          if (term.note.isNotBlank()) append(" (catatan: ${term.note})")
          append('\n')
        }
      }
      if (config.customSystemPrompt.isNotBlank()) {
        append("\nInstruksi tambahan pengguna:\n")
        append(config.customSystemPrompt.trim())
      }
    }
  }

  private fun parseTextBlockResponse(
    raw: String,
    originalBlocks: List<OcrTextBlock>,
    modelUsed: String,
  ): AiBlockTranslationOutput {
    val jsonString = extractJsonObject(raw)
    if (jsonString != null) {
      val parsed = runCatching { JSONObject(jsonString) }.getOrNull()
      if (parsed != null) {
        val summary = parsed.optString("summary").trim()
        val array = parsed.optJSONArray("translations") ?: JSONArray()
        val map = mutableMapOf<Int, String>()
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val id = obj.optInt("id", i)
          val text = obj.optString("text").trim()
          if (text.isNotEmpty()) map[id] = text
        }
        val translated =
          originalBlocks.map { block ->
            TranslatedBlock(
              id = block.id,
              originalText = block.text,
              translatedText = map[block.id] ?: block.text,
              box = block.box,
              isRtl = block.isRtl,
              darkBackgroundHint = block.darkBackgroundHint,
            )
          }
        val finalSummary =
          summary.ifBlank { translated.joinToString("\n") { it.translatedText }.take(280) }
        return AiBlockTranslationOutput(translated, finalSummary, modelUsed)
      }
    }

    // Fallback when model responds in plain text instead of strict JSON
    val cleaned = raw.trim()
    val fallbackBlocks =
      originalBlocks.mapIndexed { index, block ->
        TranslatedBlock(
          id = block.id,
          originalText = block.text,
          translatedText = if (index == 0) cleaned else "",
          box = block.box,
          isRtl = block.isRtl,
          darkBackgroundHint = block.darkBackgroundHint,
        )
      }.filter { it.translatedText.isNotBlank() }

    return AiBlockTranslationOutput(
      blocks = fallbackBlocks,
      summary = cleaned,
      modelUsed = modelUsed,
    )
  }

  private fun parseVisionResponse(
    raw: String,
    script: SourceScript,
    modelUsed: String,
  ): AiBlockTranslationOutput {
    val jsonString = extractJsonObject(raw)
    if (jsonString != null) {
      val parsed = runCatching { JSONObject(jsonString) }.getOrNull()
      if (parsed != null) {
        val summary = parsed.optString("summary").trim()
        val arr = parsed.optJSONArray("blocks") ?: JSONArray()
        val blocks = buildList {
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val original = obj.optString("original").trim()
            val translated = obj.optString("translated").trim()
            if (original.isEmpty() && translated.isEmpty()) continue
            val boxArr = obj.optJSONArray("box")
            val box = parseNormalizedBox(boxArr, i, arr.length())
            add(
              TranslatedBlock(
                id = i,
                originalText = original,
                translatedText = translated.ifEmpty { original },
                box = box,
                isRtl = script.isRtl || containsArabic(original),
                darkBackgroundHint = true,
              )
            )
          }
        }
        if (blocks.isNotEmpty()) {
          val finalSummary =
            summary.ifBlank { blocks.joinToString("\n") { it.translatedText }.take(280) }
          return AiBlockTranslationOutput(blocks, finalSummary, modelUsed)
        }
      }
    }

    // Parser toleran (bug 21 Des 16:28): model lite kadang mengembalikan
    // JSON yang tidak lolos JSONObject strict — mis. terpotong, ada koma
    // berlebih, atau tanda kutip tak ter-escape di dalam teks. Sebelumnya
    // satu kegagalan itu membuat SELURUH hasil jadi JSON mentah dalam
    // satu pil generik di tengah layar. Sekarang coba selamatkan
    // blok-bloknya dengan regex; hanya kalau itu pun kosong, pakai
    // fallback JSON mentah.
    parseVisionResponseLenient(raw, script, modelUsed)?.let { return it }

    val cleaned = raw.trim()
    val fallbackBlock =
      TranslatedBlock(
        id = 0,
        originalText = "(Hasil Vision OCR)",
        translatedText = cleaned,
        box = NormalizedBox(0.08f, 0.25f, 0.92f, 0.55f),
        isRtl = script.isRtl,
        darkBackgroundHint = true,
      )
    return AiBlockTranslationOutput(listOf(fallbackBlock), cleaned, modelUsed)
  }

  private fun unescapeJsonString(s: String): String =
    s.replace("\\\"", "\"")
      .replace("\\n", "\n")
      .replace("\\t", "\t")
      .replace("\\/", "/")
      .replace("\\\\", "\\")

  private fun parseVisionResponseLenient(
    raw: String,
    script: SourceScript,
    modelUsed: String,
  ): AiBlockTranslationOutput? {
    val summary =
      Regex(
          "\"summary\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"",
          RegexOption.DOT_MATCHES_ALL,
        )
        .find(raw)
        ?.groupValues
        ?.getOrNull(1)
        ?.let { unescapeJsonString(it) }
        ?.trim()
        .orEmpty()
    val blockRegex =
      Regex(
        "\"original\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*,\\s*\"translated\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"(?:\\s*,\\s*\"box\"\\s*:\\s*\\[([^\\]]*)\\])?",
        RegexOption.DOT_MATCHES_ALL,
      )
    val blocks =
      blockRegex
        .findAll(raw)
        .mapIndexed { index, match ->
          val original = unescapeJsonString(match.groupValues[1]).trim()
          val translated = unescapeJsonString(match.groupValues[2]).trim()
          if (original.isEmpty() && translated.isEmpty()) return@mapIndexed null
          val boxNumbers =
            match.groupValues
              .getOrNull(3)
              ?.split(",")
              ?.mapNotNull { it.trim().toDoubleOrNull() }
              .orEmpty()
          val box =
            if (boxNumbers.size == 4) {
              val arr = JSONArray().apply { boxNumbers.forEach { put(it) } }
              parseNormalizedBox(arr, index, 10)
            } else {
              parseNormalizedBox(null, index, 10)
            }
          TranslatedBlock(
            id = index,
            originalText = original,
            translatedText = translated.ifEmpty { original },
            box = box,
            isRtl = script.isRtl || containsArabic(original),
            darkBackgroundHint = true,
          )
        }
        .filterNotNull()
        .toList()
    if (blocks.isEmpty()) return null
    val finalSummary =
      summary.ifBlank { blocks.joinToString("\n") { it.translatedText }.take(280) }
    return AiBlockTranslationOutput(blocks, finalSummary, modelUsed)
  }

  private fun parseNormalizedBox(arr: JSONArray?, index: Int, total: Int): NormalizedBox {
    if (arr != null && arr.length() == 4) {
      val rawTop = arr.optDouble(0, 100.0).toFloat()
      val rawLeft = arr.optDouble(1, 80.0).toFloat()
      val rawBottom = arr.optDouble(2, 220.0).toFloat()
      val rawRight = arr.optDouble(3, 920.0).toFloat()
      val scale = if (maxOf(rawTop, rawLeft, rawBottom, rawRight) > 1.5f) 1000f else 1f
      val top = (rawTop / scale).coerceIn(0f, 0.95f)
      val left = (rawLeft / scale).coerceIn(0f, 0.95f)
      val bottom = (rawBottom / scale).coerceIn(top + 0.04f, 1f)
      val right = (rawRight / scale).coerceIn(left + 0.08f, 1f)
      return NormalizedBox(left = left, top = top, right = right, bottom = bottom)
    }
    val step = (0.72f / total.coerceAtLeast(1)).coerceAtMost(0.16f)
    val startTop = 0.12f + index * step
    return NormalizedBox(
      left = 0.08f,
      top = startTop.coerceAtMost(0.84f),
      right = 0.92f,
      bottom = (startTop + step * 0.85f).coerceAtMost(0.96f),
    )
  }

  private fun extractJsonObject(raw: String): String? {
    // Buang pagar markdown ```json ... ``` kalau model membungkus JSON.
    val withoutFences =
      raw
        .trim()
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
    val start = withoutFences.indexOf('{')
    val end = withoutFences.lastIndexOf('}')
    if (start == -1 || end == -1 || end <= start) return null
    return withoutFences.substring(start, end + 1)
  }

  private fun containsArabic(text: String): Boolean =
    text.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }

  private fun formatHttpError(code: Int, body: String): String {
    val serverMessage =
      runCatching {
        val json = JSONObject(body)
        json.optJSONObject("error")?.optString("message")
          ?.takeIf { it.isNotBlank() }
          ?: json.optString("message").takeIf { it.isNotBlank() }
      }.getOrNull()
    val prefix =
      when (code) {
        401 -> "API Key tidak valid atau kedaluwarsa (401)."
        403 -> "Akses ditolak oleh provider AI (403)."
        404 -> "Endpoint atau nama model tidak ditemukan (404)."
        429 -> "Batas kuota atau laju permintaan terlampaui (429)."
        in 500..599 -> "Server AI sedang mengalami gangguan ($code)."
        else -> "Permintaan gagal dengan kode HTTP $code."
      }
    return if (serverMessage != null) "$prefix $serverMessage" else prefix
  }
}

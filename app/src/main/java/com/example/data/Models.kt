package com.example.data

import com.squareup.moshi.JsonClass

enum class ProviderPreset(
  val label: String,
  val baseUrl: String,
  val defaultTextModel: String,
  val defaultVisionModel: String,
  val description: String,
) {
  OPENAI(
    label = "OpenAI",
    baseUrl = "https://api.openai.com/v1",
    defaultTextModel = "gpt-4o-mini",
    defaultVisionModel = "gpt-4o-mini",
    description = "API resmi OpenAI, stabil untuk teks dan gambar (Vision).",
  ),
  OPENROUTER(
    label = "OpenRouter",
    baseUrl = "https://openrouter.ai/api/v1",
    defaultTextModel = "openai/gpt-4o-mini",
    defaultVisionModel = "google/gemini-2.0-flash-001",
    description = "Satu kunci untuk ratusan model teks dan vision lintas vendor.",
  ),
  GROQ(
    label = "Groq",
    baseUrl = "https://api.groq.com/openai/v1",
    defaultTextModel = "llama-3.3-70b-versatile",
    defaultVisionModel = "meta-llama/llama-4-scout-17b-16e-instruct",
    description = "Inferensi super cepat untuk terjemahan layar instan.",
  ),
  CUSTOM(
    label = "Custom",
    baseUrl = "",
    defaultTextModel = "",
    defaultVisionModel = "",
    description = "Endpoint OpenAI-compatible lain (Ollama, LM Studio, vLLM, dsb.).",
  ),
}

/**
 * Model Vision lite untuk eksperimen kecepatan (saran review No. 5).
 * Belum teruji untuk OCR kaligrafi Arab — JANGAN jadikan default sebelum
 * uji A/B vs gemini/gemini-3-flash-preview. Dipakai lewat chip "Coba Lite"
 * di Pengaturan, bukan sebagai default.
 */
object VisionModelExperiments {
  const val LITE_35 = "gemini/gemini-3.5-flash-lite"
  const val LITE_31 = "gemini/gemini-3.1-flash-lite"
  const val STANDARD = "gemini/gemini-3-flash-preview"
}

enum class SourceScript(
  val label: String,
  val shortLabel: String,
  val sampleGlyph: String,
  val usesVisionByDefault: Boolean,
  val isRtl: Boolean,
) {
  LATIN(
    label = "Latin (EN, ID, dll.)",
    shortLabel = "Latin",
    sampleGlyph = "Aa",
    usesVisionByDefault = false,
    isRtl = false,
  ),
  ARABIC(
    label = "Arab (Vision OCR)",
    shortLabel = "Arab",
    sampleGlyph = "ع",
    usesVisionByDefault = true,
    isRtl = true,
  ),
  JAPANESE(
    label = "Jepang",
    shortLabel = "Jepang",
    sampleGlyph = "あ",
    usesVisionByDefault = false,
    isRtl = false,
  ),
  KOREAN(
    label = "Korea",
    shortLabel = "Korea",
    sampleGlyph = "한",
    usesVisionByDefault = false,
    isRtl = false,
  ),
  CHINESE(
    label = "Mandarin",
    shortLabel = "Mandarin",
    sampleGlyph = "汉",
    usesVisionByDefault = false,
    isRtl = false,
  ),
}

enum class DisplayMode(val label: String, val description: String) {
  IN_PLACE(
    label = "Overlay In-Place",
    description = "Menempelkan terjemahan tepat di atas posisi teks asli.",
  ),
  FLOATING_CARD(
    label = "Kartu Ringkasan",
    description = "Menampilkan hasil rapi dalam kartu melayang yang mudah dibaca.",
  ),
}

enum class TranslationStyle(val label: String, val instruction: String) {
  NATURAL(
    label = "Natural",
    instruction = "Gunakan bahasa yang luwes, alami, dan enak dibaca seperti penutur asli.",
  ),
  FORMAL(
    label = "Formal",
    instruction = "Gunakan bahasa baku, sopan, dan profesional.",
  ),
  LITERAL(
    label = "Literal",
    instruction = "Pertahankan struktur dan makna asli sedekat mungkin untuk belajar bahasa.",
  ),
  CONCISE(
    label = "Ringkas",
    instruction = "Padatkan terjemahan agar pas di dalam ruang teks kecil atau gelembung komik.",
  ),
}

enum class TranslationOrigin(val label: String) {
  OVERLAY("Layar Melayang"),
  IMAGE("Gambar"),
}

data class ProviderConfig(
  val preset: ProviderPreset = ProviderPreset.OPENAI,
  val baseUrl: String = ProviderPreset.OPENAI.baseUrl,
  val apiKey: String = "",
  val textModel: String = ProviderPreset.OPENAI.defaultTextModel,
  val visionModel: String = ProviderPreset.OPENAI.defaultVisionModel,
  val temperature: Float = 0.2f,
  val targetLanguage: String = "Bahasa Indonesia",
  val sourceScript: SourceScript = SourceScript.LATIN,
  val displayMode: DisplayMode = DisplayMode.IN_PLACE,
  val translationStyle: TranslationStyle = TranslationStyle.NATURAL,
  val useVisionForAll: Boolean = false,
  val customSystemPrompt: String = "",
) {
  val hasApiKey: Boolean
    get() = apiKey.isNotBlank() || isLocalEndpoint

  val isLocalEndpoint: Boolean
    get() {
      val lower = baseUrl.lowercase()
      return lower.startsWith("http://localhost") ||
        lower.startsWith("http://127.0.0.1") ||
        lower.startsWith("http://10.") ||
        lower.startsWith("http://100.") ||
        lower.startsWith("http://192.168.")
    }

  val effectiveBaseUrl: String
    get() = baseUrl.trim().ifEmpty { preset.baseUrl }

  val effectiveTextModel: String
    get() = textModel.trim().ifEmpty { preset.defaultTextModel }

  val effectiveVisionModel: String
    get() = visionModel.trim().ifEmpty { effectiveTextModel.ifEmpty { preset.defaultVisionModel } }
}

@JsonClass(generateAdapter = true)
data class NormalizedBox(
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
) {
  val width: Float get() = (right - left).coerceAtLeast(0.02f)
  val height: Float get() = (bottom - top).coerceAtLeast(0.02f)
}

data class OcrTextBlock(
  val id: Int,
  val text: String,
  val box: NormalizedBox,
  val isRtl: Boolean = false,
  val darkBackgroundHint: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class TranslatedBlock(
  val id: Int,
  val originalText: String,
  val translatedText: String,
  val box: NormalizedBox,
  val isRtl: Boolean = false,
  val darkBackgroundHint: Boolean = true,
)

data class TranslationResult(
  val blocks: List<TranslatedBlock>,
  val summary: String,
  val sourceTextCombined: String,
  val translatedTextCombined: String,
  val sourceScript: SourceScript,
  val targetLanguage: String,
  val modelUsed: String,
  val providerLabel: String,
  val usedVisionOcr: Boolean,
  val imageWidth: Int,
  val imageHeight: Int,
  val historyId: Long? = null,
)

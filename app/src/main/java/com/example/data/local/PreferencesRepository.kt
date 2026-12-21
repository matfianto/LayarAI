package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.DisplayMode
import com.example.data.ProviderConfig
import com.example.data.ProviderPreset
import com.example.data.SourceScript
import com.example.data.TranslationStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

private val Context.layarDataStore by preferencesDataStore(name = "layarai_settings")

class PreferencesRepository(private val context: Context) {
  private val secureKeyStore = SecureKeyStore(context)
  private val apiKeyFlow = MutableStateFlow(secureKeyStore.readApiKey())

  val configFlow: Flow<ProviderConfig> =
    combine(context.layarDataStore.data, apiKeyFlow) { prefs, apiKey ->
      val preset =
        prefs[KEY_PRESET]
          ?.let { name -> ProviderPreset.entries.firstOrNull { it.name == name } }
          ?: ProviderPreset.OPENAI
      val script =
        prefs[KEY_SOURCE_SCRIPT]
          ?.let { name -> SourceScript.entries.firstOrNull { it.name == name } }
          ?: SourceScript.LATIN
      val displayMode =
        prefs[KEY_DISPLAY_MODE]
          ?.let { name -> DisplayMode.entries.firstOrNull { it.name == name } }
          ?: DisplayMode.IN_PLACE
      val style =
        prefs[KEY_TRANSLATION_STYLE]
          ?.let { name -> TranslationStyle.entries.firstOrNull { it.name == name } }
          ?: TranslationStyle.NATURAL

      ProviderConfig(
        preset = preset,
        baseUrl = prefs[KEY_BASE_URL] ?: preset.baseUrl,
        apiKey = apiKey,
        textModel = prefs[KEY_TEXT_MODEL] ?: preset.defaultTextModel,
        visionModel = prefs[KEY_VISION_MODEL] ?: preset.defaultVisionModel,
        temperature = prefs[KEY_TEMPERATURE] ?: 0.2f,
        targetLanguage = prefs[KEY_TARGET_LANG] ?: "Bahasa Indonesia",
        sourceScript = script,
        displayMode = displayMode,
        translationStyle = style,
        useVisionForAll = prefs[KEY_USE_VISION_ALL] ?: false,
        customSystemPrompt = prefs[KEY_CUSTOM_PROMPT] ?: "",
      )
    }

  suspend fun getCurrentConfig(): ProviderConfig = configFlow.first()

  suspend fun saveConfig(config: ProviderConfig) {
    secureKeyStore.saveApiKey(config.apiKey)
    apiKeyFlow.value = config.apiKey.trim()
    context.layarDataStore.edit { prefs ->
      prefs[KEY_PRESET] = config.preset.name
      prefs[KEY_BASE_URL] = config.baseUrl.trim()
      prefs[KEY_TEXT_MODEL] = config.textModel.trim()
      prefs[KEY_VISION_MODEL] = config.visionModel.trim()
      prefs[KEY_TEMPERATURE] = config.temperature.coerceIn(0f, 1.5f)
      prefs[KEY_TARGET_LANG] = config.targetLanguage.trim().ifEmpty { "Bahasa Indonesia" }
      prefs[KEY_SOURCE_SCRIPT] = config.sourceScript.name
      prefs[KEY_DISPLAY_MODE] = config.displayMode.name
      prefs[KEY_TRANSLATION_STYLE] = config.translationStyle.name
      prefs[KEY_USE_VISION_ALL] = config.useVisionForAll
      prefs[KEY_CUSTOM_PROMPT] = config.customSystemPrompt.trim()
      prefs[KEY_API_KEY_VERSION] = (prefs[KEY_API_KEY_VERSION] ?: 0) + 1
    }
  }

  suspend fun updateSourceScript(script: SourceScript) {
    context.layarDataStore.edit { it[KEY_SOURCE_SCRIPT] = script.name }
  }

  suspend fun updateDisplayMode(mode: DisplayMode) {
    context.layarDataStore.edit { it[KEY_DISPLAY_MODE] = mode.name }
  }

  suspend fun updateTargetLanguage(language: String) {
    context.layarDataStore.edit {
      it[KEY_TARGET_LANG] = language.trim().ifEmpty { "Bahasa Indonesia" }
    }
  }

  companion object {
    private val KEY_PRESET = stringPreferencesKey("provider_preset")
    private val KEY_BASE_URL = stringPreferencesKey("base_url")
    private val KEY_TEXT_MODEL = stringPreferencesKey("text_model")
    private val KEY_VISION_MODEL = stringPreferencesKey("vision_model")
    private val KEY_TEMPERATURE = floatPreferencesKey("temperature")
    private val KEY_TARGET_LANG = stringPreferencesKey("target_language")
    private val KEY_SOURCE_SCRIPT = stringPreferencesKey("source_script")
    private val KEY_DISPLAY_MODE = stringPreferencesKey("display_mode")
    private val KEY_TRANSLATION_STYLE = stringPreferencesKey("translation_style")
    private val KEY_USE_VISION_ALL = booleanPreferencesKey("use_vision_for_all")
    private val KEY_CUSTOM_PROMPT = stringPreferencesKey("custom_system_prompt")
    private val KEY_API_KEY_VERSION = intPreferencesKey("api_key_version")
  }
}

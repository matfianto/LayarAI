package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.LayarAiApplication
import com.example.data.DisplayMode
import com.example.data.ProviderConfig
import com.example.data.ProviderPreset
import com.example.data.SourceScript
import com.example.data.TranslationOrigin
import com.example.data.TranslationResult
import com.example.data.local.GlossaryTermEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.TranslationHistoryEntity
import com.example.data.local.TranslatorRepository
import com.example.network.OpenAiCompatibleClient
import com.example.ocr.BitmapUtils
import com.example.ocr.PipelineProgress
import com.example.ocr.TranslationPipeline
import com.example.overlay.OverlayStateHolder
import com.example.overlay.OverlayStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ImageTranslateState {
  data object Idle : ImageTranslateState
  data class Processing(val stepLabel: String, val bitmap: Bitmap?) : ImageTranslateState
  data class Success(val result: TranslationResult, val bitmap: Bitmap) : ImageTranslateState
  data class Error(val message: String, val bitmap: Bitmap?) : ImageTranslateState
}

class HomeTranslatorViewModel(
  private val preferencesRepository: PreferencesRepository,
  private val repository: TranslatorRepository,
  private val pipeline: TranslationPipeline,
) : ViewModel() {
  val config: StateFlow<ProviderConfig> =
    preferencesRepository.configFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = ProviderConfig(),
    )

  val overlayStatus: StateFlow<OverlayStatus> = OverlayStateHolder.state

  val historyCount: StateFlow<Int> =
    repository.historyCountFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = 0,
    )

  val activeGlossaryCount: StateFlow<Int> =
    repository.enabledGlossaryCountFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = 0,
    )

  private val _imageState = MutableStateFlow<ImageTranslateState>(ImageTranslateState.Idle)
  val imageState: StateFlow<ImageTranslateState> = _imageState.asStateFlow()

  private var translateJob: Job? = null
  private var lastBitmap: Bitmap? = null

  fun selectScript(script: SourceScript) {
    viewModelScope.launch { preferencesRepository.updateSourceScript(script) }
  }

  fun selectDisplayMode(mode: DisplayMode) {
    viewModelScope.launch { preferencesRepository.updateDisplayMode(mode) }
  }

  fun translatePickedImage(context: Context, uri: Uri) {
    translateJob?.cancel()
    translateJob =
      viewModelScope.launch {
        _imageState.value = ImageTranslateState.Processing("Memuat gambar...", lastBitmap)
        val bitmap = BitmapUtils.decodeSampledBitmap(context.applicationContext, uri)
        if (bitmap == null) {
          _imageState.value =
            ImageTranslateState.Error("Gagal membuka gambar yang dipilih.", lastBitmap)
          return@launch
        }
        lastBitmap = bitmap
        processBitmapInternal(bitmap)
      }
  }

  fun retranslateCurrentImage() {
    val bmp = lastBitmap ?: return
    translateJob?.cancel()
    translateJob = viewModelScope.launch { processBitmapInternal(bmp) }
  }

  fun cancelProcessing() {
    translateJob?.cancel()
    _imageState.value = ImageTranslateState.Idle
  }

  fun clearImagePreview() {
    translateJob?.cancel()
    _imageState.value = ImageTranslateState.Idle
  }

  private suspend fun processBitmapInternal(bitmap: Bitmap) {
    _imageState.value = ImageTranslateState.Processing("Menyiapkan pemindaian OCR...", bitmap)
    val result =
      pipeline.processBitmap(
        bitmap = bitmap,
        origin = TranslationOrigin.IMAGE,
        onProgress = { progress ->
          val label =
            when (progress) {
              PipelineProgress.ReadingOcr -> "Membaca teks di gambar..."
              is PipelineProgress.Translating ->
                if (progress.usedVision) "Membaca & menerjemahkan via Vision AI..."
                else "Menerjemahkan blok teks dengan AI..."
            }
          _imageState.value = ImageTranslateState.Processing(label, bitmap)
        },
      )
    result
      .onSuccess { translation ->
        _imageState.value = ImageTranslateState.Success(translation, bitmap)
      }
      .onFailure { error ->
        _imageState.value =
          ImageTranslateState.Error(
            error.message ?: "Terjemahan gagal. Periksa konfigurasi API Anda.",
            bitmap,
          )
      }
  }

  fun addToGlossary(source: String, target: String, note: String) {
    if (source.isBlank() || target.isBlank()) return
    viewModelScope.launch {
      repository.upsertGlossaryTerm(sourceTerm = source, targetTerm = target, note = note)
    }
  }
}

data class HistoryFilterState(
  val query: String = "",
  val favoritesOnly: Boolean = false,
  val scriptFilter: SourceScript? = null,
)

class HistoryViewModel(private val repository: TranslatorRepository) : ViewModel() {
  private val _filter = MutableStateFlow(HistoryFilterState())
  val filter: StateFlow<HistoryFilterState> = _filter.asStateFlow()

  val items: StateFlow<List<TranslationHistoryEntity>> =
    combine(repository.historyFlow, _filter) { list, filter ->
        list.filter { item ->
          val matchesQuery =
            filter.query.isBlank() ||
              item.sourceText.contains(filter.query, ignoreCase = true) ||
              item.translatedText.contains(filter.query, ignoreCase = true) ||
              item.summary.contains(filter.query, ignoreCase = true)
          val matchesFavorite = !filter.favoritesOnly || item.isFavorite
          val matchesScript =
            filter.scriptFilter == null || item.sourceScript == filter.scriptFilter.name
          matchesQuery && matchesFavorite && matchesScript
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  fun parseBlocks(blocksJson: String) = repository.parseBlocks(blocksJson)

  fun updateQuery(query: String) {
    _filter.update { it.copy(query = query) }
  }

  fun toggleFavoritesOnly() {
    _filter.update { it.copy(favoritesOnly = !it.favoritesOnly) }
  }

  fun setScriptFilter(script: SourceScript?) {
    _filter.update { it.copy(scriptFilter = script) }
  }

  fun toggleFavorite(entry: TranslationHistoryEntity) {
    viewModelScope.launch { repository.setHistoryFavorite(entry.id, !entry.isFavorite) }
  }

  fun deleteEntry(id: Long) {
    viewModelScope.launch { repository.deleteHistory(id) }
  }

  fun clearAll() {
    viewModelScope.launch { repository.clearAllHistory() }
  }

  fun addToGlossary(source: String, target: String, note: String) {
    if (source.isBlank() || target.isBlank()) return
    viewModelScope.launch {
      repository.upsertGlossaryTerm(sourceTerm = source, targetTerm = target, note = note)
    }
  }
}

class GlossaryViewModel(private val repository: TranslatorRepository) : ViewModel() {
  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  val allTerms: StateFlow<List<GlossaryTermEntity>> =
    repository.glossaryFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val filteredTerms: StateFlow<List<GlossaryTermEntity>> =
    combine(allTerms, _searchQuery) { list, q ->
        if (q.isBlank()) list
        else
          list.filter { term ->
            term.sourceTerm.contains(q, ignoreCase = true) ||
              term.targetTerm.contains(q, ignoreCase = true) ||
              term.note.contains(q, ignoreCase = true)
          }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      )

  fun updateSearch(query: String) {
    _searchQuery.value = query
  }

  fun saveTerm(
    id: Long = 0,
    source: String,
    target: String,
    note: String,
    enabled: Boolean = true,
  ) {
    if (source.isBlank() || target.isBlank()) return
    viewModelScope.launch {
      repository.upsertGlossaryTerm(
        id = id,
        sourceTerm = source,
        targetTerm = target,
        note = note,
        isEnabled = enabled,
      )
    }
  }

  fun toggleEnabled(term: GlossaryTermEntity) {
    viewModelScope.launch { repository.setGlossaryEnabled(term.id, !term.isEnabled) }
  }

  fun deleteTerm(id: Long) {
    viewModelScope.launch { repository.deleteGlossaryTerm(id) }
  }
}

data class SettingsUiState(
  val draft: ProviderConfig = ProviderConfig(),
  val hasLoadedInitial: Boolean = false,
  val isTesting: Boolean = false,
  val isLoadingModels: Boolean = false,
  val availableModels: List<String> = emptyList(),
  val statusMessage: String? = null,
  val statusIsError: Boolean = false,
  val savedBanner: Boolean = false,
)

class SettingsViewModel(
  private val preferencesRepository: PreferencesRepository,
  private val aiClient: OpenAiCompatibleClient,
) : ViewModel() {
  private val _uiState = MutableStateFlow(SettingsUiState())
  val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      preferencesRepository.configFlow.collect { config ->
        _uiState.update { current ->
          if (!current.hasLoadedInitial) {
            current.copy(draft = config, hasLoadedInitial = true)
          } else {
            current.copy(
              draft =
                current.draft.copy(
                  sourceScript = config.sourceScript,
                  displayMode = config.displayMode,
                )
            )
          }
        }
      }
    }
  }

  fun selectPreset(preset: ProviderPreset) {
    _uiState.update { current ->
      val updated =
        if (preset == ProviderPreset.CUSTOM) {
          current.draft.copy(preset = preset)
        } else {
          current.draft.copy(
            preset = preset,
            baseUrl = preset.baseUrl,
            textModel = preset.defaultTextModel,
            visionModel = preset.defaultVisionModel,
          )
        }
      current.copy(draft = updated, statusMessage = null, savedBanner = false)
    }
  }

  fun updateDraft(transform: (ProviderConfig) -> ProviderConfig) {
    _uiState.update { current ->
      current.copy(draft = transform(current.draft), savedBanner = false)
    }
  }

  fun save() {
    val draft = _uiState.value.draft
    viewModelScope.launch {
      preferencesRepository.saveConfig(draft)
      _uiState.update {
        it.copy(
          savedBanner = true,
          statusMessage = "Pengaturan disimpan dengan aman di perangkat.",
          statusIsError = false,
        )
      }
    }
  }

  fun testConnection() {
    val draft = _uiState.value.draft
    viewModelScope.launch {
      _uiState.update { it.copy(isTesting = true, statusMessage = null) }
      preferencesRepository.saveConfig(draft)
      val result = aiClient.testConnection(draft)
      result
        .onSuccess { message ->
          _uiState.update {
            it.copy(isTesting = false, statusMessage = message, statusIsError = false)
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isTesting = false,
              statusMessage = err.message ?: "Gagal terhubung ke endpoint AI.",
              statusIsError = true,
            )
          }
        }
    }
  }

  fun fetchModels() {
    val draft = _uiState.value.draft
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingModels = true, statusMessage = null) }
      preferencesRepository.saveConfig(draft)
      val result = aiClient.fetchModels(draft)
      result
        .onSuccess { models ->
          _uiState.update {
            it.copy(
              isLoadingModels = false,
              availableModels = models,
              statusMessage =
                if (models.isNotEmpty()) "${models.size} model berhasil dimuat."
                else "Endpoint tidak mengembalikan daftar model.",
              statusIsError = models.isEmpty(),
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingModels = false,
              statusMessage = err.message ?: "Gagal memuat daftar model.",
              statusIsError = true,
            )
          }
        }
    }
  }
}

class LayarViewModelFactory(private val app: LayarAiApplication) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    return when {
      modelClass.isAssignableFrom(HomeTranslatorViewModel::class.java) ->
        HomeTranslatorViewModel(
          app.preferencesRepository,
          app.repository,
          app.translationPipeline,
        ) as T
      modelClass.isAssignableFrom(HistoryViewModel::class.java) ->
        HistoryViewModel(app.repository) as T
      modelClass.isAssignableFrom(GlossaryViewModel::class.java) ->
        GlossaryViewModel(app.repository) as T
      modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
        SettingsViewModel(app.preferencesRepository, app.aiClient) as T
      else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
  }
}

package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.TranslatorRepository
import com.example.network.OpenAiCompatibleClient
import com.example.ocr.OcrEngine
import com.example.ocr.TranslationPipeline

class LayarAiApplication : Application() {
  lateinit var database: AppDatabase
    private set
  lateinit var preferencesRepository: PreferencesRepository
    private set
  lateinit var repository: TranslatorRepository
    private set
  lateinit var aiClient: OpenAiCompatibleClient
    private set
  lateinit var ocrEngine: OcrEngine
    private set
  lateinit var translationPipeline: TranslationPipeline
    private set

  override fun onCreate() {
    super.onCreate()
    database = AppDatabase.getInstance(this)
    preferencesRepository = PreferencesRepository(this)
    repository = TranslatorRepository(database.historyDao(), database.glossaryDao())
    aiClient = OpenAiCompatibleClient()
    ocrEngine = OcrEngine()
    translationPipeline =
      TranslationPipeline(
        ocrEngine = ocrEngine,
        aiClient = aiClient,
        preferencesRepository = preferencesRepository,
        repository = repository,
      )
  }
}

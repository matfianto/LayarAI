package com.example.data.local

import com.example.data.TranslatedBlock
import com.example.data.TranslationOrigin
import com.example.data.TranslationResult
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow

class TranslatorRepository(
  private val historyDao: HistoryDao,
  private val glossaryDao: GlossaryDao,
) {
  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val blocksAdapter =
    moshi.adapter<List<TranslatedBlock>>(
      Types.newParameterizedType(List::class.java, TranslatedBlock::class.java)
    )

  val historyFlow: Flow<List<TranslationHistoryEntity>> = historyDao.observeAll()
  val historyCountFlow: Flow<Int> = historyDao.observeCount()
  val glossaryFlow: Flow<List<GlossaryTermEntity>> = glossaryDao.observeAll()
  val enabledGlossaryCountFlow: Flow<Int> = glossaryDao.observeEnabledCount()

  suspend fun getEnabledGlossary(): List<GlossaryTermEntity> = glossaryDao.getEnabledTerms()

  suspend fun saveTranslation(result: TranslationResult, origin: TranslationOrigin): Long {
    val entity =
      TranslationHistoryEntity(
        sourceText = result.sourceTextCombined,
        translatedText = result.translatedTextCombined,
        summary = result.summary,
        blocksJson = runCatching { blocksAdapter.toJson(result.blocks) }.getOrDefault("[]"),
        sourceScript = result.sourceScript.name,
        targetLanguage = result.targetLanguage,
        modelUsed = result.modelUsed,
        providerLabel = result.providerLabel,
        origin = origin.name,
        usedVisionOcr = result.usedVisionOcr,
      )
    return historyDao.insert(entity)
  }

  fun parseBlocks(blocksJson: String): List<TranslatedBlock> =
    runCatching { blocksAdapter.fromJson(blocksJson).orEmpty() }.getOrDefault(emptyList())

  suspend fun setHistoryFavorite(id: Long, favorite: Boolean) =
    historyDao.setFavorite(id, favorite)

  suspend fun deleteHistory(id: Long) = historyDao.deleteById(id)

  suspend fun clearAllHistory() = historyDao.deleteAll()

  suspend fun upsertGlossaryTerm(
    id: Long = 0,
    sourceTerm: String,
    targetTerm: String,
    note: String = "",
    isEnabled: Boolean = true,
  ): Long {
    val entity =
      GlossaryTermEntity(
        id = id,
        sourceTerm = sourceTerm.trim(),
        targetTerm = targetTerm.trim(),
        note = note.trim(),
        isEnabled = isEnabled,
      )
    return if (id == 0L) {
      glossaryDao.insert(entity)
    } else {
      glossaryDao.update(entity)
      id
    }
  }

  suspend fun setGlossaryEnabled(id: Long, enabled: Boolean) =
    glossaryDao.setEnabled(id, enabled)

  suspend fun deleteGlossaryTerm(id: Long) = glossaryDao.deleteById(id)
}

package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val sourceText: String,
  val translatedText: String,
  val summary: String,
  val blocksJson: String,
  val sourceScript: String,
  val targetLanguage: String,
  val modelUsed: String,
  val providerLabel: String,
  val origin: String,
  val usedVisionOcr: Boolean,
  val isFavorite: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "glossary_terms")
data class GlossaryTermEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val sourceTerm: String,
  val targetTerm: String,
  val note: String = "",
  val isEnabled: Boolean = true,
  val createdAt: Long = System.currentTimeMillis(),
)

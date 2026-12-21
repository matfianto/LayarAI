package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
  @Query("SELECT * FROM translation_history ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<TranslationHistoryEntity>>

  @Query("SELECT COUNT(*) FROM translation_history")
  fun observeCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entry: TranslationHistoryEntity): Long

  @Query("UPDATE translation_history SET isFavorite = :isFavorite WHERE id = :id")
  suspend fun setFavorite(id: Long, isFavorite: Boolean)

  @Query("DELETE FROM translation_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM translation_history")
  suspend fun deleteAll()
}

@Dao
interface GlossaryDao {
  @Query("SELECT * FROM glossary_terms ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<GlossaryTermEntity>>

  @Query("SELECT * FROM glossary_terms WHERE isEnabled = 1 ORDER BY sourceTerm ASC")
  suspend fun getEnabledTerms(): List<GlossaryTermEntity>

  @Query("SELECT COUNT(*) FROM glossary_terms WHERE isEnabled = 1")
  fun observeEnabledCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(term: GlossaryTermEntity): Long

  @Update
  suspend fun update(term: GlossaryTermEntity)

  @Query("UPDATE glossary_terms SET isEnabled = :enabled WHERE id = :id")
  suspend fun setEnabled(id: Long, enabled: Boolean)

  @Delete
  suspend fun delete(term: GlossaryTermEntity)

  @Query("DELETE FROM glossary_terms WHERE id = :id")
  suspend fun deleteById(id: Long)
}

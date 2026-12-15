package com.vakedit.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vakedit.core.database.entity.SavedTextStyleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedTextStyleDao {
    @Query("SELECT * FROM saved_text_styles WHERE isDeleted = 0 ORDER BY updatedAtEpochMs DESC")
    fun observeActive(): Flow<List<SavedTextStyleEntity>>

    @Query("SELECT * FROM saved_text_styles WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getById(id: String): SavedTextStyleEntity?

    @Query("SELECT * FROM saved_text_styles WHERE isSynced = 0 OR isDeleted = 1")
    suspend fun getPendingSync(): List<SavedTextStyleEntity>

    @Upsert
    suspend fun upsert(entity: SavedTextStyleEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SavedTextStyleEntity>)

    @Query("UPDATE saved_text_styles SET isSynced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("UPDATE saved_text_styles SET isDeleted = 1, isSynced = 0, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id")
    suspend fun softDelete(id: String, updatedAtEpochMs: Long)

    @Query("DELETE FROM saved_text_styles WHERE id = :id")
    suspend fun hardDelete(id: String)
}

package com.vakedit.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vakedit.core.database.entity.ProjectEntity
import kotlinx.coroutines.flow.Flow

/**
 * Room KMP Data Access Object for offline [ProjectEntity] persistence.
 */
@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE deletedAtEpochMs IS NULL ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE deletedAtEpochMs IS NOT NULL ORDER BY deletedAtEpochMs DESC")
    fun observeTrashed(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE deletedAtEpochMs IS NULL ORDER BY updatedAtEpochMs DESC")
    suspend fun getAll(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE folderId = :folderId")
    suspend fun getByFolderId(folderId: String): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE isDirty = 1 AND deletedAtEpochMs IS NULL ORDER BY updatedAtEpochMs ASC")
    suspend fun getDirty(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectEntity?

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM projects WHERE deletedAtEpochMs IS NOT NULL")
    suspend fun deleteAllTrashed()
}

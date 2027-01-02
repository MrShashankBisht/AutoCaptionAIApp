package com.vakedit.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vakedit.core.database.entity.ProjectFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectFolderDao {
    @Query("SELECT * FROM project_folders ORDER BY isSystem DESC, createdAtEpochMs ASC")
    fun observeAll(): Flow<List<ProjectFolderEntity>>

    @Query("SELECT * FROM project_folders ORDER BY isSystem DESC, createdAtEpochMs ASC")
    suspend fun getAll(): List<ProjectFolderEntity>

    @Query("SELECT * FROM project_folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProjectFolderEntity?

    @Query("SELECT COUNT(*) FROM project_folders")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: ProjectFolderEntity)

    @Query("DELETE FROM project_folders WHERE id = :id")
    suspend fun deleteById(id: String)
}

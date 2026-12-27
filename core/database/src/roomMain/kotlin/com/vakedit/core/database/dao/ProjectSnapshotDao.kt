package com.vakedit.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vakedit.core.database.entity.ProjectSnapshotEntity
import com.vakedit.core.database.entity.ProjectTemplateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectSnapshotDao {
    @Query("SELECT * FROM project_snapshots WHERE projectId = :projectId ORDER BY createdAtEpochMs DESC LIMIT 30")
    fun observeSnapshots(projectId: String): Flow<List<ProjectSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(entity: ProjectSnapshotEntity)

    @Query("SELECT * FROM project_snapshots WHERE projectId = :projectId AND isAutoSave = 1 ORDER BY createdAtEpochMs DESC LIMIT 1")
    suspend fun getLatestAutoSave(projectId: String): ProjectSnapshotEntity?

    @Query("DELETE FROM project_snapshots WHERE id = :snapshotId")
    suspend fun deleteSnapshot(snapshotId: String)

    @Query("SELECT * FROM project_templates ORDER BY createdAtEpochMs DESC")
    fun observeTemplates(): Flow<List<ProjectTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(entity: ProjectTemplateEntity)

    @Query("DELETE FROM project_templates WHERE id = :templateId")
    suspend fun deleteTemplate(templateId: String)
}

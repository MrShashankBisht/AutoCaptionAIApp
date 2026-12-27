package com.vakedit.core.domain.repository

import com.vakedit.core.domain.model.ProjectSnapshot
import com.vakedit.core.domain.model.VakProjectTemplate
import kotlinx.coroutines.flow.Flow

interface ProjectSnapshotRepository {
    fun observeSnapshots(projectId: String): Flow<List<ProjectSnapshot>>
    suspend fun saveSnapshot(snapshot: ProjectSnapshot)
    suspend fun getLatestAutoSave(projectId: String): ProjectSnapshot?
    suspend fun deleteSnapshot(snapshotId: String)

    fun observeTemplates(): Flow<List<VakProjectTemplate>>
    suspend fun saveTemplate(template: VakProjectTemplate)
    suspend fun deleteTemplate(templateId: String)
}

package com.vakedit.core.database.repository

import com.vakedit.core.domain.model.ProjectSnapshot
import com.vakedit.core.domain.model.VakProjectTemplate
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class WebProjectSnapshotRepository : ProjectSnapshotRepository {
    private val snapshots = MutableStateFlow<List<ProjectSnapshot>>(emptyList())
    private val templates = MutableStateFlow<List<VakProjectTemplate>>(emptyList())

    override fun observeSnapshots(projectId: String): Flow<List<ProjectSnapshot>> =
        snapshots.map { list -> list.filter { it.projectId == projectId }.sortedByDescending { it.createdAtEpochMs } }

    override suspend fun saveSnapshot(snapshot: ProjectSnapshot) {
        snapshots.value = (snapshots.value.filterNot { it.id == snapshot.id } + snapshot).takeLast(30)
    }

    override suspend fun getLatestAutoSave(projectId: String): ProjectSnapshot? =
        snapshots.value.filter { it.projectId == projectId && it.isAutoSave }.maxByOrNull { it.createdAtEpochMs }

    override suspend fun deleteSnapshot(snapshotId: String) {
        snapshots.value = snapshots.value.filterNot { it.id == snapshotId }
    }

    override fun observeTemplates(): Flow<List<VakProjectTemplate>> = templates

    override suspend fun saveTemplate(template: VakProjectTemplate) {
        templates.value = templates.value.filterNot { it.id == template.id } + template
    }

    override suspend fun deleteTemplate(templateId: String) {
        templates.value = templates.value.filterNot { it.id == templateId }
    }
}

package com.vakedit.core.database.repository

import com.vakedit.core.database.dao.ProjectSnapshotDao
import com.vakedit.core.database.entity.ProjectSnapshotEntity
import com.vakedit.core.database.entity.ProjectTemplateEntity
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.ProjectSnapshot
import com.vakedit.core.domain.model.VakProjectTemplate
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProjectSnapshotRepositoryImpl(
    private val dao: ProjectSnapshotDao
) : ProjectSnapshotRepository {

    override fun observeSnapshots(projectId: String): Flow<List<ProjectSnapshot>> =
        dao.observeSnapshots(projectId).map { list ->
            list.map { it.toDomain() }
        }

    override suspend fun saveSnapshot(snapshot: ProjectSnapshot) {
        dao.upsertSnapshot(
            ProjectSnapshotEntity(
                id = snapshot.id,
                projectId = snapshot.projectId,
                label = snapshot.label,
                createdAtEpochMs = snapshot.createdAtEpochMs,
                isAutoSave = snapshot.isAutoSave,
                projectJson = snapshot.projectJson
            )
        )
    }

    override suspend fun getLatestAutoSave(projectId: String): ProjectSnapshot? =
        dao.getLatestAutoSave(projectId)?.toDomain()

    override suspend fun deleteSnapshot(snapshotId: String) {
        dao.deleteSnapshot(snapshotId)
    }

    override fun observeTemplates(): Flow<List<VakProjectTemplate>> =
        dao.observeTemplates().map { list ->
            list.map { entity ->
                VakProjectTemplate(
                    id = entity.id,
                    name = entity.name,
                    description = entity.description,
                    createdAtEpochMs = entity.createdAtEpochMs,
                    aspectRatio = runCatching { AspectRatio.valueOf(entity.aspectRatioName) }
                        .getOrDefault(AspectRatio.RATIO_9_16),
                    clipSlots = entity.clipSlots,
                    serializedProjectJson = entity.serializedProjectJson
                )
            }
        }

    override suspend fun saveTemplate(template: VakProjectTemplate) {
        dao.upsertTemplate(
            ProjectTemplateEntity(
                id = template.id,
                name = template.name,
                description = template.description,
                createdAtEpochMs = template.createdAtEpochMs,
                aspectRatioName = template.aspectRatio.name,
                clipSlots = template.clipSlots,
                serializedProjectJson = template.serializedProjectJson
            )
        )
    }

    override suspend fun deleteTemplate(templateId: String) {
        dao.deleteTemplate(templateId)
    }

    private fun ProjectSnapshotEntity.toDomain(): ProjectSnapshot =
        ProjectSnapshot(
            id = id,
            projectId = projectId,
            label = label,
            createdAtEpochMs = createdAtEpochMs,
            isAutoSave = isAutoSave,
            projectJson = projectJson
        )
}

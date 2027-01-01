package com.vakedit.core.database.repository

import com.vakedit.core.database.dao.ProjectDao
import com.vakedit.core.database.mapper.ProjectMapper
import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.domain.engine.ApplyEngineTimelineUseCase
import com.vakedit.core.domain.engine.EngineApplyMode
import com.vakedit.core.domain.model.ProjectSyncMetadata
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.random.Random

/**
 * Room KMP implementation of [ProjectRepository] storing offline [VideoProject] snapshots
 * along with cloud-sync metadata (`remoteId`, `remoteVersion`, `isDirty`).
 */
class ProjectRepositoryImpl(
    private val projectDao: ProjectDao,
    private val mapper: ProjectMapper = ProjectMapper(),
    private val firstLaunchSeeder: FirstLaunchSeeder = FirstLaunchSeeder(),
    private val applyEngineTimeline: ApplyEngineTimelineUseCase = ApplyEngineTimelineUseCase(),
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val idGenerator: () -> String = { generateProjectId(nowEpochMs()) }
) : ProjectRepository {

    private val seedMutex = Mutex()

    override fun observeAllProjects(): Flow<List<VideoProject>> =
        projectDao.observeAll().map { entities ->
            entities.mapNotNull(mapper::toDomain)
        }

    override fun observeTrashedProjects(): Flow<List<VideoProject>> =
        projectDao.observeTrashed().map { entities ->
            entities.mapNotNull(mapper::toDomain)
        }

    override suspend fun getProjectById(id: String): VideoProject? =
        projectDao.getById(id)?.let(mapper::toDomain)

    override suspend fun saveProject(project: VideoProject) {
        val existing = projectDao.getById(project.id)
        projectDao.upsert(mapper.toEntity(project = project, existing = existing, isDirty = true))
    }

    override suspend fun duplicateProject(id: String): VideoProject? {
        val original = getProjectById(id) ?: return null
        val now = nowEpochMs()
        val copyTitle = "${original.title} (Copy)"
        val duplicated = original.copy(
            id = idGenerator(),
            title = copyTitle,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        saveProject(duplicated)
        return duplicated
    }

    override suspend fun renameProject(id: String, newTitle: String) {
        val trimmed = newTitle.trim()
        require(trimmed.isNotBlank()) { "Project title must not be blank" }
        val existing = getProjectById(id) ?: return
        val updated = existing.copy(
            title = trimmed,
            updatedAtEpochMs = nowEpochMs()
        )
        saveProject(updated)
    }

    override suspend fun deleteProject(id: String) {
        projectDao.deleteById(id)
    }

    override suspend fun moveToTrash(id: String) {
        val existing = getProjectById(id) ?: return
        if (existing.deletedAtEpochMs != null) return
        saveProject(existing.copy(deletedAtEpochMs = nowEpochMs()))
    }

    override suspend fun moveProjectsToTrash(ids: List<String>) {
        val now = nowEpochMs()
        ids.forEach { id ->
            val existing = getProjectById(id) ?: return@forEach
            if (existing.deletedAtEpochMs == null) {
                saveProject(existing.copy(deletedAtEpochMs = now))
            }
        }
    }

    override suspend fun restoreFromTrash(id: String) {
        val existing = getProjectById(id) ?: return
        if (existing.deletedAtEpochMs == null) return
        saveProject(existing.copy(deletedAtEpochMs = null, updatedAtEpochMs = nowEpochMs()))
    }

    override suspend fun emptyTrash() {
        projectDao.deleteAllTrashed()
    }

    override suspend fun moveProjectToFolder(id: String, folderId: String) {
        val targetFolder = folderId.trim().ifBlank { VideoProject.DEFAULT_FOLDER_ID }
        val existing = getProjectById(id) ?: return
        if (existing.folderId == targetFolder) return
        saveProject(existing.copy(folderId = targetFolder, updatedAtEpochMs = nowEpochMs()))
    }

    override suspend fun moveProjectsToFolder(ids: List<String>, folderId: String) {
        val targetFolder = folderId.trim().ifBlank { VideoProject.DEFAULT_FOLDER_ID }
        val now = nowEpochMs()
        ids.forEach { id ->
            val existing = getProjectById(id) ?: return@forEach
            if (existing.folderId != targetFolder) {
                saveProject(existing.copy(folderId = targetFolder, updatedAtEpochMs = now))
            }
        }
    }

    override suspend fun seedDemoProjectIfEmpty() {
        seedMutex.withLock {
            if (projectDao.count() == 0) {
                saveProject(firstLaunchSeeder.createDemoProject())
            }
        }
    }

    override suspend fun importEngineTimelineJson(
        projectId: String,
        rawJson: String,
        mode: EngineApplyMode
    ): Result<VideoProject> {
        val existing = getProjectById(projectId)
            ?: return Result.failure(IllegalArgumentException("Project '$projectId' not found"))
        return applyEngineTimeline.applyJsonToProject(
            project = existing,
            rawJson = rawJson,
            mode = mode,
            updatedAtEpochMs = nowEpochMs()
        ).onSuccess { updated ->
            saveProject(updated)
        }
    }

    override suspend fun exportProjectTimelineJson(projectId: String): Result<String> {
        val existing = getProjectById(projectId)
            ?: return Result.failure(IllegalArgumentException("Project '$projectId' not found"))
        return Result.success(applyEngineTimeline.exportToResponseJson(existing))
    }

    override suspend fun getSyncMetadata(projectId: String): ProjectSyncMetadata? =
        projectDao.getById(projectId)?.let(mapper::toSyncMetadata)

    override suspend fun getDirtyProjectsWithMetadata(): List<Pair<VideoProject, ProjectSyncMetadata>> =
        projectDao.getDirty().mapNotNull { entity ->
            val domain = mapper.toDomain(entity) ?: return@mapNotNull null
            domain to mapper.toSyncMetadata(entity)
        }

    override suspend fun getAllSyncMetadata(): List<ProjectSyncMetadata> =
        projectDao.getAll().map(mapper::toSyncMetadata)

    override suspend fun markProjectSynced(
        projectId: String,
        remoteId: String,
        remoteVersion: Long,
        syncedAtEpochMs: Long
    ) {
        val existing = projectDao.getById(projectId) ?: return
        projectDao.upsert(
            existing.copy(
                remoteId = remoteId,
                remoteVersion = remoteVersion,
                isDirty = false,
                lastSyncedAtEpochMs = syncedAtEpochMs
            )
        )
    }

    override suspend fun upsertSyncedFromRemote(
        project: VideoProject,
        remoteId: String,
        remoteVersion: Long,
        syncedAtEpochMs: Long
    ) {
        val entity = mapper.toEntity(project = project, existing = null, isDirty = false).copy(
            remoteId = remoteId,
            remoteVersion = remoteVersion,
            isDirty = false,
            lastSyncedAtEpochMs = syncedAtEpochMs
        )
        projectDao.upsert(entity)
    }

    private companion object {
        fun generateProjectId(timestampMs: Long): String {
            val suffix = Random.nextInt(1000, 9999)
            return "proj_${timestampMs}_$suffix"
        }
    }
}

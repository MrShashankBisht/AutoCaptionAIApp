package com.weshot.core.database.repository

import com.weshot.core.database.dao.ProjectDao
import com.weshot.core.database.mapper.ProjectMapper
import com.weshot.core.database.seed.FirstLaunchSeeder
import com.weshot.core.domain.engine.ApplyEngineTimelineUseCase
import com.weshot.core.domain.engine.EngineApplyMode
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.random.Random

/**
 * Room KMP implementation of [ProjectRepository] storing offline [VideoProject] snapshots.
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

    override suspend fun getProjectById(id: String): VideoProject? =
        projectDao.getById(id)?.let(mapper::toDomain)

    override suspend fun saveProject(project: VideoProject) {
        projectDao.upsert(mapper.toEntity(project))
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

    private companion object {
        fun generateProjectId(timestampMs: Long): String {
            val suffix = Random.nextInt(1000, 9999)
            return "proj_${timestampMs}_$suffix"
        }
    }
}

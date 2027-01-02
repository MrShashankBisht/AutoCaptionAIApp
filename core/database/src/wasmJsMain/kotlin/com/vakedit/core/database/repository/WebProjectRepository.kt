package com.vakedit.core.database.repository

import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.database.web.ProjectRecordStore
import com.vakedit.core.domain.engine.ApplyEngineTimelineUseCase
import com.vakedit.core.domain.engine.EngineApplyMode
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Offline Web (`wasmJsMain`) implementation of [ProjectRepository] storing serialized
 * [VideoProject] snapshots in browser IndexedDB via [ProjectRecordStore].
 */
class WebProjectRepository(
    private val store: ProjectRecordStore,
    private val firstLaunchSeeder: FirstLaunchSeeder = FirstLaunchSeeder(),
    private val applyEngineTimeline: ApplyEngineTimelineUseCase = ApplyEngineTimelineUseCase(),
    private val json: Json = defaultJson,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val idGenerator: () -> String = { generateProjectId(nowEpochMs()) }
) : ProjectRepository {

    private val mutex = Mutex()
    private val projectsFlow = MutableStateFlow<List<VideoProject>>(emptyList())
    private var hasHydrated = false

    override fun observeAllProjects(): Flow<List<VideoProject>> =
        projectsFlow.onStart {
            ensureHydrated()
        }.map { list -> list.filter { it.deletedAtEpochMs == null } }

    override fun observeTrashedProjects(): Flow<List<VideoProject>> =
        projectsFlow.onStart {
            ensureHydrated()
        }.map { list ->
            list.filter { it.deletedAtEpochMs != null }
                .sortedByDescending { it.deletedAtEpochMs ?: 0L }
        }

    override suspend fun getProjectById(id: String): VideoProject? = mutex.withLock {
        val raw = store.getProjectJson(id) ?: return@withLock null
        decodeProject(raw)
    }

    override suspend fun saveProject(project: VideoProject) {
        mutex.withLock {
            store.putProject(
                id = project.id,
                updatedAtEpochMs = project.updatedAtEpochMs.toDouble(),
                projectJson = json.encodeToString(project)
            )
            refreshSnapshotLocked()
        }
    }

    override suspend fun duplicateProject(id: String): VideoProject? {
        val original = getProjectById(id) ?: return null
        val now = nowEpochMs()
        val duplicated = original.copy(
            id = idGenerator(),
            title = "${original.title} (Copy)",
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
        saveProject(
            existing.copy(
                title = trimmed,
                updatedAtEpochMs = nowEpochMs()
            )
        )
    }

    override suspend fun deleteProject(id: String) {
        mutex.withLock {
            store.deleteProject(id)
            refreshSnapshotLocked()
        }
    }

    override suspend fun moveToTrash(id: String) {
        val existing = getProjectById(id) ?: return
        if (existing.deletedAtEpochMs == null) {
            saveProject(existing.copy(deletedAtEpochMs = nowEpochMs()))
        }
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
        if (existing.deletedAtEpochMs != null) {
            saveProject(existing.copy(deletedAtEpochMs = null, updatedAtEpochMs = nowEpochMs()))
        }
    }

    override suspend fun emptyTrash() {
        val trashed = mutex.withLock {
            store.getAllProjectJsons().mapNotNull(::decodeProject).filter { it.deletedAtEpochMs != null }
        }
        trashed.forEach { deleteProject(it.id) }
    }

    override suspend fun moveProjectToFolder(id: String, folderId: String) {
        val target = folderId.trim().ifBlank { VideoProject.DEFAULT_FOLDER_ID }
        val existing = getProjectById(id) ?: return
        if (existing.folderId != target) {
            saveProject(existing.copy(folderId = target, updatedAtEpochMs = nowEpochMs()))
        }
    }

    override suspend fun moveProjectsToFolder(ids: List<String>, folderId: String) {
        val target = folderId.trim().ifBlank { VideoProject.DEFAULT_FOLDER_ID }
        val now = nowEpochMs()
        ids.forEach { id ->
            val existing = getProjectById(id) ?: return@forEach
            if (existing.folderId != target) {
                saveProject(existing.copy(folderId = target, updatedAtEpochMs = now))
            }
        }
    }

    override suspend fun seedDemoProjectIfEmpty() {
        mutex.withLock {
            if (store.count() == 0) {
                val demo = firstLaunchSeeder.createDemoProject()
                store.putProject(
                    id = demo.id,
                    updatedAtEpochMs = demo.updatedAtEpochMs.toDouble(),
                    projectJson = json.encodeToString(demo)
                )
            }
            refreshSnapshotLocked()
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

    private suspend fun ensureHydrated() {
        mutex.withLock {
            if (!hasHydrated) {
                hasHydrated = true
                refreshSnapshotLocked()
            }
        }
    }

    private suspend fun refreshSnapshotLocked() {
        val decoded = store.getAllProjectJsons()
            .mapNotNull(::decodeProject)
            .sortedByDescending { it.updatedAtEpochMs }
        projectsFlow.value = decoded
    }

    private fun decodeProject(raw: String): VideoProject? =
        runCatching { json.decodeFromString<VideoProject>(raw) }.getOrNull()

    companion object {
        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        private fun generateProjectId(timestampMs: Long): String {
            val suffix = Random.nextInt(1000, 9999)
            return "proj_${timestampMs}_$suffix"
        }
    }
}

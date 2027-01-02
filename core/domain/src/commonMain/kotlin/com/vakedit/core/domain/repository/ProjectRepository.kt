package com.vakedit.core.domain.repository

import com.vakedit.core.domain.engine.EngineApplyMode
import com.vakedit.core.domain.model.ProjectSyncMetadata
import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface ProjectRepository {
    fun observeAllProjects(): Flow<List<VideoProject>>
    fun observeTrashedProjects(): Flow<List<VideoProject>> = flowOf(emptyList())
    suspend fun getProjectById(id: String): VideoProject?
    suspend fun saveProject(project: VideoProject)
    suspend fun duplicateProject(id: String): VideoProject?
    suspend fun renameProject(id: String, newTitle: String)
    suspend fun deleteProject(id: String)
    suspend fun moveToTrash(id: String) = deleteProject(id)
    suspend fun moveProjectsToTrash(ids: List<String>) {
        ids.forEach { moveToTrash(it) }
    }
    suspend fun restoreFromTrash(id: String) = Unit
    suspend fun emptyTrash() = Unit
    suspend fun moveProjectToFolder(id: String, folderId: String) = Unit
    suspend fun moveProjectsToFolder(ids: List<String>, folderId: String) {
        ids.forEach { moveProjectToFolder(it, folderId) }
    }
    suspend fun seedDemoProjectIfEmpty()

    /**
     * Parses a server/AI engine timeline JSON payload, applies it to the project (or creates
     * updates on the timeline), and persists it directly to the local database.
     */
    suspend fun importEngineTimelineJson(
        projectId: String,
        rawJson: String,
        mode: EngineApplyMode = EngineApplyMode.MERGE
    ): Result<VideoProject> = Result.failure(UnsupportedOperationException("Not implemented"))

    /** Serializes the project's timeline into engine-compatible JSON. */
    suspend fun exportProjectTimelineJson(projectId: String): Result<String> =
        Result.failure(UnsupportedOperationException("Not implemented"))

    suspend fun getSyncMetadata(projectId: String): ProjectSyncMetadata? = null

    suspend fun getDirtyProjectsWithMetadata(): List<Pair<VideoProject, ProjectSyncMetadata>> = emptyList()

    suspend fun getAllSyncMetadata(): List<ProjectSyncMetadata> = emptyList()

    suspend fun markProjectSynced(
        projectId: String,
        remoteId: String,
        remoteVersion: Long,
        syncedAtEpochMs: Long
    ) = Unit

    suspend fun upsertSyncedFromRemote(
        project: VideoProject,
        remoteId: String,
        remoteVersion: Long,
        syncedAtEpochMs: Long
    ) {
        saveProject(project)
    }
}

package com.weshot.core.domain.repository

import com.weshot.core.domain.engine.EngineApplyMode
import com.weshot.core.domain.model.VideoProject
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {
    fun observeAllProjects(): Flow<List<VideoProject>>
    suspend fun getProjectById(id: String): VideoProject?
    suspend fun saveProject(project: VideoProject)
    suspend fun duplicateProject(id: String): VideoProject?
    suspend fun renameProject(id: String, newTitle: String)
    suspend fun deleteProject(id: String)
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
}

package com.weshot.core.domain.repository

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
}

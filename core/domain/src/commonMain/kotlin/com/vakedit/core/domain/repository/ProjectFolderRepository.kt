package com.vakedit.core.domain.repository

import com.vakedit.core.domain.model.ProjectFolder
import kotlinx.coroutines.flow.Flow

interface ProjectFolderRepository {
    fun observeFolders(): Flow<List<ProjectFolder>>
    suspend fun ensureSystemFolders()
    suspend fun createFolder(name: String, colorHex: Long = 0xFF7A78FFL): Result<ProjectFolder>
    suspend fun renameFolder(folderId: String, newName: String): Result<Unit>
    suspend fun deleteFolder(folderId: String): Result<Unit>
}

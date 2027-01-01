package com.vakedit.core.database.repository

import com.vakedit.core.database.preferences.PreferenceKeyValueStorage
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.repository.ProjectFolderRepository
import com.vakedit.core.domain.repository.ProjectRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

class WebProjectFolderRepository(
    private val storage: PreferenceKeyValueStorage,
    private val projectRepository: ProjectRepository,
    private val json: Json = defaultJson,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : ProjectFolderRepository {

    private val mutex = Mutex()
    private val foldersFlow = MutableStateFlow<List<ProjectFolder>>(loadFolders())

    override fun observeFolders(): Flow<List<ProjectFolder>> =
        foldersFlow.onStart { ensureSystemFolders() }

    override suspend fun ensureSystemFolders() {
        mutex.withLock {
            val current = loadFolders().toMutableList()
            var changed = false
            val now = nowEpochMs()
            if (current.none { it.id == ProjectFolder.DEFAULT_ID }) {
                current.add(
                    0,
                    ProjectFolder(
                        id = ProjectFolder.DEFAULT_ID,
                        name = "Default",
                        createdAtEpochMs = now,
                        isSystem = true,
                        colorHex = 0xFF7A78FFL
                    )
                )
                changed = true
            }
            if (current.none { it.id == ProjectFolder.IMPORTED_ID }) {
                current.add(
                    ProjectFolder(
                        id = ProjectFolder.IMPORTED_ID,
                        name = "Imported",
                        createdAtEpochMs = now + 1L,
                        isSystem = true,
                        colorHex = 0xFF5EB5F7L
                    )
                )
                changed = true
            }
            if (changed) saveFoldersLocked(current)
        }
    }

    override suspend fun createFolder(name: String, colorHex: Long): Result<ProjectFolder> {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Folder name cannot be blank"))
        ensureSystemFolders()
        return mutex.withLock {
            val current = loadFolders().toMutableList()
            if (current.any { it.name.equals(trimmed, ignoreCase = true) }) {
                return@withLock Result.failure(IllegalArgumentException("Folder '$trimmed' already exists"))
            }
            val folder = ProjectFolder(
                id = "fld_${nowEpochMs()}_${Random.nextInt(100, 999)}",
                name = trimmed,
                createdAtEpochMs = nowEpochMs(),
                isSystem = false,
                colorHex = colorHex
            )
            current.add(folder)
            saveFoldersLocked(current)
            Result.success(folder)
        }
    }

    override suspend fun renameFolder(folderId: String, newName: String): Result<Unit> {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Folder name cannot be blank"))
        return mutex.withLock {
            val current = loadFolders().toMutableList()
            val idx = current.indexOfFirst { it.id == folderId }
            if (idx < 0) return@withLock Result.failure(IllegalArgumentException("Folder not found"))
            if (current[idx].isSystem) {
                return@withLock Result.failure(IllegalArgumentException("System folders cannot be renamed"))
            }
            if (current.any { it.id != folderId && it.name.equals(trimmed, ignoreCase = true) }) {
                return@withLock Result.failure(IllegalArgumentException("Folder '$trimmed' already exists"))
            }
            current[idx] = current[idx].copy(name = trimmed)
            saveFoldersLocked(current)
            Result.success(Unit)
        }
    }

    override suspend fun deleteFolder(folderId: String): Result<Unit> {
        val existing = mutex.withLock { loadFolders().firstOrNull { it.id == folderId } }
            ?: return Result.failure(IllegalArgumentException("Folder not found"))
        if (existing.isSystem) {
            return Result.failure(IllegalArgumentException("System folders cannot be deleted"))
        }
        val activeIds = projectRepository.observeAllProjects().first()
            .filter { it.folderId == folderId }
            .map { it.id }
        val trashedIds = projectRepository.observeTrashedProjects().first()
            .filter { it.folderId == folderId }
            .map { it.id }
        projectRepository.moveProjectsToFolder(activeIds + trashedIds, VideoProject.DEFAULT_FOLDER_ID)
        mutex.withLock {
            val updated = loadFolders().filterNot { it.id == folderId }
            saveFoldersLocked(updated)
        }
        return Result.success(Unit)
    }

    private fun loadFolders(): List<ProjectFolder> {
        val raw = storage.read(STORAGE_KEY) ?: return emptyList()
        return runCatching { json.decodeFromString<List<ProjectFolder>>(raw) }.getOrDefault(emptyList())
    }

    private fun saveFoldersLocked(folders: List<ProjectFolder>) {
        val sorted = folders.sortedWith(compareByDescending<ProjectFolder> { it.isSystem }.thenBy { it.createdAtEpochMs })
        storage.write(STORAGE_KEY, json.encodeToString(sorted))
        foldersFlow.value = sorted
    }

    companion object {
        private const val STORAGE_KEY = "vakedit_project_folders_v1"
        private val defaultJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

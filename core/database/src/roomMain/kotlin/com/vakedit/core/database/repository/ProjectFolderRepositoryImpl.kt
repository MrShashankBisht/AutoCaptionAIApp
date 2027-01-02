package com.vakedit.core.database.repository

import com.vakedit.core.database.dao.ProjectDao
import com.vakedit.core.database.dao.ProjectFolderDao
import com.vakedit.core.database.entity.ProjectFolderEntity
import com.vakedit.core.database.mapper.ProjectMapper
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.repository.ProjectFolderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.random.Random

class ProjectFolderRepositoryImpl(
    private val folderDao: ProjectFolderDao,
    private val projectDao: ProjectDao,
    private val mapper: ProjectMapper = ProjectMapper(),
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : ProjectFolderRepository {

    private val seedMutex = Mutex()

    override fun observeFolders(): Flow<List<ProjectFolder>> =
        folderDao.observeAll().map { entities ->
            entities.map { entity ->
                ProjectFolder(
                    id = entity.id,
                    name = entity.name,
                    createdAtEpochMs = entity.createdAtEpochMs,
                    isSystem = entity.isSystem,
                    colorHex = entity.colorHex
                )
            }
        }

    override suspend fun ensureSystemFolders() {
        seedMutex.withLock {
            val now = nowEpochMs()
            if (folderDao.getById(ProjectFolder.DEFAULT_ID) == null) {
                folderDao.upsert(
                    ProjectFolderEntity(
                        id = ProjectFolder.DEFAULT_ID,
                        name = "Default",
                        createdAtEpochMs = now,
                        isSystem = true,
                        colorHex = 0xFF7A78FFL
                    )
                )
            }
            if (folderDao.getById(ProjectFolder.IMPORTED_ID) == null) {
                folderDao.upsert(
                    ProjectFolderEntity(
                        id = ProjectFolder.IMPORTED_ID,
                        name = "Imported",
                        createdAtEpochMs = now + 1L,
                        isSystem = true,
                        colorHex = 0xFF5EB5F7L
                    )
                )
            }
        }
    }

    override suspend fun createFolder(name: String, colorHex: Long): Result<ProjectFolder> {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Folder name cannot be blank"))
        ensureSystemFolders()
        val duplicate = folderDao.getAll().any { it.name.equals(trimmed, ignoreCase = true) }
        if (duplicate) return Result.failure(IllegalArgumentException("Folder '$trimmed' already exists"))

        val now = nowEpochMs()
        val entity = ProjectFolderEntity(
            id = "fld_${now}_${Random.nextInt(100, 999)}",
            name = trimmed,
            createdAtEpochMs = now,
            isSystem = false,
            colorHex = colorHex
        )
        folderDao.upsert(entity)
        return Result.success(
            ProjectFolder(
                id = entity.id,
                name = entity.name,
                createdAtEpochMs = entity.createdAtEpochMs,
                isSystem = false,
                colorHex = entity.colorHex
            )
        )
    }

    override suspend fun renameFolder(folderId: String, newName: String): Result<Unit> {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return Result.failure(IllegalArgumentException("Folder name cannot be blank"))
        val existing = folderDao.getById(folderId)
            ?: return Result.failure(IllegalArgumentException("Folder not found"))
        if (existing.isSystem) {
            return Result.failure(IllegalArgumentException("System folders cannot be renamed"))
        }
        val duplicate = folderDao.getAll().any { it.id != folderId && it.name.equals(trimmed, ignoreCase = true) }
        if (duplicate) return Result.failure(IllegalArgumentException("Folder '$trimmed' already exists"))
        folderDao.upsert(existing.copy(name = trimmed))
        return Result.success(Unit)
    }

    override suspend fun deleteFolder(folderId: String): Result<Unit> {
        val existing = folderDao.getById(folderId)
            ?: return Result.failure(IllegalArgumentException("Folder not found"))
        if (existing.isSystem) {
            return Result.failure(IllegalArgumentException("System folders cannot be deleted"))
        }
        val affectedProjects = projectDao.getByFolderId(folderId)
        val now = nowEpochMs()
        affectedProjects.forEach { projEntity ->
            val domain = mapper.toDomain(projEntity)?.copy(
                folderId = VideoProject.DEFAULT_FOLDER_ID,
                updatedAtEpochMs = now
            )
            if (domain != null) {
                projectDao.upsert(mapper.toEntity(domain, existing = projEntity, isDirty = true))
            } else {
                projectDao.upsert(projEntity.copy(folderId = VideoProject.DEFAULT_FOLDER_ID))
            }
        }
        folderDao.deleteById(folderId)
        return Result.success(Unit)
    }
}

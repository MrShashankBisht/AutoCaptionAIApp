package com.vakedit.server.service

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.ObjectMapper
import com.vakedit.server.domain.ProjectAssetEntity
import com.vakedit.server.domain.ProjectEntity
import com.vakedit.server.dto.CreateProjectRequest
import com.vakedit.server.dto.PagedProjectsResponse
import com.vakedit.server.dto.ProjectAssetRequest
import com.vakedit.server.dto.ProjectResponse
import com.vakedit.server.dto.UpdateProjectRequest
import com.vakedit.server.exception.ForbiddenAccessException
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.OptimisticConflictException
import com.vakedit.server.exception.ResourceNotFoundException
import com.vakedit.server.repository.ProjectAssetRepository
import com.vakedit.server.repository.ProjectRepository
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class ProjectService(
    private val projectRepository: ProjectRepository,
    private val projectAssetRepository: ProjectAssetRepository,
    private val objectMapper: ObjectMapper = ObjectMapper()
) {

    @Transactional(readOnly = true)
    fun listProjects(
        userId: UUID,
        page: Int,
        size: Int,
        updatedAfter: Instant?
    ): PagedProjectsResponse {
        val safePage = page.coerceAtLeast(0)
        val safeSize = size.coerceIn(1, 100)
        val pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "updatedAt"))

        val result = if (updatedAfter != null) {
            projectRepository.findAllByUserIdAndDeletedAtIsNullAndUpdatedAtAfter(userId, updatedAfter, pageable)
        } else {
            projectRepository.findAllByUserIdAndDeletedAtIsNull(userId, pageable)
        }

        val items = result.content.map { project ->
            val assets = projectAssetRepository.findAllByProjectId(project.id)
            ProjectResponse.from(project, assets)
        }
        return PagedProjectsResponse(
            items = items,
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages
        )
    }

    @Transactional(readOnly = true)
    fun getProject(userId: UUID, projectId: UUID): ProjectResponse {
        val project = loadOwnedProject(userId, projectId)
        val assets = projectAssetRepository.findAllByProjectId(project.id)
        return ProjectResponse.from(project, assets)
    }

    @Transactional
    fun createProject(userId: UUID, request: CreateProjectRequest): ProjectResponse {
        validateProjectJson(request.projectJson)
        val now = Instant.now()
        val project = projectRepository.save(
            ProjectEntity(
                userId = userId,
                title = request.title.trim(),
                projectJson = request.projectJson,
                version = 0L,
                clientUpdatedAt = request.clientUpdatedAt,
                createdAt = now,
                updatedAt = now
            )
        )
        val savedAssets = saveAssets(project.id, request.assets, now)
        return ProjectResponse.from(project, savedAssets)
    }

    @Transactional
    fun updateProject(userId: UUID, projectId: UUID, request: UpdateProjectRequest): ProjectResponse {
        validateProjectJson(request.projectJson)
        val existing = loadOwnedProject(userId, projectId)
        if (existing.version != request.expectedVersion) {
            throw OptimisticConflictException(
                "Project '$projectId' version conflict: expected ${request.expectedVersion}, actual ${existing.version}"
            )
        }

        val now = Instant.now()
        existing.title = request.title.trim()
        existing.projectJson = request.projectJson
        existing.version = existing.version + 1L
        existing.clientUpdatedAt = request.clientUpdatedAt
        existing.updatedAt = now

        val saved = projectRepository.save(existing)
        projectAssetRepository.deleteAllByProjectId(saved.id)
        val savedAssets = saveAssets(saved.id, request.assets, now)
        return ProjectResponse.from(saved, savedAssets)
    }

    @Transactional
    fun softDeleteProject(userId: UUID, projectId: UUID) {
        val existing = loadOwnedProject(userId, projectId)
        val now = Instant.now()
        existing.deletedAt = now
        existing.updatedAt = now
        projectRepository.save(existing)
    }

    private fun validateProjectJson(rawJson: String) {
        val parsed = try {
            objectMapper.readTree(rawJson)
        } catch (_: JsonProcessingException) {
            throw InvalidRequestException("projectJson must be valid JSON")
        }
        if (parsed == null || !parsed.isObject) {
            throw InvalidRequestException("projectJson must be a JSON object")
        }
    }

    private fun loadOwnedProject(userId: UUID, projectId: UUID): ProjectEntity {
        val project = projectRepository.findByIdAndDeletedAtIsNull(projectId)
            ?: throw ResourceNotFoundException("Project '$projectId' not found")
        if (project.userId != userId) {
            throw ForbiddenAccessException("You do not have permission to access project '$projectId'")
        }
        return project
    }

    private fun saveAssets(
        projectId: UUID,
        requests: List<ProjectAssetRequest>,
        now: Instant
    ): List<ProjectAssetEntity> {
        if (requests.isEmpty()) return emptyList()
        val entities = requests.map { req ->
            ProjectAssetEntity(
                projectId = projectId,
                assetType = req.assetType,
                localStoragePath = req.localStoragePath.trim(),
                storageProvider = "LOCAL",
                s3Bucket = null,
                s3ObjectKey = null,
                s3Region = null,
                createdAt = now
            )
        }
        return projectAssetRepository.saveAll(entities)
    }
}

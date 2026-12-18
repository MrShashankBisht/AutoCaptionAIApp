package com.vakedit.server.dto

import com.vakedit.server.domain.AssetType
import com.vakedit.server.domain.ProjectAssetEntity
import com.vakedit.server.domain.ProjectEntity
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class ProjectAssetRequest(
    val assetType: AssetType,
    @field:NotBlank(message = "localStoragePath must not be blank")
    val localStoragePath: String,
    val s3Bucket: String? = null,
    val s3ObjectKey: String? = null,
    val s3Region: String? = null
)

data class ProjectAssetResponse(
    val id: UUID,
    val assetType: AssetType,
    val localStoragePath: String,
    val storageProvider: String,
    val s3Bucket: String?,
    val s3ObjectKey: String?,
    val s3Region: String?,
    val createdAt: Instant
) {
    companion object {
        fun from(entity: ProjectAssetEntity): ProjectAssetResponse = ProjectAssetResponse(
            id = entity.id,
            assetType = entity.assetType,
            localStoragePath = entity.localStoragePath,
            storageProvider = entity.storageProvider,
            s3Bucket = entity.s3Bucket,
            s3ObjectKey = entity.s3ObjectKey,
            s3Region = entity.s3Region,
            createdAt = entity.createdAt
        )
    }
}

data class CreateProjectRequest(
    @field:NotBlank(message = "title must not be blank")
    @field:Size(max = 255, message = "title must be at most 255 characters")
    val title: String,
    @field:NotBlank(message = "projectJson must not be blank")
    val projectJson: String,
    val clientUpdatedAt: Instant? = null,
    @field:Valid
    val assets: List<ProjectAssetRequest> = emptyList()
)

data class UpdateProjectRequest(
    @field:NotBlank(message = "title must not be blank")
    @field:Size(max = 255, message = "title must be at most 255 characters")
    val title: String,
    @field:NotBlank(message = "projectJson must not be blank")
    val projectJson: String,
    val expectedVersion: Long,
    val clientUpdatedAt: Instant? = null,
    @field:Valid
    val assets: List<ProjectAssetRequest> = emptyList()
)

data class ProjectResponse(
    val id: UUID,
    val userId: UUID,
    val title: String,
    val projectJson: String,
    val version: Long,
    val clientUpdatedAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val assets: List<ProjectAssetResponse>
) {
    companion object {
        fun from(entity: ProjectEntity, assets: List<ProjectAssetEntity>): ProjectResponse = ProjectResponse(
            id = entity.id,
            userId = entity.userId,
            title = entity.title,
            projectJson = entity.projectJson,
            version = entity.version,
            clientUpdatedAt = entity.clientUpdatedAt,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            assets = assets.map(ProjectAssetResponse::from)
        )
    }
}

data class PagedProjectsResponse(
    val items: List<ProjectResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
)

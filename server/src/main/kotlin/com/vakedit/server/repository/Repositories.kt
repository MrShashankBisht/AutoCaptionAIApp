package com.vakedit.server.repository

import com.vakedit.server.domain.AuthProvider
import com.vakedit.server.domain.ProjectAssetEntity
import com.vakedit.server.domain.ProjectEntity
import com.vakedit.server.domain.RefreshTokenEntity
import com.vakedit.server.domain.TranscriptionJobEntity
import com.vakedit.server.domain.UserAuthProviderEntity
import com.vakedit.server.domain.UserEntity
import com.vakedit.server.domain.UserTextStyleEntity
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

interface UserRepository : JpaRepository<UserEntity, UUID> {
    fun findByEmailIgnoreCase(email: String): UserEntity?
}

interface UserAuthProviderRepository : JpaRepository<UserAuthProviderEntity, UUID> {
    fun findByProviderAndProviderUserId(provider: AuthProvider, providerUserId: String): UserAuthProviderEntity?
    fun findAllByUserId(userId: UUID): List<UserAuthProviderEntity>
}

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {
    fun findByTokenHash(tokenHash: String): RefreshTokenEntity?
    fun deleteAllByUserId(userId: UUID)
}

interface ProjectRepository : JpaRepository<ProjectEntity, UUID> {
    fun findByIdAndDeletedAtIsNull(id: UUID): ProjectEntity?

    fun findAllByUserIdAndDeletedAtIsNull(userId: UUID, pageable: Pageable): Page<ProjectEntity>

    fun findAllByUserIdAndDeletedAtIsNullAndUpdatedAtAfter(
        userId: UUID,
        updatedAfter: Instant,
        pageable: Pageable
    ): Page<ProjectEntity>
}

interface ProjectAssetRepository : JpaRepository<ProjectAssetEntity, UUID> {
    fun findAllByProjectId(projectId: UUID): List<ProjectAssetEntity>
    fun deleteAllByProjectId(projectId: UUID)
}

interface UserTextStyleRepository : JpaRepository<UserTextStyleEntity, UUID> {
    fun findByIdAndDeletedAtIsNull(id: UUID): UserTextStyleEntity?
    fun findAllByUserIdAndDeletedAtIsNullOrderByUpdatedAtDesc(userId: UUID): List<UserTextStyleEntity>
    fun findAllByUserIdAndDeletedAtIsNullAndUpdatedAtAfterOrderByUpdatedAtDesc(
        userId: UUID,
        updatedAfter: Instant
    ): List<UserTextStyleEntity>
}

interface TranscriptionJobRepository : JpaRepository<TranscriptionJobEntity, UUID> {
    fun findAllByUserIdOrderByCreatedAtDesc(userId: UUID, pageable: Pageable): Page<TranscriptionJobEntity>
}

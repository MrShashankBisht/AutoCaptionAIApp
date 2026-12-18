package com.vakedit.server.dto

import com.vakedit.server.domain.UserEntity
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class UserProfileResponse(
    val id: UUID,
    val email: String,
    val displayName: String,
    val avatarUrl: String?,
    val bio: String?,
    val linkedProviders: List<String>,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    companion object {
        fun from(user: UserEntity, linkedProviders: List<String>): UserProfileResponse =
            UserProfileResponse(
                id = user.id,
                email = user.email,
                displayName = user.displayName,
                avatarUrl = user.avatarUrl,
                bio = user.bio,
                linkedProviders = linkedProviders,
                createdAt = user.createdAt,
                updatedAt = user.updatedAt
            )
    }
}

data class UpdateUserProfileRequest(
    @field:Size(min = 1, max = 120, message = "displayName must be 1..120 characters")
    val displayName: String? = null,
    @field:Size(max = 2048, message = "avatarUrl must be at most 2048 characters")
    val avatarUrl: String? = null,
    @field:Size(max = 500, message = "bio must be at most 500 characters")
    val bio: String? = null
)

package com.vakedit.server.service

import com.vakedit.server.dto.UpdateUserProfileRequest
import com.vakedit.server.dto.UserProfileResponse
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.ResourceNotFoundException
import com.vakedit.server.repository.UserAuthProviderRepository
import com.vakedit.server.repository.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class UserProfileService(
    private val userRepository: UserRepository,
    private val authProviderRepository: UserAuthProviderRepository
) {

    @Transactional(readOnly = true)
    fun getProfile(userId: UUID): UserProfileResponse {
        val user = userRepository.findById(userId)
            .orElseThrow { ResourceNotFoundException("User '$userId' not found") }
        val providers = authProviderRepository.findAllByUserId(userId).map { it.provider.name }
        return UserProfileResponse.from(user, providers)
    }

    @Transactional
    fun updateProfile(userId: UUID, request: UpdateUserProfileRequest): UserProfileResponse {
        val user = userRepository.findById(userId)
            .orElseThrow { ResourceNotFoundException("User '$userId' not found") }

        request.displayName?.let { raw ->
            val trimmed = raw.trim()
            if (trimmed.isBlank()) {
                throw InvalidRequestException("displayName must not be blank")
            }
            user.displayName = trimmed
        }
        if (request.avatarUrl != null) {
            user.avatarUrl = request.avatarUrl.trim().ifBlank { null }
        }
        if (request.bio != null) {
            user.bio = request.bio.trim().ifBlank { null }
        }
        user.updatedAt = Instant.now()

        val saved = userRepository.save(user)
        val providers = authProviderRepository.findAllByUserId(userId).map { it.provider.name }
        return UserProfileResponse.from(saved, providers)
    }

    @Transactional
    fun deleteAccount(userId: UUID) {
        val user = userRepository.findById(userId)
            .orElseThrow { ResourceNotFoundException("User '$userId' not found") }
        userRepository.delete(user)
    }
}

package com.weshot.server.service

import com.weshot.server.domain.AuthProvider
import com.weshot.server.domain.UserAuthProviderEntity
import com.weshot.server.domain.UserEntity
import com.weshot.server.dto.UpdateUserProfileRequest
import com.weshot.server.exception.InvalidRequestException
import com.weshot.server.exception.ResourceNotFoundException
import com.weshot.server.repository.UserAuthProviderRepository
import com.weshot.server.repository.UserRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.util.Optional
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class UserProfileServiceTest {

    @Mock
    private lateinit var userRepository: UserRepository

    @Mock
    private lateinit var authProviderRepository: UserAuthProviderRepository

    private lateinit var userProfileService: UserProfileService

    @BeforeEach
    fun setUp() {
        userProfileService = UserProfileService(userRepository, authProviderRepository)
    }

    @Test
    fun `getProfile returns user and linked providers`() {
        val user = UserEntity(email = "editor@weshot.app", displayName = "Editor")
        `when`(userRepository.findById(user.id)).thenReturn(Optional.of(user))
        `when`(authProviderRepository.findAllByUserId(user.id)).thenReturn(
            listOf(
                UserAuthProviderEntity(
                    user = user,
                    provider = AuthProvider.GOOGLE,
                    providerUserId = "google-123"
                )
            )
        )

        val profile = userProfileService.getProfile(user.id)
        assertEquals("editor@weshot.app", profile.email)
        assertEquals(listOf("GOOGLE"), profile.linkedProviders)
    }

    @Test
    fun `updateProfile updates fields and rejects blank displayName`() {
        val user = UserEntity(
            email = "editor@weshot.app",
            displayName = "Original",
            avatarUrl = "https://example.com/a.png",
            bio = "Old bio"
        )
        `when`(userRepository.findById(user.id)).thenReturn(Optional.of(user))
        `when`(userRepository.save(anyUser())).thenAnswer { it.arguments[0] }
        `when`(authProviderRepository.findAllByUserId(user.id)).thenReturn(emptyList())

        assertThrows(InvalidRequestException::class.java) {
            userProfileService.updateProfile(user.id, UpdateUserProfileRequest(displayName = "   "))
        }

        val updated = userProfileService.updateProfile(
            user.id,
            UpdateUserProfileRequest(displayName = "  Updated Name ", avatarUrl = "   ", bio = " Filmmaker ")
        )
        assertEquals("Updated Name", updated.displayName)
        assertNull(updated.avatarUrl)
        assertEquals("Filmmaker", updated.bio)
    }

    @Test
    fun `deleteAccount deletes existing user and throws when missing`() {
        val user = UserEntity(email = "delete@weshot.app", displayName = "Delete Me")
        val missingId = UUID.randomUUID()
        `when`(userRepository.findById(user.id)).thenReturn(Optional.of(user))
        `when`(userRepository.findById(missingId)).thenReturn(Optional.empty())

        userProfileService.deleteAccount(user.id)
        verify(userRepository).delete(user)

        assertThrows(ResourceNotFoundException::class.java) {
            userProfileService.deleteAccount(missingId)
        }
    }

    private fun anyUser(): UserEntity {
        Mockito.any(UserEntity::class.java)
        return UserEntity(email = "dummy@weshot.app", displayName = "Dummy")
    }
}

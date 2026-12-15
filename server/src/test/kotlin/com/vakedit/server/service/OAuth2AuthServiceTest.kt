package com.vakedit.server.service

import com.vakedit.server.domain.AuthProvider
import com.vakedit.server.domain.RefreshTokenEntity
import com.vakedit.server.domain.UserAuthProviderEntity
import com.vakedit.server.domain.UserEntity
import com.vakedit.server.dto.OAuthLoginRequest
import com.vakedit.server.dto.RefreshTokenRequest
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.UnauthorizedException
import com.vakedit.server.repository.RefreshTokenRepository
import com.vakedit.server.repository.UserAuthProviderRepository
import com.vakedit.server.repository.UserRepository
import com.vakedit.server.security.JwtProperties
import com.vakedit.server.security.JwtTokenProvider
import com.vakedit.server.security.OAuth2TokenVerifier
import com.vakedit.server.security.VerifiedOAuthUser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.time.Instant
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class OAuth2AuthServiceTest {

    @Mock
    private lateinit var oauth2TokenVerifier: OAuth2TokenVerifier

    @Mock
    private lateinit var userRepository: UserRepository

    @Mock
    private lateinit var authProviderRepository: UserAuthProviderRepository

    @Mock
    private lateinit var refreshTokenRepository: RefreshTokenRepository

    private lateinit var jwtTokenProvider: JwtTokenProvider
    private lateinit var authService: OAuth2AuthService

    @BeforeEach
    fun setUp() {
        jwtTokenProvider = JwtTokenProvider(
            JwtProperties(
                secret = "unit-test-jwt-secret-key-at-least-32-bytes",
                issuer = "vakedit-test",
                accessTokenTtlSeconds = 3600L,
                refreshTokenTtlSeconds = 86400L
            )
        )
        authService = OAuth2AuthService(
            oauth2TokenVerifier = oauth2TokenVerifier,
            userRepository = userRepository,
            authProviderRepository = authProviderRepository,
            refreshTokenRepository = refreshTokenRepository,
            jwtTokenProvider = jwtTokenProvider
        )
    }

    @Test
    fun `authenticate rejects unsupported providers`() {
        assertThrows(InvalidRequestException::class.java) {
            authService.authenticate("github", OAuthLoginRequest(token = "abc"))
        }
    }

    @Test
    fun `authenticate creates user and issues JWT + refresh token for Google`() {
        val verified = VerifiedOAuthUser(
            provider = AuthProvider.GOOGLE,
            providerUserId = "google-sub-1",
            email = "Creator@VakEdit.app",
            displayName = "Creator One",
            avatarUrl = "https://example.com/avatar.png"
        )
        `when`(oauth2TokenVerifier.verify(AuthProvider.GOOGLE, "google-token", false, null))
            .thenReturn(verified)
        `when`(authProviderRepository.findByProviderAndProviderUserId(AuthProvider.GOOGLE, "google-sub-1"))
            .thenReturn(null)
        `when`(userRepository.findByEmailIgnoreCase("Creator@VakEdit.app")).thenReturn(null)
        `when`(userRepository.save(anyUser())).thenAnswer { it.arguments[0] }
        `when`(authProviderRepository.save(anyAuthProvider())).thenAnswer { it.arguments[0] }
        `when`(refreshTokenRepository.save(anyRefreshToken())).thenAnswer { it.arguments[0] }
        `when`(authProviderRepository.findAllByUserId(anyUuid())).thenReturn(
            listOf(
                UserAuthProviderEntity(
                    user = UserEntity(email = "creator@vakedit.app", displayName = "Creator One"),
                    provider = AuthProvider.GOOGLE,
                    providerUserId = "google-sub-1"
                )
            )
        )

        val response = authService.authenticate("google", OAuthLoginRequest(token = "google-token"))

        assertEquals("Bearer", response.tokenType)
        assertEquals("creator@vakedit.app", response.user.email)
        assertEquals(listOf("GOOGLE"), response.user.linkedProviders)
        assertTrue(response.accessToken.isNotBlank())
        assertTrue(response.refreshToken.isNotBlank())
        val decoded = jwtTokenProvider.jwtDecoder.decode(response.accessToken)
        assertEquals(response.user.id.toString(), decoded.subject)
    }

    @Test
    fun `refresh rotates valid token and rejects revoked or expired token`() {
        val user = UserEntity(email = "user@vakedit.app", displayName = "User")
        var storedToken: RefreshTokenEntity? = null

        `when`(refreshTokenRepository.save(anyRefreshToken())).thenAnswer {
            val entity = it.arguments[0] as RefreshTokenEntity
            if (!entity.revoked) {
                storedToken = entity
            }
            entity
        }
        `when`(authProviderRepository.findAllByUserId(user.id)).thenReturn(emptyList())

        `when`(oauth2TokenVerifier.verify(AuthProvider.LINKEDIN, "li-token", false, null))
            .thenReturn(VerifiedOAuthUser(AuthProvider.LINKEDIN, "li-1", "user@vakedit.app", "User"))
        `when`(authProviderRepository.findByProviderAndProviderUserId(AuthProvider.LINKEDIN, "li-1"))
            .thenReturn(
                UserAuthProviderEntity(user = user, provider = AuthProvider.LINKEDIN, providerUserId = "li-1")
            )
        `when`(userRepository.save(anyUser())).thenReturn(user)

        val initial = authService.authenticate("linkedin", OAuthLoginRequest(token = "li-token"))
        val firstEntity = requireNotNull(storedToken)
        `when`(refreshTokenRepository.findByTokenHash(firstEntity.tokenHash)).thenReturn(firstEntity)

        val rotated = authService.refresh(RefreshTokenRequest(initial.refreshToken))
        assertTrue(firstEntity.revoked)
        assertNotEquals(initial.refreshToken, rotated.refreshToken)

        assertThrows(UnauthorizedException::class.java) {
            authService.refresh(RefreshTokenRequest(initial.refreshToken))
        }

        val expiredEntity = RefreshTokenEntity(
            user = user,
            tokenHash = "expired-hash",
            expiresAt = Instant.now().minusSeconds(10),
            revoked = false
        )
        `when`(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(expiredEntity)
        assertThrows(UnauthorizedException::class.java) {
            authService.refresh(RefreshTokenRequest("some-expired-token"))
        }
    }

    @Test
    fun `logout revokes active refresh token`() {
        val user = UserEntity(email = "user@vakedit.app", displayName = "User")
        val entity = RefreshTokenEntity(
            user = user,
            tokenHash = "hash",
            expiresAt = Instant.now().plusSeconds(600),
            revoked = false
        )
        `when`(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(entity)

        authService.logout(RefreshTokenRequest("raw-token"))

        assertTrue(entity.revoked)
        verify(refreshTokenRepository).save(entity)
    }

    private fun anyUser(): UserEntity {
        Mockito.any(UserEntity::class.java)
        return UserEntity(email = "dummy@vakedit.app", displayName = "Dummy")
    }

    private fun anyAuthProvider(): UserAuthProviderEntity {
        Mockito.any(UserAuthProviderEntity::class.java)
        return UserAuthProviderEntity(
            user = UserEntity(email = "dummy@vakedit.app", displayName = "Dummy"),
            provider = AuthProvider.GOOGLE,
            providerUserId = "dummy"
        )
    }

    private fun anyRefreshToken(): RefreshTokenEntity {
        Mockito.any(RefreshTokenEntity::class.java)
        return RefreshTokenEntity(
            user = UserEntity(email = "dummy@vakedit.app", displayName = "Dummy"),
            tokenHash = "dummy",
            expiresAt = Instant.EPOCH
        )
    }

    private fun anyUuid(): UUID {
        Mockito.any(UUID::class.java)
        return UUID.randomUUID()
    }

    private fun anyString(): String {
        Mockito.anyString()
        return ""
    }
}

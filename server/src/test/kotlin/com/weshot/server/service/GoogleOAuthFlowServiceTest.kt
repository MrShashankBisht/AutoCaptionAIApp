package com.weshot.server.service

import com.weshot.server.domain.AuthProvider
import com.weshot.server.domain.UserEntity
import com.weshot.server.dto.AuthTokenResponse
import com.weshot.server.dto.OAuthLoginRequest
import com.weshot.server.dto.UserProfileResponse
import com.weshot.server.exception.InvalidRequestException
import com.weshot.server.exception.UnauthorizedException
import com.weshot.server.security.JwtProperties
import com.weshot.server.security.JwtTokenProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class GoogleOAuthFlowServiceTest {

    @Mock
    private lateinit var oauth2AuthService: OAuth2AuthService

    private lateinit var jwtTokenProvider: JwtTokenProvider

    @BeforeEach
    fun setUp() {
        jwtTokenProvider = JwtTokenProvider(
            JwtProperties(
                secret = "unit-test-jwt-secret-key-at-least-32-bytes",
                issuer = "weshot-test",
                accessTokenTtlSeconds = 3600L,
                refreshTokenTtlSeconds = 86400L
            )
        )
    }

    @Test
    fun `status reports disabled when placeholder client credentials are active`() {
        val service = GoogleOAuthFlowService(
            oauth2AuthService = oauth2AuthService,
            jwtTokenProvider = jwtTokenProvider,
            googleClientId = "placeholder-google-client-id",
            googleClientSecret = "placeholder-google-client-secret"
        )
        val status = service.status()
        assertFalse(status.enabled)
        assertThrows(InvalidRequestException::class.java) {
            service.buildAuthorizationRedirect("weshot://auth/callback", "https://www.shashankbisht.com/weshot/api/v1/auth/google/callback")
        }
    }

    @Test
    fun `start, callback, and single-use ticket exchange work end to end`() {
        val service = GoogleOAuthFlowService(
            oauth2AuthService = oauth2AuthService,
            jwtTokenProvider = jwtTokenProvider,
            googleClientId = "real-google-client-id",
            googleClientSecret = "real-google-client-secret"
        )
        assertTrue(service.status().enabled)

        val serverCallback = "https://www.shashankbisht.com/weshot-dev/api/v1/auth/google/callback"
        val googleUrl = service.buildAuthorizationRedirect(
            clientRedirectUri = "weshot://auth/callback",
            serverCallbackUri = serverCallback
        )
        assertEquals("accounts.google.com", googleUrl.host)
        val stateParam = googleUrl.rawQuery.split('&')
            .first { it.startsWith("state=") }
            .substringAfter("state=")
            .let { URLDecoder.decode(it, StandardCharsets.UTF_8) }

        val user = UserEntity(email = "google@weshot.app", displayName = "Google User")
        val expectedTokens = AuthTokenResponse(
            accessToken = "jwt-access-1",
            refreshToken = "jwt-refresh-1",
            expiresInSeconds = 3600L,
            user = UserProfileResponse.from(user, listOf(AuthProvider.GOOGLE.name))
        )
        `when`(
            oauth2AuthService.authenticate(
                "google",
                OAuthLoginRequest(
                    token = "google-auth-code",
                    isAuthorizationCode = true,
                    redirectUri = serverCallback
                )
            )
        ).thenReturn(expectedTokens)

        val appRedirect = service.handleCallback(code = "google-auth-code", state = stateParam, error = null)
        assertEquals("weshot", appRedirect.scheme)
        assertEquals("auth", appRedirect.host)
        assertEquals("/callback", appRedirect.path)

        val ticket = appRedirect.rawQuery.substringAfter("ticket=")
        assertNotNull(ticket)
        val exchanged = service.exchangeTicket(ticket)
        assertEquals("jwt-access-1", exchanged.accessToken)
        assertEquals(UUID.fromString(user.id.toString()), exchanged.user.id)

        // Single-use ticket cannot be replayed
        assertThrows(UnauthorizedException::class.java) {
            service.exchangeTicket(ticket)
        }
    }

    @Test
    fun `flavor redirect URIs and error cancellation redirect work while invalid redirects are rejected`() {
        val service = GoogleOAuthFlowService(
            oauth2AuthService = oauth2AuthService,
            jwtTokenProvider = jwtTokenProvider,
            googleClientId = "real-google-client-id",
            googleClientSecret = "real-google-client-secret"
        )
        val serverCallback = "https://www.shashankbisht.com/weshot-dev/api/v1/auth/google/callback"
        val devUrl = service.buildAuthorizationRedirect("weshot://auth/callback/development", serverCallback)
        val stateParam = devUrl.rawQuery.split('&')
            .first { it.startsWith("state=") }
            .substringAfter("state=")
            .let { URLDecoder.decode(it, StandardCharsets.UTF_8) }

        val cancelledRedirect = service.handleCallback(code = null, state = stateParam, error = "access_denied")
        assertEquals("weshot", cancelledRedirect.scheme)
        assertEquals("auth", cancelledRedirect.host)
        assertEquals("/callback/development", cancelledRedirect.path)
        assertTrue(cancelledRedirect.rawQuery.contains("error=access_denied"))

        assertThrows(InvalidRequestException::class.java) {
            service.buildAuthorizationRedirect("https://evil.example.com/steal", serverCallback)
        }
    }
}

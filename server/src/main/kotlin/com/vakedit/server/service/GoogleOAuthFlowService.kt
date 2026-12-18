package com.vakedit.server.service

import com.vakedit.server.dto.AuthTokenResponse
import com.vakedit.server.dto.GoogleOAuthStatusResponse
import com.vakedit.server.dto.OAuthLoginRequest
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.UnauthorizedException
import com.vakedit.server.security.JwtTokenProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

@Service
class GoogleOAuthFlowService(
    private val oauth2AuthService: OAuth2AuthService,
    private val jwtTokenProvider: JwtTokenProvider,
    @param:Value("\${spring.security.oauth2.client.registration.google.client-id:}")
    private val googleClientId: String,
    @param:Value("\${spring.security.oauth2.client.registration.google.client-secret:}")
    private val googleClientSecret: String
) {
    private data class PendingTicket(
        val response: AuthTokenResponse,
        val expiresAt: Instant
    )

    private val secureRandom = SecureRandom()
    private val pendingTickets = ConcurrentHashMap<String, PendingTicket>()

    fun status(): GoogleOAuthStatusResponse {
        val enabled = isConfigured()
        return if (enabled) {
            GoogleOAuthStatusResponse(enabled = true, message = "Google Sign-In is ready")
        } else {
            GoogleOAuthStatusResponse(
                enabled = false,
                message = "Google Sign-In is not configured on this server yet (set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET)."
            )
        }
    }

    fun buildAuthorizationRedirect(
        clientRedirectUri: String,
        serverCallbackUri: String
    ): URI {
        if (!isConfigured()) {
            throw InvalidRequestException(
                "Google Sign-In is not configured on this server yet (set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET)."
            )
        }
        val validatedRedirect = validateClientRedirectUri(clientRedirectUri)
        val now = Instant.now()
        val stateClaims = JwtClaimsSet.builder()
            .issuer(jwtTokenProvider.properties.issuer)
            .subject("google-oauth-state")
            .issuedAt(now)
            .expiresAt(now.plusSeconds(STATE_TTL_SECONDS))
            .claim("client_redirect_uri", validatedRedirect)
            .claim("server_callback_uri", serverCallbackUri)
            .build()
        val stateToken = jwtTokenProvider.jwtEncoder.encode(
            JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), stateClaims)
        ).tokenValue

        val url = UriComponentsBuilder
            .fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
            .queryParam("client_id", googleClientId)
            .queryParam("redirect_uri", serverCallbackUri)
            .queryParam("response_type", "code")
            .queryParam("scope", "openid email profile")
            .queryParam("access_type", "offline")
            .queryParam("prompt", "select_account")
            .queryParam("state", stateToken)
            .build()
            .encode(StandardCharsets.UTF_8)
            .toUri()
        return url
    }

    fun handleCallback(
        code: String?,
        state: String,
        error: String?
    ): URI {
        val decodedState = runCatching { jwtTokenProvider.jwtDecoder.decode(state) }
            .getOrElse { throw UnauthorizedException("Invalid or expired Google OAuth2 state") }
        val expiresAt = decodedState.expiresAt
        if (expiresAt != null && expiresAt.isBefore(Instant.now())) {
            throw UnauthorizedException("Google OAuth2 state has expired")
        }
        val clientRedirectUri = decodedState.getClaimAsString("client_redirect_uri")
            ?.let(::validateClientRedirectUri)
            ?: throw UnauthorizedException("Missing client redirect URI in OAuth2 state")
        val serverCallbackUri = decodedState.getClaimAsString("server_callback_uri")
            ?.takeIf { it.isNotBlank() }
            ?: throw UnauthorizedException("Missing callback URI in OAuth2 state")

        if (!error.isNullOrBlank()) {
            return appendQueryParam(clientRedirectUri, "error", error)
        }
        if (code.isNullOrBlank()) {
            return appendQueryParam(clientRedirectUri, "error", "missing_authorization_code")
        }

        return runCatching {
            val authResponse = oauth2AuthService.authenticate(
                providerRaw = "google",
                request = OAuthLoginRequest(
                    token = code,
                    isAuthorizationCode = true,
                    redirectUri = serverCallbackUri
                )
            )
            purgeExpiredTickets()
            val ticket = generateTicket()
            pendingTickets[ticket] = PendingTicket(
                response = authResponse,
                expiresAt = Instant.now().plusSeconds(TICKET_TTL_SECONDS)
            )
            appendQueryParam(clientRedirectUri, "ticket", ticket)
        }.getOrElse { ex ->
            appendQueryParam(clientRedirectUri, "error", ex.message ?: "google_login_failed")
        }
    }

    fun exchangeTicket(ticket: String): AuthTokenResponse {
        purgeExpiredTickets()
        val entry = pendingTickets.remove(ticket.trim())
            ?: throw UnauthorizedException("Invalid or expired Google login ticket")
        if (entry.expiresAt.isBefore(Instant.now())) {
            throw UnauthorizedException("Google login ticket has expired")
        }
        return entry.response
    }

    private fun isConfigured(): Boolean =
        googleClientId.isNotBlank() &&
            !googleClientId.startsWith("placeholder-") &&
            googleClientSecret.isNotBlank() &&
            !googleClientSecret.startsWith("placeholder-")

    private fun validateClientRedirectUri(raw: String): String {
        val trimmed = raw.trim()
        val uri = runCatching { URI.create(trimmed) }.getOrNull()
            ?: throw InvalidRequestException("Invalid redirect_uri")
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val allowed = when {
            scheme == "vakedit" && host == "auth" -> true
            scheme == "http" && (host == "127.0.0.1" || host == "localhost") -> true
            scheme == "https" && (
                host == "vakedit.com" ||
                    host == "www.vakedit.com" ||
                    host == "staging.vakedit.com" ||
                    host == "dev.vakedit.com"
                ) -> true
            else -> false
        }
        if (!allowed) {
            throw InvalidRequestException("Unsupported redirect_uri '$raw'")
        }
        return trimmed
    }

    private fun appendQueryParam(baseUrl: String, key: String, value: String): URI {
        val separator = if ('?' in baseUrl) '&' else '?'
        val encodedKey = URLEncoder.encode(key, StandardCharsets.UTF_8)
        val encodedValue = URLEncoder.encode(value, StandardCharsets.UTF_8)
        return URI.create("$baseUrl$separator$encodedKey=$encodedValue")
    }

    private fun generateTicket(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun purgeExpiredTickets() {
        val now = Instant.now()
        pendingTickets.entries.removeIf { it.value.expiresAt.isBefore(now) }
    }

    private companion object {
        const val STATE_TTL_SECONDS = 300L
        const val TICKET_TTL_SECONDS = 120L
    }
}

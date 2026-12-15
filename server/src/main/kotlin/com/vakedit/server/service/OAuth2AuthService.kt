package com.vakedit.server.service

import com.vakedit.server.domain.AuthProvider
import com.vakedit.server.domain.RefreshTokenEntity
import com.vakedit.server.domain.UserAuthProviderEntity
import com.vakedit.server.domain.UserEntity
import com.vakedit.server.dto.AuthTokenResponse
import com.vakedit.server.dto.OAuthLoginRequest
import com.vakedit.server.dto.RefreshTokenRequest
import com.vakedit.server.dto.UserProfileResponse
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.UnauthorizedException
import com.vakedit.server.repository.RefreshTokenRepository
import com.vakedit.server.repository.UserAuthProviderRepository
import com.vakedit.server.repository.UserRepository
import com.vakedit.server.security.JwtTokenProvider
import com.vakedit.server.security.OAuth2TokenVerifier
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64

@Service
class OAuth2AuthService(
    private val oauth2TokenVerifier: OAuth2TokenVerifier,
    private val userRepository: UserRepository,
    private val authProviderRepository: UserAuthProviderRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val jwtTokenProvider: JwtTokenProvider
) {
    private val secureRandom = SecureRandom()

    @Transactional
    fun authenticate(providerRaw: String, request: OAuthLoginRequest): AuthTokenResponse {
        val provider = parseSupportedProvider(providerRaw)
        val verified = oauth2TokenVerifier.verify(
            provider = provider,
            token = request.token,
            isAuthorizationCode = request.isAuthorizationCode,
            redirectUri = request.redirectUri
        )

        val now = Instant.now()
        val existingLink = authProviderRepository.findByProviderAndProviderUserId(
            provider = verified.provider,
            providerUserId = verified.providerUserId
        )

        val user = if (existingLink != null) {
            existingLink.user.apply {
                if (displayName.isBlank()) {
                    displayName = verified.displayName
                }
                if (verified.avatarUrl != null && avatarUrl == null) {
                    avatarUrl = verified.avatarUrl
                }
                updatedAt = now
            }.let(userRepository::save)
        } else {
            val byEmail = userRepository.findByEmailIgnoreCase(verified.email)
            val resolvedUser = byEmail ?: userRepository.save(
                UserEntity(
                    email = verified.email.lowercase(),
                    displayName = verified.displayName,
                    avatarUrl = verified.avatarUrl,
                    createdAt = now,
                    updatedAt = now
                )
            )
            authProviderRepository.save(
                UserAuthProviderEntity(
                    user = resolvedUser,
                    provider = verified.provider,
                    providerUserId = verified.providerUserId,
                    createdAt = now
                )
            )
            resolvedUser
        }

        return issueTokensForUser(user, now)
    }

    @Transactional
    fun refresh(request: RefreshTokenRequest): AuthTokenResponse {
        val now = Instant.now()
        val hash = sha256Hex(request.refreshToken)
        val stored = refreshTokenRepository.findByTokenHash(hash)
            ?: throw UnauthorizedException("Invalid refresh token")

        if (stored.revoked || stored.expiresAt.isBefore(now)) {
            throw UnauthorizedException("Refresh token has expired or been revoked")
        }

        stored.revoked = true
        refreshTokenRepository.save(stored)

        return issueTokensForUser(stored.user, now)
    }

    @Transactional
    fun logout(request: RefreshTokenRequest) {
        val hash = sha256Hex(request.refreshToken)
        val stored = refreshTokenRepository.findByTokenHash(hash) ?: return
        if (!stored.revoked) {
            stored.revoked = true
            refreshTokenRepository.save(stored)
        }
    }

    private fun issueTokensForUser(user: UserEntity, now: Instant): AuthTokenResponse {
        val accessToken = jwtTokenProvider.createAccessToken(user, now)
        val rawRefresh = generateOpaqueToken()
        refreshTokenRepository.save(
            RefreshTokenEntity(
                user = user,
                tokenHash = sha256Hex(rawRefresh),
                expiresAt = now.plusSeconds(jwtTokenProvider.properties.refreshTokenTtlSeconds),
                revoked = false,
                createdAt = now
            )
        )
        val providers = authProviderRepository.findAllByUserId(user.id).map { it.provider.name }
        return AuthTokenResponse(
            accessToken = accessToken,
            refreshToken = rawRefresh,
            expiresInSeconds = jwtTokenProvider.properties.accessTokenTtlSeconds,
            user = UserProfileResponse.from(user, providers)
        )
    }

    private fun parseSupportedProvider(raw: String): AuthProvider = when (raw.trim().lowercase()) {
        "google" -> AuthProvider.GOOGLE
        "linkedin" -> AuthProvider.LINKEDIN
        else -> throw InvalidRequestException("Unsupported OAuth2 provider '$raw'. Supported: google, linkedin")
    }

    private fun generateOpaqueToken(): String {
        val bytes = ByteArray(48)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

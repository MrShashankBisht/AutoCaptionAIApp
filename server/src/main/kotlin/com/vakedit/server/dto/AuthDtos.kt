package com.vakedit.server.dto

import jakarta.validation.constraints.NotBlank

data class OAuthLoginRequest(
    @field:NotBlank(message = "token must not be blank")
    val token: String,
    val isAuthorizationCode: Boolean = false,
    val redirectUri: String? = null
)

data class RefreshTokenRequest(
    @field:NotBlank(message = "refreshToken must not be blank")
    val refreshToken: String
)

data class AuthTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long,
    val user: UserProfileResponse
)

data class GoogleOAuthStatusResponse(
    val enabled: Boolean,
    val message: String? = null
)

data class GoogleTicketExchangeRequest(
    @field:NotBlank(message = "ticket must not be blank")
    val ticket: String
)

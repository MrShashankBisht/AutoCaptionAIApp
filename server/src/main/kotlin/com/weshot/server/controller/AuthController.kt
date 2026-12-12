package com.weshot.server.controller

import com.weshot.server.dto.AuthTokenResponse
import com.weshot.server.dto.OAuthLoginRequest
import com.weshot.server.dto.RefreshTokenRequest
import com.weshot.server.service.OAuth2AuthService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Google & LinkedIn OAuth2 authentication and JWT token lifecycle")
class AuthController(
    private val authService: OAuth2AuthService
) {

    @PostMapping("/oauth/{provider}")
    @Operation(summary = "Authenticate via Google or LinkedIn OAuth2 and issue JWT access + refresh tokens")
    fun oauthLogin(
        @PathVariable provider: String,
        @Valid @RequestBody request: OAuthLoginRequest
    ): AuthTokenResponse = authService.authenticate(provider, request)

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue a fresh JWT access token")
    fun refresh(
        @Valid @RequestBody request: RefreshTokenRequest
    ): AuthTokenResponse = authService.refresh(request)

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke an active refresh token")
    fun logout(
        @Valid @RequestBody request: RefreshTokenRequest
    ) {
        authService.logout(request)
    }
}

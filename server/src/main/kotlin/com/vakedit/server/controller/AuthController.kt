package com.vakedit.server.controller

import com.vakedit.server.dto.AuthTokenResponse
import com.vakedit.server.dto.GoogleOAuthStatusResponse
import com.vakedit.server.dto.GoogleTicketExchangeRequest
import com.vakedit.server.dto.OAuthLoginRequest
import com.vakedit.server.dto.RefreshTokenRequest
import com.vakedit.server.service.GoogleOAuthFlowService
import com.vakedit.server.service.OAuth2AuthService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.support.ServletUriComponentsBuilder

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Google OAuth2 authentication and JWT token lifecycle")
class AuthController(
    private val authService: OAuth2AuthService,
    private val googleOAuthFlowService: GoogleOAuthFlowService
) {

    @GetMapping("/google/status")
    @Operation(summary = "Check whether one-click Google OAuth2 sign-in is configured")
    fun googleStatus(): GoogleOAuthStatusResponse = googleOAuthFlowService.status()

    @GetMapping("/google/start")
    @Operation(summary = "Start one-click Google OAuth2 authorization code redirect flow")
    fun startGoogleOAuth(
        @RequestParam("redirect_uri", defaultValue = "vakedit://auth/callback") redirectUri: String,
        request: HttpServletRequest
    ): ResponseEntity<Void> {
        val callbackUri = ServletUriComponentsBuilder.fromCurrentContextPath()
            .path("/api/v1/auth/google/callback")
            .build()
            .toUriString()
        val target = googleOAuthFlowService.buildAuthorizationRedirect(
            clientRedirectUri = redirectUri,
            serverCallbackUri = callbackUri
        )
        return ResponseEntity.status(HttpStatus.FOUND).location(target).build()
    }

    @GetMapping("/google/callback")
    @Operation(summary = "Handle Google OAuth2 redirect callback and redirect back to client with a one-time ticket")
    fun handleGoogleCallback(
        @RequestParam(required = false) code: String?,
        @RequestParam(required = false) state: String?,
        @RequestParam(required = false) error: String?
    ): ResponseEntity<Void> {
        val safeState = state?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw com.vakedit.server.exception.UnauthorizedException("Missing Google OAuth2 state")
        val redirectBack = googleOAuthFlowService.handleCallback(
            code = code,
            state = safeState,
            error = error
        )
        return ResponseEntity.status(HttpStatus.FOUND).location(redirectBack).build()
    }

    @PostMapping("/google/complete")
    @Operation(summary = "Exchange a one-time Google OAuth2 callback ticket for JWT access + refresh tokens")
    fun completeGoogleOAuth(
        @Valid @RequestBody request: GoogleTicketExchangeRequest
    ): AuthTokenResponse = googleOAuthFlowService.exchangeTicket(request.ticket)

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

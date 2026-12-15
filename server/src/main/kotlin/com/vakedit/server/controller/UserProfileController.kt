package com.vakedit.server.controller

import com.vakedit.server.dto.UpdateUserProfileRequest
import com.vakedit.server.dto.UserProfileResponse
import com.vakedit.server.security.requireUserId
import com.vakedit.server.service.UserProfileService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "User Profile", description = "Authenticated user profile read, update, and account deletion")
class UserProfileController(
    private val userProfileService: UserProfileService
) {

    @GetMapping
    @Operation(summary = "Get current authenticated user profile and linked OAuth2 providers")
    fun getMe(@AuthenticationPrincipal jwt: Jwt): UserProfileResponse =
        userProfileService.getProfile(jwt.requireUserId())

    @PatchMapping
    @Operation(summary = "Update current user's displayName, avatarUrl, or bio")
    fun updateMe(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: UpdateUserProfileRequest
    ): UserProfileResponse = userProfileService.updateProfile(jwt.requireUserId(), request)

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete current user account and cascade delete tokens and projects")
    fun deleteMe(@AuthenticationPrincipal jwt: Jwt) {
        userProfileService.deleteAccount(jwt.requireUserId())
    }
}

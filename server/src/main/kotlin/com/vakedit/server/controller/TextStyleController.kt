package com.vakedit.server.controller

import com.vakedit.server.dto.TextStyleResponse
import com.vakedit.server.dto.UpsertTextStyleRequest
import com.vakedit.server.security.requireUserId
import com.vakedit.server.service.TextStyleService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/v1/text-styles")
@Tag(name = "Text Styles", description = "Custom user text style presets sync and CRUD")
class TextStyleController(
    private val textStyleService: TextStyleService
) {

    @GetMapping
    @Operation(summary = "List active custom text styles for the authenticated user")
    fun listStyles(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(required = false) updatedAfter: Instant?
    ): List<TextStyleResponse> = textStyleService.listStyles(jwt.requireUserId(), updatedAfter)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create (or upsert by client UUID) a custom text style preset")
    fun createStyle(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: UpsertTextStyleRequest
    ): TextStyleResponse = textStyleService.createStyle(jwt.requireUserId(), request)

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing custom text style owned by the authenticated user")
    fun updateStyle(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
        @Valid @RequestBody request: UpsertTextStyleRequest
    ): TextStyleResponse = textStyleService.updateStyle(jwt.requireUserId(), id, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Soft delete a custom text style owned by the authenticated user")
    fun deleteStyle(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID
    ) {
        textStyleService.deleteStyle(jwt.requireUserId(), id)
    }
}

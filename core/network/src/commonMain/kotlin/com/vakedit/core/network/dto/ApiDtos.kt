package com.vakedit.core.network.dto

import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.CloudTranscriptionJob
import com.vakedit.core.domain.model.CloudUserProfile
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.TextAlignment
import kotlinx.datetime.Instant
import kotlinx.serialization.Serializable

@Serializable
data class ProblemDetailDto(
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val instance: String? = null
)

@Serializable
data class OAuthLoginRequestDto(
    val token: String,
    val isAuthorizationCode: Boolean = false,
    val redirectUri: String? = null
)

@Serializable
data class RefreshTokenRequestDto(
    val refreshToken: String
)

@Serializable
data class GoogleOAuthStatusResponseDto(
    val enabled: Boolean,
    val message: String? = null
)

@Serializable
data class GoogleTicketExchangeRequestDto(
    val ticket: String
)

@Serializable
data class UserProfileResponseDto(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val bio: String? = null,
    val linkedProviders: List<String> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null
) {
    fun toDomain(): CloudUserProfile = CloudUserProfile(
        id = id,
        email = email,
        displayName = displayName,
        avatarUrl = avatarUrl,
        bio = bio,
        linkedProviders = linkedProviders
    )
}

@Serializable
data class UpdateUserProfileRequestDto(
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val bio: String? = null
)

@Serializable
data class AuthResponseDto(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long,
    val user: UserProfileResponseDto
) {
    fun toDomain(): AuthSession = AuthSession(
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresInSeconds = expiresInSeconds,
        user = user.toDomain()
    )
}

@Serializable
data class ProjectAssetDto(
    val assetType: String,
    val localStoragePath: String
)

@Serializable
data class CreateProjectRequestDto(
    val title: String,
    val projectJson: String,
    val clientUpdatedAt: String? = null,
    val assets: List<ProjectAssetDto> = emptyList()
)

@Serializable
data class UpdateProjectRequestDto(
    val title: String,
    val projectJson: String,
    val expectedVersion: Long,
    val clientUpdatedAt: String? = null,
    val assets: List<ProjectAssetDto> = emptyList()
)

@Serializable
data class ProjectResponseDto(
    val id: String,
    val userId: String,
    val title: String,
    val projectJson: String,
    val version: Long,
    val clientUpdatedAt: String? = null,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class PagedProjectsResponseDto(
    val items: List<ProjectResponseDto> = emptyList(),
    val page: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0L,
    val totalPages: Int = 0
)

@Serializable
data class UpsertTextStyleRequestDto(
    val id: String? = null,
    val name: String,
    val fontId: String,
    val fontSizeSp: Float,
    val letterSpacingEm: Float = 0f,
    val lineHeightMultiplier: Float = 1.2f,
    val alignment: String = "CENTER",
    val textColorArgb: Long,
    val borderColorArgb: Long? = null,
    val hasShadow: Boolean = false,
    val opacity: Float = 1.0f,
    val scale: Float = 1.0f,
    val defaultTrackLane: Int = 0,
    val animationPreset: String? = null
) {
    companion object {
        fun from(style: SavedTextStyle): UpsertTextStyleRequestDto = UpsertTextStyleRequestDto(
            id = style.id,
            name = style.name,
            fontId = style.fontId,
            fontSizeSp = style.fontSizeSp,
            letterSpacingEm = style.letterSpacingEm,
            lineHeightMultiplier = style.lineHeightMultiplier,
            alignment = style.alignment.name,
            textColorArgb = style.textColorArgb,
            borderColorArgb = style.borderColorArgb,
            hasShadow = style.hasShadow,
            opacity = style.opacity,
            scale = style.scale,
            defaultTrackLane = style.defaultTrackLane,
            animationPreset = style.animationPreset
        )
    }
}

@Serializable
data class TextStyleResponseDto(
    val id: String,
    val userId: String,
    val name: String,
    val fontId: String,
    val fontSizeSp: Float,
    val letterSpacingEm: Float = 0f,
    val lineHeightMultiplier: Float = 1.2f,
    val alignment: String = "CENTER",
    val textColorArgb: Long,
    val borderColorArgb: Long? = null,
    val hasShadow: Boolean = false,
    val opacity: Float = 1.0f,
    val scale: Float = 1.0f,
    val defaultTrackLane: Int = 0,
    val animationPreset: String? = null,
    val createdAt: String,
    val updatedAt: String
) {
    fun toDomain(): SavedTextStyle = SavedTextStyle(
        id = id,
        name = name,
        fontId = fontId,
        fontSizeSp = fontSizeSp,
        letterSpacingEm = letterSpacingEm,
        lineHeightMultiplier = lineHeightMultiplier,
        alignment = runCatching { TextAlignment.valueOf(alignment) }.getOrDefault(TextAlignment.CENTER),
        textColorArgb = textColorArgb,
        borderColorArgb = borderColorArgb,
        hasShadow = hasShadow,
        opacity = opacity,
        scale = scale,
        defaultTrackLane = defaultTrackLane,
        animationPreset = animationPreset,
        updatedAtEpochMs = runCatching { Instant.parse(updatedAt).toEpochMilliseconds() }.getOrDefault(0L),
        isSynced = true
    )
}

@Serializable
data class TranscriptionJobResponseDto(
    val id: String,
    val userId: String,
    val projectId: String? = null,
    val whisperJobId: String? = null,
    val whisperMediaFileId: String? = null,
    val whisperResultId: String? = null,
    val status: String,
    val languageMode: String = "auto",
    val detectedLanguage: String? = null,
    val captionMode: String = "MULTI_LAYER",
    val stylePreset: String? = null,
    val textStyleId: String? = null,
    val engineTimelineJson: String? = null,
    val errorMessage: String? = null,
    val createdAt: String,
    val updatedAt: String
) {
    fun toDomain(): CloudTranscriptionJob = CloudTranscriptionJob(
        id = id,
        status = status,
        detectedLanguage = detectedLanguage,
        engineTimelineJson = engineTimelineJson,
        errorMessage = errorMessage
    )
}

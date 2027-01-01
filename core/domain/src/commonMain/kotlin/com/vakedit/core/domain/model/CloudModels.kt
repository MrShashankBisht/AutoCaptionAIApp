package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

data class AppEnvironmentConfig(
    val apiBaseUrl: String = "https://vakedit.com",
    val envName: String = "production",
    val appVersionName: String = "1.0.0",
    val appVersionCode: Long = 1L,
    val platformTarget: String = "desktop"
)

enum class OAuthProvider(val wireName: String, val displayName: String) {
    GOOGLE("google", "Google")
}

@Serializable
data class CloudUserProfile(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val bio: String? = null,
    val linkedProviders: List<String> = emptyList()
)

@Serializable
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val user: CloudUserProfile
)

@Serializable
data class SavedTextStyle(
    val id: String,
    val name: String,
    val fontId: String = TextLayer.DEFAULT_FONT_ID,
    val fontSizeSp: Float = TextLayer.DEFAULT_FONT_SIZE_SP,
    val letterSpacingEm: Float = 0f,
    val lineHeightMultiplier: Float = 1.2f,
    val alignment: TextAlignment = TextAlignment.CENTER,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val borderColorArgb: Long? = null,
    val hasShadow: Boolean = false,
    val opacity: Float = 1.0f,
    val scale: Float = 1.0f,
    val defaultTrackLane: Int = 0,
    val animationPreset: String? = null,
    val updatedAtEpochMs: Long = 0L,
    val isSynced: Boolean = false
)

enum class CloudCaptionMode(val wireName: String) {
    SENTENCE_ONLY("SENTENCE_ONLY"),
    WORD_ONLY("WORD_ONLY"),
    MULTI_LAYER("MULTI_LAYER")
}

@Serializable
data class CloudTranscriptionJob(
    val id: String,
    val status: String,
    val detectedLanguage: String? = null,
    val engineTimelineJson: String? = null,
    val errorMessage: String? = null
)

data class CloudSyncSummary(
    val pushedCount: Int,
    val pulledCount: Int,
    val conflictsResolved: Int,
    val stylesSyncedCount: Int
)

data class ProjectSyncMetadata(
    val projectId: String,
    val remoteId: String? = null,
    val remoteVersion: Long? = null,
    val isDirty: Boolean = true,
    val lastSyncedAtEpochMs: Long? = null
)

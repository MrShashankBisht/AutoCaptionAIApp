package com.vakedit.server.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

enum class AuthProvider {
    GOOGLE,
    LINKEDIN
}

enum class AssetType {
    VIDEO,
    AUDIO,
    IMAGE
}

enum class TextAlignment {
    START,
    CENTER,
    END
}

enum class TranscriptionStatus {
    PENDING,
    UPLOADING,
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED
}

enum class CaptionMode {
    SENTENCE_ONLY,
    WORD_ONLY,
    MULTI_LAYER
}

@Entity
@Table(name = "users")
class UserEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @Column(name = "email", nullable = false, unique = true, length = 320)
    var email: String,

    @Column(name = "display_name", nullable = false, length = 120)
    var displayName: String,

    @Column(name = "avatar_url")
    var avatarUrl: String? = null,

    @Column(name = "bio")
    var bio: String? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
)

@Entity
@Table(
    name = "user_auth_providers",
    uniqueConstraints = [
        UniqueConstraint(name = "uq_user_auth_provider", columnNames = ["provider", "provider_user_id"])
    ]
)
class UserAuthProviderEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    val user: UserEntity,

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 32)
    val provider: AuthProvider,

    @Column(name = "provider_user_id", nullable = false, length = 255)
    val providerUserId: String,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
)

@Entity
@Table(name = "refresh_tokens")
class RefreshTokenEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    val user: UserEntity,

    @Column(name = "token_hash", nullable = false, unique = true, length = 128)
    val tokenHash: String,

    @Column(name = "expires_at", nullable = false)
    val expiresAt: Instant,

    @Column(name = "revoked", nullable = false)
    var revoked: Boolean = false,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
)

@Entity
@Table(name = "projects")
class ProjectEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false, updatable = false)
    val userId: UUID,

    @Column(name = "title", nullable = false, length = 255)
    var title: String,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "project_json", nullable = false, columnDefinition = "jsonb")
    var projectJson: String,

    @Column(name = "version", nullable = false)
    var version: Long = 0L,

    @Column(name = "client_updated_at")
    var clientUpdatedAt: Instant? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),

    @Column(name = "deleted_at")
    var deletedAt: Instant? = null
)

@Entity
@Table(name = "project_assets")
class ProjectAssetEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @Column(name = "project_id", nullable = false, updatable = false)
    val projectId: UUID,

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_type", nullable = false, length = 16)
    val assetType: AssetType,

    @Column(name = "local_storage_path", nullable = false)
    var localStoragePath: String,

    @Column(name = "storage_provider", nullable = false, length = 32)
    val storageProvider: String = "LOCAL",

    @Column(name = "s3_bucket", length = 255)
    val s3Bucket: String? = null,

    @Column(name = "s3_object_key", length = 512)
    val s3ObjectKey: String? = null,

    @Column(name = "s3_region", length = 64)
    val s3Region: String? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
)

@Entity
@Table(name = "user_text_styles")
class UserTextStyleEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false, updatable = false)
    val userId: UUID,

    @Column(name = "name", nullable = false, length = 120)
    var name: String,

    @Column(name = "font_id", nullable = false, length = 64)
    var fontId: String,

    @Column(name = "font_size_sp", nullable = false)
    var fontSizeSp: Float,

    @Column(name = "letter_spacing_em", nullable = false)
    var letterSpacingEm: Float = 0f,

    @Column(name = "line_height_multiplier", nullable = false)
    var lineHeightMultiplier: Float = 1.2f,

    @Enumerated(EnumType.STRING)
    @Column(name = "alignment", nullable = false, length = 16)
    var alignment: TextAlignment = TextAlignment.CENTER,

    @Column(name = "text_color_argb", nullable = false)
    var textColorArgb: Long,

    @Column(name = "border_color_argb")
    var borderColorArgb: Long? = null,

    @Column(name = "has_shadow", nullable = false)
    var hasShadow: Boolean = false,

    @Column(name = "opacity", nullable = false)
    var opacity: Float = 1.0f,

    @Column(name = "scale", nullable = false)
    var scale: Float = 1.0f,

    @Column(name = "default_track_lane", nullable = false)
    var defaultTrackLane: Int = 0,

    @Column(name = "animation_preset", length = 32)
    var animationPreset: String? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),

    @Column(name = "deleted_at")
    var deletedAt: Instant? = null
)

@Entity
@Table(name = "transcription_jobs")
class TranscriptionJobEntity(
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    val id: UUID = UUID.randomUUID(),

    @Column(name = "user_id", nullable = false, updatable = false)
    val userId: UUID,

    @Column(name = "project_id")
    var projectId: UUID? = null,

    @Column(name = "whisper_job_id")
    var whisperJobId: UUID? = null,

    @Column(name = "whisper_media_file_id")
    var whisperMediaFileId: UUID? = null,

    @Column(name = "whisper_result_id")
    var whisperResultId: UUID? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: TranscriptionStatus = TranscriptionStatus.PENDING,

    @Column(name = "language_mode", nullable = false, length = 32)
    var languageMode: String = "auto",

    @Column(name = "detected_language", length = 32)
    var detectedLanguage: String? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "caption_mode", nullable = false, length = 32)
    var captionMode: CaptionMode = CaptionMode.MULTI_LAYER,

    @Column(name = "style_preset", length = 64)
    var stylePreset: String? = null,

    @Column(name = "text_style_id")
    var textStyleId: UUID? = null,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "engine_timeline_json", columnDefinition = "jsonb")
    var engineTimelineJson: String? = null,

    @Column(name = "error_message")
    var errorMessage: String? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()
)

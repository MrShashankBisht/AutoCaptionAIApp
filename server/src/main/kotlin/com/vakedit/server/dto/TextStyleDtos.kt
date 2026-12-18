package com.vakedit.server.dto

import com.vakedit.server.domain.TextAlignment
import com.vakedit.server.domain.UserTextStyleEntity
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class UpsertTextStyleRequest(
    val id: UUID? = null,
    @field:NotBlank(message = "name must not be blank")
    @field:Size(max = 120, message = "name must be at most 120 characters")
    val name: String,
    @field:NotBlank(message = "fontId must not be blank")
    @field:Size(max = 64, message = "fontId must be at most 64 characters")
    val fontId: String,
    @field:DecimalMin(value = "8.0", message = "fontSizeSp must be >= 8.0")
    @field:DecimalMax(value = "120.0", message = "fontSizeSp must be <= 120.0")
    val fontSizeSp: Float = 28f,
    val letterSpacingEm: Float = 0f,
    @field:DecimalMin(value = "0.5", message = "lineHeightMultiplier must be >= 0.5")
    @field:DecimalMax(value = "3.0", message = "lineHeightMultiplier must be <= 3.0")
    val lineHeightMultiplier: Float = 1.2f,
    val alignment: TextAlignment = TextAlignment.CENTER,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val borderColorArgb: Long? = null,
    val hasShadow: Boolean = false,
    @field:DecimalMin(value = "0.0", message = "opacity must be >= 0.0")
    @field:DecimalMax(value = "1.0", message = "opacity must be <= 1.0")
    val opacity: Float = 1.0f,
    @field:DecimalMin(value = "0.2", message = "scale must be >= 0.2")
    @field:DecimalMax(value = "5.0", message = "scale must be <= 5.0")
    val scale: Float = 1.0f,
    @field:Min(value = 0, message = "defaultTrackLane must be >= 0")
    val defaultTrackLane: Int = 0,
    @field:Size(max = 32, message = "animationPreset must be at most 32 characters")
    val animationPreset: String? = null
)

data class TextStyleResponse(
    val id: UUID,
    val userId: UUID,
    val name: String,
    val fontId: String,
    val fontSizeSp: Float,
    val letterSpacingEm: Float,
    val lineHeightMultiplier: Float,
    val alignment: TextAlignment,
    val textColorArgb: Long,
    val borderColorArgb: Long?,
    val hasShadow: Boolean,
    val opacity: Float,
    val scale: Float,
    val defaultTrackLane: Int,
    val animationPreset: String?,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    companion object {
        fun from(entity: UserTextStyleEntity): TextStyleResponse = TextStyleResponse(
            id = entity.id,
            userId = entity.userId,
            name = entity.name,
            fontId = entity.fontId,
            fontSizeSp = entity.fontSizeSp,
            letterSpacingEm = entity.letterSpacingEm,
            lineHeightMultiplier = entity.lineHeightMultiplier,
            alignment = entity.alignment,
            textColorArgb = entity.textColorArgb,
            borderColorArgb = entity.borderColorArgb,
            hasShadow = entity.hasShadow,
            opacity = entity.opacity,
            scale = entity.scale,
            defaultTrackLane = entity.defaultTrackLane,
            animationPreset = entity.animationPreset,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}

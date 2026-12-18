package com.vakedit.server.service

import com.vakedit.server.domain.UserTextStyleEntity
import com.vakedit.server.dto.TextStyleResponse
import com.vakedit.server.dto.UpsertTextStyleRequest
import com.vakedit.server.exception.ForbiddenAccessException
import com.vakedit.server.exception.ResourceNotFoundException
import com.vakedit.server.repository.UserTextStyleRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class TextStyleService(
    private val userTextStyleRepository: UserTextStyleRepository
) {

    @Transactional(readOnly = true)
    fun listStyles(userId: UUID, updatedAfter: Instant? = null): List<TextStyleResponse> {
        val entities = if (updatedAfter != null) {
            userTextStyleRepository.findAllByUserIdAndDeletedAtIsNullAndUpdatedAtAfterOrderByUpdatedAtDesc(
                userId = userId,
                updatedAfter = updatedAfter
            )
        } else {
            userTextStyleRepository.findAllByUserIdAndDeletedAtIsNullOrderByUpdatedAtDesc(userId)
        }
        return entities.map(TextStyleResponse::from)
    }

    @Transactional(readOnly = true)
    fun getOwnedStyleEntity(userId: UUID, styleId: UUID): UserTextStyleEntity {
        val entity = userTextStyleRepository.findByIdAndDeletedAtIsNull(styleId)
            ?: throw ResourceNotFoundException("Text style '$styleId' not found")
        if (entity.userId != userId) {
            throw ForbiddenAccessException("You do not have permission to access text style '$styleId'")
        }
        return entity
    }

    @Transactional
    fun createStyle(userId: UUID, request: UpsertTextStyleRequest): TextStyleResponse {
        val styleId = request.id ?: UUID.randomUUID()
        val existing = userTextStyleRepository.findByIdAndDeletedAtIsNull(styleId)
        if (existing != null) {
            if (existing.userId != userId) {
                throw ForbiddenAccessException("You do not have permission to overwrite text style '$styleId'")
            }
            return applyAndSave(existing, request)
        }

        val now = Instant.now()
        val created = UserTextStyleEntity(
            id = styleId,
            userId = userId,
            name = request.name.trim(),
            fontId = request.fontId.trim(),
            fontSizeSp = request.fontSizeSp,
            letterSpacingEm = request.letterSpacingEm,
            lineHeightMultiplier = request.lineHeightMultiplier,
            alignment = request.alignment,
            textColorArgb = request.textColorArgb,
            borderColorArgb = request.borderColorArgb,
            hasShadow = request.hasShadow,
            opacity = request.opacity,
            scale = request.scale,
            defaultTrackLane = request.defaultTrackLane,
            animationPreset = request.animationPreset?.trim()?.takeIf { it.isNotEmpty() },
            createdAt = now,
            updatedAt = now
        )
        return TextStyleResponse.from(userTextStyleRepository.save(created))
    }

    @Transactional
    fun updateStyle(userId: UUID, styleId: UUID, request: UpsertTextStyleRequest): TextStyleResponse {
        val existing = getOwnedStyleEntity(userId, styleId)
        return applyAndSave(existing, request)
    }

    @Transactional
    fun deleteStyle(userId: UUID, styleId: UUID) {
        val existing = getOwnedStyleEntity(userId, styleId)
        val now = Instant.now()
        existing.deletedAt = now
        existing.updatedAt = now
        userTextStyleRepository.save(existing)
    }

    private fun applyAndSave(entity: UserTextStyleEntity, request: UpsertTextStyleRequest): TextStyleResponse {
        entity.name = request.name.trim()
        entity.fontId = request.fontId.trim()
        entity.fontSizeSp = request.fontSizeSp
        entity.letterSpacingEm = request.letterSpacingEm
        entity.lineHeightMultiplier = request.lineHeightMultiplier
        entity.alignment = request.alignment
        entity.textColorArgb = request.textColorArgb
        entity.borderColorArgb = request.borderColorArgb
        entity.hasShadow = request.hasShadow
        entity.opacity = request.opacity
        entity.scale = request.scale
        entity.defaultTrackLane = request.defaultTrackLane
        entity.animationPreset = request.animationPreset?.trim()?.takeIf { it.isNotEmpty() }
        entity.updatedAt = Instant.now()
        return TextStyleResponse.from(userTextStyleRepository.save(entity))
    }
}

package com.vakedit.server.dto

import com.vakedit.server.domain.CaptionMode
import com.vakedit.server.domain.TranscriptionJobEntity
import com.vakedit.server.domain.TranscriptionStatus
import java.time.Instant
import java.util.UUID

data class TranscriptionJobResponse(
    val id: UUID,
    val userId: UUID,
    val projectId: UUID?,
    val whisperJobId: UUID?,
    val whisperMediaFileId: UUID?,
    val whisperResultId: UUID?,
    val status: TranscriptionStatus,
    val languageMode: String,
    val detectedLanguage: String?,
    val captionMode: CaptionMode,
    val stylePreset: String?,
    val textStyleId: UUID?,
    val engineTimelineJson: String?,
    val errorMessage: String?,
    val createdAt: Instant,
    val updatedAt: Instant
) {
    companion object {
        fun from(entity: TranscriptionJobEntity): TranscriptionJobResponse = TranscriptionJobResponse(
            id = entity.id,
            userId = entity.userId,
            projectId = entity.projectId,
            whisperJobId = entity.whisperJobId,
            whisperMediaFileId = entity.whisperMediaFileId,
            whisperResultId = entity.whisperResultId,
            status = entity.status,
            languageMode = entity.languageMode,
            detectedLanguage = entity.detectedLanguage,
            captionMode = entity.captionMode,
            stylePreset = entity.stylePreset,
            textStyleId = entity.textStyleId,
            engineTimelineJson = entity.engineTimelineJson,
            errorMessage = entity.errorMessage,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}

data class PagedTranscriptionJobsResponse(
    val items: List<TranscriptionJobResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
)

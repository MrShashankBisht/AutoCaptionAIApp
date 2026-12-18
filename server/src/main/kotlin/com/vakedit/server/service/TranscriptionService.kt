package com.vakedit.server.service

import com.vakedit.server.domain.CaptionMode
import com.vakedit.server.domain.TranscriptionJobEntity
import com.vakedit.server.domain.TranscriptionStatus
import com.vakedit.server.dto.PagedTranscriptionJobsResponse
import com.vakedit.server.dto.TranscriptionJobResponse
import com.vakedit.server.exception.ForbiddenAccessException
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.ResourceNotFoundException
import com.vakedit.server.repository.ProjectRepository
import com.vakedit.server.repository.TranscriptionJobRepository
import com.vakedit.server.repository.UserTextStyleRepository
import com.vakedit.server.whisper.WhisperProperties
import com.vakedit.server.whisper.WhisperStudioClient
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor

@Service
class TranscriptionService(
    private val transcriptionJobRepository: TranscriptionJobRepository,
    private val projectRepository: ProjectRepository,
    private val userTextStyleRepository: UserTextStyleRepository,
    private val whisperStudioClient: WhisperStudioClient,
    private val captionTimelineMapper: CaptionTimelineMapper,
    private val whisperProperties: WhisperProperties,
    @param:Qualifier("transcriptionTaskExecutor")
    private val transcriptionTaskExecutor: Executor
) {

    private val logger = LoggerFactory.getLogger(TranscriptionService::class.java)

    /**
     * Validates inputs, persists an initial PENDING transcription job inside a committed transaction,
     * and dispatches background Whisper Studio processing so HTTP clients receive 202 Accepted immediately.
     */
    fun submitAudioTranscription(
        userId: UUID,
        file: MultipartFile,
        projectId: UUID? = null,
        languageMode: String = "auto",
        captionMode: CaptionMode = CaptionMode.MULTI_LAYER,
        stylePreset: String? = null,
        textStyleId: UUID? = null,
        headerText: String? = null,
        userJwt: String? = null
    ): TranscriptionJobResponse {
        if (file.isEmpty) {
            throw InvalidRequestException("Uploaded audio file must not be empty")
        }
        val audioBytes = file.bytes
        val originalFilename = file.originalFilename ?: "audio.m4a"
        val contentType = file.contentType

        val created = createPendingJob(
            userId = userId,
            projectId = projectId,
            languageMode = languageMode,
            captionMode = captionMode,
            stylePreset = stylePreset,
            textStyleId = textStyleId
        )

        CompletableFuture.runAsync({
            processJob(
                jobId = created.id,
                userId = userId,
                audioBytes = audioBytes,
                filename = originalFilename,
                contentType = contentType,
                headerText = headerText,
                userJwt = userJwt
            )
        }, transcriptionTaskExecutor)

        return created
    }

    @Transactional
    fun createPendingJob(
        userId: UUID,
        projectId: UUID?,
        languageMode: String,
        captionMode: CaptionMode,
        stylePreset: String?,
        textStyleId: UUID?
    ): TranscriptionJobResponse {
        if (projectId != null) {
            val project = projectRepository.findByIdAndDeletedAtIsNull(projectId)
                ?: throw ResourceNotFoundException("Project '$projectId' not found")
            if (project.userId != userId) {
                throw ForbiddenAccessException("You do not have permission to access project '$projectId'")
            }
        }
        if (textStyleId != null) {
            val style = userTextStyleRepository.findByIdAndDeletedAtIsNull(textStyleId)
                ?: throw ResourceNotFoundException("Text style '$textStyleId' not found")
            if (style.userId != userId) {
                throw ForbiddenAccessException("You do not have permission to access text style '$textStyleId'")
            }
        }

        val now = Instant.now()
        val entity = transcriptionJobRepository.save(
            TranscriptionJobEntity(
                userId = userId,
                projectId = projectId,
                status = TranscriptionStatus.PENDING,
                languageMode = languageMode.trim().ifBlank { "auto" },
                captionMode = captionMode,
                stylePreset = stylePreset?.trim()?.takeIf { it.isNotEmpty() },
                textStyleId = textStyleId,
                createdAt = now,
                updatedAt = now
            )
        )
        return TranscriptionJobResponse.from(entity)
    }

    fun processJob(
        jobId: UUID,
        userId: UUID,
        audioBytes: ByteArray,
        filename: String,
        contentType: String?,
        headerText: String? = null,
        userJwt: String? = null
    ) {
        try {
            val job = loadJobOrNull(jobId) ?: return
            updateJobState(jobId) {
                status = TranscriptionStatus.UPLOADING
            }

            // Never forward VakEdit's internal project UUID as Whisper Studio's project_id;
            // Whisper Studio resolves the caller's default project when omitted.
            val uploadResp = whisperStudioClient.uploadAudio(
                audioBytes = audioBytes,
                filename = filename,
                contentType = contentType,
                projectId = null,
                userJwt = userJwt
            )
            val mediaFileId = uploadResp.resolvedMediaFileId()

            updateJobState(jobId) {
                whisperMediaFileId = mediaFileId
                status = TranscriptionStatus.QUEUED
            }

            val whisperJob = whisperStudioClient.createTranscriptionJob(
                mediaFileId = mediaFileId,
                languageMode = job.languageMode,
                idempotencyKey = jobId.toString(),
                userJwt = userJwt
            )

            updateJobState(jobId) {
                whisperJobId = whisperJob.id
                status = TranscriptionStatus.PROCESSING
            }

            val deadline = Instant.now().plusSeconds(whisperProperties.maxPollSeconds.coerceAtLeast(10))
            val pollSleepMs = whisperProperties.pollIntervalMs.coerceIn(50L, 5000L)
            var detail = whisperStudioClient.getTranscriptionJob(whisperJob.id, userJwt = userJwt)

            while (isNonTerminalWhisperStatus(detail.status)) {
                if (Instant.now().isAfter(deadline)) {
                    throw IllegalStateException("Whisper transcription timed out after ${whisperProperties.maxPollSeconds}s")
                }
                Thread.sleep(pollSleepMs)
                detail = whisperStudioClient.getTranscriptionJob(whisperJob.id, userJwt = userJwt)
            }

            if (detail.status.equals("failed", ignoreCase = true) ||
                detail.status.equals("cancelled", ignoreCase = true)
            ) {
                throw IllegalStateException(detail.errorMessage ?: "Whisper job ended with status '${detail.status}'")
            }

            val result = detail.result
                ?: throw IllegalStateException("Whisper job completed without result payload")
            val segments = whisperStudioClient.getSegmentsByResult(result.id, userJwt = userJwt)
            val customStyle = job.textStyleId?.let { styleId ->
                userTextStyleRepository.findByIdAndDeletedAtIsNull(styleId)?.takeIf { it.userId == userId }
            }

            val timelineJson = captionTimelineMapper.mapToEngineTimelineJson(
                jobId = jobId,
                segments = segments,
                captionMode = job.captionMode,
                stylePreset = job.stylePreset,
                customStyle = customStyle,
                detectedLanguage = result.detectedLanguage,
                headerText = headerText
            )

            updateJobState(jobId) {
                whisperResultId = result.id
                detectedLanguage = result.detectedLanguage
                engineTimelineJson = timelineJson
                status = TranscriptionStatus.COMPLETED
                errorMessage = null
            }
        } catch (ex: InterruptedException) {
            Thread.currentThread().interrupt()
            markFailed(jobId, "Transcription processing interrupted")
        } catch (ex: Exception) {
            logger.warn("Transcription job {} failed: {}", jobId, ex.message)
            markFailed(jobId, ex.message ?: "Transcription processing failed")
        }
    }

    @Transactional(readOnly = true)
    fun getJob(userId: UUID, jobId: UUID): TranscriptionJobResponse {
        val job = transcriptionJobRepository.findById(jobId).orElseThrow {
            ResourceNotFoundException("Transcription job '$jobId' not found")
        }
        if (job.userId != userId) {
            throw ForbiddenAccessException("You do not have permission to access transcription job '$jobId'")
        }
        return TranscriptionJobResponse.from(job)
    }

    @Transactional(readOnly = true)
    fun listJobs(userId: UUID, page: Int, size: Int): PagedTranscriptionJobsResponse {
        val safePage = page.coerceAtLeast(0)
        val safeSize = size.coerceIn(1, 100)
        val pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"))
        val result = transcriptionJobRepository.findAllByUserIdOrderByCreatedAtDesc(userId, pageable)
        return PagedTranscriptionJobsResponse(
            items = result.content.map(TranscriptionJobResponse::from),
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages
        )
    }

    private fun isNonTerminalWhisperStatus(status: String): Boolean {
        val normalized = status.trim().lowercase()
        return normalized !in setOf("completed", "failed", "cancelled")
    }

    private fun loadJobOrNull(jobId: UUID): TranscriptionJobEntity? =
        transcriptionJobRepository.findById(jobId).orElse(null)

    private fun updateJobState(jobId: UUID, mutate: TranscriptionJobEntity.() -> Unit) {
        val entity = transcriptionJobRepository.findById(jobId).orElse(null) ?: return
        entity.mutate()
        entity.updatedAt = Instant.now()
        transcriptionJobRepository.save(entity)
    }

    private fun markFailed(jobId: UUID, message: String) {
        updateJobState(jobId) {
            status = TranscriptionStatus.FAILED
            errorMessage = message.take(1000)
        }
    }
}

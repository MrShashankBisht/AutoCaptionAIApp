package com.vakedit.server.controller

import com.vakedit.server.domain.CaptionMode
import com.vakedit.server.dto.PagedTranscriptionJobsResponse
import com.vakedit.server.dto.TranscriptionJobResponse
import com.vakedit.server.security.requireUserId
import com.vakedit.server.service.TranscriptionService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import java.util.UUID

@RestController
@RequestMapping("/api/v1/transcriptions")
@Tag(name = "Transcriptions", description = "Audio upload, Whisper Studio transcription orchestration, and multi-layer EngineTimelineResponse generation")
class TranscriptionController(
    private val transcriptionService: TranscriptionService
) {

    @PostMapping("/audio", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Upload extracted audio to trigger Whisper transcription and multi-layer caption generation")
    fun uploadAudioForCaptions(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestPart("file") file: MultipartFile,
        @RequestParam(required = false) projectId: UUID?,
        @RequestParam(defaultValue = "auto") languageMode: String,
        @RequestParam(defaultValue = "MULTI_LAYER") captionMode: CaptionMode,
        @RequestParam(required = false) stylePreset: String?,
        @RequestParam(required = false) textStyleId: UUID?,
        @RequestParam(required = false) headerText: String?
    ): TranscriptionJobResponse = transcriptionService.submitAudioTranscription(
        userId = jwt.requireUserId(),
        file = file,
        projectId = projectId,
        languageMode = languageMode,
        captionMode = captionMode,
        stylePreset = stylePreset,
        textStyleId = textStyleId,
        headerText = headerText,
        userJwt = jwt.tokenValue
    )

    @GetMapping("/{id}")
    @Operation(summary = "Poll transcription job status and retrieve generated EngineTimelineResponse JSON")
    fun getTranscriptionJob(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID
    ): TranscriptionJobResponse = transcriptionService.getJob(jwt.requireUserId(), id)

    @GetMapping
    @Operation(summary = "List transcription jobs for the authenticated user")
    fun listTranscriptionJobs(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int
    ): PagedTranscriptionJobsResponse = transcriptionService.listJobs(jwt.requireUserId(), page, size)
}

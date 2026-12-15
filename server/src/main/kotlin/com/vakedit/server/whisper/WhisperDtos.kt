package com.vakedit.server.whisper

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import java.util.UUID

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperMediaFileDto(
    val id: UUID,
    @param:JsonProperty("original_filename") val originalFilename: String? = null,
    @param:JsonProperty("sha256_hash") val sha256Hash: String? = null,
    @param:JsonProperty("duration_sec") val durationSec: Double? = null,
    val status: String? = null
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperMediaUploadResponse(
    @param:JsonProperty("media_file") val mediaFile: WhisperMediaFileDto? = null,
    val id: UUID? = null,
    @param:JsonProperty("is_duplicate") val isDuplicate: Boolean = false,
    @param:JsonProperty("duplicate_of_id") val duplicateOfId: UUID? = null
) {
    fun resolvedMediaFileId(): UUID = mediaFile?.id ?: id
        ?: error("Whisper upload response missing media_file.id")
}

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperCreateJobRequest(
    @get:JsonProperty("media_file_id") val mediaFileId: UUID,
    @get:JsonProperty("model_id") val modelId: String? = null,
    @get:JsonProperty("language_mode") val languageMode: String = "auto",
    @get:JsonProperty("word_timestamps_enabled") val wordTimestampsEnabled: Boolean = true,
    @get:JsonProperty("vad_enabled") val vadEnabled: Boolean = true,
    @get:JsonProperty("condition_on_previous_text") val conditionOnPreviousText: Boolean = false
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperJobResponse(
    val id: UUID,
    @param:JsonProperty("media_file_id") val mediaFileId: UUID? = null,
    val status: String,
    val stage: String? = null,
    @param:JsonProperty("progress_pct") val progressPct: Double? = null,
    @param:JsonProperty("error_message") val errorMessage: String? = null
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperResultSummaryDto(
    val id: UUID,
    @param:JsonProperty("detected_language") val detectedLanguage: String? = null,
    @param:JsonProperty("full_text") val fullText: String = ""
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperJobDetailResponse(
    val id: UUID,
    val status: String,
    val stage: String? = null,
    @param:JsonProperty("progress_pct") val progressPct: Double? = null,
    @param:JsonProperty("error_message") val errorMessage: String? = null,
    val result: WhisperResultSummaryDto? = null
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperWordDto(
    val id: UUID? = null,
    @param:JsonProperty("word_index") val wordIndex: Int = 0,
    val word: String,
    @param:JsonProperty("start_sec") val startSec: Double,
    @param:JsonProperty("end_sec") val endSec: Double,
    val probability: Double? = null
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperSegmentDto(
    val id: UUID? = null,
    @param:JsonProperty("segment_index") val segmentIndex: Int = 0,
    @param:JsonProperty("start_sec") val startSec: Double,
    @param:JsonProperty("end_sec") val endSec: Double,
    val text: String,
    val words: List<WhisperWordDto> = emptyList()
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperPaginatedSegmentsResponse(
    val items: List<WhisperSegmentDto> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    @param:JsonProperty("page_size") val pageSize: Int = 100,
    val pages: Int = 1
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperLoginRequest(
    @get:JsonProperty("username_or_email") val usernameOrEmail: String,
    val password: String
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class WhisperTokenResponse(
    @param:JsonProperty("access_token") val accessToken: String,
    @param:JsonProperty("expires_in_sec") val expiresInSec: Long = 900
)

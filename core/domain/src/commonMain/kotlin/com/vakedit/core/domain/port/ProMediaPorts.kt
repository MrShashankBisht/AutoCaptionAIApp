package com.vakedit.core.domain.port

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.BeatMarker
import com.vakedit.core.domain.model.CaptionWord
import com.vakedit.core.domain.model.ReverseAudioMode
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.Flow

data class OfflineTranscriptionResult(
    val segments: List<TranscribedSegment>,
    val languageCode: String = "en",
    val engineUsed: String = "on-device"
)

data class TranscribedSegment(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val words: List<CaptionWord>
)

interface OfflineCaptionPort {
    suspend fun transcribeOffline(
        sourceUri: String,
        sourceStartMs: Long = 0L,
        sourceDurationMs: Long? = null,
        languageMode: String = "auto",
        onStatusUpdate: (String) -> Unit = {}
    ): Result<OfflineTranscriptionResult>
}

data class SilenceCutCandidate(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val reason: String, // "Silence" or "Filler: \"um\""
    val isSelected: Boolean = true
)

interface SilenceDetectorPort {
    suspend fun detectSilenceAndFillers(
        project: VideoProject,
        silenceThresholdDb: Float = -35f,
        minSilenceDurationMs: Long = 700L
    ): Result<List<SilenceCutCandidate>>
}

interface BeatDetectorPort {
    suspend fun detectBeats(
        audioUri: String,
        timelineOffsetMs: Long = 0L,
        sourceStartMs: Long = 0L,
        durationMs: Long? = null
    ): Result<List<BeatMarker>>
}

interface ProxyGeneratorPort {
    fun generateProxy(
        sourceUri: String,
        clipId: String,
        targetHeightPx: Int = 720
    ): Flow<ProxyProgress>
}

sealed interface ProxyProgress {
    data class Running(val progress: Float) : ProxyProgress
    data class Completed(val proxyUri: String) : ProxyProgress
    data class Failed(val reason: String) : ProxyProgress
}

interface ReverseVideoPort {
    suspend fun reverseClip(
        sourceUri: String,
        clipId: String,
        trimStartMs: Long,
        trimEndMs: Long,
        audioMode: ReverseAudioMode,
        onProgress: (Float) -> Unit = {}
    ): Result<String>
}

interface FreezeFramePort {
    suspend fun extractFreezeFrame(
        sourceUri: String,
        positionMs: Long,
        outputId: String
    ): Result<String>
}

interface VoiceoverRecorderPort {
    val isRecording: Boolean
    suspend fun startRecording(outputId: String): Result<Unit>
    suspend fun stopRecording(): Result<ExtractedAudioResult>
    fun currentAmplitude(): Float
}

interface TextToSpeechPort {
    suspend fun synthesizeToAudioFile(
        text: String,
        outputId: String,
        pitch: Float = 1.0f,
        rate: Float = 1.0f
    ): Result<ExtractedAudioResult>
}

enum class ExportFormat(val extension: String, val displayName: String) {
    MP4_H264("mp4", "MP4 (H.264)"),
    MP4_H265("mp4", "MP4 (H.265 / HEVC)"),
    GIF("gif", "Animated GIF"),
    MP3("mp3", "Audio MP3"),
    WAV("wav", "Audio WAV (PCM)"),
    WEBM_ALPHA("webm", "WebM (Alpha)")
}

data class BatchExportItem(
    val id: String,
    val aspectRatio: AspectRatio,
    val format: ExportFormat = ExportFormat.MP4_H264,
    val resolution: ExportResolution = ExportResolution.FHD_1080P,
    val fps: ExportFps = ExportFps.FPS_30,
    val smartReframe: Boolean = true
)

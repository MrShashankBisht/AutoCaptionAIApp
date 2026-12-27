package com.vakedit.core.mediaengine.preview

import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.CropMode
import kotlinx.coroutines.flow.StateFlow

/**
 * Internal media-engine contract for an interactive preview session.
 *
 * The editor continues to depend on the stable domain VideoPlayerPort. Platform composition
 * code may use this contract to coordinate the next-generation preview pipeline without leaking
 * Android surfaces, codecs, EGL objects, or Media3 classes into common code.
 */
interface PreviewEngine {
    val state: StateFlow<PreviewEngineState>

    /** Opens or replaces the project loaded by this preview session. */
    suspend fun open(project: VideoProject)

    /** Applies a new immutable project snapshot without requiring a new session. */
    suspend fun updateProject(project: VideoProject)

    /** Attaches an opaque platform output surface to this preview session. */
    suspend fun attachOutput(output: PreviewOutputHandle)

    /** Detaches an output without closing the preview session. */
    suspend fun detachOutput(outputId: String)

    /** Moves the preview clock to a timeline position in microseconds. */
    suspend fun seekTo(positionUs: Long)

    fun play()
    fun pause()
    fun setMuted(muted: Boolean)

    /** Releases session resources. The owning platform output may have a separate lifecycle. */
    suspend fun close()
}

/** Observable state published by a preview engine implementation. */
data class PreviewEngineState(
    val positionUs: Long = 0L,
    val durationUs: Long = 0L,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val renderedFrames: Long = 0L,
    val droppedFrames: Long = 0L,
    val activeClipIds: List<String> = emptyList(),
    val aspectRatio: AspectRatio = AspectRatio.RATIO_9_16,
    val cropMode: CropMode = CropMode.CROP,
    val error: PreviewEngineError? = null
)

/** Stable, platform-neutral error information for preview diagnostics. */
data class PreviewEngineError(
    val code: PreviewEngineErrorCode,
    val message: String,
    val isRecoverable: Boolean
)

enum class PreviewEngineErrorCode {
    PROJECT_NOT_OPEN,
    INVALID_TIMELINE_POSITION,
    DECODER_INITIALIZATION_FAILED,
    DECODER_RUNTIME_FAILED,
    RENDERER_INITIALIZATION_FAILED,
    RENDERER_RUNTIME_FAILED,
    AUDIO_INITIALIZATION_FAILED,
    AUDIO_RUNTIME_FAILED,
    OUTPUT_UNAVAILABLE,
    RESOURCE_EXHAUSTED,
    UNKNOWN
}

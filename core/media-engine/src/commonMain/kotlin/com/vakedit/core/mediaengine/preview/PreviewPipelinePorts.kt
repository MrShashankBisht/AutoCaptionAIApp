package com.vakedit.core.mediaengine.preview

import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.mediaengine.timeline.TimelineFramePlan
import kotlinx.coroutines.flow.StateFlow

/**
 * Platform-neutral decoder contracts used by the advanced preview pipeline.
 *
 * A frame token identifies a platform-owned decoded frame. Android implementations keep the
 * associated SurfaceTexture / GL texture details private to androidMain.
 */
interface VideoDecoderFactory {
    suspend fun create(configuration: VideoDecoderConfiguration): VideoDecoderSession
}

data class VideoDecoderConfiguration(
    val sourceUri: String,
    val trimStartUs: Long,
    val trimEndUs: Long,
    val isOverlay: Boolean = false
)

interface VideoDecoderSession {
    val latestFrame: StateFlow<DecodedVideoFrame?>

    suspend fun prepare()
    suspend fun seekTo(positionUs: Long)
    fun start()
    fun stop()
    suspend fun release()
}

data class DecodedVideoFrame(
    val token: Long,
    val presentationTimeUs: Long,
    val width: Int,
    val height: Int,
    val generation: Long
)

/**
 * Renderer contract. Output handles are opaque identifiers; platform surface objects must never
 * cross into commonMain. All implementations must serialize graphics work on their render thread.
 */
interface GpuPreviewRenderer {
    suspend fun initialize()
    suspend fun attachOutput(output: PreviewOutputHandle)
    suspend fun detachOutput(outputId: String)
    suspend fun render(
        plan: TimelineFramePlan,
        decodedFrames: Map<String, DecodedVideoFrame>
    )
    suspend fun release()
}

data class PreviewOutputHandle(
    val id: String,
    val widthPx: Int,
    val heightPx: Int
) {
    init {
        require(id.isNotBlank()) { "Preview output id must not be blank" }
        require(widthPx > 0) { "Preview output width must be positive" }
        require(heightPx > 0) { "Preview output height must be positive" }
    }
}

/** Audio engine contract kept separate from video decoding and GPU rendering. */
interface PreviewAudioMixer {
    suspend fun configure(clips: List<AudioClip>)
    suspend fun seekTo(positionUs: Long)
    fun play()
    fun pause()
    fun setMuted(muted: Boolean)
    suspend fun release()
}

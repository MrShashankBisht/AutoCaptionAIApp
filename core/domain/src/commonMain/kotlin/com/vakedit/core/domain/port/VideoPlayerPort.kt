package com.vakedit.core.domain.port

import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.StateFlow

data class PlaybackState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val isBuffering: Boolean = false,
    val activeClipId: String? = null
)

interface VideoPlayerPort {
    val playbackState: StateFlow<PlaybackState>

    /** Binds or updates the playback timeline from the immutable [VideoProject] snapshot. */
    suspend fun loadProject(project: VideoProject)

    /** Applies live non-destructive preview updates (LUT intensity, text transforms, volume) without full reload when possible. */
    suspend fun updateLiveParameters(project: VideoProject)

    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setMuted(muted: Boolean)
    fun release()
}

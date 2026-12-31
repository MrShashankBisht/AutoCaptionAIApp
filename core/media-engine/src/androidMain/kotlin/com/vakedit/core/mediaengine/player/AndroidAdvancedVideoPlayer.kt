package com.vakedit.core.mediaengine.player

import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.mediaengine.preview.PreviewEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Compatibility adapter that exposes the advanced preview engine through the existing editor port.
 * It allows the editor ViewModel to migrate without depending on Android codecs or EGL types.
 */
class AndroidAdvancedVideoPlayer(
    val previewEngine: PreviewEngine
) : VideoPlayerPort {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()
    override val isApplyingVideoEffects: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override val handlesMainClipTransformInRenderer: Boolean = true

    init {
        scope.launch {
            previewEngine.state.collect { state ->
                _playbackState.value = PlaybackState(
                    isPlaying = state.isPlaying,
                    positionMs = state.positionUs / 1_000L,
                    totalDurationMs = state.durationUs / 1_000L,
                    isBuffering = state.isBuffering,
                    activeClipId = state.activeClipIds.firstOrNull()
                )
            }
        }
    }

    override suspend fun loadProject(project: VideoProject) {
        previewEngine.open(project)
    }

    override suspend fun updateLiveParameters(project: VideoProject) {
        previewEngine.updateProject(project)
    }

    override fun play() {
        previewEngine.play()
    }

    override fun pause() {
        previewEngine.pause()
    }

    override fun seekTo(positionMs: Long) {
        scope.launch {
            previewEngine.seekTo(positionMs.coerceAtLeast(0L) * 1_000L)
        }
    }

    override fun setMuted(muted: Boolean) {
        previewEngine.setMuted(muted)
    }

    override fun release() {
        scope.launch {
            try {
                previewEngine.close()
            } finally {
                scope.cancel()
            }
        }
    }
}

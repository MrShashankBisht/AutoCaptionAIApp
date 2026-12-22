package com.vakedit.previewcatalog.fake

import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * In-memory [VideoPlayerPort] for isolated `:preview-catalog` rendering without hardware codecs.
 */
class FakeVideoPlayerPort(
    private val speedCurveEvaluator: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : VideoPlayerPort {

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()
    override val isApplyingVideoEffects: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    private var currentProject: VideoProject? = null
    private var tickerJob: Job? = null
    var isMuted: Boolean = false
        private set

    override suspend fun loadProject(project: VideoProject) {
        currentProject = project
        val totalMs = computeProjectDurationMs(project)
        val firstClipId = project.clips.firstOrNull()?.id
        _playbackState.update { current ->
            current.copy(
                positionMs = current.positionMs.coerceIn(0L, totalMs),
                totalDurationMs = totalMs,
                isBuffering = false,
                activeClipId = firstClipId
            )
        }
    }

    override suspend fun updateLiveParameters(project: VideoProject) {
        currentProject = project
        val totalMs = computeProjectDurationMs(project)
        _playbackState.update { current ->
            val clampedPos = current.positionMs.coerceIn(0L, totalMs)
            current.copy(
                positionMs = clampedPos,
                totalDurationMs = totalMs,
                activeClipId = resolveActiveClipId(project, clampedPos)
            )
        }
    }

    override fun play() {
        if (_playbackState.value.totalDurationMs <= 0L) return
        _playbackState.update { it.copy(isPlaying = true) }
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && _playbackState.value.isPlaying) {
                delay(TICK_INTERVAL_MS)
                _playbackState.update { state ->
                    val nextPos = state.positionMs + TICK_INTERVAL_MS
                    if (nextPos >= state.totalDurationMs) {
                        state.copy(
                            isPlaying = false,
                            positionMs = state.totalDurationMs,
                            activeClipId = resolveActiveClipId(currentProject, state.totalDurationMs)
                        )
                    } else {
                        state.copy(
                            positionMs = nextPos,
                            activeClipId = resolveActiveClipId(currentProject, nextPos)
                        )
                    }
                }
            }
        }
    }

    override fun pause() {
        tickerJob?.cancel()
        tickerJob = null
        _playbackState.update { it.copy(isPlaying = false) }
    }

    override fun seekTo(positionMs: Long) {
        _playbackState.update { state ->
            val clamped = positionMs.coerceIn(0L, state.totalDurationMs)
            state.copy(
                positionMs = clamped,
                activeClipId = resolveActiveClipId(currentProject, clamped)
            )
        }
    }

    override fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    override fun release() {
        pause()
        scope.cancel()
    }

    private fun computeProjectDurationMs(project: VideoProject): Long =
        speedCurveEvaluator.totalProjectDurationMs(project)

    private fun resolveActiveClipId(project: VideoProject?, positionMs: Long): String? {
        val clips = project?.clips ?: return null
        if (clips.isEmpty()) return null
        var elapsed = 0L
        for (clip in clips) {
            val clipDur = speedCurveEvaluator.calculateEffectiveDurationMs(clip)
            if (positionMs <= elapsed + clipDur) {
                return clip.id
            }
            elapsed += clipDur
        }
        return clips.last().id
    }

    private companion object {
        const val TICK_INTERVAL_MS = 33L
    }
}

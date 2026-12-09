package com.weshot.core.mediaengine.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.weshot.core.domain.model.AudioClip
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoOverlay
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.PlaybackState
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.mediaengine.asset.OfflineAssetResolver
import com.weshot.core.mediaengine.lut.AndroidLutEffectFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Jetpack Media3 [ExoPlayer] implementation of [VideoPlayerPort].
 * Runs player commands on the Main looper, applies real-time `.cube` 3D LUTs and
 * aspect ratio effects, updates dynamic speed curve rates, and syncs companion audio clips.
 */
@OptIn(UnstableApi::class)
class AndroidVideoPlayer(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver,
    private val lutEffectFactory: AndroidLutEffectFactory,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : VideoPlayerPort {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    internal val exoPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private val companionAudioPlayers = mutableMapOf<String, ExoPlayer>()
    private val companionAudioSignatures = mutableMapOf<String, String>()
    private val overlayVideoPlayers = mutableMapOf<String, ExoPlayer>()
    private val overlaySignatures = mutableMapOf<String, String>()
    private val overlayFilterKeys = mutableMapOf<String, String>()

    private val _overlayRevision = MutableStateFlow(0)
    internal val overlayRevision: StateFlow<Int> = _overlayRevision.asStateFlow()

    internal fun getOverlayPlayer(overlayId: String): ExoPlayer? = overlayVideoPlayers[overlayId]

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private var currentProject: VideoProject? = null
    private var normalizedClips: List<VideoClip> = emptyList()
    private var isGloballyMuted: Boolean = false
    private var tickerJob: Job? = null
    private var lastAppliedFilterKey: String? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startTicker()
            } else {
                stopTicker()
                pauseCompanionAudio()
                pauseOverlayVideos()
            }
            syncPlaybackSnapshot()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                pauseCompanionAudio()
                pauseOverlayVideos()
            }
            syncPlaybackSnapshot()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            applyEffectsForCurrentClip()
            syncPlaybackSnapshot()
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    override suspend fun loadProject(project: VideoProject) {
        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        val resolvedUris = syncedClips.map { clip ->
            assetResolver.resolveLocalFileUri(clip.sourceUri) ?: clip.sourceUri
        }
        val audioUris = project.audioClips.associate { audio ->
            audio.id to (assetResolver.resolveLocalFileUri(audio.assetPath) ?: audio.assetPath)
        }
        val overlayUris = project.videoOverlays.associate { overlay ->
            overlay.id to (assetResolver.resolveLocalFileUri(overlay.sourceUri) ?: overlay.sourceUri)
        }

        withContext(Dispatchers.Main.immediate) {
            currentProject = project.copy(clips = syncedClips)
            normalizedClips = syncedClips

            val mediaItems = syncedClips.mapIndexed { index, clip ->
                MediaItem.Builder()
                    .setMediaId(clip.id)
                    .setUri(resolvedUris[index])
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.trimStartMs)
                            .setEndPositionMs(clip.trimEndMs)
                            .build()
                    )
                    .build()
            }

            lastAppliedFilterKey = null
            applyEffectsForCurrentClip(force = true)

            if (mediaItems.isEmpty()) {
                exoPlayer.clearMediaItems()
            } else {
                exoPlayer.setMediaItems(mediaItems, /* resetPosition = */ true)
                exoPlayer.prepare()
            }

            syncCompanionAudioPlayers(project.audioClips, audioUris)
            syncOverlayVideoPlayers(project.videoOverlays, overlayUris)
            syncOverlayVideoState(timelinePositionMs(), shouldPlay = exoPlayer.isPlaying)
            syncPlaybackSnapshot()
        }
    }

    override suspend fun updateLiveParameters(project: VideoProject) {
        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        val audioUris = project.audioClips.associate { audio ->
            audio.id to (assetResolver.resolveLocalFileUri(audio.assetPath) ?: audio.assetPath)
        }
        val overlayUris = project.videoOverlays.associate { overlay ->
            overlay.id to (assetResolver.resolveLocalFileUri(overlay.sourceUri) ?: overlay.sourceUri)
        }

        withContext(Dispatchers.Main.immediate) {
            val previousClips = normalizedClips
            val structureChanged = previousClips.size != syncedClips.size ||
                previousClips.zip(syncedClips).any { (a, b) ->
                    a.sourceUri != b.sourceUri || a.trimStartMs != b.trimStartMs || a.trimEndMs != b.trimEndMs
                }

            if (structureChanged) {
                val savedPos = _playbackState.value.positionMs
                loadProject(project)
                seekTo(savedPos)
                return@withContext
            }

            currentProject = project.copy(clips = syncedClips)
            normalizedClips = syncedClips
            applyEffectsForCurrentClip(force = false)
            applyClipAudioAndSpeed()
            syncCompanionAudioPlayers(project.audioClips, audioUris)
            syncOverlayVideoPlayers(project.videoOverlays, overlayUris)
            syncOverlayVideoState(timelinePositionMs(), shouldPlay = exoPlayer.isPlaying)
            syncPlaybackSnapshot()
        }
    }

    override fun play() {
        scope.launch {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0, 0L)
            }
            exoPlayer.playWhenReady = true
            exoPlayer.play()
            val pos = timelinePositionMs()
            syncCompanionAudioState(pos, shouldPlay = true)
            syncOverlayVideoState(pos, shouldPlay = true)
            syncPlaybackSnapshot()
        }
    }

    override fun pause() {
        scope.launch {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
            pauseCompanionAudio()
            pauseOverlayVideos()
            syncPlaybackSnapshot()
        }
    }

    override fun seekTo(positionMs: Long) {
        scope.launch {
            val clips = normalizedClips
            if (clips.isEmpty()) return@launch
            val totalDuration = evaluateSpeedCurve.totalProjectDurationMs(
                currentProject ?: return@launch
            )
            val clampedTimelineMs = positionMs.coerceIn(0L, totalDuration)

            var targetIndex = clips.lastIndex
            for (index in clips.indices) {
                val clip = clips[index]
                val clipEnd = clip.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                if (clampedTimelineMs <= clipEnd || index == clips.lastIndex) {
                    targetIndex = index
                    break
                }
            }

            val targetClip = clips[targetIndex]
            val effectiveOffset = (clampedTimelineMs - targetClip.timelineStartMs).coerceAtLeast(0L)
            val sourceOffsetMs = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(targetClip, effectiveOffset)

            exoPlayer.seekTo(targetIndex, sourceOffsetMs)
            applyEffectsForCurrentClip()
            syncCompanionAudioState(clampedTimelineMs, shouldPlay = exoPlayer.isPlaying)
            syncOverlayVideoState(clampedTimelineMs, shouldPlay = exoPlayer.isPlaying)
            syncPlaybackSnapshot()
        }
    }

    override fun setMuted(muted: Boolean) {
        scope.launch {
            isGloballyMuted = muted
            applyClipAudioAndSpeed()
            val pos = timelinePositionMs()
            syncCompanionAudioState(pos, shouldPlay = exoPlayer.isPlaying)
            syncOverlayVideoState(pos, shouldPlay = exoPlayer.isPlaying)
        }
    }

    override fun release() {
        stopTicker()
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        companionAudioPlayers.values.forEach { it.release() }
        companionAudioPlayers.clear()
        companionAudioSignatures.clear()
        overlayVideoPlayers.values.forEach { it.release() }
        overlayVideoPlayers.clear()
        overlaySignatures.clear()
        overlayFilterKeys.clear()
        scope.cancel()
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && exoPlayer.isPlaying) {
                applyClipAudioAndSpeed()
                val pos = timelinePositionMs()
                syncCompanionAudioState(pos, shouldPlay = true)
                syncOverlayVideoState(pos, shouldPlay = true)
                syncPlaybackSnapshot()
                delay(PLAYHEAD_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun applyEffectsForCurrentClip(force: Boolean = false) {
        val project = currentProject ?: return
        val clip = activeClip() ?: project.clips.firstOrNull()
        val filterKey = "${clip?.lutFilter?.name}_${clip?.lutIntensity}_${project.aspectRatio.name}_${project.cropMode.name}"
        if (!force && filterKey == lastAppliedFilterKey) return
        lastAppliedFilterKey = filterKey

        scope.launch {
            val effects = buildList<Effect> {
                if (clip != null) {
                    lutEffectFactory.createLutEffect(clip.lutFilter, clip.lutIntensity)?.let(::add)
                }
                lutEffectFactory.createAspectRatioEffect(project.aspectRatio, project.cropMode)?.let(::add)
            }
            exoPlayer.setVideoEffects(effects)
        }
    }

    private fun applyClipAudioAndSpeed() {
        val clip = activeClip() ?: return
        val clipVolume = if (isGloballyMuted || clip.isMuted) 0f else clip.volume
        exoPlayer.volume = clipVolume

        val sourceDuration = clip.sourceTrimmedDurationMs.coerceAtLeast(1L)
        val sourceOffset = exoPlayer.currentPosition.coerceIn(0L, sourceDuration)
        val normalizedTime = (sourceOffset.toFloat() / sourceDuration.toFloat()).coerceIn(0f, 1f)
        val speed = evaluateSpeedCurve.interpolateSpeed(clip.speedCurve, normalizedTime)
        if (kotlin.math.abs(exoPlayer.playbackParameters.speed - speed) > 0.02f) {
            exoPlayer.setPlaybackSpeed(speed)
        }
    }

    private fun syncCompanionAudioPlayers(
        audioClips: List<AudioClip>,
        resolvedUris: Map<String, String>
    ) {
        val activeIds = audioClips.mapTo(mutableSetOf()) { it.id }
        val removed = companionAudioPlayers.keys.filterNot { it in activeIds }
        removed.forEach { id ->
            companionAudioPlayers.remove(id)?.release()
            companionAudioSignatures.remove(id)
        }

        audioClips.forEach { audioClip ->
            val player = companionAudioPlayers.getOrPut(audioClip.id) {
                ExoPlayer.Builder(context).build()
            }
            val uri = resolvedUris[audioClip.id] ?: audioClip.assetPath
            val clipEnd = (audioClip.sourceStartMs + audioClip.durationMs)
                .coerceAtLeast(audioClip.sourceStartMs + AudioClip.MIN_DURATION_MS)
            val sig = "$uri|${audioClip.sourceStartMs}|$clipEnd"
            if (companionAudioSignatures[audioClip.id] != sig) {
                companionAudioSignatures[audioClip.id] = sig
                val item = MediaItem.Builder()
                    .setUri(uri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(audioClip.sourceStartMs)
                            .setEndPositionMs(clipEnd)
                            .build()
                    )
                    .build()
                player.setMediaItem(item)
                player.prepare()
            }
            player.volume = if (isGloballyMuted || audioClip.isMuted) 0f else audioClip.volume
        }
    }

    private fun syncCompanionAudioState(timelineMs: Long, shouldPlay: Boolean) {
        val audioClips = currentProject?.audioClips ?: return
        audioClips.forEach { audio ->
            val player = companionAudioPlayers[audio.id] ?: return@forEach
            val inWindow = timelineMs in audio.startMs until audio.endMs
            if (inWindow && shouldPlay) {
                val offsetInClip = (timelineMs - audio.startMs).coerceAtLeast(0L)
                if (kotlin.math.abs(player.currentPosition - offsetInClip) > AUDIO_DRIFT_TOLERANCE_MS) {
                    player.seekTo(offsetInClip)
                }
                player.volume = if (isGloballyMuted || audio.isMuted) 0f else computeAudioVolume(audio, offsetInClip)
                if (!player.isPlaying) {
                    player.play()
                }
            } else if (player.isPlaying) {
                player.pause()
            }
        }
    }

    private fun pauseCompanionAudio() {
        companionAudioPlayers.values.forEach { player ->
            if (player.isPlaying) player.pause()
        }
    }

    private fun syncOverlayVideoPlayers(
        overlays: List<VideoOverlay>,
        resolvedUris: Map<String, String>
    ) {
        var revisionChanged = false
        val activeIds = overlays.mapTo(mutableSetOf()) { it.id }
        val removed = overlayVideoPlayers.keys.filterNot { it in activeIds }
        removed.forEach { id ->
            overlayVideoPlayers.remove(id)?.release()
            overlaySignatures.remove(id)
            overlayFilterKeys.remove(id)
            revisionChanged = true
        }

        overlays.forEach { overlay ->
            val isNew = !overlayVideoPlayers.containsKey(overlay.id)
            val player = overlayVideoPlayers.getOrPut(overlay.id) {
                revisionChanged = true
                ExoPlayer.Builder(context).build()
            }
            if (isNew) revisionChanged = true
            val uri = resolvedUris[overlay.id] ?: overlay.sourceUri
            val sig = "$uri|${overlay.trimStartMs}|${overlay.trimEndMs}"
            if (overlaySignatures[overlay.id] != sig) {
                overlaySignatures[overlay.id] = sig
                val item = MediaItem.Builder()
                    .setMediaId(overlay.id)
                    .setUri(uri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(overlay.trimStartMs)
                            .setEndPositionMs(overlay.trimEndMs)
                            .build()
                    )
                    .build()
                player.setMediaItem(item)
                player.prepare()
            }

            val filterKey = "${overlay.lutFilter.name}_${overlay.lutIntensity}"
            if (overlayFilterKeys[overlay.id] != filterKey) {
                overlayFilterKeys[overlay.id] = filterKey
                scope.launch {
                    val effect = lutEffectFactory.createLutEffect(overlay.lutFilter, overlay.lutIntensity)
                    player.setVideoEffects(listOfNotNull(effect))
                }
            }

            player.volume = if (isGloballyMuted || overlay.isMuted) 0f else overlay.volume
        }

        if (revisionChanged) {
            _overlayRevision.value += 1
        }
    }

    private fun syncOverlayVideoState(timelineMs: Long, shouldPlay: Boolean) {
        val overlays = currentProject?.videoOverlays ?: return
        overlays.forEach { overlay ->
            val player = overlayVideoPlayers[overlay.id] ?: return@forEach
            val inWindow = timelineMs in overlay.timelineStartMs until overlay.timelineEndMs
            if (inWindow) {
                val offsetInOverlay = (timelineMs - overlay.timelineStartMs)
                    .coerceIn(0L, overlay.trimmedDurationMs)
                val tolerance = if (shouldPlay) AUDIO_DRIFT_TOLERANCE_MS else 40L
                if (kotlin.math.abs(player.currentPosition - offsetInOverlay) > tolerance) {
                    player.seekTo(offsetInOverlay)
                }
                player.volume = if (isGloballyMuted || overlay.isMuted) {
                    0f
                } else {
                    computeOverlayVolume(overlay, offsetInOverlay)
                }
                if (shouldPlay && !player.isPlaying) {
                    player.play()
                } else if (!shouldPlay && player.isPlaying) {
                    player.pause()
                }
            } else if (player.isPlaying) {
                player.pause()
            }
        }
    }

    private fun pauseOverlayVideos() {
        overlayVideoPlayers.values.forEach { player ->
            if (player.isPlaying) player.pause()
        }
    }

    private fun computeAudioVolume(audio: AudioClip, offsetMs: Long): Float {
        var factor = 1f
        if (audio.fadeInMs > 0L && offsetMs < audio.fadeInMs) {
            factor = (offsetMs.toFloat() / audio.fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = (audio.durationMs - offsetMs).coerceAtLeast(0L)
        if (audio.fadeOutMs > 0L && remaining < audio.fadeOutMs) {
            factor = minOf(factor, (remaining.toFloat() / audio.fadeOutMs.toFloat()).coerceIn(0f, 1f))
        }
        return (audio.volume * factor).coerceIn(0f, 1f)
    }

    private fun computeOverlayVolume(overlay: VideoOverlay, offsetMs: Long): Float {
        var factor = 1f
        if (overlay.fadeInMs > 0L && offsetMs < overlay.fadeInMs) {
            factor = (offsetMs.toFloat() / overlay.fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = (overlay.trimmedDurationMs - offsetMs).coerceAtLeast(0L)
        if (overlay.fadeOutMs > 0L && remaining < overlay.fadeOutMs) {
            factor = minOf(factor, (remaining.toFloat() / overlay.fadeOutMs.toFloat()).coerceIn(0f, 1f))
        }
        return (overlay.volume * factor).coerceIn(0f, 1f)
    }

    private fun activeClip(): VideoClip? {
        val index = exoPlayer.currentMediaItemIndex
        return if (index != C.INDEX_UNSET && index in normalizedClips.indices) {
            normalizedClips[index]
        } else {
            normalizedClips.firstOrNull()
        }
    }

    private fun timelinePositionMs(): Long {
        val clip = activeClip() ?: return 0L
        val sourceOffset = exoPlayer.currentPosition.coerceIn(0L, clip.sourceTrimmedDurationMs)
        val effectiveOffset = evaluateSpeedCurve.mapSourceOffsetToEffectiveOffsetMs(clip, sourceOffset)
        return clip.timelineStartMs + effectiveOffset
    }

    private fun syncPlaybackSnapshot() {
        val project = currentProject
        val total = project?.let { evaluateSpeedCurve.totalProjectDurationMs(it) } ?: 0L
        val clip = activeClip()
        _playbackState.value = PlaybackState(
            isPlaying = exoPlayer.isPlaying,
            positionMs = timelinePositionMs().coerceIn(0L, total),
            totalDurationMs = total,
            isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
            activeClipId = clip?.id
        )
    }

    private companion object {
        const val PLAYHEAD_POLL_INTERVAL_MS = 33L
        const val AUDIO_DRIFT_TOLERANCE_MS = 180L
    }
}

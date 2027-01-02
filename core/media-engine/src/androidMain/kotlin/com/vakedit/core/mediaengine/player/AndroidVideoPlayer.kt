package com.vakedit.core.mediaengine.player

import android.content.Context
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.AndroidLutEffectFactory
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Jetpack Media3 [ExoPlayer] implementation of [VideoPlayerPort].
 * Runs player commands on the Main looper, applies real-time `.cube` 3D LUTs,
 * exposes aspect/crop/video-size state for layout-based preview framing, updates dynamic
 * speed curve rates, and lazily manages overlay decoders to prevent codec/buffer exhaustion.
 */
@OptIn(UnstableApi::class)
class AndroidVideoPlayer(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver,
    private val lutEffectFactory: AndroidLutEffectFactory,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : VideoPlayerPort {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val playerMutex = Mutex()

    @Volatile
    private var isReleased: Boolean = false

    internal val exoPlayer: ExoPlayer = ExoPlayer.Builder(context).build()
    private val companionAudioPlayers = mutableMapOf<String, ExoPlayer>()
    private val companionAudioSignatures = mutableMapOf<String, String>()
    private val companionAudioLastSeekMs = mutableMapOf<String, Long>()

    private val overlayVideoPlayers = mutableMapOf<String, ExoPlayer>()
    private val overlayPreparedSignatures = mutableMapOf<String, String>()
    private val overlayFilterKeys = mutableMapOf<String, String>()
    private val overlayHasVideoSink = mutableMapOf<String, Boolean>()
    private val overlayLastSeekMs = mutableMapOf<String, Long>()

    private val _overlayRevision = MutableStateFlow(0)
    internal val overlayRevision: StateFlow<Int> = _overlayRevision.asStateFlow()

    private val _cropModeFlow = MutableStateFlow(CropMode.CROP)
    internal val cropModeFlow: StateFlow<CropMode> = _cropModeFlow.asStateFlow()

    private val _videoSizeFlow = MutableStateFlow(0 to 0)
    internal val videoSizeFlow: StateFlow<Pair<Int, Int>> = _videoSizeFlow.asStateFlow()

    internal fun getOverlayPlayer(overlayId: String): ExoPlayer? = overlayVideoPlayers[overlayId]

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _isApplyingVideoEffects = MutableStateFlow(false)
    override val isApplyingVideoEffects: StateFlow<Boolean> = _isApplyingVideoEffects.asStateFlow()

    private var currentProject: VideoProject? = null
    private var normalizedClips: List<VideoClip> = emptyList()
    private var resolvedOverlayUris: Map<String, String> = emptyMap()
    private var isGloballyMuted: Boolean = false
    private var tickerJob: Job? = null
    private var mainEffectsJob: Job? = null
    private var effectsGeneration: Long = 0L
    private var lastAppliedFilterKey: String? = null
    private var mainPlayerHasVideoSink: Boolean = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isReleased) return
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
            if (isReleased) return
            if (playbackState == Player.STATE_ENDED) {
                pauseCompanionAudio()
                pauseOverlayVideos()
            }
            syncPlaybackSnapshot()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            android.util.Log.e("VakEditPlayer", "onPlayerError code=${error.errorCodeName}", error)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (isReleased) return
            if (videoSize.width > 0 && videoSize.height > 0) {
                val displayWidth = (videoSize.width * videoSize.pixelWidthHeightRatio)
                    .toInt()
                    .coerceAtLeast(1)
                _videoSizeFlow.value = displayWidth to videoSize.height
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (isReleased) return
            applyEffectsForCurrentClip(force = false, debounceIntensity = false)
            syncPlaybackSnapshot()
        }
    }

    init {
        exoPlayer.addListener(playerListener)
    }

    override suspend fun loadProject(project: VideoProject) {
        if (isReleased) return
        playerMutex.withLock {
            if (isReleased) return
            loadProjectInternal(project)
        }
    }

    private suspend fun loadProjectInternal(project: VideoProject) {
        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        val resolvedUris = syncedClips.map { clip ->
            val effectiveSource = when {
                clip.isFreezeFrame && !clip.freezeFrameUri.isNullOrBlank() -> clip.freezeFrameUri!!
                clip.isReversed && !clip.reversedCacheUri.isNullOrBlank() -> clip.reversedCacheUri!!
                project.proxyModeEnabled &&
                    clip.proxyState == com.vakedit.core.domain.model.ProxyState.READY &&
                    !clip.proxyUri.isNullOrBlank() -> clip.proxyUri!!
                else -> clip.sourceUri
            }
            assetResolver.resolveLocalFileUri(effectiveSource) ?: effectiveSource
        }
        val audioUris = project.audioClips.associate { audio ->
            audio.id to (assetResolver.resolveLocalFileUri(audio.assetPath) ?: audio.assetPath)
        }
        val overlayUris = project.videoOverlays.associate { overlay ->
            overlay.id to (assetResolver.resolveLocalFileUri(overlay.sourceUri) ?: overlay.sourceUri)
        }

        withContext(Dispatchers.Main.immediate) {
            if (isReleased) return@withContext
            currentProject = project.copy(clips = syncedClips)
            normalizedClips = syncedClips
            resolvedOverlayUris = overlayUris
            _cropModeFlow.value = project.cropMode

            mainEffectsJob?.cancel()
            val firstClip = syncedClips.firstOrNull()
            val initialEffects = if (firstClip != null) {
                lutEffectFactory.createClipEffects(firstClip)
            } else {
                emptyList()
            }
            lastAppliedFilterKey = filterKeyFor(firstClip)
            if (initialEffects.isNotEmpty()) {
                mainPlayerHasVideoSink = true
                exoPlayer.setVideoEffects(initialEffects)
            } else if (mainPlayerHasVideoSink) {
                exoPlayer.setVideoEffects(emptyList())
            }

            val mediaItems = syncedClips.mapIndexed { index, clip ->
                val builder = MediaItem.Builder()
                    .setMediaId(clip.id)
                    .setUri(resolvedUris[index])
                if (clip.isFreezeFrame) {
                    builder.setImageDurationMs(clip.sourceTrimmedDurationMs)
                } else {
                    builder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.trimStartMs)
                            .setEndPositionMs(clip.trimEndMs)
                            .build()
                    )
                }
                builder.build()
            }

            if (mediaItems.isEmpty()) {
                exoPlayer.clearMediaItems()
            } else {
                exoPlayer.setMediaItems(mediaItems, /* resetPosition = */ true)
                exoPlayer.prepare()
            }

            syncCompanionAudioPlayers(project.audioClips, audioUris)
            syncOverlayVideoPlayers(project.videoOverlays)
            syncOverlayVideoState(timelinePositionMs(), shouldPlay = exoPlayer.isPlaying)
            syncPlaybackSnapshot()
        }
    }

    override suspend fun updateLiveParameters(project: VideoProject) {
        if (isReleased) return
        playerMutex.withLock {
            if (isReleased) return
            val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
            val previousClips = normalizedClips
            val structureChanged = previousClips.size != syncedClips.size ||
                previousClips.zip(syncedClips).any { (a, b) ->
                    a.sourceUri != b.sourceUri || a.trimStartMs != b.trimStartMs || a.trimEndMs != b.trimEndMs
                }

            if (structureChanged) {
                val savedPos = _playbackState.value.positionMs
                loadProjectInternal(project)
                seekToInternal(savedPos)
                return
            }

            val audioUris = project.audioClips.associate { audio ->
                audio.id to (assetResolver.resolveLocalFileUri(audio.assetPath) ?: audio.assetPath)
            }
            val overlayUris = project.videoOverlays.associate { overlay ->
                overlay.id to (assetResolver.resolveLocalFileUri(overlay.sourceUri) ?: overlay.sourceUri)
            }

            withContext(Dispatchers.Main.immediate) {
                if (isReleased) return@withContext
                val prevClip = activeClip()
                currentProject = project.copy(clips = syncedClips)
                normalizedClips = syncedClips
                resolvedOverlayUris = overlayUris
                _cropModeFlow.value = project.cropMode

                val currentClip = activeClip() ?: syncedClips.firstOrNull()
                val onlyLutIntensityChanged = prevClip != null &&
                    currentClip != null &&
                    prevClip.lutFilter == currentClip.lutFilter &&
                    prevClip.lutIntensity != currentClip.lutIntensity
                applyEffectsForCurrentClip(force = false, debounceIntensity = onlyLutIntensityChanged)
                applyClipAudioAndSpeed()
                syncCompanionAudioPlayers(project.audioClips, audioUris)
                syncOverlayVideoPlayers(project.videoOverlays)
                syncOverlayVideoState(timelinePositionMs(), shouldPlay = exoPlayer.isPlaying)
                syncPlaybackSnapshot()
            }
        }
    }

    override fun play() {
        if (isReleased) return
        scope.launch {
            if (isReleased) return@launch
            if (exoPlayer.playbackState == Player.STATE_IDLE && exoPlayer.mediaItemCount > 0) {
                exoPlayer.prepare()
            }
            val totalDuration = currentProject?.let { evaluateSpeedCurve.totalProjectDurationMs(it) } ?: 0L
            val currentPos = timelinePositionMs()
            if (exoPlayer.playbackState == Player.STATE_ENDED ||
                (totalDuration > 0L && currentPos >= (totalDuration - 50L).coerceAtLeast(0L))
            ) {
                seekToInternal(0L)
            }
            exoPlayer.playWhenReady = true
            exoPlayer.play()
            startTicker()
            val pos = timelinePositionMs()
            syncCompanionAudioState(pos, shouldPlay = true)
            syncOverlayVideoState(pos, shouldPlay = true)
            syncPlaybackSnapshot()
        }
    }

    override fun pause() {
        if (isReleased) return
        scope.launch {
            if (isReleased) return@launch
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
            pauseCompanionAudio()
            pauseOverlayVideos()
            syncPlaybackSnapshot()
        }
    }

    override fun seekTo(positionMs: Long) {
        if (isReleased) return
        scope.launch {
            if (isReleased) return@launch
            seekToInternal(positionMs)
        }
    }

    private fun seekToInternal(positionMs: Long) {
        if (isReleased) return
        val clips = normalizedClips
        if (clips.isEmpty()) return
        val totalDuration = evaluateSpeedCurve.totalProjectDurationMs(
            currentProject ?: return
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
        applyEffectsForCurrentClip(force = false, debounceIntensity = false)
        syncCompanionAudioState(clampedTimelineMs, shouldPlay = exoPlayer.isPlaying)
        syncOverlayVideoState(clampedTimelineMs, shouldPlay = exoPlayer.isPlaying)
        syncPlaybackSnapshot()
    }

    override fun setMuted(muted: Boolean) {
        if (isReleased) return
        scope.launch {
            if (isReleased) return@launch
            isGloballyMuted = muted
            applyClipAudioAndSpeed()
            val pos = timelinePositionMs()
            syncCompanionAudioState(pos, shouldPlay = exoPlayer.isPlaying)
            syncOverlayVideoState(pos, shouldPlay = exoPlayer.isPlaying)
        }
    }

    override fun release() {
        if (isReleased) return
        isReleased = true
        stopTicker()
        mainEffectsJob?.cancel()
        mainEffectsJob = null
        exoPlayer.removeListener(playerListener)
        exoPlayer.clearVideoSurface()
        exoPlayer.release()
        companionAudioPlayers.values.forEach { it.release() }
        companionAudioPlayers.clear()
        companionAudioSignatures.clear()
        companionAudioLastSeekMs.clear()
        overlayVideoPlayers.values.forEach {
            it.clearVideoSurface()
            it.release()
        }
        overlayVideoPlayers.clear()
        overlayPreparedSignatures.clear()
        overlayFilterKeys.clear()
        overlayHasVideoSink.clear()
        overlayLastSeekMs.clear()
        scope.cancel()
    }

    private fun startTicker() {
        if (isReleased || tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && !isReleased && exoPlayer.isPlaying) {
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

    private fun filterKeyFor(clip: VideoClip?): String =
        if (clip == null) {
            "NONE"
        } else {
            "${clip.id}_${clip.lutFilter.name}_${(clip.lutIntensity * 100f).toInt()}_" +
                "${clip.colorGrade.hashCode()}_${clip.effects.hashCode()}_" +
                "${clip.mask.hashCode()}_${clip.chromaKey.hashCode()}_" +
                "${clip.transitionOut.hashCode()}_${(clip.opacity * 100f).toInt()}_${clip.isHidden}"
        }

    private fun applyEffectsForCurrentClip(force: Boolean = false, debounceIntensity: Boolean = false) {
        if (isReleased) return
        val project = currentProject ?: return
        val clip = activeClip() ?: project.clips.firstOrNull()
        val filterKey = filterKeyFor(clip)
        if (!force && filterKey == lastAppliedFilterKey) return
        lastAppliedFilterKey = filterKey

        mainEffectsJob?.cancel()
        val generation = ++effectsGeneration
        val needsInitialSinkAttach = !mainPlayerHasVideoSink
        if (needsInitialSinkAttach || debounceIntensity) {
            _isApplyingVideoEffects.value = true
        }
        mainEffectsJob = scope.launch {
            try {
                if (debounceIntensity) {
                    delay(LUT_SLIDER_DEBOUNCE_MS)
                } else if (!needsInitialSinkAttach) {
                    // Coalesce rapid live drag updates (mask handles, sliders) to ~60fps
                    delay(16L)
                }
                if (isReleased) return@launch

                // LUT parsing and effect-stack construction can be CPU/asset-heavy.
                // Keep that work off the main looper so playback and the timeline ticker
                // continue to receive frames while a filter is being prepared.
                val targetEffects: List<Effect> = withContext(Dispatchers.Default) {
                    if (clip != null) lutEffectFactory.createClipEffects(clip) else emptyList()
                }
                if (isReleased) return@launch
                if (targetEffects.isEmpty() && !mainPlayerHasVideoSink) {
                    return@launch
                }

                if (!mainPlayerHasVideoSink) {
                    // First effect attachment: Media3 requires re-preparing so the VideoSink /
                    // DefaultVideoFrameProcessor pipeline is inserted before MediaCodec renders.
                    mainPlayerHasVideoSink = true
                    val savedIndex = exoPlayer.currentMediaItemIndex
                    val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val wasPlaying = exoPlayer.isPlaying
                    exoPlayer.stop()
                    exoPlayer.setVideoEffects(targetEffects)
                    exoPlayer.prepare()
                    if (savedIndex != C.INDEX_UNSET) {
                        exoPlayer.seekTo(savedIndex, savedPos)
                    } else {
                        exoPlayer.seekTo(savedPos)
                    }
                    exoPlayer.playWhenReady = wasPlaying
                } else {
                    exoPlayer.setVideoEffects(targetEffects)
                    if (!exoPlayer.isPlaying) {
                        // Force Media3 VideoFrameProcessor to re-render the paused frame with new uniforms.
                        val savedIndex = exoPlayer.currentMediaItemIndex
                        val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        if (savedIndex != C.INDEX_UNSET) {
                            exoPlayer.seekTo(savedIndex, savedPos)
                        } else {
                            exoPlayer.seekTo(savedPos)
                        }
                    }
                }
            } finally {
                if (generation == effectsGeneration) {
                    _isApplyingVideoEffects.value = false
                }
            }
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
        if (abs(exoPlayer.playbackParameters.speed - speed) > 0.02f) {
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
            companionAudioLastSeekMs.remove(id)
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
        val nowMs = SystemClock.elapsedRealtime()
        audioClips.forEach { audio ->
            val player = companionAudioPlayers[audio.id] ?: return@forEach
            val inWindow = timelineMs in audio.startMs until audio.endMs
            if (inWindow) {
                val offsetInClip = (timelineMs - audio.startMs).coerceAtLeast(0L)
                if (abs(player.playbackParameters.speed - 1.0f) > 0.02f) {
                    player.setPlaybackSpeed(1.0f)
                }
                val tolerance = if (shouldPlay) PLAYBACK_DRIFT_TOLERANCE_MS else 40L
                val lastSeek = companionAudioLastSeekMs[audio.id] ?: 0L
                val canSeek = !shouldPlay || (nowMs - lastSeek > DRIFT_SEEK_COOLDOWN_MS)
                if (abs(player.currentPosition - offsetInClip) > tolerance && canSeek) {
                    companionAudioLastSeekMs[audio.id] = nowMs
                    player.seekTo(offsetInClip)
                }
                player.volume = if (isGloballyMuted || audio.isMuted) 0f else computeAudioVolume(audio, offsetInClip)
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

    private fun pauseCompanionAudio() {
        companionAudioPlayers.values.forEach { player ->
            if (player.isPlaying) player.pause()
        }
    }

    private fun syncOverlayVideoPlayers(overlays: List<VideoOverlay>) {
        var revisionChanged = false
        val activeIds = overlays.mapTo(mutableSetOf()) { it.id }
        val removed = overlayVideoPlayers.keys.filterNot { it in activeIds }
        removed.forEach { id ->
            overlayVideoPlayers.remove(id)?.let {
                it.clearVideoSurface()
                it.release()
            }
            overlayPreparedSignatures.remove(id)
            overlayFilterKeys.remove(id)
            overlayHasVideoSink.remove(id)
            overlayLastSeekMs.remove(id)
            revisionChanged = true
        }

        overlays.forEach { overlay ->
            if (!overlayVideoPlayers.containsKey(overlay.id)) {
                overlayVideoPlayers[overlay.id] = ExoPlayer.Builder(context).build()
                revisionChanged = true
            }
        }

        if (revisionChanged) {
            _overlayRevision.value += 1
        }
    }

    private fun syncOverlayVideoState(timelineMs: Long, shouldPlay: Boolean) {
        val overlays = currentProject?.videoOverlays ?: return
        val nowMs = SystemClock.elapsedRealtime()

        overlays.forEach { overlay ->
            val player = overlayVideoPlayers[overlay.id] ?: return@forEach
            val effectiveDurationMs = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
            val overlayEndMs = overlay.timelineStartMs + effectiveDurationMs
            val inWindow = timelineMs in overlay.timelineStartMs..overlayEndMs
            if (inWindow) {
                val uri = resolvedOverlayUris[overlay.id] ?: overlay.sourceUri
                val sig = "$uri|${overlay.trimStartMs}|${overlay.trimEndMs}"
                val filterKey = "${overlay.lutFilter.name}_${(overlay.lutIntensity * 100f).toInt()}_" +
                    "${overlay.colorGrade.hashCode()}_${overlay.effects.hashCode()}_" +
                    "${overlay.mask.hashCode()}_${overlay.chromaKey.hashCode()}_" +
                    "${(overlay.opacity * 100f).toInt()}_${overlay.isHidden}"
                val mediaChanged = overlayPreparedSignatures[overlay.id] != sig
                val filterChanged = overlayFilterKeys[overlay.id] != filterKey

                if (mediaChanged || filterChanged) {
                    overlayPreparedSignatures[overlay.id] = sig
                    overlayFilterKeys[overlay.id] = filterKey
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

                    val needsSink = (overlay.lutFilter != LutFilter.NONE && overlay.lutIntensity > 0.001f) ||
                        !overlay.colorGrade.isIdentity() ||
                        overlay.effects.isNotEmpty() ||
                        overlay.mask.shape != com.vakedit.core.domain.model.MaskShape.NONE ||
                        overlay.chromaKey.enabled ||
                        overlay.opacity < 0.999f ||
                        overlay.isHidden
                    val hadSink = overlayHasVideoSink[overlay.id] == true
                    if (needsSink || hadSink) {
                        scope.launch {
                            if (isReleased) return@launch
                            val effectsList = lutEffectFactory.createOverlayEffects(overlay)
                            if (isReleased) return@launch
                            val activePlayer = overlayVideoPlayers[overlay.id] ?: return@launch
                            if (mediaChanged || !hadSink) {
                                overlayHasVideoSink[overlay.id] = true
                                activePlayer.stop()
                                activePlayer.setVideoEffects(effectsList)
                                activePlayer.setMediaItem(item)
                                activePlayer.prepare()
                            } else {
                                activePlayer.setVideoEffects(effectsList)
                            }
                            val effOffset = (timelineMs - overlay.timelineStartMs).coerceIn(0L, effectiveDurationMs)
                            val srcOffset = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(overlay, effOffset)
                            activePlayer.seekTo(srcOffset)
                            if (exoPlayer.isPlaying && timelineMs < overlayEndMs && !activePlayer.isPlaying) {
                                activePlayer.play()
                            }
                        }
                    } else {
                        player.setMediaItem(item)
                        player.prepare()
                    }
                }

                val offsetInOverlay = (timelineMs - overlay.timelineStartMs)
                    .coerceIn(0L, effectiveDurationMs)
                val sourceOffset = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(overlay, offsetInOverlay)
                val normTime = (sourceOffset.toFloat() / overlay.trimmedDurationMs.coerceAtLeast(1L).toFloat())
                    .coerceIn(0f, 1f)
                val overlaySpeed = evaluateSpeedCurve.interpolateSpeed(overlay.speedCurve, normTime)
                    .coerceIn(0.125f, 8.0f)
                if (abs(player.playbackParameters.speed - overlaySpeed) > 0.02f) {
                    player.setPlaybackSpeed(overlaySpeed)
                }
                val tolerance = if (shouldPlay) PLAYBACK_DRIFT_TOLERANCE_MS else 40L
                val lastSeek = overlayLastSeekMs[overlay.id] ?: 0L
                val canSeek = !shouldPlay || (nowMs - lastSeek > DRIFT_SEEK_COOLDOWN_MS)
                if (abs(player.currentPosition - sourceOffset) > tolerance && canSeek) {
                    overlayLastSeekMs[overlay.id] = nowMs
                    player.seekTo(sourceOffset)
                }
                player.volume = if (isGloballyMuted || overlay.isMuted) {
                    0f
                } else {
                    computeOverlayVolume(overlay, offsetInOverlay, effectiveDurationMs)
                }
                if (shouldPlay && timelineMs < overlayEndMs && !player.isPlaying) {
                    player.play()
                } else if ((!shouldPlay || timelineMs >= overlayEndMs) && player.isPlaying) {
                    player.pause()
                }
            } else {
                // Release hardware MediaCodec and BufferQueue slots while this overlay is offscreen.
                if (player.isPlaying) {
                    player.pause()
                }
                if (overlayPreparedSignatures.containsKey(overlay.id)) {
                    overlayPreparedSignatures.remove(overlay.id)
                    overlayFilterKeys.remove(overlay.id)
                    player.stop()
                    player.clearMediaItems()
                }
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

    private fun computeOverlayVolume(
        overlay: VideoOverlay,
        offsetMs: Long,
        effectiveDurationMs: Long
    ): Float {
        var factor = 1f
        if (overlay.fadeInMs > 0L && offsetMs < overlay.fadeInMs) {
            factor = (offsetMs.toFloat() / overlay.fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = (effectiveDurationMs - offsetMs).coerceAtLeast(0L)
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
        val isEffectivelyPlaying = exoPlayer.isPlaying ||
            (exoPlayer.playWhenReady && exoPlayer.playbackState == Player.STATE_BUFFERING)
        _playbackState.value = PlaybackState(
            isPlaying = isEffectivelyPlaying,
            positionMs = timelinePositionMs().coerceIn(0L, total),
            totalDurationMs = total,
            isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
            activeClipId = clip?.id
        )
    }

    private companion object {
        const val PLAYHEAD_POLL_INTERVAL_MS = 33L
        const val PLAYBACK_DRIFT_TOLERANCE_MS = 320L
        const val DRIFT_SEEK_COOLDOWN_MS = 450L
        const val LUT_SLIDER_DEBOUNCE_MS = 140L
    }
}

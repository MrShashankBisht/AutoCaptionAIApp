package com.vakedit.core.mediaengine.player

import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.IosCubeLutBuilder
import com.vakedit.core.mediaengine.lut.IosTransitionCompositor
import com.vakedit.core.mediaengine.timeline.TransitionTimelineMath
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.interpretObjCPointer
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.readValue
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
import platform.AVFoundation.AVAsset
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableAudioMix
import platform.AVFoundation.AVMutableAudioMixInputParameters
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVVideoComposition
import platform.AVFoundation.addMutableTrackWithMediaType
import platform.AVFoundation.asset
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.rate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.setAudioMix
import platform.AVFoundation.setRate
import platform.AVFoundation.setVideoComposition
import platform.AVFoundation.setVolume
import platform.AVFoundation.tracksWithMediaType
import platform.AVFoundation.videoCompositionWithAsset
import platform.CoreImage.CIFilter
import platform.CoreImage.CIImage
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSURL
import platform.Foundation.setValue
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * AVFoundation + CoreImage implementation of [VideoPlayerPort].
 * Builds an [AVMutableComposition] timeline with [AVVideoComposition] applying real-time
 * `.cube` 3D LUTs via `CIFilter.colorCubeWithColorSpace`, aspect-ratio framing, dynamic
 * speed curve playback rates, and synchronized companion audio tracks.
 */
@OptIn(ExperimentalForeignApi::class)
class IosVideoPlayer(
    private val assetResolver: OfflineAssetResolver,
    private val lutBuilder: IosCubeLutBuilder,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : VideoPlayerPort {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    internal val avPlayer: AVPlayer = AVPlayer()
    private val companionAudioPlayers = mutableMapOf<String, AVPlayer>()
    private val companionAudioPlaying = mutableSetOf<String>()
    private val overlayVideoPlayers = mutableMapOf<String, AVPlayer>()
    private val overlayPlayingIds = mutableSetOf<String>()
    private val overlaySignatures = mutableMapOf<String, String>()
    private val overlayFilterKeys = mutableMapOf<String, String>()

    private val _overlayRevision = MutableStateFlow(0)
    internal val overlayRevision: StateFlow<Int> = _overlayRevision.asStateFlow()

    internal fun getOverlayPlayer(overlayId: String): AVPlayer? = overlayVideoPlayers[overlayId]

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _isApplyingVideoEffects = MutableStateFlow(false)
    override val isApplyingVideoEffects: StateFlow<Boolean> = _isApplyingVideoEffects.asStateFlow()

    private var currentProject: VideoProject? = null
    private var normalizedClips: List<VideoClip> = emptyList()
    private var clipSourceRangesMs: List<Pair<Long, Long>> = emptyList()
    private var isGloballyMuted: Boolean = false
    private var isPlayingFlag: Boolean = false
    private var tickerJob: Job? = null

    override suspend fun loadProject(project: VideoProject) {
        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        if (syncedClips.isEmpty()) {
            withContext(Dispatchers.Main) {
                currentProject = project.copy(clips = emptyList())
                normalizedClips = emptyList()
                clipSourceRangesMs = emptyList()
                avPlayer.replaceCurrentItemWithPlayerItem(null)
                syncPlaybackSnapshot()
            }
            return
        }

        val resolvedAssets = syncedClips.map { clip ->
            assetResolver.resolveAvAsset(clip.sourceUri)
        }
        val lutFilters = syncedClips.map { clip ->
            lutBuilder.createColorCubeFilter(clip.lutFilter, clip.lutIntensity)
        }
        val audioUrls = project.audioClips.associate { audio ->
            val resolved = assetResolver.resolveLocalFileUri(audio.assetPath) ?: audio.assetPath
            audio.id to resolved
        }
        val overlayAssets = project.videoOverlays.associate { overlay ->
            overlay.id to assetResolver.resolveAvAsset(overlay.sourceUri)
        }
        val overlayFilters = project.videoOverlays.associate { overlay ->
            overlay.id to lutBuilder.createColorCubeFilter(overlay.lutFilter, overlay.lutIntensity)
        }

        val composition = AVMutableComposition()
        val videoTrack = composition.addMutableTrackWithMediaType(AVMediaTypeVideo, preferredTrackID = 0)
        val audioTrack = composition.addMutableTrackWithMediaType(AVMediaTypeAudio, preferredTrackID = 0)

        val sourceRanges = ArrayList<Pair<Long, Long>>(syncedClips.size)
        var cursorMs = 0L

        syncedClips.forEachIndexed { index, clip ->
            val sourceAsset = resolvedAssets[index]
            val clipLenMs = clip.sourceTrimmedDurationMs
            if (sourceAsset != null && videoTrack != null) {
                val srcVideoTrack = sourceAsset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack
                val timeRange = CMTimeRangeMake(
                    start = CMTimeMake(clip.trimStartMs, 1000),
                    duration = CMTimeMake(clipLenMs, 1000)
                )
                val insertAt = CMTimeMake(cursorMs, 1000)
                if (srcVideoTrack != null) {
                    videoTrack.insertTimeRange(timeRange, ofTrack = srcVideoTrack, atTime = insertAt, error = null)
                    if (index == 0) {
                        videoTrack.setPreferredTransform(srcVideoTrack.preferredTransform)
                    }
                }
                val srcAudioTrack = sourceAsset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack
                if (srcAudioTrack != null && audioTrack != null) {
                    audioTrack.insertTimeRange(timeRange, ofTrack = srcAudioTrack, atTime = insertAt, error = null)
                }
            }
            sourceRanges.add(cursorMs to (cursorMs + clipLenMs))
            cursorMs += clipLenMs
        }

        val projectSnapshot = project.copy(clips = syncedClips)
        val transitionWindows = TransitionTimelineMath.computeTransitionWindows(syncedClips, evaluateSpeedCurve)
        val incomingFrameGenerators = transitionWindows.associate { win ->
            win.leftIndex to resolvedAssets.getOrNull(win.rightIndex)?.let { asset ->
                AVAssetImageGenerator(asset = asset).apply {
                    appliesPreferredTrackTransform = true
                    requestedTimeToleranceBefore = kCMTimeZero.readValue()
                    requestedTimeToleranceAfter = kCMTimeZero.readValue()
                }
            }
        }
        val videoComposition = buildVideoComposition(
            asset = composition,
            project = projectSnapshot,
            sourceRanges = sourceRanges,
            lutFilters = lutFilters,
            transitionWindows = transitionWindows,
            incomingFrameGenerators = incomingFrameGenerators
        )

        val audioMix = if (audioTrack != null) {
            val params = AVMutableAudioMixInputParameters.audioMixInputParametersWithTrack(audioTrack)
            val firstClip = syncedClips.firstOrNull()
            val vol = if (isGloballyMuted || firstClip?.isMuted == true) 0f else (firstClip?.volume ?: 1f)
            params.setVolume(vol, atTime = kCMTimeZero.readValue())
            transitionWindows.forEach { win ->
                val outClip = syncedClips.getOrNull(win.leftIndex)
                val inClip = syncedClips.getOrNull(win.rightIndex)
                val leftRange = sourceRanges.getOrNull(win.leftIndex)
                val rightRange = sourceRanges.getOrNull(win.rightIndex)
                if (outClip != null && leftRange != null && !isGloballyMuted && !outClip.isMuted) {
                    val cutCompMs = leftRange.second
                    val fadeOutDur = (win.cutPositionMs - win.windowStartMs).coerceIn(25L, leftRange.second - leftRange.first)
                    params.setVolumeRampFromStartVolume(
                        startVolume = outClip.volume,
                        toEndVolume = 0f,
                        timeRange = CMTimeRangeMake(CMTimeMake((cutCompMs - fadeOutDur).coerceAtLeast(0L), 1000), CMTimeMake(fadeOutDur, 1000))
                    )
                }
                if (inClip != null && rightRange != null && !isGloballyMuted && !inClip.isMuted) {
                    val cutCompMs = rightRange.first
                    val fadeInDur = (win.windowEndMs - win.cutPositionMs).coerceIn(25L, rightRange.second - rightRange.first)
                    params.setVolumeRampFromStartVolume(
                        startVolume = 0f,
                        toEndVolume = inClip.volume,
                        timeRange = CMTimeRangeMake(CMTimeMake(cutCompMs, 1000), CMTimeMake(fadeInDur, 1000))
                    )
                }
            }
            AVMutableAudioMix().apply {
                setInputParameters(listOf(params))
            }
        } else {
            null
        }

        withContext(Dispatchers.Main) {
            currentProject = projectSnapshot
            normalizedClips = syncedClips
            clipSourceRangesMs = sourceRanges
            val item = AVPlayerItem(asset = composition).apply {
                setVideoComposition(videoComposition)
                setAudioMix(audioMix)
            }
            avPlayer.replaceCurrentItemWithPlayerItem(item)
            syncCompanionAudioPlayers(project.audioClips, audioUrls)
            syncOverlayVideoPlayers(project.videoOverlays, overlayAssets, overlayFilters)
            syncOverlayVideoState(timelinePositionMs(), shouldPlay = isPlayingFlag)
            syncPlaybackSnapshot()
        }
    }

    override suspend fun updateLiveParameters(project: VideoProject) {
        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        val previousClips = normalizedClips
        val structureChanged = previousClips.size != syncedClips.size ||
            previousClips.zip(syncedClips).any { (a, b) ->
                a.sourceUri != b.sourceUri || a.trimStartMs != b.trimStartMs || a.trimEndMs != b.trimEndMs
            }

        if (structureChanged) {
            val savedPos = _playbackState.value.positionMs
            loadProject(project)
            seekTo(savedPos)
            return
        }

        val lutFilters = syncedClips.map { clip ->
            lutBuilder.createColorCubeFilter(clip.lutFilter, clip.lutIntensity)
        }
        val audioUrls = project.audioClips.associate { audio ->
            val resolved = assetResolver.resolveLocalFileUri(audio.assetPath) ?: audio.assetPath
            audio.id to resolved
        }
        val overlayAssets = project.videoOverlays.associate { overlay ->
            overlay.id to assetResolver.resolveAvAsset(overlay.sourceUri)
        }
        val overlayFilters = project.videoOverlays.associate { overlay ->
            overlay.id to lutBuilder.createColorCubeFilter(overlay.lutFilter, overlay.lutIntensity)
        }

        withContext(Dispatchers.Main) {
            val updatedProject = project.copy(clips = syncedClips)
            currentProject = updatedProject
            normalizedClips = syncedClips

            val currentItem = avPlayer.currentItem
            val asset = currentItem?.asset
            if (currentItem != null && asset != null) {
                currentItem.setVideoComposition(
                    buildVideoComposition(
                        asset = asset,
                        project = updatedProject,
                        sourceRanges = clipSourceRangesMs,
                        lutFilters = lutFilters
                    )
                )
            }
            applyCurrentAudioVolumeAndSpeed()
            syncCompanionAudioPlayers(project.audioClips, audioUrls)
            syncOverlayVideoPlayers(project.videoOverlays, overlayAssets, overlayFilters)
            syncOverlayVideoState(timelinePositionMs(), shouldPlay = isPlayingFlag)
            syncPlaybackSnapshot()
        }
    }

    override fun play() {
        scope.launch {
            val project = currentProject
            val total = project?.let { evaluateSpeedCurve.totalProjectDurationMs(it) } ?: 0L
            val currentPos = timelinePositionMs()
            if (total > 0L && currentPos >= (total - 50L).coerceAtLeast(0L)) {
                val resetCompMs = mapTimelineMsToCompositionMs(0L)
                avPlayer.seekToTime(CMTimeMake(resetCompMs, 1000))
            }
            isPlayingFlag = true
            val rate = currentDesiredPlaybackRate()
            avPlayer.play()
            avPlayer.setRate(rate)
            startTicker()
            val pos = timelinePositionMs()
            syncCompanionAudioState(pos, shouldPlay = true)
            syncOverlayVideoState(pos, shouldPlay = true)
            syncPlaybackSnapshot()
        }
    }

    override fun pause() {
        scope.launch {
            isPlayingFlag = false
            avPlayer.pause()
            stopTicker()
            pauseCompanionAudio()
            pauseOverlayVideos()
            syncPlaybackSnapshot()
        }
    }

    override fun seekTo(positionMs: Long) {
        scope.launch {
            val project = currentProject ?: return@launch
            val total = evaluateSpeedCurve.totalProjectDurationMs(project)
            val clampedTimelineMs = positionMs.coerceIn(0L, total)
            val rawCompositionMs = mapTimelineMsToCompositionMs(clampedTimelineMs)
            avPlayer.seekToTime(CMTimeMake(rawCompositionMs, 1000))
            syncCompanionAudioState(clampedTimelineMs, shouldPlay = isPlayingFlag)
            syncOverlayVideoState(clampedTimelineMs, shouldPlay = isPlayingFlag)
            syncPlaybackSnapshot()
        }
    }

    override fun setMuted(muted: Boolean) {
        scope.launch {
            isGloballyMuted = muted
            applyCurrentAudioVolumeAndSpeed()
            val pos = timelinePositionMs()
            syncCompanionAudioState(pos, shouldPlay = isPlayingFlag)
            syncOverlayVideoState(pos, shouldPlay = isPlayingFlag)
        }
    }

    override fun release() {
        stopTicker()
        avPlayer.pause()
        avPlayer.replaceCurrentItemWithPlayerItem(null)
        companionAudioPlayers.values.forEach { player ->
            player.pause()
            player.replaceCurrentItemWithPlayerItem(null)
        }
        companionAudioPlayers.clear()
        companionAudioPlaying.clear()
        overlayVideoPlayers.values.forEach { player ->
            player.pause()
            player.replaceCurrentItemWithPlayerItem(null)
        }
        overlayVideoPlayers.clear()
        overlayPlayingIds.clear()
        overlaySignatures.clear()
        overlayFilterKeys.clear()
        scope.cancel()
    }

    @Suppress("UNCHECKED_CAST")
    private fun buildVideoComposition(
        asset: AVAsset,
        project: VideoProject,
        sourceRanges: List<Pair<Long, Long>>,
        lutFilters: List<CIFilter?>,
        transitionWindows: List<com.vakedit.core.mediaengine.timeline.TransitionWindow> = emptyList(),
        incomingFrameGenerators: Map<Int, AVAssetImageGenerator?> = emptyMap()
    ): AVVideoComposition {
        var lastOutgoingFrame: CIImage? = null
        return AVVideoComposition.videoCompositionWithAsset(asset) { request ->
            val req = request ?: return@videoCompositionWithAsset
            val compTimeSec = CMTimeGetSeconds(req.compositionTime)
            val compTimeMs = (compTimeSec * 1000.0).roundToLong().coerceAtLeast(0L)
            val clipIndex = sourceRanges.indexOfFirst { (start, end) -> compTimeMs in start..end }
                .takeIf { it >= 0 } ?: 0

            var image: CIImage = interpretObjCPointer<CIImage>(req.sourceImage.objcPtr())
            val filter = lutFilters.getOrNull(clipIndex)
            if (filter != null) {
                filter.setValue(image, forKey = "inputImage")
                val filtered = filter.outputImage
                if (filtered != null) image = filtered
            }
            image = lutBuilder.applyAspectRatioTransform(image, project.aspectRatio, project.cropMode)

            val clip = project.clips.getOrNull(clipIndex)
            val range = sourceRanges.getOrNull(clipIndex)
            val timelinePosMs = if (clip != null && range != null) {
                val srcOff = (compTimeMs - range.first).coerceIn(0L, clip.sourceTrimmedDurationMs)
                clip.timelineStartMs + evaluateSpeedCurve.mapSourceOffsetToEffectiveOffsetMs(clip, srcOff)
            } else {
                compTimeMs
            }
            val activeWin = TransitionTimelineMath.findActiveWindow(transitionWindows, timelinePosMs)
            if (activeWin != null && activeWin.transition.type != TransitionType.NONE) {
                val rawProgress = activeWin.rawProgressAt(timelinePosMs)
                val eased = activeWin.transition.easedProgress(rawProgress)
                val outImage: CIImage
                val inImage: CIImage?
                if (timelinePosMs < activeWin.cutPositionMs) {
                    outImage = image
                    lastOutgoingFrame = image
                    val cgB = incomingFrameGenerators[activeWin.leftIndex]?.copyCGImageAtTime(
                        CMTimeMake(activeWin.rightClip.trimStartMs, 1000),
                        actualTime = null,
                        error = null
                    )
                    inImage = cgB?.let {
                        var ciB = CIImage.imageWithCGImage(it)
                        lutFilters.getOrNull(activeWin.rightIndex)?.let { flt ->
                            flt.setValue(ciB, forKey = "inputImage")
                            flt.outputImage?.let { out -> ciB = out }
                        }
                        lutBuilder.applyAspectRatioTransform(ciB, project.aspectRatio, project.cropMode)
                    }
                } else {
                    outImage = lastOutgoingFrame ?: image
                    inImage = image
                }
                image = IosTransitionCompositor.composite(outImage, inImage, activeWin.transition, eased)
            } else {
                lastOutgoingFrame = image
            }

            req.finishWithImage(
                interpretObjCPointer<objcnames.classes.CIImage>(image.objcPtr()),
                context = null
            )
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && isPlayingFlag) {
                applyCurrentAudioVolumeAndSpeed()
                val pos = timelinePositionMs()
                val total = currentProject?.let { evaluateSpeedCurve.totalProjectDurationMs(it) } ?: 0L
                if (total > 0L && pos >= total) {
                    isPlayingFlag = false
                    avPlayer.pause()
                    pauseCompanionAudio()
                    pauseOverlayVideos()
                    syncPlaybackSnapshot()
                    break
                }
                syncCompanionAudioState(pos, shouldPlay = true)
                syncOverlayVideoState(pos, shouldPlay = true)
                syncPlaybackSnapshot()
                delay(33L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun applyCurrentAudioVolumeAndSpeed() {
        val clip = activeClip()
        val vol = if (isGloballyMuted || clip?.isMuted == true) 0f else (clip?.volume ?: 1f)
        avPlayer.setVolume(vol)
        if (isPlayingFlag) {
            val desired = currentDesiredPlaybackRate()
            if (abs(avPlayer.rate - desired) > 0.02f) {
                avPlayer.setRate(desired)
            }
        }
    }

    private fun currentDesiredPlaybackRate(): Float {
        val clipIndex = activeClipIndex()
        val clip = normalizedClips.getOrNull(clipIndex) ?: return 1.0f
        val range = clipSourceRangesMs.getOrNull(clipIndex) ?: return 1.0f
        val rawCompMs = currentCompositionMs()
        val sourceOffset = (rawCompMs - range.first).coerceIn(0L, clip.sourceTrimmedDurationMs)
        val norm = (sourceOffset.toFloat() / clip.sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat())
            .coerceIn(0f, 1f)
        return evaluateSpeedCurve.interpolateSpeed(clip.speedCurve, norm)
    }

    private fun currentCompositionMs(): Long {
        val sec = CMTimeGetSeconds(avPlayer.currentTime())
        return if (sec.isNaN() || sec < 0.0) 0L else (sec * 1000.0).roundToLong()
    }

    private fun activeClipIndex(): Int {
        val compMs = currentCompositionMs()
        val idx = clipSourceRangesMs.indexOfFirst { (start, end) -> compMs in start..end }
        return if (idx >= 0) idx else 0
    }

    private fun activeClip(): VideoClip? = normalizedClips.getOrNull(activeClipIndex())

    private fun timelinePositionMs(): Long {
        val index = activeClipIndex()
        val clip = normalizedClips.getOrNull(index) ?: return 0L
        val range = clipSourceRangesMs.getOrNull(index) ?: return 0L
        val sourceOffset = (currentCompositionMs() - range.first).coerceIn(0L, clip.sourceTrimmedDurationMs)
        val effective = evaluateSpeedCurve.mapSourceOffsetToEffectiveOffsetMs(clip, sourceOffset)
        return clip.timelineStartMs + effective
    }

    private fun mapTimelineMsToCompositionMs(timelineMs: Long): Long {
        val clips = normalizedClips
        if (clips.isEmpty()) return 0L
        var targetIndex = clips.lastIndex
        for (i in clips.indices) {
            val clip = clips[i]
            val end = clip.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            if (timelineMs <= end || i == clips.lastIndex) {
                targetIndex = i
                break
            }
        }
        val clip = clips[targetIndex]
        val range = clipSourceRangesMs.getOrNull(targetIndex) ?: (0L to clip.sourceTrimmedDurationMs)
        val effectiveOffset = (timelineMs - clip.timelineStartMs).coerceAtLeast(0L)
        val sourceOffset = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(clip, effectiveOffset)
        return range.first + sourceOffset
    }

    private fun syncCompanionAudioPlayers(
        audioClips: List<AudioClip>,
        resolvedUrls: Map<String, String>
    ) {
        val activeIds = audioClips.mapTo(mutableSetOf()) { it.id }
        val removed = companionAudioPlayers.keys.filterNot { it in activeIds }
        removed.forEach { id ->
            companionAudioPlaying.remove(id)
            companionAudioPlayers.remove(id)?.let { player ->
                player.pause()
                player.replaceCurrentItemWithPlayerItem(null)
            }
        }

        audioClips.forEach { audio ->
            if (!companionAudioPlayers.containsKey(audio.id)) {
                val urlStr = resolvedUrls[audio.id] ?: audio.assetPath
                val nsUrl = if (urlStr.startsWith("file://")) {
                    NSURL.URLWithString(urlStr)
                } else {
                    NSURL.fileURLWithPath(urlStr)
                }
                if (nsUrl != null) {
                    companionAudioPlayers[audio.id] = AVPlayer(uRL = nsUrl)
                }
            }
        }
    }

    private fun syncCompanionAudioState(timelineMs: Long, shouldPlay: Boolean) {
        val clips = currentProject?.audioClips ?: return
        clips.forEach { audio ->
            val player = companionAudioPlayers[audio.id] ?: return@forEach
            val inWindow = timelineMs in audio.startMs until audio.endMs
            if (inWindow && shouldPlay) {
                val offsetMs = (timelineMs - audio.startMs).coerceAtLeast(0L)
                val targetSourceMs = audio.sourceStartMs + offsetMs
                val currentSec = CMTimeGetSeconds(player.currentTime())
                val currentMs = if (currentSec.isNaN()) 0L else (currentSec * 1000.0).roundToLong()
                if (abs(currentMs - targetSourceMs) > 180L) {
                    player.seekToTime(CMTimeMake(targetSourceMs, 1000))
                }
                player.setVolume(if (isGloballyMuted || audio.isMuted) 0f else computeAudioVolume(audio, offsetMs))
                if (companionAudioPlaying.add(audio.id)) {
                    player.play()
                }
            } else if (companionAudioPlaying.remove(audio.id)) {
                player.pause()
            }
        }
    }

    private fun pauseCompanionAudio() {
        companionAudioPlaying.clear()
        companionAudioPlayers.values.forEach { it.pause() }
    }

    private fun syncOverlayVideoPlayers(
        overlays: List<VideoOverlay>,
        resolvedAssets: Map<String, AVAsset?>,
        lutFilters: Map<String, CIFilter?>
    ) {
        var revisionChanged = false
        val activeIds = overlays.mapTo(mutableSetOf()) { it.id }
        val removed = overlayVideoPlayers.keys.filterNot { it in activeIds }
        removed.forEach { id ->
            overlayPlayingIds.remove(id)
            overlaySignatures.remove(id)
            overlayFilterKeys.remove(id)
            overlayVideoPlayers.remove(id)?.let { player ->
                player.pause()
                player.replaceCurrentItemWithPlayerItem(null)
            }
            revisionChanged = true
        }

        overlays.forEach { overlay ->
            val asset = resolvedAssets[overlay.id] ?: return@forEach
            val player = overlayVideoPlayers.getOrPut(overlay.id) {
                revisionChanged = true
                AVPlayer()
            }
            val sig = "${overlay.sourceUri}|${overlay.trimStartMs}|${overlay.trimEndMs}"
            val filterKey = "${overlay.lutFilter.name}_${overlay.lutIntensity}"
            if (overlaySignatures[overlay.id] != sig || overlayFilterKeys[overlay.id] != filterKey) {
                overlaySignatures[overlay.id] = sig
                overlayFilterKeys[overlay.id] = filterKey
                val item = AVPlayerItem(asset = asset)
                val filter = lutFilters[overlay.id]
                if (filter != null) {
                    val videoComp = AVVideoComposition.videoCompositionWithAsset(asset) { request ->
                        val req = request ?: return@videoCompositionWithAsset
                        var image: CIImage = interpretObjCPointer<CIImage>(req.sourceImage.objcPtr())
                        filter.setValue(image, forKey = "inputImage")
                        filter.outputImage?.let { image = it }
                        req.finishWithImage(
                            interpretObjCPointer<objcnames.classes.CIImage>(image.objcPtr()),
                            context = null
                        )
                    }
                    item.setVideoComposition(videoComp)
                }
                player.replaceCurrentItemWithPlayerItem(item)
            }
            player.setVolume(if (isGloballyMuted || overlay.isMuted) 0f else overlay.volume)
        }

        if (revisionChanged) {
            _overlayRevision.value += 1
        }
    }

    private fun syncOverlayVideoState(timelineMs: Long, shouldPlay: Boolean) {
        val overlays = currentProject?.videoOverlays ?: return
        overlays.forEach { overlay ->
            val player = overlayVideoPlayers[overlay.id] ?: return@forEach
            val effectiveDurationMs = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
            val overlayEndMs = overlay.timelineStartMs + effectiveDurationMs
            val inWindow = timelineMs in overlay.timelineStartMs until overlayEndMs
            if (inWindow) {
                val offsetMs = (timelineMs - overlay.timelineStartMs)
                    .coerceIn(0L, effectiveDurationMs)
                val sourceOffset = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(overlay, offsetMs)
                val targetSourceMs = overlay.trimStartMs + sourceOffset
                val currentSec = CMTimeGetSeconds(player.currentTime())
                val currentMs = if (currentSec.isNaN()) 0L else (currentSec * 1000.0).roundToLong()
                val tolerance = if (shouldPlay) 180L else 40L
                if (abs(currentMs - targetSourceMs) > tolerance) {
                    player.seekToTime(CMTimeMake(targetSourceMs, 1000))
                }
                player.setVolume(
                    if (isGloballyMuted || overlay.isMuted) 0f
                    else computeOverlayVolume(overlay, offsetMs, effectiveDurationMs)
                )
                if (shouldPlay) {
                    val norm = (sourceOffset.toFloat() / overlay.trimmedDurationMs.coerceAtLeast(1L).toFloat())
                        .coerceIn(0f, 1f)
                    val desiredRate = evaluateSpeedCurve.interpolateSpeed(overlay.speedCurve, norm)
                        .coerceIn(0.125f, 8.0f)
                    if (overlayPlayingIds.add(overlay.id)) {
                        player.play()
                        player.setRate(desiredRate)
                    } else if (abs(player.rate - desiredRate) > 0.02f) {
                        player.setRate(desiredRate)
                    }
                } else if (overlayPlayingIds.remove(overlay.id)) {
                    player.pause()
                }
            } else if (overlayPlayingIds.remove(overlay.id)) {
                player.pause()
            }
        }
    }

    private fun pauseOverlayVideos() {
        overlayPlayingIds.clear()
        overlayVideoPlayers.values.forEach { it.pause() }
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

    private fun syncPlaybackSnapshot() {
        val total = currentProject?.let { evaluateSpeedCurve.totalProjectDurationMs(it) } ?: 0L
        _playbackState.value = PlaybackState(
            isPlaying = isPlayingFlag,
            positionMs = timelinePositionMs().coerceIn(0L, total),
            totalDurationMs = total,
            isBuffering = false,
            activeClipId = activeClip()?.id
        )
    }
}

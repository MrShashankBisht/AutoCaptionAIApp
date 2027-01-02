package com.vakedit.core.mediaengine.player

import androidx.compose.ui.graphics.ImageBitmap
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.WebGl2LutRenderer
import com.vakedit.core.mediaengine.lut.WebTransitionCompositor
import com.vakedit.core.mediaengine.timeline.TimelineScheduler
import com.vakedit.core.mediaengine.timeline.TransitionTimelineMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.await
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.js.JsAny
import kotlin.js.Promise

/**
 * Web (`wasmJsMain`) local [VideoPlayerPort] backed by offscreen HTML5 `<video>` decoders,
 * WebGL2 `.cube` 3D LUT shader grading, dynamic `playbackRate` speed-curve modulation,
 * and synchronized `<audio>` companion track playback.
 */
class WebVideoPlayer(
    private val assetResolver: OfflineAssetResolver,
    private val lutRenderer: WebGl2LutRenderer,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : VideoPlayerPort {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _isApplyingVideoEffects = MutableStateFlow(false)
    override val isApplyingVideoEffects: StateFlow<Boolean> = _isApplyingVideoEffects.asStateFlow()

    private val _currentFrameFlow = MutableStateFlow<ImageBitmap?>(null)
    internal val currentFrameFlow: StateFlow<ImageBitmap?> = _currentFrameFlow.asStateFlow()

    private val _cropModeFlow = MutableStateFlow(CropMode.CROP)
    internal val cropModeFlow: StateFlow<CropMode> = _cropModeFlow.asStateFlow()

    private val overlayFrameFlows = mutableMapOf<String, MutableStateFlow<ImageBitmap?>>()
    private val videoElements = mutableMapOf<String, JsAny>()
    private val overlayVideoElements = mutableMapOf<String, JsAny>()
    private val companionAudioElements = mutableMapOf<String, JsAny>()
    private var transitionOutScratchCanvas: JsAny? = null
    private var transitionDestCanvas: JsAny? = null

    private var currentProject: VideoProject? = null
    private var normalizedClips: List<VideoClip> = emptyList()
    private var isGloballyMuted: Boolean = false
    private var isReleased: Boolean = false
    private var renderJob: Job? = null

    internal fun overlayFrameFlow(overlayId: String): StateFlow<ImageBitmap?> =
        overlayFrameFlows.getOrPut(overlayId) { MutableStateFlow(null) }.asStateFlow()

    override suspend fun loadProject(project: VideoProject) {
        if (isReleased) return
        pause()
        releaseMediaElements()

        val resolvedClips = normalizeClips(project)
        for (clip in resolvedClips) {
            val url = assetResolver.resolveLocalFileUri(clip.sourceUri) ?: continue
            videoElements[clip.id] = createVideoElementJs(url).await<JsAny>()
        }
        for (ov in project.videoOverlays) {
            val url = assetResolver.resolveLocalFileUri(ov.sourceUri) ?: continue
            overlayVideoElements[ov.id] = createVideoElementJs(url).await<JsAny>()
        }
        for (audio in project.audioClips) {
            val url = assetResolver.resolveLocalFileUri(audio.assetPath) ?: continue
            companionAudioElements[audio.id] = createAudioElementJs(url)
        }

        currentProject = project
        normalizedClips = resolvedClips
        _cropModeFlow.value = project.cropMode

        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
        val clamped = _playbackState.value.positionMs.coerceIn(0L, totalMs)
        _playbackState.value = PlaybackState(
            isPlaying = false,
            positionMs = clamped,
            totalDurationMs = totalMs,
            isBuffering = false,
            activeClipId = findActiveClip(clamped)?.id
        )
        renderSnapshotAt(clamped)
    }

    override suspend fun updateLiveParameters(project: VideoProject) {
        if (isReleased) return
        val resolvedClips = normalizeClips(project)
        val oldSources = currentProject?.clips?.associate { it.id to it.sourceUri }.orEmpty()
        val newSources = resolvedClips.associate { it.id to it.sourceUri }
        val oldOverlays = currentProject?.videoOverlays?.associate { it.id to it.sourceUri }.orEmpty()
        val newOverlays = project.videoOverlays.associate { it.id to it.sourceUri }

        if (oldSources != newSources || oldOverlays != newOverlays) {
            loadProject(project)
            return
        }

        for (audio in project.audioClips) {
            if (!companionAudioElements.containsKey(audio.id)) {
                assetResolver.resolveLocalFileUri(audio.assetPath)?.let { url ->
                    companionAudioElements[audio.id] = createAudioElementJs(url)
                }
            }
        }

        currentProject = project
        normalizedClips = resolvedClips
        _cropModeFlow.value = project.cropMode

        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
        val clamped = _playbackState.value.positionMs.coerceIn(0L, totalMs)
        _playbackState.value = _playbackState.value.copy(
            positionMs = clamped,
            totalDurationMs = totalMs,
            activeClipId = findActiveClip(clamped)?.id
        )
        if (!_playbackState.value.isPlaying) {
            renderSnapshotAt(clamped)
        }
    }

    override fun play() {
        if (isReleased || _playbackState.value.isPlaying) return
        val total = _playbackState.value.totalDurationMs
        if (total <= 0L) return

        val startPos = if (_playbackState.value.positionMs >= total - 30L) 0L else _playbackState.value.positionMs
        _playbackState.value = _playbackState.value.copy(isPlaying = true, positionMs = startPos)

        renderJob?.cancel()
        renderJob = scope.launch {
            runPlaybackLoop(startPos)
        }
    }

    override fun pause() {
        renderJob?.cancel()
        renderJob = null
        pauseAllDomMedia()
        if (_playbackState.value.isPlaying) {
            _playbackState.value = _playbackState.value.copy(isPlaying = false)
        }
    }

    override fun seekTo(positionMs: Long) {
        if (isReleased) return
        val total = _playbackState.value.totalDurationMs
        val clamped = positionMs.coerceIn(0L, total)
        val wasPlaying = _playbackState.value.isPlaying
        if (wasPlaying) pause()
        _playbackState.value = _playbackState.value.copy(
            positionMs = clamped,
            activeClipId = findActiveClip(clamped)?.id
        )
        scope.launch {
            renderSnapshotAt(clamped)
            if (wasPlaying) play()
        }
    }

    override fun setMuted(muted: Boolean) {
        isGloballyMuted = muted
        applyMuteAndVolumeState(_playbackState.value.positionMs)
    }

    override fun release() {
        isReleased = true
        pause()
        releaseMediaElements()
        lutRenderer.release()
        scope.cancel()
    }

    private suspend fun runPlaybackLoop(startPositionMs: Long) {
        var posMs = startPositionMs
        val stepMs = 33L
        var activePlayingClipId: String? = null

        try {
            while (scope.isActive && !isReleased) {
                val project = currentProject ?: break
                val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
                if (posMs >= totalMs) {
                    pauseAllDomMedia()
                    _playbackState.value = _playbackState.value.copy(
                        isPlaying = false,
                        positionMs = totalMs,
                        activeClipId = findActiveClip(totalMs)?.id
                    )
                    break
                }

                val activeClip = findActiveClip(posMs)
                if (activeClip != null) {
                    val el = videoElements[activeClip.id]
                    if (el != null) {
                        val rel = (posMs - activeClip.timelineStartMs).coerceAtLeast(0L)
                        val srcOff = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(activeClip, rel)
                        val srcSec = (activeClip.trimStartMs + srcOff) / 1000.0
                        val normU = (srcOff.toFloat() / activeClip.sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val rate = evaluateSpeedCurve.interpolateSpeed(activeClip.speedCurve, normU).coerceIn(0.125f, 8.0f)

                        if (activePlayingClipId != activeClip.id) {
                            activePlayingClipId?.let { prev -> videoElements[prev]?.let { pauseElementJs(it) } }
                            activePlayingClipId = activeClip.id
                            syncPlayElementJs(el, srcSec, rate.toDouble(), isGloballyMuted || activeClip.isMuted, activeClip.volume.toDouble())
                        } else {
                            updateElementPlaybackJs(el, srcSec, rate.toDouble(), isGloballyMuted || activeClip.isMuted, activeClip.volume.toDouble())
                        }
                        val (w, h) = previewSizeFor(project)
                        renderWebFrameWithTransition(
                            project = project,
                            positionMs = posMs,
                            outW = w,
                            outH = h,
                            seekPrimary = false
                        )
                    }
                }

                syncActiveOverlays(project, posMs, playing = true)
                syncCompanionAudio(project, posMs, playing = true)

                delay(stepMs)
                posMs = (posMs + stepMs).coerceAtMost(totalMs)
                _playbackState.value = _playbackState.value.copy(
                    isPlaying = true,
                    positionMs = posMs,
                    totalDurationMs = totalMs,
                    activeClipId = findActiveClip(posMs)?.id
                )
            }
        } finally {
            pauseAllDomMedia()
        }
    }

    private suspend fun renderSnapshotAt(positionMs: Long) {
        val project = currentProject ?: return
        val (w, h) = previewSizeFor(project)
        renderWebFrameWithTransition(
            project = project,
            positionMs = positionMs,
            outW = w,
            outH = h,
            seekPrimary = true
        )
        syncActiveOverlays(project, positionMs, playing = false)
    }

    private suspend fun renderWebFrameWithTransition(
        project: VideoProject,
        positionMs: Long,
        outW: Int,
        outH: Int,
        seekPrimary: Boolean
    ) {
        val scheduler = TimelineScheduler(evaluateSpeedCurve)
        val plan = scheduler.evaluate(project, positionMs)
        val primary = plan.primaryVideo ?: return
        val activeClip = primary.clip
        val elA = videoElements[activeClip.id] ?: return

        if (seekPrimary) {
            val srcSecA = primary.sourcePositionMs / 1000.0
            seekVideoElementJs(elA, srcSecA).await<JsAny?>()
        }

        val transition = plan.activeTransition
        val incoming = plan.transitionIncomingVideo
        if (transition != null &&
            transition.type != TransitionType.NONE &&
            plan.easedTransitionProgress > 0.0005f
        ) {
            val renderedOut = lutRenderer.renderVideoToCanvas(
                videoElement = elA,
                filter = activeClip.lutFilter,
                intensity = activeClip.lutIntensity,
                cropModeIsCrop = project.cropMode == CropMode.CROP,
                targetW = outW,
                targetH = outH
            ) ?: return
            val outScratch = transitionOutScratchCanvas
                ?: WebTransitionCompositor.createScratchCanvas(outW, outH).also { transitionOutScratchCanvas = it }
            WebTransitionCompositor.copyCanvas(renderedOut, outScratch, outW, outH)

            val renderedIn = incoming?.let { inc ->
                val elB = videoElements[inc.clip.id] ?: return@let null
                seekVideoElementJs(elB, inc.sourcePositionMs / 1000.0).await<JsAny?>()
                lutRenderer.renderVideoToCanvas(
                    videoElement = elB,
                    filter = inc.clip.lutFilter,
                    intensity = inc.clip.lutIntensity,
                    cropModeIsCrop = project.cropMode == CropMode.CROP,
                    targetW = outW,
                    targetH = outH
                )
            }
            val dest = transitionDestCanvas
                ?: WebTransitionCompositor.createScratchCanvas(outW, outH).also { transitionDestCanvas = it }
            WebTransitionCompositor.composite(
                dest = dest,
                outCanvas = outScratch,
                inCanvas = renderedIn,
                width = outW,
                height = outH,
                transId = transition.type.shaderId,
                easedProgress = plan.easedTransitionProgress
            )
            lutRenderer.canvasToImageBitmap(dest, outW, outH)?.let { _currentFrameFlow.value = it }
        } else {
            lutRenderer.renderVideoToBitmap(
                videoElement = elA,
                filter = activeClip.lutFilter,
                intensity = activeClip.lutIntensity,
                cropModeIsCrop = project.cropMode == CropMode.CROP,
                targetW = outW,
                targetH = outH
            )?.let { _currentFrameFlow.value = it }
        }
    }

    private suspend fun syncActiveOverlays(project: VideoProject, positionMs: Long, playing: Boolean) {
        for (ov in project.videoOverlays) {
            val flow = overlayFrameFlows.getOrPut(ov.id) { MutableStateFlow(null) }
            val el = overlayVideoElements[ov.id] ?: continue
            val eff = evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
            if (positionMs !in ov.timelineStartMs..(ov.timelineStartMs + eff)) {
                pauseElementJs(el)
                if (flow.value != null) flow.value = null
                continue
            }
            val rel = (positionMs - ov.timelineStartMs).coerceAtLeast(0L)
            val srcOff = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(ov, rel)
            val srcSec = (ov.trimStartMs + srcOff) / 1000.0
            val normU = (srcOff.toFloat() / ov.trimmedDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val rate = evaluateSpeedCurve.interpolateSpeed(ov.speedCurve, normU).coerceIn(0.125f, 8.0f)
            if (playing) {
                updateElementPlaybackJs(el, srcSec, rate.toDouble(), isGloballyMuted || ov.isMuted, ov.volume.toDouble())
            } else {
                seekVideoElementJs(el, srcSec).await<JsAny?>()
            }
            lutRenderer.renderVideoToBitmap(
                videoElement = el,
                filter = ov.lutFilter,
                intensity = ov.lutIntensity,
                cropModeIsCrop = true,
                targetW = 360,
                targetH = 360
            )?.let { flow.value = it }
        }
    }

    private fun syncCompanionAudio(project: VideoProject, positionMs: Long, playing: Boolean) {
        for (audio in project.audioClips) {
            val el = companionAudioElements[audio.id] ?: continue
            if (!playing || positionMs !in audio.startMs..audio.endMs || isGloballyMuted || audio.isMuted) {
                pauseElementJs(el)
                continue
            }
            val rel = (positionMs - audio.startMs).coerceAtLeast(0L)
            val srcSec = (audio.sourceStartMs + rel) / 1000.0
            updateElementPlaybackJs(el, srcSec, 1.0, false, audio.volume.toDouble())
        }
    }

    private fun applyMuteAndVolumeState(positionMs: Long) {
        val project = currentProject ?: return
        syncCompanionAudio(project, positionMs, playing = _playbackState.value.isPlaying)
        for (clip in normalizedClips) {
            videoElements[clip.id]?.let { el ->
                setMutedVolumeJs(el, isGloballyMuted || clip.isMuted, clip.volume.toDouble())
            }
        }
        for (ov in project.videoOverlays) {
            overlayVideoElements[ov.id]?.let { el ->
                setMutedVolumeJs(el, isGloballyMuted || ov.isMuted, ov.volume.toDouble())
            }
        }
    }

    private fun pauseAllDomMedia() {
        videoElements.values.forEach { pauseElementJs(it) }
        overlayVideoElements.values.forEach { pauseElementJs(it) }
        companionAudioElements.values.forEach { pauseElementJs(it) }
    }

    private fun releaseMediaElements() {
        videoElements.values.forEach { disposeMediaElementJs(it) }
        videoElements.clear()
        overlayVideoElements.values.forEach { disposeMediaElementJs(it) }
        overlayVideoElements.clear()
        companionAudioElements.values.forEach { disposeMediaElementJs(it) }
        companionAudioElements.clear()
    }

    private fun previewSizeFor(project: VideoProject): Pair<Int, Int> {
        val ratio = project.aspectRatio.ratioValue ?: (9f / 16f)
        return if (ratio >= 1f) {
            640 to (640f / ratio).toInt().coerceIn(240, 640)
        } else {
            (640f * ratio).toInt().coerceIn(240, 640) to 640
        }
    }

    private fun normalizeClips(project: VideoProject): List<VideoClip> {
        var cursor = 0L
        return project.clips.map { clip ->
            val eff = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            val aligned = clip.copy(timelineStartMs = cursor)
            cursor += eff
            aligned
        }
    }

    private fun findActiveClip(positionMs: Long): VideoClip? {
        for (clip in normalizedClips) {
            val end = clip.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            if (positionMs in clip.timelineStartMs..end) return clip
        }
        return normalizedClips.lastOrNull()
    }
}

private fun createVideoElementJs(url: String): Promise<JsAny> = js(
    """
    new Promise((resolve) => {
        const v = document.createElement('video');
        v.playsInline = true;
        v.preload = 'auto';
        v.muted = true;
        const done = () => resolve(v);
        v.onloadeddata = done;
        v.onerror = done;
        setTimeout(done, 2500);
        v.src = url;
    })
    """
)

private fun createAudioElementJs(url: String): JsAny = js(
    """
    (() => {
        const a = document.createElement('audio');
        a.preload = 'auto';
        a.src = url;
        return a;
    })()
    """
)

private fun seekVideoElementJs(el: JsAny, timeSec: Double): Promise<JsAny?> = js(
    """
    new Promise((resolve) => {
        if (!el) { resolve(null); return; }
        const target = Math.max(0, Math.min(timeSec, el.duration || timeSec));
        if (Math.abs((el.currentTime || 0) - target) < 0.02 && el.readyState >= 2) {
            resolve(null);
            return;
        }
        let done = false;
        const finish = () => { if (!done) { done = true; resolve(null); } };
        const timer = setTimeout(finish, 300);
        el.onseeked = () => { clearTimeout(timer); finish(); };
        el.currentTime = target;
    })
    """
)

private fun syncPlayElementJs(el: JsAny, timeSec: Double, rate: Double, muted: Boolean, volume: Double): Unit = js(
    """
    (() => {
        if (!el) return;
        el.muted = muted;
        el.volume = Math.max(0, Math.min(1, volume));
        el.playbackRate = Math.max(0.125, Math.min(8, rate));
        if (Math.abs((el.currentTime || 0) - timeSec) > 0.12) el.currentTime = timeSec;
        if (el.paused) el.play().catch(() => {});
    })()
    """
)

private fun updateElementPlaybackJs(el: JsAny, timeSec: Double, rate: Double, muted: Boolean, volume: Double): Unit = js(
    """
    (() => {
        if (!el) return;
        el.muted = muted;
        el.volume = Math.max(0, Math.min(1, volume));
        el.playbackRate = Math.max(0.125, Math.min(8, rate));
        if (Math.abs((el.currentTime || 0) - timeSec) > 0.25) el.currentTime = timeSec;
        if (el.paused) el.play().catch(() => {});
    })()
    """
)

private fun setMutedVolumeJs(el: JsAny, muted: Boolean, volume: Double): Unit = js(
    """
    (() => {
        if (!el) return;
        el.muted = muted;
        el.volume = Math.max(0, Math.min(1, volume));
    })()
    """
)

private fun pauseElementJs(el: JsAny): Unit = js("{ if (el && !el.paused) el.pause(); }")

private fun disposeMediaElementJs(el: JsAny): Unit = js(
    """
    (() => {
        if (!el) return;
        try { el.pause(); } catch (_e) {}
        el.removeAttribute('src');
        if (el.load) el.load();
    })()
    """
)

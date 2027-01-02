package com.vakedit.core.mediaengine.preview

import android.content.Context
import android.view.Surface
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.timeline.TimelineFramePlan
import com.vakedit.core.mediaengine.timeline.TimelineScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * Android-first preview coordinator. It owns the timeline clock and a bounded set of active
 * MediaCodec sessions while delegating all graphics work to the EGL renderer.
 *
 * The existing VideoPlayerPort remains the editor-facing compatibility API until the new preview
 * surface and adapter are migrated in a separate step.
 */
class AndroidPreviewEngine(
    context: Context,
    private val assetResolver: OfflineAssetResolver,
    private val outputRegistry: AndroidPreviewOutputRegistry,
    private val audioMixer: PreviewAudioMixer,
    private val timelineScheduler: TimelineScheduler = TimelineScheduler(),
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : PreviewEngine {

    private val renderer = AndroidEglPreviewRenderer(
        outputRegistry = outputRegistry,
        context = context,
        assetResolver = assetResolver
    )
    private val decoderFactory = AndroidMediaCodecVideoDecoderFactory(
        context = context,
        assetResolver = assetResolver,
        renderer = renderer
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(PreviewEngineState())
    override val state: StateFlow<PreviewEngineState> = _state.asStateFlow()

    private var project: VideoProject? = null
    private var positionUs = 0L
    private var isPlaying = false
    private var clockAnchorPositionUs = 0L
    private var clockAnchorNanos = 0L
    private var clockJob: Job? = null
    private val decoders = mutableMapOf<String, DecoderEntry>()
    private val pendingSeekUs = AtomicLong(-1L)
    private var closed = false

    override suspend fun open(project: VideoProject) = mutex.withLock {
        check(!closed) { "Preview engine is closed" }
        stopClock()
        releaseDecoders()
        renderer.initialize()
        this.project = project
        positionUs = 0L
        isPlaying = false
        renderAt(positionUs, forceSeek = true)
        audioMixer.configure(project)
        audioMixer.seekTo(positionUs)
    }

    override suspend fun updateProject(project: VideoProject) = mutex.withLock {
        check(!closed) { "Preview engine is closed" }
        if (this.project == null) {
            renderer.initialize()
        }
        val previousProject = this.project
        this.project = project
        if (previousProject == null || audioConfigurationChanged(previousProject, project)) {
            val resumeAudio = isPlaying
            audioMixer.configure(project)
            audioMixer.seekTo(positionUs)
            if (resumeAudio) audioMixer.play()
        }
        val durationUs = projectDurationUs(project)
        positionUs = positionUs.coerceAtMost(durationUs)
        val structureChanged = previousProject == null ||
            previousProject.clips.map {
                Triple(it.id, it.sourceUri to (it.trimStartMs to it.trimEndMs), it.transitionOut)
            } != project.clips.map {
                Triple(it.id, it.sourceUri to (it.trimStartMs to it.trimEndMs), it.transitionOut)
            } ||
            previousProject.videoOverlays.map { it.id to (it.sourceUri to (it.trimStartMs to it.trimEndMs)) } !=
            project.videoOverlays.map { it.id to (it.sourceUri to (it.trimStartMs to it.trimEndMs)) }
        renderAt(positionUs, forceSeek = structureChanged)
        if (isPlaying) resetClockAnchor()
    }

    override suspend fun attachOutput(output: PreviewOutputHandle) = mutex.withLock {
        if (closed) return@withLock
        renderer.initialize()
        renderer.attachOutput(output)
        project?.let {
            val needsPrime = decoders.values.any { entry -> entry.session.latestFrame.value == null }
            renderAt(positionUs, forceSeek = needsPrime)
        }
        Unit
    }

    override suspend fun detachOutput(outputId: String) = mutex.withLock {
        if (!closed) renderer.detachOutput(outputId)
    }

    override suspend fun seekTo(positionUs: Long) {
        if (positionUs >= 0L) {
            pendingSeekUs.set(positionUs)
        }
        mutex.withLock {
            check(!closed) { "Preview engine is closed" }
            val currentProject = project ?: run {
                publishError(
                    PreviewEngineErrorCode.PROJECT_NOT_OPEN,
                    "Open a project before seeking.",
                    isRecoverable = true
                )
                return@withLock
            }
            if (positionUs < 0L) {
                publishError(
                    PreviewEngineErrorCode.INVALID_TIMELINE_POSITION,
                    "Timeline position cannot be negative.",
                    isRecoverable = true
                )
                return@withLock
            }

            val latestTargetUs = pendingSeekUs.getAndSet(-1L)
            if (latestTargetUs < 0L) return@withLock

            this.positionUs = latestTargetUs.coerceAtMost(projectDurationUs(currentProject))
            if (isPlaying) {
                audioMixer.seekTo(this.positionUs)
            }
            renderAt(this.positionUs, forceSeek = true)
            if (isPlaying) resetClockAnchor()
            Unit
        }
    }

    override fun play() {
        scope.launch {
            mutex.withLock {
                if (closed || project == null || isPlaying) return@withLock
                val durationUs = projectDurationUs(checkNotNull(project))
                if (durationUs == 0L) return@withLock
                if (positionUs >= durationUs) {
                    positionUs = 0L
                    renderAt(positionUs, forceSeek = true)
                }
                audioMixer.seekTo(positionUs)
                audioMixer.play()
                isPlaying = true
                decoders.values.forEach { it.session.start() }
                resetClockAnchor()
                startClock()
                publishState()
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        audioMixer.setMuted(muted)
    }

    fun registerOutputSurface(outputId: String, surface: Surface) {
        outputRegistry.register(outputId, surface)
    }

    fun unregisterOutputSurface(outputId: String) {
        outputRegistry.unregister(outputId)
    }

    override fun pause() {
        scope.launch {
            mutex.withLock {
                if (!isPlaying) return@withLock
                isPlaying = false
                stopClock()
                audioMixer.pause()
                decoders.values.forEach { it.session.stop() }
                publishState()
            }
        }
    }

    override suspend fun close() {
        if (closed) return
        mutex.withLock {
            if (closed) return@withLock
            isPlaying = false
            stopClock()
            releaseDecoders()
            audioMixer.release()
            renderer.release()
            project = null
            closed = true
            _state.value = PreviewEngineState()
        }
        scope.cancel()
    }

    private fun startClock() {
        if (clockJob?.isActive == true) return
        clockJob = scope.launch {
            while (true) {
                delay(FRAME_INTERVAL_MS)
                val shouldContinue = mutex.withLock {
                    if (!isPlaying || closed) {
                        false
                    } else {
                        val elapsedUs =
                            ((System.nanoTime() - clockAnchorNanos) / 1_000L)
                                .coerceAtLeast(0L)
                        val durationUs = project?.let(::projectDurationUs) ?: 0L
                        positionUs = (clockAnchorPositionUs + elapsedUs).coerceAtMost(durationUs)
                        renderAt(positionUs, forceSeek = false)
                        if (positionUs >= durationUs) {
                            isPlaying = false
                            audioMixer.pause()
                            decoders.values.forEach { it.session.stop() }
                            publishState()
                            false
                        } else {
                            true
                        }
                    }
                }
                if (!shouldContinue) break
            }
        }
    }

    private fun stopClock() {
        clockJob?.cancel()
        clockJob = null
    }

    private fun resetClockAnchor() {
        clockAnchorPositionUs = positionUs
        clockAnchorNanos = System.nanoTime()
    }

    private suspend fun renderAt(positionUs: Long, forceSeek: Boolean) {
        val currentProject = project ?: return
        val plan = timelineScheduler.evaluate(currentProject, positionUs / 1_000L)
        try {
            syncDecoders(plan, forceSeek)
            val frames = decoders.mapNotNull { (id, entry) ->
                entry.session.latestFrame.value?.let { id to it }
            }.toMap()
            renderer.render(plan, frames)
            publishState(plan, frames, frameRendered = true)
        } catch (error: Throwable) {
            isPlaying = false
            stopClock()
            audioMixer.pause()
            decoders.values.forEach { it.session.stop() }
            publishError(
                code = PreviewEngineErrorCode.DECODER_RUNTIME_FAILED,
                message = error.message ?: "The preview engine failed to render this frame.",
                isRecoverable = true
            )
            throw error
        }
    }

    private suspend fun syncDecoders(plan: TimelineFramePlan, forceSeek: Boolean) {
        val requests = buildList {
            plan.primaryVideo?.let { active ->
                val clip = active.clip
                val effDurMs = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
                val holdOutgoingAtCut = plan.transitionIncomingVideo != null &&
                    plan.positionMs >= (clip.timelineStartMs + effDurMs)
                add(
                    DecoderRequest(
                        id = clip.id,
                        sourceUri = resolveClipSourceUri(clip),
                        trimStartMs = clip.trimStartMs,
                        trimEndMs = clip.trimEndMs,
                        sourcePositionMs = active.sourcePositionMs,
                        speed = speedFor(clip, active.sourcePositionMs),
                        isStillImage = clip.isFreezeFrame && !clip.freezeFrameUri.isNullOrBlank(),
                        holdPlayback = holdOutgoingAtCut
                    )
                )
            }
            plan.transitionIncomingVideo?.let { incoming ->
                val clip = incoming.clip
                val holdIncomingPreCut = plan.positionMs < clip.timelineStartMs
                add(
                    DecoderRequest(
                        id = clip.id,
                        sourceUri = resolveClipSourceUri(clip),
                        trimStartMs = clip.trimStartMs,
                        trimEndMs = clip.trimEndMs,
                        sourcePositionMs = incoming.sourcePositionMs,
                        speed = speedFor(clip, incoming.sourcePositionMs),
                        isStillImage = clip.isFreezeFrame && !clip.freezeFrameUri.isNullOrBlank(),
                        holdPlayback = holdIncomingPreCut
                    )
                )
            }
            val reservedMainDecoders =
                (if (plan.primaryVideo != null) 1 else 0) +
                    (if (plan.transitionIncomingVideo != null) 1 else 0)
            val overlayCapacity = (MAX_ACTIVE_VIDEO_DECODERS - reservedMainDecoders).coerceAtLeast(0)
            plan.videoOverlays.take(overlayCapacity).forEach { active ->
                val overlay = active.overlay
                add(
                    DecoderRequest(
                        id = overlay.id,
                        sourceUri = overlay.sourceUri,
                        trimStartMs = overlay.trimStartMs,
                        trimEndMs = overlay.trimEndMs,
                        sourcePositionMs = active.sourcePositionMs,
                        speed = speedFor(overlay, active.sourcePositionMs)
                    )
                )
            }
        }
        val desiredIds = requests.mapTo(mutableSetOf()) { it.id }
        val removedIds = decoders.keys.filterNot { it in desiredIds }
        removedIds.forEach { id ->
            decoders.remove(id)?.session?.release()
        }

        requests.forEach { request ->
            val existing = decoders[request.id]
            val shouldRun = isPlaying && !request.holdPlayback
            if (existing == null || !existing.matches(request)) {
                existing?.session?.release()
                val resolvedSourceUri = assetResolver.resolveLocalFileUri(request.sourceUri)
                    ?: request.sourceUri
                val session = decoderFactory.create(
                    VideoDecoderConfiguration(
                        sourceUri = resolvedSourceUri,
                        trimStartUs = request.trimStartMs * 1_000L,
                        trimEndUs = request.trimEndMs * 1_000L,
                        isOverlay = request.id != plan.primaryVideo?.clip?.id,
                        isStillImage = request.isStillImage
                    )
                )
                session.prepare()
                session.seekTo(
                    (request.sourcePositionMs - request.trimStartMs).coerceAtLeast(0L) * 1_000L
                )
                session.setPlaybackSpeed(request.speed)
                decoders[request.id] = DecoderEntry(
                    sourceUri = request.sourceUri,
                    trimStartMs = request.trimStartMs,
                    trimEndMs = request.trimEndMs,
                    speed = request.speed,
                    session = session,
                    isStillImage = request.isStillImage,
                    isRunning = shouldRun
                )
                if (shouldRun) {
                    session.start()
                } else {
                    primePausedFrame(session)
                }
            } else {
                if (abs(existing.speed - request.speed) > SPEED_CHANGE_EPSILON) {
                    existing.session.setPlaybackSpeed(request.speed)
                    existing.speed = request.speed
                }
                if (forceSeek) {
                    existing.session.seekTo(
                        (request.sourcePositionMs - request.trimStartMs).coerceAtLeast(0L) * 1_000L
                    )
                    existing.isRunning = shouldRun
                    if (shouldRun) {
                        existing.session.start()
                    } else {
                        primePausedFrame(existing.session)
                    }
                } else if (existing.isRunning != shouldRun) {
                    existing.isRunning = shouldRun
                    if (shouldRun) {
                        existing.session.seekTo(
                            (request.sourcePositionMs - request.trimStartMs).coerceAtLeast(0L) * 1_000L
                        )
                        existing.session.start()
                    } else {
                        existing.session.stop()
                    }
                }
            }
        }
    }

    private suspend fun primePausedFrame(session: VideoDecoderSession) {
        session.primeFrame(FIRST_FRAME_TIMEOUT_MS)
    }

    private fun resolveClipSourceUri(clip: VideoClip): String {
        val activeProject = project
        return when {
            clip.isFreezeFrame && !clip.freezeFrameUri.isNullOrBlank() -> clip.freezeFrameUri!!
            clip.isReversed && !clip.reversedCacheUri.isNullOrBlank() -> clip.reversedCacheUri!!
            activeProject?.proxyModeEnabled == true &&
                clip.proxyState == com.vakedit.core.domain.model.ProxyState.READY &&
                !clip.proxyUri.isNullOrBlank() -> clip.proxyUri!!
            else -> clip.sourceUri
        }
    }

    private fun speedFor(clip: VideoClip, sourcePositionMs: Long): Float {
        val normalized = (
            (sourcePositionMs - clip.trimStartMs).toFloat() /
                clip.sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat()
            ).coerceIn(0f, 1f)
        return evaluateSpeedCurve.interpolateSpeed(clip.speedCurve, normalized)
    }

    private fun speedFor(overlay: VideoOverlay, sourcePositionMs: Long): Float {
        val normalized = (
            (sourcePositionMs - overlay.trimStartMs).toFloat() /
                overlay.trimmedDurationMs.coerceAtLeast(1L).toFloat()
            ).coerceIn(0f, 1f)
        return evaluateSpeedCurve.interpolateSpeed(overlay.speedCurve, normalized)
    }

    private fun audioConfigurationChanged(
        previous: VideoProject,
        updated: VideoProject
    ): Boolean =
        previous.audioClips != updated.audioClips ||
            previous.audioDucking != updated.audioDucking ||
            previous.clips.map { clip ->
                ClipAudioSignature(
                    id = clip.id,
                    sourceUri = clip.sourceUri,
                    trimStartMs = clip.trimStartMs,
                    trimEndMs = clip.trimEndMs,
                    timelineStartMs = clip.timelineStartMs,
                    speedCurve = clip.speedCurve,
                    volume = clip.volume,
                    isMuted = clip.isMuted,
                    isHidden = clip.isHidden,
                    isReversed = clip.isReversed,
                    reverseAudioMode = clip.reverseAudioMode,
                    reversedCacheUri = clip.reversedCacheUri,
                    isFreezeFrame = clip.isFreezeFrame
                )
            } != updated.clips.map { clip ->
                ClipAudioSignature(
                    id = clip.id,
                    sourceUri = clip.sourceUri,
                    trimStartMs = clip.trimStartMs,
                    trimEndMs = clip.trimEndMs,
                    timelineStartMs = clip.timelineStartMs,
                    speedCurve = clip.speedCurve,
                    volume = clip.volume,
                    isMuted = clip.isMuted,
                    isHidden = clip.isHidden,
                    isReversed = clip.isReversed,
                    reverseAudioMode = clip.reverseAudioMode,
                    reversedCacheUri = clip.reversedCacheUri,
                    isFreezeFrame = clip.isFreezeFrame
                )
            } ||
            previous.videoOverlays.map { overlay ->
                OverlayAudioSignature(
                    id = overlay.id,
                    sourceUri = overlay.sourceUri,
                    trimStartMs = overlay.trimStartMs,
                    trimEndMs = overlay.trimEndMs,
                    timelineStartMs = overlay.timelineStartMs,
                    speedCurve = overlay.speedCurve,
                    volume = overlay.volume,
                    isMuted = overlay.isMuted,
                    isHidden = overlay.isHidden,
                    fadeInMs = overlay.fadeInMs,
                    fadeOutMs = overlay.fadeOutMs
                )
            } != updated.videoOverlays.map { overlay ->
                OverlayAudioSignature(
                    id = overlay.id,
                    sourceUri = overlay.sourceUri,
                    trimStartMs = overlay.trimStartMs,
                    trimEndMs = overlay.trimEndMs,
                    timelineStartMs = overlay.timelineStartMs,
                    speedCurve = overlay.speedCurve,
                    volume = overlay.volume,
                    isMuted = overlay.isMuted,
                    isHidden = overlay.isHidden,
                    fadeInMs = overlay.fadeInMs,
                    fadeOutMs = overlay.fadeOutMs
                )
            }

    private fun projectDurationUs(project: VideoProject): Long {
        val primaryDurationMs = evaluateSpeedCurve.totalProjectDurationMs(project)
        val overlayDurationMs = project.videoOverlays.maxOfOrNull { overlay ->
            overlay.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
        } ?: 0L
        val audioDurationMs = project.audioClips.maxOfOrNull { it.endMs } ?: 0L
        val textDurationMs = project.textLayers.maxOfOrNull { it.endMs } ?: 0L
        val stickerDurationMs = project.stickerLayers.maxOfOrNull { it.endMs } ?: 0L
        return maxOf(
            primaryDurationMs,
            overlayDurationMs,
            audioDurationMs,
            textDurationMs,
            stickerDurationMs
        ) * 1_000L
    }

    private fun publishState(
        plan: TimelineFramePlan? = null,
        frames: Map<String, DecodedVideoFrame> = emptyMap(),
        frameRendered: Boolean = false
    ) {
        val currentProject = project
        _state.value = PreviewEngineState(
            positionUs = positionUs,
            durationUs = currentProject?.let(::projectDurationUs) ?: 0L,
            isPlaying = isPlaying,
            isBuffering = decoders.isNotEmpty() && frames.size < decoders.size,
            renderedFrames = _state.value.renderedFrames + if (frameRendered) 1L else 0L,
            droppedFrames = _state.value.droppedFrames,
            activeClipIds = plan?.let { active ->
                buildList {
                    active.primaryVideo?.clip?.id?.let(::add)
                    active.transitionIncomingVideo?.clip?.id?.let(::add)
                    active.videoOverlays.forEach { add(it.overlay.id) }
                }
            } ?: decoders.keys.toList(),
            aspectRatio = currentProject?.aspectRatio ?: com.vakedit.core.domain.model.AspectRatio.RATIO_9_16,
            cropMode = currentProject?.cropMode ?: com.vakedit.core.domain.model.CropMode.CROP,
            error = null
        )
    }

    private fun publishError(
        code: PreviewEngineErrorCode,
        message: String,
        isRecoverable: Boolean
    ) {
        _state.value = _state.value.copy(
            isPlaying = false,
            isBuffering = false,
            error = PreviewEngineError(code, message, isRecoverable)
        )
    }

    private suspend fun releaseDecoders() {
        decoders.values.forEach { entry ->
            runCatching { entry.session.release() }
        }
        decoders.clear()
    }

    private data class ClipAudioSignature(
        val id: String,
        val sourceUri: String,
        val trimStartMs: Long,
        val trimEndMs: Long,
        val timelineStartMs: Long,
        val speedCurve: List<com.vakedit.core.domain.model.SpeedPoint>,
        val volume: Float,
        val isMuted: Boolean,
        val isHidden: Boolean,
        val isReversed: Boolean,
        val reverseAudioMode: com.vakedit.core.domain.model.ReverseAudioMode,
        val reversedCacheUri: String?,
        val isFreezeFrame: Boolean
    )

    private data class OverlayAudioSignature(
        val id: String,
        val sourceUri: String,
        val trimStartMs: Long,
        val trimEndMs: Long,
        val timelineStartMs: Long,
        val speedCurve: List<com.vakedit.core.domain.model.SpeedPoint>,
        val volume: Float,
        val isMuted: Boolean,
        val isHidden: Boolean,
        val fadeInMs: Long,
        val fadeOutMs: Long
    )

    private data class DecoderRequest(
        val id: String,
        val sourceUri: String,
        val trimStartMs: Long,
        val trimEndMs: Long,
        val sourcePositionMs: Long,
        val speed: Float,
        val isStillImage: Boolean = false,
        val holdPlayback: Boolean = false
    )

    private class DecoderEntry(
        val sourceUri: String,
        val trimStartMs: Long,
        val trimEndMs: Long,
        var speed: Float,
        val session: VideoDecoderSession,
        val isStillImage: Boolean = false,
        var isRunning: Boolean = false
    ) {
        fun matches(request: DecoderRequest): Boolean =
            sourceUri == request.sourceUri &&
                trimStartMs == request.trimStartMs &&
                trimEndMs == request.trimEndMs &&
                isStillImage == request.isStillImage
    }

    private companion object {
        const val FRAME_INTERVAL_MS = 16L
        const val FIRST_FRAME_TIMEOUT_MS = 1_500L
        const val SPEED_CHANGE_EPSILON = 0.02f
        const val MAX_ACTIVE_VIDEO_DECODERS = 4
    }
}

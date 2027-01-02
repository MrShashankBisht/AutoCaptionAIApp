package com.vakedit.core.mediaengine.player

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.DesktopLutProcessor
import com.vakedit.core.mediaengine.lut.DesktopTransitionCompositor
import com.vakedit.core.mediaengine.timeline.TimelineScheduler
import com.vakedit.core.mediaengine.timeline.TransitionTimelineMath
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
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import org.jetbrains.skia.Color
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ShortBuffer
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Desktop hardware-accelerated [VideoPlayerPort] backed by JavaCV [FFmpegFrameGrabber]
 * (VideoToolbox on macOS, D3D11VA/DXVA2 on Windows with CPU fallback), Skia [ImageBitmap]
 * frame rendering, real-time `.cube` 3D LUT grading, speed curve modulation, and
 * synchronized `javax.sound.sampled` audio mixing.
 */
class DesktopVideoPlayer(
    private val assetResolver: OfflineAssetResolver,
    private val lutProcessor: DesktopLutProcessor,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : VideoPlayerPort {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val grabberMutex = Mutex()

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()
    override val isApplyingVideoEffects: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    private val _currentFrameFlow = MutableStateFlow<ImageBitmap?>(null)
    internal val currentFrameFlow: StateFlow<ImageBitmap?> = _currentFrameFlow.asStateFlow()

    private val _cropModeFlow = MutableStateFlow(CropMode.CROP)
    internal val cropModeFlow: StateFlow<CropMode> = _cropModeFlow.asStateFlow()

    private val _videoSizeFlow = MutableStateFlow(0 to 0)
    internal val videoSizeFlow: StateFlow<Pair<Int, Int>> = _videoSizeFlow.asStateFlow()

    private val overlayFrameFlows = mutableMapOf<String, MutableStateFlow<ImageBitmap?>>()

    private var currentProject: VideoProject? = null
    private var normalizedClips: List<VideoClip> = emptyList()
    private var clipFiles: Map<String, File> = emptyMap()
    private var overlayFiles: Map<String, File> = emptyMap()
    private var audioPcmCache: Map<String, ShortArray> = emptyMap()

    private val mainGrabbers = mutableMapOf<String, GrabberHandle>()
    private val overlayGrabbers = mutableMapOf<String, GrabberHandle>()

    private var isGloballyMuted: Boolean = false
    private var isReleased: Boolean = false
    private var playbackJob: Job? = null

    internal fun overlayFrameFlow(overlayId: String): StateFlow<ImageBitmap?> =
        overlayFrameFlows.getOrPut(overlayId) { MutableStateFlow(null) }.asStateFlow()

    override suspend fun loadProject(project: VideoProject) {
        if (isReleased) return
        pause()

        val resolvedClips = normalizeClips(project)
        val newClipFiles = mutableMapOf<String, File>()
        for (clip in resolvedClips) {
            assetResolver.resolveLocalFile(clip.sourceUri)?.let { newClipFiles[clip.id] = it }
        }
        val newOverlayFiles = mutableMapOf<String, File>()
        for (ov in project.videoOverlays) {
            assetResolver.resolveLocalFile(ov.sourceUri)?.let { newOverlayFiles[ov.id] = it }
        }

        val newAudioPcm = mutableMapOf<String, ShortArray>()
        for (audio in project.audioClips) {
            val file = assetResolver.resolveLocalFile(audio.assetPath) ?: continue
            newAudioPcm[audio.assetPath] = decodeStereo44kPcm(file)
        }
        for (clip in resolvedClips) {
            val file = newClipFiles[clip.id] ?: continue
            if (!newAudioPcm.containsKey(clip.sourceUri)) {
                newAudioPcm[clip.sourceUri] = decodeStereo44kPcm(file)
            }
        }
        for (ov in project.videoOverlays) {
            val file = newOverlayFiles[ov.id] ?: continue
            if (!newAudioPcm.containsKey(ov.sourceUri)) {
                newAudioPcm[ov.sourceUri] = decodeStereo44kPcm(file)
            }
        }

        grabberMutex.withLock {
            releaseGrabbersLocked()
            currentProject = project
            normalizedClips = resolvedClips
            clipFiles = newClipFiles
            overlayFiles = newOverlayFiles
            audioPcmCache = newAudioPcm
            _cropModeFlow.value = project.cropMode
        }

        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
        val clampedPos = _playbackState.value.positionMs.coerceIn(0L, totalMs)
        _playbackState.value = PlaybackState(
            isPlaying = false,
            positionMs = clampedPos,
            totalDurationMs = totalMs,
            isBuffering = false,
            activeClipId = findActiveClip(clampedPos)?.id
        )
        renderAtPosition(clampedPos)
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

        val missingAudio = mutableMapOf<String, ShortArray>()
        for (audio in project.audioClips) {
            if (!audioPcmCache.containsKey(audio.assetPath)) {
                assetResolver.resolveLocalFile(audio.assetPath)?.let { file ->
                    missingAudio[audio.assetPath] = decodeStereo44kPcm(file)
                }
            }
        }

        grabberMutex.withLock {
            currentProject = project
            normalizedClips = resolvedClips
            if (missingAudio.isNotEmpty()) {
                audioPcmCache = audioPcmCache + missingAudio
            }
            _cropModeFlow.value = project.cropMode
        }

        val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
        val clampedPos = _playbackState.value.positionMs.coerceIn(0L, totalMs)
        _playbackState.value = _playbackState.value.copy(
            positionMs = clampedPos,
            totalDurationMs = totalMs,
            activeClipId = findActiveClip(clampedPos)?.id
        )
        if (!_playbackState.value.isPlaying) {
            renderAtPosition(clampedPos)
        }
    }

    override fun play() {
        if (isReleased || _playbackState.value.isPlaying) return
        val total = _playbackState.value.totalDurationMs
        if (total <= 0L) return

        val startPos = if (_playbackState.value.positionMs >= total - 30L) 0L else _playbackState.value.positionMs
        _playbackState.value = _playbackState.value.copy(isPlaying = true, positionMs = startPos)

        playbackJob?.cancel()
        playbackJob = scope.launch {
            runPlaybackLoop(startPos)
        }
    }

    override fun pause() {
        playbackJob?.cancel()
        playbackJob = null
        if (_playbackState.value.isPlaying) {
            _playbackState.value = _playbackState.value.copy(isPlaying = false)
        }
    }

    override fun seekTo(positionMs: Long) {
        if (isReleased) return
        val total = _playbackState.value.totalDurationMs
        val clamped = positionMs.coerceIn(0L, total)
        val wasPlaying = _playbackState.value.isPlaying
        if (wasPlaying) {
            pause()
        }
        _playbackState.value = _playbackState.value.copy(
            positionMs = clamped,
            activeClipId = findActiveClip(clamped)?.id
        )
        scope.launch {
            renderAtPosition(clamped)
            if (wasPlaying) {
                play()
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        isGloballyMuted = muted
    }

    override fun release() {
        isReleased = true
        pause()
        scope.launch {
            grabberMutex.withLock {
                releaseGrabbersLocked()
                audioPcmCache = emptyMap()
            }
            scope.cancel()
        }
    }

    private suspend fun runPlaybackLoop(initialPositionMs: Long) {
        var posMs = initialPositionMs
        val frameStepMs = 33L // ~30fps playback cadence
        val audioLine = openAudioLineOrNull()
        var wallClockLastNs = System.nanoTime()

        try {
            while (scope.isActive && !isReleased) {
                val project = currentProject ?: break
                val totalMs = evaluateSpeedCurve.totalProjectDurationMs(project)
                if (posMs >= totalMs) {
                    _playbackState.value = _playbackState.value.copy(
                        isPlaying = false,
                        positionMs = totalMs,
                        activeClipId = findActiveClip(totalMs)?.id
                    )
                    break
                }

                renderAtPosition(posMs)

                // Mix and write one frame-duration of 44.1kHz stereo audio
                if (audioLine != null) {
                    val pcmBytes = mixAudioSliceBytes(project, posMs, frameStepMs)
                    audioLine.write(pcmBytes, 0, pcmBytes.size)
                }

                val nowNs = System.nanoTime()
                val elapsedMs = ((nowNs - wallClockLastNs) / 1_000_000L).coerceIn(1L, 80L)
                wallClockLastNs = nowNs
                val sleepMs = (frameStepMs - elapsedMs).coerceAtLeast(1L)
                if (audioLine == null) {
                    delay(frameStepMs)
                } else if (sleepMs > 2L) {
                    delay(sleepMs)
                }

                posMs = (posMs + frameStepMs).coerceAtMost(totalMs)
                _playbackState.value = _playbackState.value.copy(
                    isPlaying = true,
                    positionMs = posMs,
                    totalDurationMs = totalMs,
                    activeClipId = findActiveClip(posMs)?.id
                )
            }
        } finally {
            runCatching {
                audioLine?.drain()
                audioLine?.stop()
                audioLine?.close()
            }
        }
    }

    private suspend fun renderAtPosition(positionMs: Long) {
        val project = currentProject ?: return
        val scheduler = TimelineScheduler(evaluateSpeedCurve)
        val evaluateKeyframes = EvaluateKeyframesUseCase()
        val plan = scheduler.evaluate(project, positionMs)
        val primary = plan.primaryVideo

        if (primary != null) {
            val activeClip = primary.clip
            val transition = plan.activeTransition
            val incoming = plan.transitionIncomingVideo

            val bitmap = grabberMutex.withLock {
                val fileA = clipFiles[activeClip.id] ?: return@withLock null
                val handleA = getOrOpenGrabber(mainGrabbers, activeClip.id, fileA) ?: return@withLock null
                val rawA = grabFrameNearTimestamp(handleA, primary.sourcePositionMs) ?: return@withLock null
                val lutA = lutProcessor.getLut(activeClip.lutFilter, activeClip.lutIntensity)
                val imgA = frameToImage(rawA, lutA, activeClip.mask, primary.timelineOffsetMs) ?: return@withLock null
                _videoSizeFlow.value = imgA.width to imgA.height

                if (transition != null &&
                    transition.type != TransitionType.NONE &&
                    plan.easedTransitionProgress > 0.0005f
                ) {
                    val imgB = incoming?.let { inc ->
                        val fileB = clipFiles[inc.clip.id] ?: return@let null
                        val handleB = getOrOpenGrabber(mainGrabbers, inc.clip.id, fileB) ?: return@let null
                        val rawB = grabFrameNearTimestamp(handleB, inc.sourcePositionMs) ?: return@let null
                        val lutB = lutProcessor.getLut(inc.clip.lutFilter, inc.clip.lutIntensity)
                        frameToImage(rawB, lutB, inc.clip.mask, inc.timelineOffsetMs)
                    }
                    val outW = imgA.width.coerceAtLeast(2)
                    val outH = imgA.height.coerceAtLeast(2)
                    val surface = Surface.makeRasterN32Premul(outW, outH)
                    val canvas = surface.canvas
                    canvas.clear(Color.BLACK)
                    val tfA = evaluateKeyframes.evaluate(activeClip.keyframes, primary.timelineOffsetMs, activeClip.baseTransform())
                    val tfB = incoming?.let { inc ->
                        evaluateKeyframes.evaluate(inc.clip.keyframes, inc.timelineOffsetMs, inc.clip.baseTransform())
                    } ?: tfA
                    DesktopTransitionCompositor.drawTransition(
                        canvas = canvas,
                        outgoing = imgA,
                        incoming = imgB,
                        outW = outW.toFloat(),
                        outH = outH.toFloat(),
                        cropMode = project.cropMode,
                        outTransform = tfA,
                        inTransform = tfB,
                        transition = transition,
                        easedProgress = plan.easedTransitionProgress
                    )
                    val composite = surface.makeImageSnapshot()
                    val resultBmp = composite.toComposeImageBitmap()
                    composite.close()
                    surface.close()
                    imgB?.close()
                    imgA.close()
                    resultBmp
                } else {
                    val resultBmp = imgA.toComposeImageBitmap()
                    imgA.close()
                    resultBmp
                }
            }
            if (bitmap != null) {
                _currentFrameFlow.value = bitmap
            }
        }

        // Render active video overlays
        for (ov in project.videoOverlays) {
            val flow = overlayFrameFlows.getOrPut(ov.id) { MutableStateFlow(null) }
            val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
            val endMs = ov.timelineStartMs + effDur
            if (positionMs !in ov.timelineStartMs..endMs) {
                if (flow.value != null) flow.value = null
                continue
            }
            val offsetMs = (positionMs - ov.timelineStartMs).coerceAtLeast(0L)
            val sourceOffset = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(ov, offsetMs)
            val sourceMs = (ov.trimStartMs + sourceOffset).coerceIn(ov.trimStartMs, ov.trimEndMs)
            val ovBitmap = grabberMutex.withLock {
                val file = overlayFiles[ov.id] ?: return@withLock null
                val handle = getOrOpenGrabber(overlayGrabbers, ov.id, file) ?: return@withLock null
                val rawFrame = grabFrameNearTimestamp(handle, sourceMs) ?: return@withLock null
                val lut = lutProcessor.getLut(ov.lutFilter, ov.lutIntensity)
                frameToImage(rawFrame, lut, ov.mask, offsetMs)?.toComposeImageBitmap()
            }
            if (ovBitmap != null) {
                flow.value = ovBitmap
            }
        }
    }

    private fun getOrOpenGrabber(
        pool: MutableMap<String, GrabberHandle>,
        key: String,
        file: File
    ): GrabberHandle? {
        pool[key]?.let { existing ->
            if (existing.file.absolutePath == file.absolutePath) return existing
            existing.close()
            pool.remove(key)
        }
        val grabber = openHardwareOrSoftwareGrabber(file) ?: return null
        val handle = GrabberHandle(file = file, grabber = grabber)
        pool[key] = handle
        return handle
    }

    private fun openHardwareOrSoftwareGrabber(file: File): FFmpegFrameGrabber? {
        val hwAccelHint = detectDesktopHwAccel()
        if (hwAccelHint != null) {
            val hw = runCatching {
                FFmpegFrameGrabber(file).apply {
                    pixelFormat = avutil.AV_PIX_FMT_BGR24
                    setOption("hwaccel", hwAccelHint)
                    start()
                }
            }.getOrNull()
            if (hw != null) return hw
        }
        return runCatching {
            FFmpegFrameGrabber(file).apply {
                pixelFormat = avutil.AV_PIX_FMT_BGR24
                start()
            }
        }.getOrNull()
    }

    private fun grabFrameNearTimestamp(handle: GrabberHandle, targetMs: Long): Frame? {
        val targetUs = targetMs.coerceAtLeast(0L) * 1_000L
        val deltaUs = targetUs - handle.lastTimestampUs
        // Seek if jumping backwards or forward by > 350ms
        if (handle.lastTimestampUs < 0L || deltaUs < -20_000L || deltaUs > 350_000L) {
            runCatching { handle.grabber.setVideoTimestamp(targetUs) }
        }
        var frame = runCatching { handle.grabber.grabImage() }.getOrNull()
        var guard = 0
        while (frame != null && handle.grabber.timestamp < targetUs - 35_000L && guard < 12) {
            frame = runCatching { handle.grabber.grabImage() }.getOrNull()
            guard++
        }
        if (frame != null) {
            handle.lastTimestampUs = handle.grabber.timestamp
        }
        return frame
    }

    private fun frameToImage(
        frame: Frame,
        lut: com.vakedit.core.mediaengine.lut.CubeLutData?,
        mask: LayerMask? = null,
        maskTimeOffsetMs: Long = 0L
    ): Image? {
        val buf = frame.image?.firstOrNull() as? ByteBuffer ?: return null
        val w = frame.imageWidth
        val h = frame.imageHeight
        if (w <= 0 || h <= 0) return null
        val raw = ByteArray(buf.remaining())
        buf.duplicate().get(raw)
        return lutProcessor.bgrToBgraImage(
            bgrBytes = raw,
            width = w,
            height = h,
            srcStride = frame.imageStride,
            lut = lut,
            mask = mask,
            maskTimeOffsetMs = maskTimeOffsetMs
        )
    }

    private fun mixAudioSliceBytes(project: VideoProject, startMs: Long, durationMs: Long): ByteArray {
        val sampleCount = ((SAMPLE_RATE * durationMs) / 1000L).toInt().coerceAtLeast(1)
        val outBytes = ByteArray(sampleCount * 4) // 2 channels * 2 bytes (16-bit LE)
        if (isGloballyMuted) return outBytes

        val mixFloat = FloatArray(sampleCount * 2)
        val transitionWindows = TransitionTimelineMath.computeTransitionWindows(normalizedClips, evaluateSpeedCurve)
        val lastVisibleIdx = normalizedClips.indexOfLast { !it.isHidden }
        val activeClip = findActiveClip(startMs)
        val activeClipIdx = activeClip?.let { normalizedClips.indexOf(it) } ?: -1

        // 1. Main clip audio (with crossfade envelope over transition cuts)
        if (activeClip != null && activeClipIdx >= 0 && !activeClip.isMuted && activeClip.volume > 0.001f) {
            val pcm = audioPcmCache[activeClip.sourceUri]
            if (pcm != null && pcm.isNotEmpty()) {
                val clipOffsetMs = (startMs - activeClip.timelineStartMs).coerceAtLeast(0L)
                val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(activeClip)
                val transGain = DesktopTransitionCompositor.clipCrossfadeGain(
                    clipIndex = activeClipIdx,
                    clipTimelineStartMs = activeClip.timelineStartMs,
                    clipEffectiveDurationMs = effDur,
                    timelinePosMs = startMs,
                    windows = transitionWindows,
                    isLastVisible = activeClipIdx == lastVisibleIdx,
                    clip = activeClip
                )
                val srcOffsetMs = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(activeClip, clipOffsetMs)
                val sourceMs = activeClip.trimStartMs + srcOffsetMs
                val normU = (srcOffsetMs.toFloat() / activeClip.sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val speed = evaluateSpeedCurve.interpolateSpeed(activeClip.speedCurve, normU)
                addPcmSlice(mixFloat, pcm, sourceMs, speed, activeClip.volume * transGain, sampleCount)
            }
        }

        // 2. Active video overlay audio
        for (ov in project.videoOverlays) {
            if (ov.isMuted || ov.volume <= 0.001f) continue
            val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
            if (startMs !in ov.timelineStartMs..(ov.timelineStartMs + effDur)) continue
            val pcm = audioPcmCache[ov.sourceUri] ?: continue
            val relMs = (startMs - ov.timelineStartMs).coerceAtLeast(0L)
            val gain = ov.volume * fadeGain(relMs, effDur, ov.fadeInMs, ov.fadeOutMs)
            val srcOffsetMs = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(ov, relMs)
            val sourceMs = ov.trimStartMs + srcOffsetMs
            val normU = (srcOffsetMs.toFloat() / ov.trimmedDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val speed = evaluateSpeedCurve.interpolateSpeed(ov.speedCurve, normU)
            addPcmSlice(mixFloat, pcm, sourceMs, speed, gain, sampleCount)
        }

        // 3. Companion AudioClips (Music / SFX / Extracted)
        for (audio in project.audioClips) {
            if (audio.isMuted || audio.volume <= 0.001f) continue
            if (startMs !in audio.startMs..audio.endMs) continue
            val pcm = audioPcmCache[audio.assetPath] ?: continue
            val relMs = (startMs - audio.startMs).coerceAtLeast(0L)
            val gain = audio.volume * fadeGain(relMs, audio.durationMs, audio.fadeInMs, audio.fadeOutMs)
            val sourceMs = audio.sourceStartMs + relMs
            addPcmSlice(mixFloat, pcm, sourceMs, 1f, gain, sampleCount)
        }

        for (i in 0 until sampleCount * 2) {
            val clamped = (mixFloat[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
            outBytes[i * 2] = (clamped.toInt() and 0xFF).toByte()
            outBytes[i * 2 + 1] = ((clamped.toInt() shr 8) and 0xFF).toByte()
        }
        return outBytes
    }

    private fun addPcmSlice(
        dest: FloatArray,
        src: ShortArray,
        sourceStartMs: Long,
        speed: Float,
        gain: Float,
        sampleCount: Int
    ) {
        if (src.size < 2 || gain <= 0.001f) return
        val totalSrcFrames = src.size / 2
        val startFrame = ((sourceStartMs * SAMPLE_RATE) / 1000.0)
        for (i in 0 until sampleCount) {
            val srcFrame = (startFrame + i * speed).roundToLong()
            if (srcFrame < 0L || srcFrame >= totalSrcFrames) continue
            val idx = srcFrame.toInt() * 2
            dest[i * 2] += (src[idx] / 32768f) * gain
            dest[i * 2 + 1] += (src[idx + 1] / 32768f) * gain
        }
    }

    private fun fadeGain(relMs: Long, totalMs: Long, fadeInMs: Long, fadeOutMs: Long): Float {
        var g = 1f
        if (fadeInMs > 0L && relMs < fadeInMs) {
            g *= (relMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        if (fadeOutMs > 0L && totalMs - relMs < fadeOutMs) {
            g *= ((totalMs - relMs).toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
        }
        return g
    }

    private fun decodeStereo44kPcm(file: File): ShortArray {
        return runCatching {
            val grabber = FFmpegFrameGrabber(file).apply {
                sampleRate = SAMPLE_RATE
                audioChannels = 2
                start()
            }
            try {
                if (grabber.audioChannels <= 0) return@runCatching ShortArray(0)
                val samples = ArrayList<Short>(44_100 * 10)
                while (true) {
                    val frame = grabber.grabSamples() ?: break
                    val buf = frame.samples?.firstOrNull() as? ShortBuffer ?: continue
                    val dup = buf.duplicate()
                    while (dup.hasRemaining()) {
                        samples.add(dup.get())
                    }
                }
                samples.toShortArray()
            } finally {
                runCatching { grabber.stop() }
                runCatching { grabber.release() }
            }
        }.getOrDefault(ShortArray(0))
    }

    private fun openAudioLineOrNull(): SourceDataLine? = runCatching {
        val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 2, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        if (!AudioSystem.isLineSupported(info)) return null
        (AudioSystem.getLine(info) as SourceDataLine).apply {
            open(format, SAMPLE_RATE / 4)
            start()
        }
    }.getOrNull()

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

    private fun releaseGrabbersLocked() {
        mainGrabbers.values.forEach { it.close() }
        mainGrabbers.clear()
        overlayGrabbers.values.forEach { it.close() }
        overlayGrabbers.clear()
    }

    private fun detectDesktopHwAccel(): String? {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            os.contains("mac") -> "videotoolbox"
            os.contains("win") -> "d3d11va"
            else -> null
        }
    }

    private class GrabberHandle(
        val file: File,
        val grabber: FFmpegFrameGrabber,
        var lastTimestampUs: Long = -1L
    ) {
        fun close() {
            runCatching { grabber.stop() }
            runCatching { grabber.release() }
        }
    }

    companion object {
        private const val SAMPLE_RATE = 44_100
    }
}

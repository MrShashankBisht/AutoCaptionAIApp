package com.vakedit.core.mediaengine.preview

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.AudioDuckingConfig
import com.vakedit.core.domain.model.AudioFxConfig
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.ReverseAudioMode
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.audio.AndroidPcmDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Dedicated PCM preview mixer for music, SFX, primary video audio, and video-overlay audio.
 *
 * Source audio is decoded off the playback loop, mixed into fixed 20 ms blocks, and written to one
 * streaming AudioTrack. Video source offsets follow the same speed-curve mapping as the timeline.
 */
class AndroidPreviewAudioMixer(
    private val pcmDecoder: AndroidPcmDecoder,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) : PreviewAudioMixer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val clockLock = Any()
    private var preparedTracks: List<PreparedAudioTrack> = emptyList()
    private var duckingConfig = AudioDuckingConfig()
    private var duckingEnvelope = 1f
    private var audioTrack: AudioTrack? = null
    private var playbackJob: Job? = null
    @Volatile
    private var isPlaying = false
    @Volatile
    private var isMuted = false
    @Volatile
    private var released = false
    private var positionUs = 0L
    private var positionRevision = 0L

    override suspend fun configure(project: VideoProject) = mutex.withLock {
        check(!released) { "Audio mixer has been released" }
        isPlaying = false
        stopPlaybackLoop()
        audioTrack?.pause()
        audioTrack?.flush()

        val prepared = mutableListOf<PreparedAudioTrack>()
        duckingConfig = project.audioDucking
        duckingEnvelope = 1f

        project.audioClips.forEach { clip ->
            if (clip.isHidden || clip.isMuted) return@forEach
            val availableSourceMs = (clip.sourceDurationMs - clip.sourceStartMs).coerceAtLeast(0L)
            val decodeDurationMs = minOf(clip.durationMs, availableSourceMs)
            val decoded = pcmDecoder.decodeTo16kMono(
                sourceUri = clip.assetPath,
                startMs = clip.sourceStartMs,
                durationMs = decodeDurationMs
            ).getOrThrow()
            val keyframes = clip.volumeKeyframes.sortedBy { it.timeOffsetMs }
            prepared += PreparedAudioTrack(
                id = clip.id,
                timelineStartMs = clip.startMs,
                timelineEndMs = clip.endMs,
                samples16kMono = decoded.samples,
                sourceSpeedAtSourceOffsetMs = { 1f },
                sourceOffsetAtTimelineMs = { timelineMs -> timelineMs - clip.startMs },
                volumeAtTimelineMs = { timelineMs ->
                    volumeAt(clip.volume, keyframes, timelineMs - clip.startMs)
                },
                fadeInMs = clip.fadeInMs,
                fadeOutMs = clip.fadeOutMs,
                isVoiceover = clip.isVoiceover,
                duckingTarget = clip.duckingTarget,
                fxConfig = clip.fxConfig
            )
        }

        val normalizedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        normalizedClips.forEach { clip ->
            if (clip.isHidden || clip.isMuted || clip.isFreezeFrame) return@forEach
            if (clip.isReversed && clip.reverseAudioMode == ReverseAudioMode.MUTE) return@forEach

            val useReversedCache = clip.isReversed && !clip.reversedCacheUri.isNullOrBlank()
            val sourceUri = if (useReversedCache) clip.reversedCacheUri!! else clip.sourceUri
            val sourceStartMs = if (useReversedCache) 0L else clip.trimStartMs
            val sourceDurationMs = clip.sourceTrimmedDurationMs
            val decoded = pcmDecoder.decodeTo16kMono(
                sourceUri = sourceUri,
                startMs = sourceStartMs,
                durationMs = sourceDurationMs
            ).getOrNull() ?: return@forEach
            val samples = decoded.samples
            if (clip.isReversed && !useReversedCache && clip.reverseAudioMode == ReverseAudioMode.REVERSE_AUDIO) {
                samples.reverse()
            }
            val effectiveDurationMs = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            prepared += PreparedAudioTrack(
                id = clip.id,
                timelineStartMs = clip.timelineStartMs,
                timelineEndMs = clip.timelineStartMs + effectiveDurationMs,
                samples16kMono = samples,
                sourceOffsetAtTimelineMs = { timelineMs ->
                    evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(
                        clip,
                        (timelineMs - clip.timelineStartMs).coerceIn(0L, effectiveDurationMs)
                    )
                },
                sourceSpeedAtSourceOffsetMs = { sourceOffsetMs ->
                    evaluateSpeedCurve.interpolateSpeed(
                        clip.speedCurve,
                        sourceOffsetMs.toFloat() / clip.sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat()
                    )
                },
                volumeAtTimelineMs = { clip.volume },
                fadeInMs = 0L,
                fadeOutMs = if (clip.transitionOut.type == TransitionType.FADE) {
                    clip.transitionOut.durationMs
                } else {
                    0L
                },
                isVoiceover = false,
                duckingTarget = true,
                fxConfig = AudioFxConfig()
            )
        }

        project.videoOverlays.forEach { overlay ->
            if (overlay.isHidden || overlay.isMuted) return@forEach
            val decoded = pcmDecoder.decodeTo16kMono(
                sourceUri = overlay.sourceUri,
                startMs = overlay.trimStartMs,
                durationMs = overlay.trimmedDurationMs
            ).getOrNull() ?: return@forEach
            val effectiveDurationMs = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
            prepared += PreparedAudioTrack(
                id = overlay.id,
                timelineStartMs = overlay.timelineStartMs,
                timelineEndMs = overlay.timelineStartMs + effectiveDurationMs,
                samples16kMono = decoded.samples,
                sourceOffsetAtTimelineMs = { timelineMs ->
                    evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(
                        overlay,
                        (timelineMs - overlay.timelineStartMs).coerceIn(0L, effectiveDurationMs)
                    )
                },
                sourceSpeedAtSourceOffsetMs = { sourceOffsetMs ->
                    evaluateSpeedCurve.interpolateSpeed(
                        overlay.speedCurve,
                        sourceOffsetMs.toFloat() / overlay.trimmedDurationMs.coerceAtLeast(1L).toFloat()
                    )
                },
                volumeAtTimelineMs = { overlay.volume },
                fadeInMs = overlay.fadeInMs,
                fadeOutMs = overlay.fadeOutMs,
                isVoiceover = false,
                duckingTarget = true,
                fxConfig = AudioFxConfig()
            )
        }

        preparedTracks = prepared
        if (preparedTracks.isNotEmpty()) ensureAudioTrack()
        synchronized(clockLock) {
            positionUs = 0L
            positionRevision += 1L
        }
    }

    override suspend fun seekTo(positionUs: Long) = mutex.withLock {
        check(!released) { "Audio mixer has been released" }
        val resumeAfterSeek = isPlaying
        isPlaying = false
        stopPlaybackLoop()
        synchronized(clockLock) {
            this.positionUs = positionUs.coerceAtLeast(0L)
            positionRevision += 1L
        }
        preparedTracks.forEach { it.fxState.reset() }
        duckingEnvelope = 1f
        audioTrack?.pause()
        audioTrack?.flush()
        if (resumeAfterSeek && preparedTracks.isNotEmpty()) {
            isPlaying = true
            audioTrack?.play()
            playbackJob = scope.launch { writeAudioBlocks() }
        }
    }

    override suspend fun play() = mutex.withLock {
        if (released || isPlaying || preparedTracks.isEmpty()) return@withLock
        val track = ensureAudioTrack()
        isPlaying = true
        track.play()
        playbackJob = scope.launch { writeAudioBlocks() }
    }

    override suspend fun pause() = mutex.withLock {
        if (!isPlaying) return@withLock
        isPlaying = false
        stopPlaybackLoop()
        audioTrack?.pause()
        audioTrack?.flush()
    }

    override fun setMuted(muted: Boolean) {
        isMuted = muted
    }

    override suspend fun release() {
        if (released) return
        mutex.withLock {
            if (released) return@withLock
            isPlaying = false
            stopPlaybackLoop()
            audioTrack?.let { track ->
                runCatching { track.pause() }
                runCatching { track.flush() }
                runCatching { track.release() }
            }
            audioTrack = null
            preparedTracks = emptyList()
            released = true
        }
        scope.cancel()
    }

    private suspend fun writeAudioBlocks() {
        val output = FloatArray(BLOCK_FRAMES * CHANNEL_COUNT)
        while (isPlaying && currentCoroutineContext().isActive) {
            val (blockStartUs, revision) = synchronized(clockLock) {
                positionUs to positionRevision
            }
            mixBlock(blockStartUs, output)
            var offset = 0
            val track = audioTrack ?: return
            while (offset < output.size && isPlaying && currentCoroutineContext().isActive) {
                val written = track.write(
                    output,
                    offset,
                    output.size - offset,
                    AudioTrack.WRITE_BLOCKING
                )
                if (written <= 0) {
                    Log.w(TAG, "AudioTrack stopped accepting preview PCM: $written")
                    isPlaying = false
                    return
                }
                offset += written
            }
            synchronized(clockLock) {
                if (positionRevision == revision) {
                    positionUs = blockStartUs + BLOCK_DURATION_US
                }
            }
        }
    }

    private fun mixBlock(blockStartUs: Long, output: FloatArray) {
        output.fill(0f)
        if (isMuted) return

        val cursors = preparedTracks.map(::TrackCursor)
        val duckGain = Math.pow(
            10.0,
            duckingConfig.strengthDb.coerceAtMost(0f).toDouble() / 20.0
        ).toFloat().coerceIn(0f, 1f)

        for (frame in 0 until BLOCK_FRAMES) {
            val timelineUs = blockStartUs + frame * 1_000_000L / OUTPUT_SAMPLE_RATE
            val voiceoverActive = duckingConfig.enabled && cursors.any { cursor ->
                cursor.track.isVoiceover && kotlin.math.abs(cursor.sampleAt(timelineUs)) >= VOICE_ACTIVITY_THRESHOLD
            }
            val targetDuckingGain = if (voiceoverActive) duckGain else 1f
            if (duckingConfig.enabled) {
                val timeConstantMs = (if (targetDuckingGain < duckingEnvelope) {
                    duckingConfig.attackMs
                } else {
                    duckingConfig.releaseMs
                }).coerceAtLeast(1L)
                val frameDurationMs = 1_000f / OUTPUT_SAMPLE_RATE.toFloat()
                val smoothing = (1.0 - kotlin.math.exp(-frameDurationMs / timeConstantMs.toFloat()))
                    .toFloat()
                duckingEnvelope += (targetDuckingGain - duckingEnvelope) * smoothing
            } else {
                duckingEnvelope = 1f
            }

            var mixedSample = 0f
            cursors.forEach { cursor ->
                var sample = cursor.sampleAt(timelineUs)
                if (cursor.track.duckingTarget && !cursor.track.isVoiceover) {
                    sample *= duckingEnvelope
                }
                mixedSample += sample
            }
            val outputIndex = frame * CHANNEL_COUNT
            output[outputIndex] = mixedSample.coerceIn(-1f, 1f)
            output[outputIndex + 1] = mixedSample.coerceIn(-1f, 1f)
        }
    }

    private inner class TrackCursor(val track: PreparedAudioTrack) {
        private var cachedTimelineMs = Long.MIN_VALUE
        private var cachedSourceOffsetMs = 0L
        private var cachedSourceSpeed = 1f
        private var cachedGain = 0f
        private var cachedSampleTimeUs = Long.MIN_VALUE
        private var cachedProcessedSample = 0f

        fun sampleAt(timelineUs: Long): Float {
            if (timelineUs == cachedSampleTimeUs) return cachedProcessedSample
            val timelineMs = timelineUs / 1_000L
            if (timelineMs < track.timelineStartMs || timelineMs >= track.timelineEndMs) return 0f

            if (timelineMs != cachedTimelineMs) {
                cachedTimelineMs = timelineMs
                cachedSourceOffsetMs = track.sourceOffsetAtTimelineMs(timelineMs).coerceAtLeast(0L)
                cachedSourceSpeed = track.sourceSpeedAtSourceOffsetMs(cachedSourceOffsetMs)
                    .coerceIn(0.125f, 8f)
                cachedGain = track.volumeAtTimelineMs(timelineMs).coerceIn(0f, 1f)
                val clipOffsetMs = timelineMs - track.timelineStartMs
                if (track.fadeInMs > 0L && clipOffsetMs < track.fadeInMs) {
                    cachedGain *= (clipOffsetMs.toFloat() / track.fadeInMs.toFloat())
                        .coerceIn(0f, 1f)
                }
                val remainingMs = track.timelineEndMs - timelineMs
                if (track.fadeOutMs > 0L && remainingMs < track.fadeOutMs) {
                    cachedGain *= (remainingMs.toFloat() / track.fadeOutMs.toFloat())
                        .coerceIn(0f, 1f)
                }
            }

            val subMillisecondUs = timelineUs % 1_000L
            val sourceOffsetUs = cachedSourceOffsetMs * 1_000L +
                (subMillisecondUs * cachedSourceSpeed).toLong()
            val sourcePosition = sourceOffsetUs * INPUT_SAMPLE_RATE.toDouble() / 1_000_000.0
            val sourceIndex = sourcePosition.toInt()
            if (sourceIndex !in track.samples16kMono.indices) return 0f
            val nextIndex = (sourceIndex + 1).coerceAtMost(track.samples16kMono.lastIndex)
            val fraction = (sourcePosition - sourceIndex).toFloat()
            val sourceSample = track.samples16kMono[sourceIndex] * (1f - fraction) +
                track.samples16kMono[nextIndex] * fraction
            val processed = track.fxState.process(sourceSample) * cachedGain
            cachedSampleTimeUs = timelineUs
            cachedProcessedSample = processed
            return processed
        }
    }

    private fun volumeAt(
        baseVolume: Float,
        keyframes: List<com.vakedit.core.domain.model.AudioVolumeKeyframe>,
        offsetMs: Long
    ): Float {
        if (keyframes.isEmpty()) return baseVolume
        val first = keyframes.first()
        if (offsetMs <= first.timeOffsetMs) return first.volume.coerceIn(0f, 1f)
        val last = keyframes.last()
        if (offsetMs >= last.timeOffsetMs) return last.volume.coerceIn(0f, 1f)

        for (index in 0 until keyframes.lastIndex) {
            val left = keyframes[index]
            val right = keyframes[index + 1]
            if (offsetMs <= right.timeOffsetMs) {
                val span = (right.timeOffsetMs - left.timeOffsetMs).coerceAtLeast(1L)
                val fraction = (offsetMs - left.timeOffsetMs).toFloat() / span.toFloat()
                return (left.volume + (right.volume - left.volume) * fraction)
                    .coerceIn(0f, 1f)
            }
        }
        return baseVolume
    }

    private fun ensureAudioTrack(): AudioTrack {
        audioTrack?.let { return it }
        val format = AudioFormat.Builder()
            .setSampleRate(OUTPUT_SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .build()
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val minBufferBytes = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        ).coerceAtLeast(BLOCK_FRAMES * CHANNEL_COUNT * Float.SIZE_BYTES * 2)
        return AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also { track ->
                check(track.state == AudioTrack.STATE_INITIALIZED) {
                    "Unable to initialize the preview AudioTrack"
                }
                audioTrack = track
            }
    }

    private suspend fun stopPlaybackLoop() {
        playbackJob?.cancelAndJoin()
        playbackJob = null
    }

    private class AudioFxState(config: AudioFxConfig) {
        private val echoMix = config.echoMix.coerceIn(0f, 1f)
        private val reverbMix = config.reverbMix.coerceIn(0f, 1f)
        private val echoBuffer = FloatArray(
            (config.echoDelayMs.coerceIn(20L, 2_000L) * OUTPUT_SAMPLE_RATE / 1_000L)
                .toInt()
                .coerceAtLeast(1)
        )
        private val reverbBuffer = FloatArray((echoBuffer.size * 2).coerceAtLeast(2))
        private var echoIndex = 0
        private var reverbIndex = 0

        fun reset() {
            echoBuffer.fill(0f)
            reverbBuffer.fill(0f)
            echoIndex = 0
            reverbIndex = 0
        }

        fun process(input: Float): Float {
            if (echoMix <= 0.001f && reverbMix <= 0.001f) return input
            val delayedEcho = echoBuffer[echoIndex]
            echoBuffer[echoIndex] = input + delayedEcho * 0.35f
            echoIndex = (echoIndex + 1) % echoBuffer.size
            val echoed = input * (1f - echoMix) + delayedEcho * echoMix

            val delayedReverb = reverbBuffer[reverbIndex]
            reverbBuffer[reverbIndex] = echoed + delayedReverb * 0.55f
            reverbIndex = (reverbIndex + 1) % reverbBuffer.size
            return echoed * (1f - reverbMix) + delayedReverb * reverbMix
        }

        private companion object {
            const val OUTPUT_SAMPLE_RATE = 48_000
        }
    }

    private data class PreparedAudioTrack(
        val id: String,
        val timelineStartMs: Long,
        val timelineEndMs: Long,
        val samples16kMono: FloatArray,
        val sourceOffsetAtTimelineMs: (Long) -> Long,
        val sourceSpeedAtSourceOffsetMs: (Long) -> Float,
        val volumeAtTimelineMs: (Long) -> Float,
        val fadeInMs: Long,
        val fadeOutMs: Long,
        val isVoiceover: Boolean,
        val duckingTarget: Boolean,
        val fxConfig: AudioFxConfig,
        val fxState: AudioFxState = AudioFxState(fxConfig)
    )

    private companion object {
        const val TAG = "VakEditAudioMixer"
        const val INPUT_SAMPLE_RATE = AndroidPcmDecoder.TARGET_SAMPLE_RATE
        const val OUTPUT_SAMPLE_RATE = 48_000
        const val CHANNEL_COUNT = 2
        const val BLOCK_FRAMES = 960
        const val VOICE_ACTIVITY_THRESHOLD = 0.02f
        const val BLOCK_DURATION_US = BLOCK_FRAMES * 1_000_000L / OUTPUT_SAMPLE_RATE
    }
}

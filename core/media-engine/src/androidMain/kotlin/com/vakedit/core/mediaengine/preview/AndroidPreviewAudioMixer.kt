package com.vakedit.core.mediaengine.preview

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import com.vakedit.core.domain.model.AudioClip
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
 * Dedicated PCM preview mixer for timeline audio clips.
 *
 * Audio is decoded off the playback thread, mixed into fixed 20 ms blocks, and written to one
 * streaming AudioTrack. The mixer does not own the video clock; seek commands are synchronized
 * with the preview coordinator.
 */
class AndroidPreviewAudioMixer(
    private val pcmDecoder: AndroidPcmDecoder
) : PreviewAudioMixer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val clockLock = Any()
    private var preparedClips: List<PreparedAudioClip> = emptyList()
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

    override suspend fun configure(clips: List<AudioClip>) = mutex.withLock {
        check(!released) { "Audio mixer has been released" }
        val wasPlaying = isPlaying
        isPlaying = false
        stopPlaybackLoop()
        audioTrack?.pause()
        audioTrack?.flush()
        val prepared = mutableListOf<PreparedAudioClip>()
        for (clip in clips) {
            if (clip.isHidden || clip.isMuted) continue
            val availableSourceMs = (clip.sourceDurationMs - clip.sourceStartMs)
                .coerceAtLeast(0L)
            val decodeDurationMs = minOf(clip.durationMs, availableSourceMs)
            val decoded = pcmDecoder.decodeTo16kMono(
                sourceUri = clip.assetPath,
                startMs = clip.sourceStartMs,
                durationMs = decodeDurationMs
            ).getOrThrow()
            prepared += PreparedAudioClip(
                clip = clip,
                samples48kMono = resampleTo48k(decoded.samples),
                volumeKeyframes = clip.volumeKeyframes.sortedBy { it.timeOffsetMs }
            )
        }
        preparedClips = prepared
        if (preparedClips.isNotEmpty()) ensureAudioTrack()
        synchronized(clockLock) {
            positionUs = 0L
            positionRevision += 1L
        }
        if (wasPlaying && preparedClips.isNotEmpty()) {
            isPlaying = true
            ensureAudioTrack().play()
            playbackJob = scope.launch { writeAudioBlocks() }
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
        audioTrack?.pause()
        audioTrack?.flush()
        if (resumeAfterSeek) {
            isPlaying = true
            audioTrack?.play()
            playbackJob = scope.launch { writeAudioBlocks() }
        }
    }

    override fun play() {
        scope.launch {
            mutex.withLock {
                if (released || isPlaying) return@withLock
                if (preparedClips.isEmpty()) return@withLock
                val track = ensureAudioTrack()
                isPlaying = true
                track.play()
                playbackJob = scope.launch { writeAudioBlocks() }
            }
        }
    }

    override fun pause() {
        scope.launch {
            mutex.withLock {
                if (!isPlaying) return@withLock
                isPlaying = false
                stopPlaybackLoop()
                audioTrack?.pause()
                audioTrack?.flush()
            }
        }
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
            preparedClips = emptyList()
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

        preparedClips.forEach { prepared ->
            val clip = prepared.clip
            val samples = prepared.samples48kMono
            for (frame in 0 until BLOCK_FRAMES) {
                val timelineUs = blockStartUs + frame * 1_000_000L / OUTPUT_SAMPLE_RATE
                val timelineMs = timelineUs / 1_000L
                if (timelineMs < clip.startMs || timelineMs >= clip.endMs) continue

                val clipOffsetMs = timelineMs - clip.startMs
                val sourceIndex = ((clipOffsetMs * OUTPUT_SAMPLE_RATE) / 1_000L)
                    .toInt()
                if (sourceIndex !in samples.indices) continue

                var gain = volumeAt(prepared, clipOffsetMs)
                if (clip.fadeInMs > 0L && clipOffsetMs < clip.fadeInMs) {
                    gain *= (clipOffsetMs.toFloat() / clip.fadeInMs.toFloat()).coerceIn(0f, 1f)
                }
                val remainingMs = clip.endMs - timelineMs
                if (clip.fadeOutMs > 0L && remainingMs < clip.fadeOutMs) {
                    gain *= (remainingMs.toFloat() / clip.fadeOutMs.toFloat()).coerceIn(0f, 1f)
                }

                val sample = samples[sourceIndex] * gain
                val outputIndex = frame * CHANNEL_COUNT
                output[outputIndex] += sample
                output[outputIndex + 1] += sample
            }
        }

        for (index in output.indices) {
            output[index] = output[index].coerceIn(-1f, 1f)
        }
    }

    private fun volumeAt(prepared: PreparedAudioClip, offsetMs: Long): Float {
        val clip = prepared.clip
        val keyframes = prepared.volumeKeyframes
        if (keyframes.isEmpty()) return clip.volume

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
        return clip.volume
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

    private fun resampleTo48k(input: FloatArray): FloatArray {
        if (input.isEmpty()) return input
        val outputSize = (input.size.toLong() * OUTPUT_SAMPLE_RATE / INPUT_SAMPLE_RATE)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val output = FloatArray(outputSize)
        val ratio = INPUT_SAMPLE_RATE.toDouble() / OUTPUT_SAMPLE_RATE.toDouble()
        for (index in output.indices) {
            val sourcePosition = index * ratio
            val left = sourcePosition.toInt().coerceIn(0, input.lastIndex)
            val right = (left + 1).coerceAtMost(input.lastIndex)
            val fraction = (sourcePosition - left).toFloat()
            output[index] = input[left] * (1f - fraction) + input[right] * fraction
        }
        return output
    }

    private data class PreparedAudioClip(
        val clip: AudioClip,
        val samples48kMono: FloatArray,
        val volumeKeyframes: List<com.vakedit.core.domain.model.AudioVolumeKeyframe>
    )

    private companion object {
        const val TAG = "VakEditAudioMixer"
        const val INPUT_SAMPLE_RATE = AndroidPcmDecoder.TARGET_SAMPLE_RATE
        const val OUTPUT_SAMPLE_RATE = 48_000
        const val CHANNEL_COUNT = 2
        const val BLOCK_FRAMES = 960
        const val BLOCK_DURATION_US = BLOCK_FRAMES * 1_000_000L / OUTPUT_SAMPLE_RATE
    }
}

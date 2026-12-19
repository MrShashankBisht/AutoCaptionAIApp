package com.vakedit.core.mediaengine.audio

import com.vakedit.core.domain.model.BeatMarker
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.BeatDetectorPort
import com.vakedit.core.domain.port.SilenceCutCandidate
import com.vakedit.core.domain.port.SilenceDetectorPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Offline DSP beat-onset detector & silence/filler-word detector operating on 16kHz mono PCM.
 */
class AndroidBeatAndSilenceDetector(
    private val pcmDecoder: AndroidPcmDecoder
) : BeatDetectorPort, SilenceDetectorPort {

    override suspend fun detectBeats(
        audioUri: String,
        timelineOffsetMs: Long,
        sourceStartMs: Long,
        durationMs: Long?
    ): Result<List<BeatMarker>> = withContext(Dispatchers.IO) {
        runCatching {
            val pcm = pcmDecoder.decodeTo16kMono(audioUri, sourceStartMs, durationMs).getOrThrow()
            val frameMs = 20
            val frameLen = (pcm.sampleRateHz * frameMs) / 1000
            val energies = ArrayList<Float>(pcm.samples.size / frameLen + 1)
            var i = 0
            while (i < pcm.samples.size) {
                val end = (i + frameLen).coerceAtMost(pcm.samples.size)
                var sum = 0f
                for (j in i until end) {
                    sum += abs(pcm.samples[j])
                }
                energies.add(sum / (end - i).coerceAtLeast(1))
                i += frameLen
            }
            if (energies.size < 4) return@runCatching emptyList()

            val markers = mutableListOf<BeatMarker>()
            var lastBeatFrame = -15 // min 300ms between beats
            val avgEnergy = energies.average().toFloat().coerceAtLeast(0.01f)
            var beatIndex = 0

            for (f in 2 until energies.size - 1) {
                val flux = energies[f] - energies[f - 1]
                val localAvg = ((energies[f - 2] + energies[f - 1] + energies[f] + energies[f + 1]) / 4f)
                if (flux > localAvg * 0.45f &&
                    energies[f] > avgEnergy * 0.8f &&
                    energies[f] >= energies[f - 1] &&
                    energies[f] >= energies[f + 1] &&
                    (f - lastBeatFrame) >= 15
                ) {
                    lastBeatFrame = f
                    val ms = timelineOffsetMs + (f * frameMs).toLong()
                    markers.add(
                        BeatMarker(
                            id = "beat_${beatIndex}",
                            timelineMs = ms,
                            isDownbeat = (beatIndex % 4 == 0)
                        )
                    )
                    beatIndex++
                }
            }
            markers
        }
    }

    override suspend fun detectSilenceAndFillers(
        project: VideoProject,
        silenceThresholdDb: Float,
        minSilenceDurationMs: Long
    ): Result<List<SilenceCutCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = mutableListOf<SilenceCutCandidate>()
            var idx = 0

            // 1. Acoustic silence detection across primary video clips
            for (clip in project.clips) {
                if (clip.isMuted || clip.isFreezeFrame) continue
                val pcm = pcmDecoder.decodeTo16kMono(
                    sourceUri = clip.sourceUri,
                    startMs = clip.trimStartMs,
                    durationMs = clip.sourceTrimmedDurationMs
                ).getOrNull() ?: continue

                val frameMs = 20
                val dbFrames = AndroidPcmDecoder.computeFrameRmsDb(pcm.samples, pcm.sampleRateHz, frameMs)
                var silentStartFrame = -1
                for (f in dbFrames.indices) {
                    val isSilent = dbFrames[f] < silenceThresholdDb
                    if (isSilent && silentStartFrame < 0) {
                        silentStartFrame = f
                    } else if (!isSilent && silentStartFrame >= 0) {
                        val durMs = (f - silentStartFrame) * frameMs.toLong()
                        if (durMs >= minSilenceDurationMs) {
                            val sMs = clip.timelineStartMs + silentStartFrame * frameMs.toLong()
                            val eMs = (sMs + durMs).coerceAtMost(clip.timelineStartMs + clip.sourceTrimmedDurationMs)
                            candidates.add(
                                SilenceCutCandidate(
                                    id = "sil_${idx++}",
                                    startMs = sMs,
                                    endMs = eMs,
                                    reason = "Silence (${durMs}ms < ${silenceThresholdDb.toInt()}dB)"
                                )
                            )
                        }
                        silentStartFrame = -1
                    }
                }
                if (silentStartFrame >= 0) {
                    val durMs = (dbFrames.size - silentStartFrame) * frameMs.toLong()
                    if (durMs >= minSilenceDurationMs) {
                        val sMs = clip.timelineStartMs + silentStartFrame * frameMs.toLong()
                        val eMs = (sMs + durMs).coerceAtMost(clip.timelineStartMs + clip.sourceTrimmedDurationMs)
                        candidates.add(
                            SilenceCutCandidate(
                                id = "sil_${idx++}",
                                startMs = sMs,
                                endMs = eMs,
                                reason = "Silence (${durMs}ms < ${silenceThresholdDb.toInt()}dB)"
                            )
                        )
                    }
                }
            }

            // 2. Filler word detection from Whisper caption word tokens
            val fillerSet = setOf("um", "uh", "erm", "ah", "like", "you know", "hmm")
            for (layer in project.textLayers) {
                for (word in layer.words) {
                    val cleaned = word.text.lowercase().replace(Regex("[^a-z]"), "")
                    if (cleaned in fillerSet && (word.endMs - word.startMs) >= 80L) {
                        candidates.add(
                            SilenceCutCandidate(
                                id = "fil_${idx++}",
                                startMs = word.startMs,
                                endMs = word.endMs,
                                reason = "Filler: \"${word.text}\""
                            )
                        )
                    }
                }
            }

            candidates.sortedBy { it.startMs }
        }
    }
}

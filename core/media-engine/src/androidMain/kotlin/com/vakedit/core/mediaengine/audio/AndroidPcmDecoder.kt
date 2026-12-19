package com.vakedit.core.mediaengine.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class DecodedPcmAudio(
    val samples: FloatArray,
    val sampleRateHz: Int = 16_000,
    val durationMs: Long
)

/**
 * Hardware-backed [MediaExtractor] + [MediaCodec] decoder that extracts the audio track
 * from any video/audio source, mixes down to mono, and resamples to 16kHz float PCM.
 */
class AndroidPcmDecoder(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver
) {
    suspend fun decodeTo16kMono(
        sourceUri: String,
        startMs: Long = 0L,
        durationMs: Long? = null
    ): Result<DecodedPcmAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedUri = assetResolver.resolveLocalFileUri(sourceUri) ?: sourceUri
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            try {
                setDataSource(extractor, resolvedUri)
                var audioTrack = -1
                var format: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val f = extractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrack = i
                        format = f
                        break
                    }
                }
                if (audioTrack < 0 || format == null) {
                    error("No audio track found in $sourceUri")
                }

                extractor.selectTrack(audioTrack)
                if (startMs > 0L) {
                    extractor.seekTo(startMs * 1_000L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                }

                val mime = format.getString(MediaFormat.KEY_MIME)!!
                var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()

                val monoChunks = ArrayList<FloatArray>()
                var totalMonoSamples = 0
                val bufferInfo = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                val endUs = durationMs?.let { (startMs + it) * 1_000L } ?: Long.MAX_VALUE
                val startUs = startMs * 1_000L

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            val sampleTimeUs = extractor.sampleTime
                            if (sampleSize < 0 || sampleTimeUs > endUs) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inIdx, 0, sampleSize, sampleTimeUs,
                                    extractor.sampleFlags
                                )
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                        }
                        outIdx >= 0 -> {
                            if (bufferInfo.size > 0 && bufferInfo.presentationTimeUs >= startUs) {
                                val outBuf = codec.getOutputBuffer(outIdx)!!
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val numShorts = shortBuf.remaining()
                                val frames = numShorts / channels
                                if (frames > 0) {
                                    val mono = FloatArray(frames)
                                    for (f in 0 until frames) {
                                        var sum = 0f
                                        for (c in 0 until channels) {
                                            sum += shortBuf.get() / 32768f
                                        }
                                        mono[f] = (sum / channels).coerceIn(-1f, 1f)
                                    }
                                    monoChunks.add(mono)
                                    totalMonoSamples += frames
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }

                val rawMono = FloatArray(totalMonoSamples)
                var offset = 0
                for (chunk in monoChunks) {
                    chunk.copyInto(rawMono, offset)
                    offset += chunk.size
                }

                val resampled = resampleTo16k(rawMono, sampleRate)
                val outDurationMs = ((resampled.size * 1000L) / TARGET_SAMPLE_RATE).coerceAtLeast(1L)
                DecodedPcmAudio(
                    samples = resampled,
                    sampleRateHz = TARGET_SAMPLE_RATE,
                    durationMs = outDurationMs
                )
            } finally {
                runCatching { codec?.stop() }
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }
        }
    }

    private fun resampleTo16k(input: FloatArray, srcRate: Int): FloatArray {
        if (input.isEmpty() || srcRate == TARGET_SAMPLE_RATE) return input
        val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val outLen = (input.size / ratio).roundToInt().coerceAtLeast(1)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = (idx0 + 1).coerceIn(0, input.lastIndex)
            val frac = (srcPos - idx0).toFloat()
            out[i] = input[idx0] * (1f - frac) + input[idx1] * frac
        }
        return out
    }

    private fun setDataSource(extractor: MediaExtractor, uriString: String) {
        when {
            uriString.startsWith("file:///android_asset/") -> {
                val assetPath = uriString.removePrefix("file:///android_asset/")
                val afd = context.assets.openFd(assetPath)
                afd.use {
                    extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            }
            uriString.startsWith("file://") -> {
                val path = Uri.parse(uriString).path ?: ""
                if (File(path).exists()) {
                    extractor.setDataSource(path)
                } else {
                    extractor.setDataSource(context, Uri.parse(uriString), null)
                }
            }
            uriString.startsWith("/") -> {
                extractor.setDataSource(uriString)
            }
            else -> {
                extractor.setDataSource(context, Uri.parse(uriString), null)
            }
        }
    }

    companion object {
        const val TARGET_SAMPLE_RATE = 16_000

        fun computeFrameRmsDb(samples: FloatArray, sampleRate: Int = TARGET_SAMPLE_RATE, frameMs: Int = 20): List<Float> {
            val frameLen = ((sampleRate * frameMs) / 1000).coerceAtLeast(1)
            val result = ArrayList<Float>(samples.size / frameLen + 1)
            var i = 0
            while (i < samples.size) {
                val end = (i + frameLen).coerceAtMost(samples.size)
                var sumSq = 0.0
                for (j in i until end) {
                    val s = samples[j].toDouble()
                    sumSq += s * s
                }
                val rms = sqrt(sumSq / (end - i).coerceAtLeast(1))
                val db = if (rms > 1e-6) (20.0 * log10(rms)).toFloat() else -96f
                result.add(db)
                i += frameLen
            }
            return result
        }
    }
}

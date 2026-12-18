package com.vakedit.core.mediaengine.audio

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.ExtractedAudioResult
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FFmpegFrameRecorder
import java.io.File

/**
 * Offline Desktop audio extractor using JavaCV [FFmpegFrameGrabber] + [FFmpegFrameRecorder]
 * to extract a video's audio stream into a local `.m4a` file under OS app data dir.
 */
class DesktopAudioExtractor(
    private val assetResolver: OfflineAssetResolver
) : AudioExtractorPort {

    private val outputDir: File by lazy {
        File(OfflineAssetResolver.resolveAppDataBaseDir(), "extracted_audio").apply { mkdirs() }
    }

    override suspend fun extractAudioFromVideo(
        sourceUri: String,
        outputId: String,
        title: String
    ): Result<ExtractedAudioResult> = withContext(Dispatchers.IO) {
        runCatching {
            val file = assetResolver.resolveLocalFile(sourceUri)
                ?: error("Unable to resolve local video file: $sourceUri")
            val safeId = outputId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
            val outFile = File(outputDir, "extracted_$safeId.m4a")
            if (outFile.exists()) outFile.delete()

            val grabber = FFmpegFrameGrabber(file)
            grabber.start()
            try {
                if (grabber.audioChannels <= 0) {
                    error("This video has no audio track to extract.")
                }
                val channels = grabber.audioChannels.coerceIn(1, 2)
                val sampleRate = grabber.sampleRate.takeIf { it > 0 } ?: 44_100
                val recorder = FFmpegFrameRecorder(outFile, channels).apply {
                    format = "ipod"
                    audioCodec = avcodec.AV_CODEC_ID_AAC
                    this.sampleRate = sampleRate
                    audioBitrate = 192_000
                    start()
                }
                var lastPtsUs = 0L
                try {
                    while (true) {
                        val frame = grabber.grabSamples() ?: break
                        if (frame.samples != null) {
                            lastPtsUs = maxOf(lastPtsUs, frame.timestamp)
                            recorder.recordSamples(frame.sampleRate, frame.audioChannels, *frame.samples)
                        }
                    }
                } finally {
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }

                val durationMs = maxOf(grabber.lengthInTime / 1_000L, lastPtsUs / 1_000L).coerceAtLeast(200L)
                ExtractedAudioResult(
                    audioUri = outFile.toURI().toString(),
                    durationMs = durationMs,
                    title = title
                )
            } finally {
                runCatching { grabber.stop() }
                runCatching { grabber.release() }
            }
        }
    }
}

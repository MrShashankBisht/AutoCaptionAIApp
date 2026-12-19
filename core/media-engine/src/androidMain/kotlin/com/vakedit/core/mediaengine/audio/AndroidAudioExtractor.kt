package com.vakedit.core.mediaengine.audio

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.ExtractedAudioResult
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * Offline Android audio extractor using [MediaExtractor] + [MediaMuxer] to demux
 * the audio stream of a video clip/overlay into a persistent `.m4a` file under `filesDir`.
 */
class AndroidAudioExtractor(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver
) : AudioExtractorPort {

    private val outputDir: File by lazy {
        File(context.filesDir, "extracted_audio").apply { mkdirs() }
    }

    override suspend fun extractAudioFromVideo(
        sourceUri: String,
        outputId: String,
        title: String
    ): Result<ExtractedAudioResult> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedUri = assetResolver.resolveLocalFileUri(sourceUri) ?: sourceUri
            val extractor = MediaExtractor()
            var muxer: MediaMuxer? = null
            val safeId = outputId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
            val outFile = File(outputDir, "extracted_${safeId}.m4a")
            if (outFile.exists()) {
                outFile.delete()
            }

            try {
                setExtractorDataSource(extractor, resolvedUri)
                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = format
                        break
                    }
                }

                if (audioTrackIndex == -1 || audioFormat == null) {
                    error("This video has no audio track to extract.")
                }

                val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    audioFormat.getLong(MediaFormat.KEY_DURATION)
                } else {
                    queryDurationMs(resolvedUri) * 1_000L
                }
                val durationMs = (durationUs / 1_000L).coerceAtLeast(200L)

                val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: ""
                // MediaMuxer MPEG_4 container supports AAC / MP4A / AMR directly; for non-MP4 audio fallback cleanly.
                val canRemuxM4a = mime.contains("mp4a", ignoreCase = true) ||
                    mime.contains("aac", ignoreCase = true) ||
                    mime.contains("amr", ignoreCase = true)

                if (!canRemuxM4a) {
                    return@runCatching ExtractedAudioResult(
                        audioUri = resolvedUri,
                        durationMs = durationMs,
                        title = title
                    )
                }

                extractor.selectTrack(audioTrackIndex)
                muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val muxerTrackIndex = muxer.addTrack(audioFormat)
                muxer.start()

                val bufferSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(64 * 1024, 1024 * 1024)
                } else {
                    256 * 1024
                }
                val buffer = ByteBuffer.allocate(bufferSize)
                val bufferInfo = android.media.MediaCodec.BufferInfo()

                while (true) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                    extractor.advance()
                }

                muxer.stop()
                muxer.release()
                muxer = null

                ExtractedAudioResult(
                    audioUri = Uri.fromFile(outFile).toString(),
                    durationMs = durationMs,
                    title = title
                )
            } catch (t: Throwable) {
                runCatching { muxer?.release() }
                if (outFile.exists()) outFile.delete()
                throw t
            } finally {
                runCatching { extractor.release() }
            }
        }
    }

    private fun setExtractorDataSource(extractor: MediaExtractor, uriString: String) {
        when {
            uriString.startsWith("file:///android_asset/") -> {
                val assetPath = uriString.removePrefix("file:///android_asset/")
                val afd = context.assets.openFd(assetPath)
                afd.use {
                    extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            }
            uriString.startsWith("content://") -> extractor.setDataSource(context, Uri.parse(uriString), null)
            uriString.startsWith("file://") -> {
                val path = Uri.parse(uriString).path
                if (path != null && File(path).exists()) {
                    extractor.setDataSource(path)
                } else {
                    extractor.setDataSource(context, Uri.parse(uriString), null)
                }
            }
            else -> extractor.setDataSource(uriString)
        }
    }

    private fun queryDurationMs(uriString: String): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            when {
                uriString.startsWith("content://") -> retriever.setDataSource(context, Uri.parse(uriString))
                uriString.startsWith("file://") -> {
                    val path = Uri.parse(uriString).path
                    if (path != null && File(path).exists()) retriever.setDataSource(path)
                    else retriever.setDataSource(context, Uri.parse(uriString))
                }
                else -> retriever.setDataSource(uriString)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5_000L
        } finally {
            retriever.release()
        }
    }.getOrDefault(5_000L)
}

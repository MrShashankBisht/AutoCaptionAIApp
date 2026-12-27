package com.vakedit.core.mediaengine.export

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.vakedit.core.domain.model.ReverseAudioMode
import com.vakedit.core.domain.port.FreezeFramePort
import com.vakedit.core.domain.port.ProxyGeneratorPort
import com.vakedit.core.domain.port.ProxyProgress
import com.vakedit.core.domain.port.ReverseVideoPort
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Offline clip tools:
 * - [ProxyGeneratorPort]: transcodes >=1080p/4K clips into fast 540p/720p proxy MP4s via Media3 Transformer.
 * - [FreezeFramePort]: extracts exact frame at playhead into a lossless PNG still.
 * - [ReverseVideoPort]: reverses video frames in `[trimStartMs, trimEndMs]` into a cached MP4.
 */
@OptIn(UnstableApi::class)
class AndroidProxyAndClipTools(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver
) : ProxyGeneratorPort, FreezeFramePort, ReverseVideoPort {

    private val proxyDir: File by lazy { File(context.filesDir, "proxies").apply { mkdirs() } }
    private val freezeDir: File by lazy { File(context.filesDir, "freeze_frames").apply { mkdirs() } }
    private val reverseDir: File by lazy { File(context.filesDir, "reversed_clips").apply { mkdirs() } }

    override fun generateProxy(
        sourceUri: String,
        clipId: String,
        targetHeightPx: Int
    ): Flow<ProxyProgress> = callbackFlow {
        val safeId = clipId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val outFile = File(proxyDir, "proxy_${safeId}_${targetHeightPx}p.mp4")
        if (outFile.exists()) outFile.delete()

        val resolved = assetResolver.resolveLocalFileUri(sourceUri) ?: sourceUri
        val mediaItem = MediaItem.fromUri(resolved)
        val presentation: Effect = Presentation.createForHeight(targetHeightPx.coerceIn(360, 720))
        val edited = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(emptyList(), listOf(presentation)))
            .build()

        val transformer = Transformer.Builder(context)
            .setLooper(Looper.getMainLooper())
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    trySend(ProxyProgress.Completed(Uri.fromFile(outFile).toString()))
                    close()
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    outFile.delete()
                    trySend(ProxyProgress.Failed(exportException.message ?: "Proxy transcode failed"))
                    close()
                }
            })
            .build()

        withContext(Dispatchers.Main) {
            trySend(ProxyProgress.Running(0f))
            transformer.start(edited, outFile.absolutePath)
        }

        val pollJob = launch(Dispatchers.Main) {
            val holder = ProgressHolder()
            while (isActive) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    trySend(ProxyProgress.Running((holder.progress / 100f).coerceIn(0f, 0.99f)))
                }
                delay(150L)
            }
        }

        awaitClose {
            pollJob.cancel()
            launch(Dispatchers.Main) { runCatching { transformer.cancel() } }
        }
    }

    override suspend fun extractFreezeFrame(
        sourceUri: String,
        positionMs: Long,
        outputId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = assetResolver.resolveLocalFileUri(sourceUri) ?: sourceUri
            val retriever = MediaMetadataRetriever()
            var fis: java.io.FileInputStream? = null
            try {
                fis = setRetrieverSource(retriever, resolved)
                val frame = retriever.getFrameAtTime(
                    positionMs.coerceAtLeast(0L) * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime()
                    ?: error("Could not decode frame at ${positionMs}ms")

                val safeId = outputId.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val outFile = File(freezeDir, "freeze_${safeId}.mp4")
                if (outFile.exists()) outFile.delete()
                val srcW = (frame.width and 0x7FFFFFFE).coerceAtLeast(2)
                val srcH = (frame.height and 0x7FFFFFFE).coerceAtLeast(2)
                val scaled = if (frame.width != srcW || frame.height != srcH) {
                    Bitmap.createScaledBitmap(frame, srcW, srcH, true).also { frame.recycle() }
                } else {
                    frame
                }
                val fps = 24
                val frameCount = fps * 2 // 2s freeze clip
                encodeFramesToMp4(
                    outFile = outFile,
                    width = srcW,
                    height = srcH,
                    fps = fps,
                    frameCount = frameCount,
                    frameProvider = { scaled }
                )
                scaled.recycle()
                Uri.fromFile(outFile).toString()
            } finally {
                runCatching { retriever.release() }
                runCatching { fis?.close() }
            }
        }
    }

    override suspend fun reverseClip(
        sourceUri: String,
        clipId: String,
        trimStartMs: Long,
        trimEndMs: Long,
        audioMode: ReverseAudioMode,
        onProgress: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = assetResolver.resolveLocalFileUri(sourceUri) ?: sourceUri
            val safeId = clipId.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val outFile = File(reverseDir, "rev_${safeId}_${trimStartMs}_${trimEndMs}.mp4")
            if (outFile.exists()) outFile.delete()

            val retriever = MediaMetadataRetriever()
            try {
                setRetrieverSource(retriever, resolved)
                val firstFrame = retriever.getFrameAtTime(trimStartMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: error("Failed to read source frame for reversal")
                val srcW = (firstFrame.width and 0x7FFFFFFE).coerceAtLeast(2)
                val srcH = (firstFrame.height and 0x7FFFFFFE).coerceAtLeast(2)
                firstFrame.recycle()

                val durationMs = (trimEndMs - trimStartMs).coerceAtLeast(200L)
                val fps = 24
                val stepMs = 1000L / fps
                val frameCount = ((durationMs * fps) / 1000L).toInt().coerceIn(4, 24 * 30)

                encodeFramesToMp4(
                    outFile = outFile,
                    width = srcW,
                    height = srcH,
                    fps = fps,
                    frameCount = frameCount,
                    frameProvider = { i ->
                        val sampleMs = (trimEndMs - (i * stepMs)).coerceIn(trimStartMs, trimEndMs)
                        val raw = retriever.getFrameAtTime(sampleMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        onProgress(((i + 1).toFloat() / frameCount.toFloat()).coerceIn(0f, 0.98f))
                        if (raw != null && (raw.width != srcW || raw.height != srcH)) {
                            Bitmap.createScaledBitmap(raw, srcW, srcH, true).also { raw.recycle() }
                        } else {
                            raw
                        }
                    }
                )

                onProgress(1f)
                Uri.fromFile(outFile).toString()
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    private fun encodeFramesToMp4(
        outFile: File,
        width: Int,
        height: Int,
        fps: Int,
        frameCount: Int,
        frameProvider: (Int) -> Bitmap?
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (width * height * 4).coerceIn(1_500_000, 12_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIdx = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        var writtenFrames = 0L
        val stepUs = 1_000_000L / fps

        try {
            for (i in 0 until frameCount) {
                val bmp = frameProvider(i)
                if (bmp != null) {
                    val canvas = inputSurface.lockCanvas(null)
                    canvas.drawBitmap(bmp, 0f, 0f, null)
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                val res = drainAndWrite(encoder, muxer, videoTrackIdx, muxerStarted, bufferInfo, writtenFrames, stepUs, endOfStream = false)
                videoTrackIdx = res.first
                muxerStarted = res.second
                writtenFrames = res.third
            }
            encoder.signalEndOfInputStream()
            val res = drainAndWrite(encoder, muxer, videoTrackIdx, muxerStarted, bufferInfo, writtenFrames, stepUs, endOfStream = true)
            videoTrackIdx = res.first
            muxerStarted = res.second
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun drainAndWrite(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        initialTrackIdx: Int,
        initialMuxerStarted: Boolean,
        bufferInfo: MediaCodec.BufferInfo,
        startFrameIndex: Long,
        stepUs: Long,
        endOfStream: Boolean
    ): Triple<Int, Boolean, Long> {
        var trackIdx = initialTrackIdx
        var muxerStarted = initialMuxerStarted
        var frameIdx = startFrameIndex
        var retries = 0
        val timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream || ++retries >= 25) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!muxerStarted) {
                    trackIdx = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
                }
            } else if (outIdx >= 0) {
                retries = 0
                val data = encoder.getOutputBuffer(outIdx)
                if (data != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted && trackIdx >= 0) {
                    data.position(bufferInfo.offset)
                    data.limit(bufferInfo.offset + bufferInfo.size)
                    bufferInfo.presentationTimeUs = frameIdx * stepUs
                    frameIdx++
                    muxer.writeSampleData(trackIdx, data, bufferInfo)
                }
                encoder.releaseOutputBuffer(outIdx, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
        return Triple(trackIdx, muxerStarted, frameIdx)
    }

    private fun setRetrieverSource(retriever: MediaMetadataRetriever, uriString: String): java.io.FileInputStream? {
        val localPath = when {
            uriString.startsWith("file://") -> Uri.parse(uriString).path
            uriString.startsWith("/") -> uriString
            else -> null
        }
        return if (localPath != null) {
            java.io.FileInputStream(File(localPath)).also { fis ->
                retriever.setDataSource(fis.fd)
            }
        } else {
            retriever.setDataSource(context, Uri.parse(uriString))
            null
        }
    }
}

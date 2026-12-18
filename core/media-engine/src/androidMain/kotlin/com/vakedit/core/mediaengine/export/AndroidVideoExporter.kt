package com.vakedit.core.mediaengine.export

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.ExportConfig
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.AndroidLutEffectFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Offline Media3 [Transformer] exporter rendering multi-clip sequences, speed ramps,
 * `.cube` 3D LUTs, video overlays, rasterized text overlays with keyframes, and mixed audio
 * into `Movies/VideoEditor`.
 */
@OptIn(UnstableApi::class)
class AndroidVideoExporter(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver,
    private val lutEffectFactory: AndroidLutEffectFactory,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase()
) : VideoExporterPort {

    private var activeTransformer: Transformer? = null
    private val textOverlayRenderer = AndroidTextOverlayRenderer(context, evaluateKeyframes)
    private val videoOverlayRenderer = AndroidVideoOverlayRenderer(context, evaluateKeyframes, evaluateSpeedCurve)

    override fun exportProject(project: VideoProject, config: ExportConfig): Flow<ExportProgress> = callbackFlow {
        if (project.clips.isEmpty()) {
            trySend(ExportProgress.Failed("Cannot export an empty project"))
            close()
            return@callbackFlow
        }

        trySend(ExportProgress.Preparing("Preparing timeline assets"))

        val exportDir = File(context.cacheDir, "editor_exports").apply { mkdirs() }
        val sanitizedName = config.outputFileName.removeSuffix(".mp4").ifBlank { "Video_Export" }
        val tempOutputFile = File(exportDir, "${sanitizedName}_${System.currentTimeMillis()}.mp4")

        val composition = runCatching {
            buildComposition(project, config)
        }.getOrElse { error ->
            trySend(ExportProgress.Failed("Failed to build export composition: ${error.message}", error))
            close()
            return@callbackFlow
        }

        val totalDurationMs = evaluateSpeedCurve.totalProjectDurationMs(project)

        val transformer = Transformer.Builder(context)
            .setLooper(Looper.getMainLooper())
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    launch(Dispatchers.IO) {
                        val savedUri = saveToMediaStore(tempOutputFile, "$sanitizedName.mp4")
                        tempOutputFile.delete()
                        if (savedUri != null) {
                            trySend(ExportProgress.Completed(savedUri, totalDurationMs))
                        } else {
                            trySend(ExportProgress.Failed("Failed to save exported video to Movies/VideoEditor"))
                        }
                        close()
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    tempOutputFile.delete()
                    trySend(
                        ExportProgress.Failed(
                            reason = exportException.message ?: "Media3 Transformer export error",
                            cause = exportException
                        )
                    )
                    close()
                }
            })
            .build()

        activeTransformer = transformer

        withContext(Dispatchers.Main) {
            trySend(ExportProgress.Rendering(0f))
            transformer.start(composition, tempOutputFile.absolutePath)
        }

        val progressJob = launch(Dispatchers.Main) {
            val holder = ProgressHolder()
            while (isActive) {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    trySend(ExportProgress.Rendering((holder.progress / 100f).coerceIn(0f, 0.99f)))
                }
                delay(PROGRESS_POLL_INTERVAL_MS)
            }
        }

        awaitClose {
            progressJob.cancel()
            launch(Dispatchers.Main) {
                if (activeTransformer === transformer) {
                    runCatching { transformer.cancel() }
                    activeTransformer = null
                }
            }
            if (tempOutputFile.exists()) {
                tempOutputFile.delete()
            }
        }
    }

    override fun cancelExport() {
        val transformer = activeTransformer ?: return
        activeTransformer = null
        android.os.Handler(Looper.getMainLooper()).post {
            runCatching { transformer.cancel() }
        }
    }

    private suspend fun buildComposition(
        project: VideoProject,
        config: ExportConfig
    ): Composition {
        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        val targetShortEdge = config.resolution.width
        val presentationEffect = lutEffectFactory.createExportPresentationEffect(
            targetShortEdgePx = targetShortEdge,
            aspectRatio = project.aspectRatio,
            cropMode = project.cropMode
        )

        val videoEditedItems = syncedClips.map { clip ->
            val uri = assetResolver.resolveLocalFileUri(clip.sourceUri) ?: clip.sourceUri
            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs)
                        .build()
                )
                .build()

            val videoEffects = buildList<Effect> {
                if (hasNonDefaultSpeed(clip.speedCurve)) {
                    add(SpeedChangeEffect(CurveSpeedProvider(clip.sourceTrimmedDurationMs, clip.speedCurve)))
                }
                lutEffectFactory.createLutEffect(clip.lutFilter, clip.lutIntensity)?.let(::add)
                add(presentationEffect)
            }

            val audioProcessors = buildList<AudioProcessor> {
                val vol = if (clip.isMuted) 0f else clip.volume
                if (vol < 0.999f) {
                    add(GainAndFadeAudioProcessor(baseVolume = vol, durationMs = clip.sourceTrimmedDurationMs))
                }
            }

            EditedMediaItem.Builder(mediaItem)
                .setFrameRate(config.fps.value)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()
        }

        val sequences = ArrayList<EditedMediaItemSequence>()
        val videoSequenceBuilder = EditedMediaItemSequence.Builder(videoEditedItems)
        sequences.add(videoSequenceBuilder.build())

        for (audioClip in project.audioClips) {
            val audioUri = assetResolver.resolveLocalFileUri(audioClip.assetPath) ?: audioClip.assetPath
            val clipEnd = (audioClip.sourceStartMs + audioClip.durationMs)
                .coerceAtLeast(audioClip.sourceStartMs + 200L)
            val audioItem = MediaItem.Builder()
                .setUri(audioUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(audioClip.sourceStartMs)
                        .setEndPositionMs(clipEnd)
                        .build()
                )
                .build()

            val effectiveVol = if (audioClip.isMuted) 0f else audioClip.volume
            val audioProcessor = GainAndFadeAudioProcessor(
                baseVolume = effectiveVol,
                durationMs = audioClip.durationMs,
                fadeInMs = audioClip.fadeInMs,
                fadeOutMs = audioClip.fadeOutMs
            )

            val editedAudio = EditedMediaItem.Builder(audioItem)
                .setRemoveVideo(true)
                .setEffects(Effects(listOf(audioProcessor), emptyList()))
                .build()

            val audioSeqBuilder = EditedMediaItemSequence.Builder()
            if (audioClip.startMs > 0L) {
                audioSeqBuilder.addGap(audioClip.startMs * 1_000L)
            }
            audioSeqBuilder.addItem(editedAudio)
            sequences.add(audioSeqBuilder.build())
        }

        val sortedOverlays = project.videoOverlays.sortedBy { it.zIndex }
        val resolvedOverlayUris = sortedOverlays.associate { overlay ->
            overlay.id to (assetResolver.resolveLocalFileUri(overlay.sourceUri) ?: overlay.sourceUri)
        }

        for (overlay in sortedOverlays) {
            if (!overlay.isMuted && overlay.volume > 0.001f) {
                val overlayUri = resolvedOverlayUris[overlay.id] ?: overlay.sourceUri
                val overlayAudioItem = MediaItem.Builder()
                    .setUri(overlayUri)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(overlay.trimStartMs)
                            .setEndPositionMs(overlay.trimEndMs)
                            .build()
                    )
                    .build()

                val effectiveOverlayDur = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
                val audioProcessor = GainAndFadeAudioProcessor(
                    baseVolume = overlay.volume,
                    durationMs = effectiveOverlayDur,
                    fadeInMs = overlay.fadeInMs,
                    fadeOutMs = overlay.fadeOutMs
                )
                val overlayAudioEffects = buildList<Effect> {
                    if (hasNonDefaultSpeed(overlay.speedCurve)) {
                        add(SpeedChangeEffect(CurveSpeedProvider(overlay.trimmedDurationMs, overlay.speedCurve)))
                    }
                }

                val editedOverlayAudio = EditedMediaItem.Builder(overlayAudioItem)
                    .setRemoveVideo(true)
                    .setEffects(Effects(listOf(audioProcessor), overlayAudioEffects))
                    .build()

                val overlayAudioSeq = EditedMediaItemSequence.Builder()
                if (overlay.timelineStartMs > 0L) {
                    overlayAudioSeq.addGap(overlay.timelineStartMs * 1_000L)
                }
                overlayAudioSeq.addItem(editedOverlayAudio)
                sequences.add(overlayAudioSeq.build())
            }
        }

        val allOverlays = buildList<TextureOverlay> {
            sortedOverlays.forEach { overlay ->
                val uri = resolvedOverlayUris[overlay.id] ?: overlay.sourceUri
                add(videoOverlayRenderer.createOverlay(overlay, uri, targetShortEdge))
            }
            project.textLayers.forEach { layer ->
                add(textOverlayRenderer.createOverlay(layer, targetShortEdge))
            }
        }

        val globalEffects = if (allOverlays.isNotEmpty()) {
            Effects(emptyList(), listOf(OverlayEffect(allOverlays)))
        } else {
            Effects.EMPTY
        }

        return Composition.Builder(sequences)
            .setEffects(globalEffects)
            .build()
    }

    private fun hasNonDefaultSpeed(curve: List<SpeedPoint>): Boolean =
        curve.any { abs(it.speedMultiplier - 1.0f) > 0.01f }

    private fun saveToMediaStore(sourceFile: File, displayName: String): String? {
        if (!sourceFile.isFile) return null
        val resolver = context.contentResolver

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VideoEditor")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: return null
            val copied = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                } ?: error("Null output stream")
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }.isSuccess

            if (!copied) {
                resolver.delete(uri, null, null)
                null
            } else {
                uri.toString()
            }
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "VideoEditor"
            ).apply { mkdirs() }
            val destFile = File(moviesDir, displayName)
            val ok = runCatching {
                sourceFile.copyTo(destFile, overwrite = true)
                MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf("video/mp4"), null)
            }.isSuccess
            if (ok) android.net.Uri.fromFile(destFile).toString() else null
        }
    }

    private inner class CurveSpeedProvider(
        sourceTrimmedDurationMs: Long,
        private val speedCurve: List<SpeedPoint>
    ) : SpeedProvider {
        private val durationUs = sourceTrimmedDurationMs * 1_000L
        private val isConstant = speedCurve.map { it.speedMultiplier }.distinct().size <= 1

        override fun getSpeed(timeUs: Long): Float {
            if (durationUs <= 0L) return 1.0f
            val normalized = (timeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f)
            return evaluateSpeedCurve.interpolateSpeed(speedCurve, normalized)
        }

        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
            if (isConstant || timeUs + SPEED_SAMPLE_STEP_US >= durationUs) return C.TIME_UNSET
            return timeUs + SPEED_SAMPLE_STEP_US
        }
    }

    private class GainAndFadeAudioProcessor(
        private val baseVolume: Float,
        private val durationMs: Long,
        private val fadeInMs: Long = 0L,
        private val fadeOutMs: Long = 0L
    ) : BaseAudioProcessor() {

        private var processedFrames = 0L

        override fun onConfigure(
            inputAudioFormat: AudioProcessor.AudioFormat
        ): AudioProcessor.AudioFormat {
            if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
                throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
            }
            return inputAudioFormat
        }

        override fun onFlush() {
            processedFrames = 0L
        }

        override fun onReset() {
            processedFrames = 0L
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val remaining = inputBuffer.remaining()
            if (remaining == 0) return

            val outBuffer = replaceOutputBuffer(remaining)
            val shortIn = inputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val shortOut = outBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

            val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
            val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
            val sampleCount = remaining / 2
            val frameCount = sampleCount / channels

            for (frame in 0 until frameCount) {
                val timeMs = ((processedFrames + frame) * 1000L) / sampleRate
                var gain = baseVolume
                if (fadeInMs > 0L && timeMs < fadeInMs) {
                    gain *= (timeMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
                }
                val fromEnd = (durationMs - timeMs).coerceAtLeast(0L)
                if (fadeOutMs > 0L && fromEnd < fadeOutMs) {
                    gain *= (fromEnd.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
                }
                gain = gain.coerceIn(0f, 1f)

                for (ch in 0 until channels) {
                    val sample = shortIn.get()
                    val scaled = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    shortOut.put(scaled.toShort())
                }
            }

            processedFrames += frameCount
            inputBuffer.position(inputBuffer.position() + frameCount * channels * 2)
            outBuffer.position(0)
            outBuffer.limit(frameCount * channels * 2)
        }
    }

    private companion object {
        const val PROGRESS_POLL_INTERVAL_MS = 100L
        const val SPEED_SAMPLE_STEP_US = 50_000L
    }
}

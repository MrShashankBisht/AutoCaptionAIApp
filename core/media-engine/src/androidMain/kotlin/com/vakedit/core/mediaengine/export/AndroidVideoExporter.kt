package com.vakedit.core.mediaengine.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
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
import com.vakedit.core.mediaengine.lut.AndroidExportTransitionGlEffect
import com.vakedit.core.mediaengine.lut.AndroidLutEffectFactory
import com.vakedit.core.mediaengine.lut.ExportTransitionCut
import com.vakedit.core.mediaengine.timeline.TransitionTimelineMath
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
        val transitionWindows = TransitionTimelineMath.computeTransitionWindows(syncedClips, evaluateSpeedCurve)
        val lastVisibleIndex = syncedClips.indexOfLast { !it.isHidden }
        val targetShortEdge = config.resolution.width
        val (outWidth, outHeight) = lutEffectFactory.resolveExportDimensions(
            targetShortEdgePx = targetShortEdge,
            aspectRatio = project.aspectRatio
        )
        val presentationEffect = lutEffectFactory.createExportPresentationEffect(
            targetShortEdgePx = targetShortEdge,
            aspectRatio = project.aspectRatio,
            cropMode = project.cropMode
        )

        val videoEditedItems = syncedClips.mapIndexed { index, clip ->
            val effectiveSource = when {
                clip.isFreezeFrame && !clip.freezeFrameUri.isNullOrBlank() -> clip.freezeFrameUri!!
                clip.isReversed && !clip.reversedCacheUri.isNullOrBlank() -> clip.reversedCacheUri!!
                else -> clip.sourceUri
            }
            val uri = assetResolver.resolveLocalFileUri(effectiveSource) ?: effectiveSource
            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs)
                        .build()
                )
            val mediaItem = mediaItemBuilder.build()

            val hasInteriorTransition = transitionWindows.any { it.leftIndex == index }
            val isTrailingFade = index == lastVisibleIndex && !hasInteriorTransition &&
                clip.transitionOut.type != com.vakedit.core.domain.model.TransitionType.NONE
            val videoEffects = buildList<Effect> {
                if (!clip.isFreezeFrame && hasNonDefaultSpeed(clip.speedCurve)) {
                    add(SpeedChangeEffect(CurveSpeedProvider(clip.sourceTrimmedDurationMs, clip.speedCurve)))
                }
                addAll(lutEffectFactory.createClipEffects(clip, includeTransition = isTrailingFade))
                add(presentationEffect)
            }

            val incomingWindow = transitionWindows.firstOrNull { it.rightIndex == index }
            val outgoingWindow = transitionWindows.firstOrNull { it.leftIndex == index }
            val effectiveClipDurMs = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            val fadeInMs = incomingWindow?.let { win ->
                maxOf(25L, (win.windowEndMs - win.cutPositionMs).coerceAtMost(effectiveClipDurMs))
            } ?: 0L
            val fadeOutMs = when {
                outgoingWindow != null ->
                    maxOf(25L, (outgoingWindow.cutPositionMs - outgoingWindow.windowStartMs).coerceAtMost(effectiveClipDurMs))
                isTrailingFade ->
                    clip.transitionOut.durationMs.coerceAtMost(effectiveClipDurMs)
                else -> 0L
            }

            val audioProcessors = buildList<AudioProcessor> {
                val vol = if (clip.isMuted || clip.isFreezeFrame) 0f else clip.volume
                if (vol < 0.999f || fadeInMs > 0L || fadeOutMs > 0L) {
                    add(
                        GainAndFadeAudioProcessor(
                            baseVolume = vol,
                            durationMs = effectiveClipDurMs,
                            fadeInMs = fadeInMs,
                            fadeOutMs = fadeOutMs
                        )
                    )
                }
            }

            val itemBuilder = EditedMediaItem.Builder(mediaItem)
                .setFrameRate(config.fps.value)
                .setEffects(Effects(audioProcessors, videoEffects))
            if (clip.isFreezeFrame || clip.isReversed) {
                itemBuilder.setRemoveAudio(true)
            }
            itemBuilder.build()
        }

        val exportTransitionCuts = withContext(Dispatchers.IO) {
            transitionWindows.map { win ->
                val rightClip = win.rightClip
                val startBitmap = extractIncomingStartFrame(
                    clip = rightClip,
                    targetWidth = outWidth,
                    targetHeight = outHeight,
                    cropMode = project.cropMode
                )
                ExportTransitionCut(
                    windowStartUs = win.windowStartMs * 1_000L,
                    cutUs = win.cutPositionMs * 1_000L,
                    windowEndUs = win.windowEndMs * 1_000L,
                    transition = win.transition,
                    incomingStartBitmap = startBitmap
                )
            }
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

            val effectiveVol = if (audioClip.isMuted || audioClip.isHidden) 0f else audioClip.volume
            val duckFactor = if (project.audioDucking.enabled && audioClip.duckingTarget && !audioClip.isVoiceover) {
                // Convert dB attenuation (e.g. -12dB) to linear gain when voiceover is present
                val hasVoice = project.audioClips.any { it.isVoiceover && !it.isMuted }
                if (hasVoice) Math.pow(10.0, project.audioDucking.strengthDb / 20.0).toFloat().coerceIn(0.05f, 1f) else 1f
            } else {
                1f
            }
            val audioProcessor = GainAndFadeAudioProcessor(
                baseVolume = effectiveVol * duckFactor,
                durationMs = audioClip.durationMs,
                fadeInMs = audioClip.fadeInMs,
                fadeOutMs = audioClip.fadeOutMs,
                fxConfig = audioClip.fxConfig,
                volumeKeyframes = audioClip.volumeKeyframes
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

        val globalVideoEffects = buildList<Effect> {
            if (exportTransitionCuts.isNotEmpty()) {
                add(AndroidExportTransitionGlEffect(exportTransitionCuts))
            }
            if (allOverlays.isNotEmpty()) {
                add(OverlayEffect(allOverlays))
            }
        }
        val globalEffects = if (globalVideoEffects.isNotEmpty()) {
            Effects(emptyList(), globalVideoEffects)
        } else {
            Effects.EMPTY
        }

        return Composition.Builder(sequences)
            .setEffects(globalEffects)
            .build()
    }

    private suspend fun extractIncomingStartFrame(
        clip: VideoClip,
        targetWidth: Int,
        targetHeight: Int,
        cropMode: com.vakedit.core.domain.model.CropMode
    ): Bitmap? {
        val effectiveSource = when {
            clip.isFreezeFrame && !clip.freezeFrameUri.isNullOrBlank() -> clip.freezeFrameUri!!
            clip.isReversed && !clip.reversedCacheUri.isNullOrBlank() -> clip.reversedCacheUri!!
            else -> clip.sourceUri
        }
        val resolved = assetResolver.resolveLocalFileUri(effectiveSource) ?: effectiveSource
        val retriever = MediaMetadataRetriever()
        return try {
            val file = File(resolved)
            when {
                resolved.startsWith("content://") -> retriever.setDataSource(context, Uri.parse(resolved))
                file.isFile -> retriever.setDataSource(resolved)
                else -> retriever.setDataSource(resolved)
            }
            val raw = retriever.getFrameAtTime(
                clip.trimStartMs * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.getFrameAtTime(0L)
            raw?.let { frame ->
                val framed = AndroidExportTransitionGlEffect.frameBitmapToExportCanvas(
                    source = frame,
                    targetWidth = targetWidth,
                    targetHeight = targetHeight,
                    cropMode = cropMode
                )
                if (framed !== frame && !frame.isRecycled) frame.recycle()
                framed
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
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
        private val fadeOutMs: Long = 0L,
        private val fxConfig: com.vakedit.core.domain.model.AudioFxConfig = com.vakedit.core.domain.model.AudioFxConfig(),
        private val volumeKeyframes: List<com.vakedit.core.domain.model.AudioVolumeKeyframe> = emptyList()
    ) : BaseAudioProcessor() {

        private var processedFrames = 0L
        private val delayRing = FloatArray(16_384)
        private var delayIdx = 0
        private var lpState = 0f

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
            delayRing.fill(0f)
            delayIdx = 0
            lpState = 0f
        }

        override fun onReset() {
            processedFrames = 0L
            delayRing.fill(0f)
            delayIdx = 0
            lpState = 0f
        }

        private fun evaluateKeyframeVolume(timeMs: Long): Float {
            if (volumeKeyframes.isEmpty()) return 1f
            val sorted = volumeKeyframes.sortedBy { it.timeOffsetMs }
            if (timeMs <= sorted.first().timeOffsetMs) return sorted.first().volume
            if (timeMs >= sorted.last().timeOffsetMs) return sorted.last().volume
            for (i in 0 until sorted.lastIndex) {
                val a = sorted[i]
                val b = sorted[i + 1]
                if (timeMs in a.timeOffsetMs..b.timeOffsetMs) {
                    val span = (b.timeOffsetMs - a.timeOffsetMs).coerceAtLeast(1L)
                    val t = (timeMs - a.timeOffsetMs).toFloat() / span.toFloat()
                    return a.volume + (b.volume - a.volume) * t
                }
            }
            return 1f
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

            // 5-band EQ average shelf / presence boost
            val avgEqDb = if (fxConfig.eqBandsDb.isNotEmpty()) fxConfig.eqBandsDb.average().toFloat() else 0f
            val eqGain = Math.pow(10.0, (avgEqDb / 20.0)).toFloat().coerceIn(0.25f, 3.0f)
            val normGain = if (fxConfig.normalizeLufs) 1.35f else 1.0f
            val echoMix = maxOf(fxConfig.echoMix, fxConfig.reverbMix * 0.6f).coerceIn(0f, 0.7f)
            val delayOffset = ((fxConfig.echoDelayMs * sampleRate) / 1000L).toInt().coerceIn(256, delayRing.size - 1)
            val gateThreshold = fxConfig.denoiseStrength * 0.035f

            for (frame in 0 until frameCount) {
                val timeMs = ((processedFrames + frame) * 1000L) / sampleRate
                var gain = baseVolume * evaluateKeyframeVolume(timeMs) * eqGain * normGain
                if (fadeInMs > 0L && timeMs < fadeInMs) {
                    gain *= (timeMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
                }
                val fromEnd = (durationMs - timeMs).coerceAtLeast(0L)
                if (fadeOutMs > 0L && fromEnd < fadeOutMs) {
                    gain *= (fromEnd.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
                }
                gain = gain.coerceIn(0f, 2.5f)

                for (ch in 0 until channels) {
                    var sampleF = shortIn.get() / 32768f
                    // Soft noise-gate denoise
                    if (gateThreshold > 0.0005f && abs(sampleF) < gateThreshold) {
                        sampleF *= 0.15f
                    }
                    // Voice preset tonal shaping
                    if (fxConfig.voicePreset == com.vakedit.core.domain.model.VoiceEffectPreset.RADIO) {
                        lpState = lpState + 0.35f * (sampleF - lpState)
                        sampleF = (sampleF - lpState * 0.5f) * 1.25f
                    } else if (fxConfig.voicePreset == com.vakedit.core.domain.model.VoiceEffectPreset.DEEP) {
                        lpState = lpState + 0.18f * (sampleF - lpState)
                        sampleF = lpState * 1.3f
                    }
                    // Echo / reverb feedback
                    if (echoMix > 0.005f && ch == 0) {
                        val readIdx = (delayIdx - delayOffset + delayRing.size) % delayRing.size
                        val delayed = delayRing[readIdx]
                        delayRing[delayIdx] = (sampleF + delayed * 0.35f).coerceIn(-1f, 1f)
                        delayIdx = (delayIdx + 1) % delayRing.size
                        sampleF = (sampleF + delayed * echoMix).coerceIn(-1f, 1f)
                    }
                    val scaled = (sampleF * gain * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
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

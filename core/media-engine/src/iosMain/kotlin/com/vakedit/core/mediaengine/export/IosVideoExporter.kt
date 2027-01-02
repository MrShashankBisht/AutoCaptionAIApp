package com.vakedit.core.mediaengine.export

import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.ExportConfig
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.ExportResolution
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.IosCubeLutBuilder
import com.vakedit.core.mediaengine.lut.IosTransitionCompositor
import com.vakedit.core.mediaengine.timeline.TransitionTimelineMath
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.interpretObjCPointer
import kotlinx.cinterop.objcPtr
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVAsset
import platform.AVFoundation.AVAssetExportPreset1280x720
import platform.AVFoundation.AVAssetExportPreset1920x1080
import platform.AVFoundation.AVAssetExportPreset3840x2160
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCancelled
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVAssetExportSessionStatusFailed
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableAudioMix
import platform.AVFoundation.AVMutableAudioMixInputParameters
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVMutableCompositionTrack
import platform.AVFoundation.AVVideoComposition
import platform.AVFoundation.addMutableTrackWithMediaType
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.setAudioMix
import platform.AVFoundation.setVideoComposition
import platform.AVFoundation.tracksWithMediaType
import platform.AVFoundation.videoCompositionWithAsset
import platform.CoreGraphics.CGAffineTransformMakeRotation
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGAffineTransformMakeTranslation
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreImage.CIFilter
import platform.CoreImage.CIImage
import platform.CoreImage.CIVector
import platform.CoreImage.filterWithName
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRangeMake
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSAttributedString
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.numberWithDouble
import platform.Foundation.setValue
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHPhotoLibrary
import platform.UIKit.NSFontAttributeName
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.NSKernAttributeName
import platform.UIKit.NSMutableParagraphStyle
import platform.UIKit.NSParagraphStyleAttributeName
import platform.UIKit.NSStrokeColorAttributeName
import platform.UIKit.NSStrokeWidthAttributeName
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.NSTextAlignmentLeft
import platform.UIKit.NSTextAlignmentRight
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.boundingRectWithSize
import platform.UIKit.drawWithRect
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Offline iOS exporter using [AVAssetExportSession], piecewise speed-ramp composition,
 * `CIFilter.colorCubeWithColorSpace` 3D LUTs, rasterized text overlays, and [AVMutableAudioMix],
 * saving the rendered `.mp4` directly to the local Photo Library via [PHPhotoLibrary].
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosVideoExporter(
    private val assetResolver: OfflineAssetResolver,
    private val lutBuilder: IosCubeLutBuilder,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase()
) : VideoExporterPort {

    private var activeExportSession: AVAssetExportSession? = null

    @Suppress("UNCHECKED_CAST")
    override fun exportProject(project: VideoProject, config: ExportConfig): Flow<ExportProgress> = callbackFlow {
        if (project.clips.isEmpty()) {
            trySend(ExportProgress.Failed("Cannot export an empty project"))
            close()
            return@callbackFlow
        }

        trySend(ExportProgress.Preparing("Preparing AVFoundation composition"))

        val syncedClips = evaluateSpeedCurve.recalculateTimelineOffsets(project.clips)
        val projectSnapshot = project.copy(clips = syncedClips)
        val transitionWindows = TransitionTimelineMath.computeTransitionWindows(syncedClips, evaluateSpeedCurve)

        val composition = AVMutableComposition()
        val videoTrack = composition.addMutableTrackWithMediaType(AVMediaTypeVideo, preferredTrackID = 0)
        val primaryAudioTrack = composition.addMutableTrackWithMediaType(AVMediaTypeAudio, preferredTrackID = 0)

        val resolvedAssets = ArrayList<AVAsset?>(syncedClips.size)
        val effectiveRanges = ArrayList<Pair<Long, Long>>(syncedClips.size)
        val lutFilters = ArrayList<CIFilter?>(syncedClips.size)
        var cursorMs = 0L

        for (clip in syncedClips) {
            val avAsset = assetResolver.resolveAvAsset(clip.sourceUri)
            resolvedAssets.add(avAsset)
            val lutFilter = lutBuilder.createColorCubeFilter(clip.lutFilter, clip.lutIntensity)
            lutFilters.add(lutFilter)

            val effectiveDuration = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            if (avAsset != null && videoTrack != null) {
                insertSpeedRampedClip(
                    clip = clip,
                    avAsset = avAsset,
                    videoTrack = videoTrack,
                    audioTrack = primaryAudioTrack,
                    timelineInsertMs = cursorMs
                )
            }
            effectiveRanges.add(cursorMs to (cursorMs + effectiveDuration))
            cursorMs += effectiveDuration
        }

        val incomingGenerators = transitionWindows.associate { win ->
            win.leftIndex to resolvedAssets.getOrNull(win.rightIndex)?.let { avAsset ->
                AVAssetImageGenerator(asset = avAsset).apply {
                    appliesPreferredTrackTransform = true
                    requestedTimeToleranceBefore = kCMTimeZero.readValue()
                    requestedTimeToleranceAfter = kCMTimeZero.readValue()
                }
            }
        }

        val audioMixParams = ArrayList<AVMutableAudioMixInputParameters>()
        if (primaryAudioTrack != null && syncedClips.isNotEmpty()) {
            val params = AVMutableAudioMixInputParameters.audioMixInputParametersWithTrack(primaryAudioTrack)
            syncedClips.forEachIndexed { idx, clip ->
                val range = effectiveRanges.getOrNull(idx) ?: (0L to 0L)
                val rangeStartMs = range.first
                val clipDur = (range.second - range.first).coerceAtLeast(1L)
                val vol = if (clip.isMuted) 0f else clip.volume
                val incomingWin = transitionWindows.firstOrNull { it.rightIndex == idx }
                val outgoingWin = transitionWindows.firstOrNull { it.leftIndex == idx }

                if (incomingWin != null && vol > 0f) {
                    val fadeIn = maxOf(25L, (incomingWin.windowEndMs - incomingWin.cutPositionMs).coerceAtMost(clipDur))
                    params.setVolumeRampFromStartVolume(
                        startVolume = 0f,
                        toEndVolume = vol,
                        timeRange = CMTimeRangeMake(CMTimeMake(rangeStartMs, 1000), CMTimeMake(fadeIn, 1000))
                    )
                } else {
                    params.setVolume(vol, atTime = CMTimeMake(rangeStartMs, 1000))
                }
                if (outgoingWin != null && vol > 0f) {
                    val fadeOut = maxOf(25L, (outgoingWin.cutPositionMs - outgoingWin.windowStartMs).coerceAtMost(clipDur))
                    params.setVolumeRampFromStartVolume(
                        startVolume = vol,
                        toEndVolume = 0f,
                        timeRange = CMTimeRangeMake(
                            CMTimeMake((range.second - fadeOut).coerceAtLeast(rangeStartMs), 1000),
                            CMTimeMake(fadeOut, 1000)
                        )
                    )
                }
            }
            audioMixParams.add(params)
        }

        for (audioClip in project.audioClips) {
            val audioAsset = assetResolver.resolveAvAsset(audioClip.assetPath) ?: continue
            val srcAudioTrack = audioAsset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack
                ?: continue
            val track = composition.addMutableTrackWithMediaType(AVMediaTypeAudio, preferredTrackID = 0)
                ?: continue
            val range = CMTimeRangeMake(CMTimeMake(audioClip.sourceStartMs, 1000), CMTimeMake(audioClip.durationMs, 1000))
            track.insertTimeRange(range, ofTrack = srcAudioTrack, atTime = CMTimeMake(audioClip.startMs, 1000), error = null)

            val effectiveVol = if (audioClip.isMuted) 0f else audioClip.volume
            val params = AVMutableAudioMixInputParameters.audioMixInputParametersWithTrack(track)
            if (audioClip.fadeInMs > 0L) {
                params.setVolumeRampFromStartVolume(
                    startVolume = 0f,
                    toEndVolume = effectiveVol,
                    timeRange = CMTimeRangeMake(
                        CMTimeMake(audioClip.startMs, 1000),
                        CMTimeMake(audioClip.fadeInMs.coerceAtMost(audioClip.durationMs), 1000)
                    )
                )
            } else {
                params.setVolume(effectiveVol, atTime = CMTimeMake(audioClip.startMs, 1000))
            }
            if (audioClip.fadeOutMs > 0L) {
                val fadeOutDuration = audioClip.fadeOutMs.coerceAtMost(audioClip.durationMs)
                val fadeOutStart = (audioClip.endMs - fadeOutDuration).coerceAtLeast(audioClip.startMs)
                params.setVolumeRampFromStartVolume(
                    startVolume = effectiveVol,
                    toEndVolume = 0f,
                    timeRange = CMTimeRangeMake(
                        CMTimeMake(fadeOutStart, 1000),
                        CMTimeMake(fadeOutDuration, 1000)
                    )
                )
            }
            audioMixParams.add(params)
        }

        val sortedVideoOverlays = project.videoOverlays.sortedBy { it.zIndex }
        val preparedVideoOverlays = sortedVideoOverlays.mapNotNull { overlay ->
            val ovAsset = assetResolver.resolveAvAsset(overlay.sourceUri) ?: return@mapNotNull null
            val effectiveOverlayDur = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
            val effectiveOverlayEnd = overlay.timelineStartMs + effectiveOverlayDur
            if (!overlay.isMuted && overlay.volume > 0.001f) {
                val srcOvAudio = ovAsset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack
                if (srcOvAudio != null) {
                    val track = composition.addMutableTrackWithMediaType(AVMediaTypeAudio, preferredTrackID = 0)
                    if (track != null) {
                        val range = CMTimeRangeMake(
                            CMTimeMake(overlay.trimStartMs, 1000),
                            CMTimeMake(overlay.trimmedDurationMs, 1000)
                        )
                        val insertAt = CMTimeMake(overlay.timelineStartMs, 1000)
                        track.insertTimeRange(
                            range,
                            ofTrack = srcOvAudio,
                            atTime = insertAt,
                            error = null
                        )
                        if (effectiveOverlayDur != overlay.trimmedDurationMs) {
                            track.scaleTimeRange(
                                CMTimeRangeMake(insertAt, CMTimeMake(overlay.trimmedDurationMs, 1000)),
                                toDuration = CMTimeMake(effectiveOverlayDur, 1000)
                            )
                        }
                        val params = AVMutableAudioMixInputParameters.audioMixInputParametersWithTrack(track)
                        if (overlay.fadeInMs > 0L) {
                            params.setVolumeRampFromStartVolume(
                                startVolume = 0f,
                                toEndVolume = overlay.volume,
                                timeRange = CMTimeRangeMake(
                                    CMTimeMake(overlay.timelineStartMs, 1000),
                                    CMTimeMake(overlay.fadeInMs.coerceAtMost(effectiveOverlayDur), 1000)
                                )
                            )
                        } else {
                            params.setVolume(overlay.volume, atTime = CMTimeMake(overlay.timelineStartMs, 1000))
                        }
                        if (overlay.fadeOutMs > 0L) {
                            val fadeOutDur = overlay.fadeOutMs.coerceAtMost(effectiveOverlayDur)
                            val fadeOutStart = (effectiveOverlayEnd - fadeOutDur).coerceAtLeast(overlay.timelineStartMs)
                            params.setVolumeRampFromStartVolume(
                                startVolume = overlay.volume,
                                toEndVolume = 0f,
                                timeRange = CMTimeRangeMake(
                                    CMTimeMake(fadeOutStart, 1000),
                                    CMTimeMake(fadeOutDur, 1000)
                                )
                            )
                        }
                        audioMixParams.add(params)
                    }
                }
            }
            val generator = AVAssetImageGenerator(asset = ovAsset).apply {
                appliesPreferredTrackTransform = true
                requestedTimeToleranceBefore = kCMTimeZero.readValue()
                requestedTimeToleranceAfter = kCMTimeZero.readValue()
                maximumSize = CGSizeMake(720.0, 720.0)
            }
            val ovFilter = lutBuilder.createColorCubeFilter(overlay.lutFilter, overlay.lutIntensity)
            PreparedVideoOverlay(
                overlay = overlay,
                effectiveDurationMs = effectiveOverlayDur,
                generator = generator,
                lutFilter = ovFilter
            )
        }

        val textOverlays = project.textLayers.map { layer ->
            layer to rasterizeTextLayerToCIImage(layer.copy(opacity = 1.0f), config.resolution.width)
        }

        var lastOutgoingFrame: CIImage? = null
        val videoComposition = AVVideoComposition.videoCompositionWithAsset(composition) { request ->
            val req = request ?: return@videoCompositionWithAsset
            val timeMs = (CMTimeGetSeconds(req.compositionTime) * 1000.0).roundToLong().coerceAtLeast(0L)
            val clipIdx = effectiveRanges.indexOfFirst { (s, e) -> timeMs in s..e }.takeIf { it >= 0 } ?: 0

            var image: CIImage = interpretObjCPointer<CIImage>(req.sourceImage.objcPtr())
            lutFilters.getOrNull(clipIdx)?.let { filter ->
                filter.setValue(image, forKey = "inputImage")
                filter.outputImage?.let { image = it }
            }
            image = lutBuilder.applyAspectRatioTransform(image, projectSnapshot.aspectRatio, projectSnapshot.cropMode)

            val activeWin = TransitionTimelineMath.findActiveWindow(transitionWindows, timeMs)
            if (activeWin != null && activeWin.transition.type != TransitionType.NONE) {
                val eased = activeWin.transition.easedProgress(activeWin.rawProgressAt(timeMs))
                val outImg: CIImage
                val inImg: CIImage?
                if (timeMs < activeWin.cutPositionMs) {
                    outImg = image
                    lastOutgoingFrame = image
                    val cgB = incomingGenerators[activeWin.leftIndex]?.copyCGImageAtTime(
                        CMTimeMake(activeWin.rightClip.trimStartMs, 1000),
                        actualTime = null,
                        error = null
                    )
                    inImg = cgB?.let {
                        var ciB = CIImage.imageWithCGImage(it)
                        lutFilters.getOrNull(activeWin.rightIndex)?.let { flt ->
                            flt.setValue(ciB, forKey = "inputImage")
                            flt.outputImage?.let { out -> ciB = out }
                        }
                        lutBuilder.applyAspectRatioTransform(ciB, projectSnapshot.aspectRatio, projectSnapshot.cropMode)
                    }
                } else {
                    outImg = lastOutgoingFrame ?: image
                    inImg = image
                }
                image = IosTransitionCompositor.composite(outImg, inImg, activeWin.transition, eased)
            } else {
                lastOutgoingFrame = image
            }

            val frameExtent = image.extent
            val frameW = frameExtent.useContents { size.width }
            val frameH = frameExtent.useContents { size.height }

            for (prepared in preparedVideoOverlays) {
                val ov = prepared.overlay
                val ovEndMs = ov.timelineStartMs + prepared.effectiveDurationMs
                if (timeMs in ov.timelineStartMs..ovEndMs) {
                    val offsetMs = (timeMs - ov.timelineStartMs).coerceIn(0L, prepared.effectiveDurationMs)
                    val srcOffsetMs = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(ov, offsetMs)
                    val srcTime = CMTimeMake(ov.trimStartMs + srcOffsetMs, 1000)
                    val cgImg = prepared.generator.copyCGImageAtTime(srcTime, actualTime = null, error = null)
                    if (cgImg != null) {
                        var ovCi = CIImage.imageWithCGImage(cgImg)
                        prepared.lutFilter?.let { filter ->
                            filter.setValue(ovCi, forKey = "inputImage")
                            filter.outputImage?.let { ovCi = it }
                        }
                        val evaluated = evaluateKeyframes.evaluate(ov.keyframes, offsetMs, ov.baseTransform())
                        val ovWidth = ovCi.extent.useContents { size.width }.coerceAtLeast(1.0)
                        val desiredScale = (evaluated.scale * frameW) / ovWidth
                        val placed = positionOverlayImage(
                            overlay = ovCi,
                            transform = evaluated.copy(scale = desiredScale.toFloat()),
                            frameW = frameW,
                            frameH = frameH
                        )
                        image = placed.imageByCompositingOverImage(image)
                    }
                }
            }

            for ((layer, overlayCi) in textOverlays) {
                if (timeMs in layer.startMs..layer.endMs && overlayCi != null) {
                    val offsetMs = (timeMs - layer.startMs).coerceAtLeast(0L)
                    val evaluated = evaluateKeyframes.evaluate(layer.keyframes, offsetMs, layer.baseTransform())
                    val placed = positionOverlayImage(overlayCi, evaluated, frameW, frameH)
                    image = placed.imageByCompositingOverImage(image)
                }
            }

            req.finishWithImage(
                interpretObjCPointer<objcnames.classes.CIImage>(image.objcPtr()),
                context = null
            )
        }

        val preset = when (config.resolution) {
            ExportResolution.HD_720P -> AVAssetExportPreset1280x720
            ExportResolution.FHD_1080P -> AVAssetExportPreset1920x1080
            ExportResolution.UHD_4K -> AVAssetExportPreset3840x2160
        }

        val sanitizedName = config.outputFileName.removeSuffix(".mp4").ifBlank { "Video_Export" }
        val outputPath = "${NSTemporaryDirectory()}$sanitizedName.mp4"
        NSFileManager.defaultManager.removeItemAtPath(outputPath, error = null)
        val outputUrl = NSURL.fileURLWithPath(outputPath)

        val session = AVAssetExportSession.exportSessionWithAsset(asset = composition, presetName = preset)
        if (session == null) {
            trySend(ExportProgress.Failed("Unable to initialize AVAssetExportSession"))
            close()
            return@callbackFlow
        }

        session.outputURL = outputUrl
        session.outputFileType = AVFileTypeMPEG4
        session.setVideoComposition(videoComposition)
        if (audioMixParams.isNotEmpty()) {
            session.setAudioMix(
                AVMutableAudioMix().apply { setInputParameters(audioMixParams) }
            )
        }
        session.shouldOptimizeForNetworkUse = false

        activeExportSession = session
        trySend(ExportProgress.Rendering(0f))

        val pollJob = launch(Dispatchers.Main) {
            while (isActive) {
                trySend(ExportProgress.Rendering(session.progress.coerceIn(0f, 0.99f)))
                delay(100L)
            }
        }

        session.exportAsynchronouslyWithCompletionHandler {
            pollJob.cancel()
            activeExportSession = null
            when (session.status) {
                AVAssetExportSessionStatusCompleted -> {
                    launch(Dispatchers.IO) {
                        val saved = saveToPhotoLibrary(outputUrl)
                        NSFileManager.defaultManager.removeItemAtPath(outputPath, error = null)
                        if (saved) {
                            trySend(ExportProgress.Completed(outputUrl.absoluteString ?: outputPath, cursorMs))
                        } else {
                            trySend(ExportProgress.Failed("Saved locally failed: Photo Library permission denied"))
                        }
                        close()
                    }
                }
                AVAssetExportSessionStatusCancelled -> {
                    NSFileManager.defaultManager.removeItemAtPath(outputPath, error = null)
                    trySend(ExportProgress.Cancelled)
                    close()
                }
                AVAssetExportSessionStatusFailed -> {
                    NSFileManager.defaultManager.removeItemAtPath(outputPath, error = null)
                    trySend(ExportProgress.Failed(session.error?.localizedDescription ?: "AVAssetExportSession failed"))
                    close()
                }
                else -> {
                    NSFileManager.defaultManager.removeItemAtPath(outputPath, error = null)
                    trySend(ExportProgress.Failed("Export ended with status ${session.status}"))
                    close()
                }
            }
        }

        awaitClose {
            pollJob.cancel()
            if (activeExportSession === session) {
                session.cancelExport()
                activeExportSession = null
            }
        }
    }

    override fun cancelExport() {
        activeExportSession?.cancelExport()
        activeExportSession = null
    }

    private fun insertSpeedRampedClip(
        clip: VideoClip,
        avAsset: AVAsset,
        videoTrack: AVMutableCompositionTrack,
        audioTrack: AVMutableCompositionTrack?,
        timelineInsertMs: Long
    ) {
        val srcVideo = avAsset.tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack ?: return
        if (timelineInsertMs == 0L) {
            videoTrack.setPreferredTransform(srcVideo.preferredTransform)
        }
        val srcAudio = avAsset.tracksWithMediaType(AVMediaTypeAudio).firstOrNull() as? AVAssetTrack
        val isConstant = clip.speedCurve.map { it.speedMultiplier }.distinct().size <= 1
        val sliceCount = if (isConstant) 1 else SPEED_RAMP_SLICES

        val srcSpan = clip.sourceTrimmedDurationMs
        var destCursorMs = timelineInsertMs

        for (i in 0 until sliceCount) {
            val srcSliceStart = clip.trimStartMs + (srcSpan * i) / sliceCount
            val srcSliceEnd = clip.trimStartMs + (srcSpan * (i + 1)) / sliceCount
            val srcSliceDur = (srcSliceEnd - srcSliceStart).coerceAtLeast(1L)

            val normMid = (i + 0.5f) / sliceCount.toFloat()
            val speed = evaluateSpeedCurve.interpolateSpeed(clip.speedCurve, normMid).coerceIn(0.125f, 8.0f)
            val destSliceDur = (srcSliceDur / speed).roundToLong().coerceAtLeast(1L)

            val srcRange = CMTimeRangeMake(CMTimeMake(srcSliceStart, 1000), CMTimeMake(srcSliceDur, 1000))
            val insertAt = CMTimeMake(destCursorMs, 1000)

            videoTrack.insertTimeRange(srcRange, ofTrack = srcVideo, atTime = insertAt, error = null)
            videoTrack.scaleTimeRange(
                CMTimeRangeMake(insertAt, CMTimeMake(srcSliceDur, 1000)),
                toDuration = CMTimeMake(destSliceDur, 1000)
            )

            if (srcAudio != null && audioTrack != null && !clip.isMuted) {
                audioTrack.insertTimeRange(srcRange, ofTrack = srcAudio, atTime = insertAt, error = null)
                audioTrack.scaleTimeRange(
                    CMTimeRangeMake(insertAt, CMTimeMake(srcSliceDur, 1000)),
                    toDuration = CMTimeMake(destSliceDur, 1000)
                )
            }

            destCursorMs += destSliceDur
        }
    }

    private fun rasterizeTextLayerToCIImage(layer: TextLayer, canvasWidthPx: Int): CIImage? {
        val scaleFactor = (canvasWidthPx / 428.0).coerceAtLeast(1.0)
        val fontSize = layer.fontSizeSp * scaleFactor
        val uiFont = UIFont.boldSystemFontOfSize(fontSize)
        val textColor = argbToUIColor(layer.textColorArgb, layer.opacity)

        val paragraphStyle = NSMutableParagraphStyle().apply {
            setAlignment(
                when (layer.alignment) {
                    TextAlignment.START -> NSTextAlignmentLeft
                    TextAlignment.CENTER -> NSTextAlignmentCenter
                    TextAlignment.END -> NSTextAlignmentRight
                }
            )
            setLineHeightMultiple(layer.lineHeightMultiplier.toDouble())
        }

        val attrs = mutableMapOf<Any?, Any?>(
            NSFontAttributeName to uiFont,
            NSForegroundColorAttributeName to textColor,
            NSParagraphStyleAttributeName to paragraphStyle,
            NSKernAttributeName to NSNumber.numberWithDouble(layer.letterSpacingEm * fontSize)
        )
        if (layer.borderColorArgb != null) {
            attrs[NSStrokeColorAttributeName] = argbToUIColor(layer.borderColorArgb!!, layer.opacity)
            attrs[NSStrokeWidthAttributeName] = NSNumber.numberWithDouble(-3.0)
        }

        val maxW = canvasWidthPx * 0.85
        val attrStr = NSAttributedString.create(string = layer.text, attributes = attrs)
        val bounds = attrStr.boundingRectWithSize(
            size = CGSizeMake(maxW, 2000.0),
            options = 1L, // NSStringDrawingUsesLineFragmentOrigin
            context = null
        )
        val w = bounds.useContents { size.width }.coerceAtLeast(4.0) + 24.0
        val h = bounds.useContents { size.height }.coerceAtLeast(4.0) + 24.0

        UIGraphicsBeginImageContextWithOptions(CGSizeMake(w, h), false, 1.0)
        return try {
            attrStr.drawWithRect(
                rect = CGRectMake(12.0, 12.0, w - 24.0, h - 24.0),
                options = 1L,
                context = null
            )
            val uiImage = UIGraphicsGetImageFromCurrentImageContext()
            uiImage?.CGImage?.let { CIImage.imageWithCGImage(it) }
        } finally {
            UIGraphicsEndImageContext()
        }
    }

    private data class PreparedVideoOverlay(
        val overlay: VideoOverlay,
        val effectiveDurationMs: Long,
        val generator: AVAssetImageGenerator,
        val lutFilter: CIFilter?
    )

    private fun positionOverlayImage(
        overlay: CIImage,
        transform: EvaluatedTransform,
        frameW: Double,
        frameH: Double
    ): CIImage {
        val ext = overlay.extent
        val w = ext.useContents { size.width }
        val h = ext.useContents { size.height }
        val targetX = transform.offsetXNorm * frameW
        val targetY = (1.0 - transform.offsetYNorm) * frameH

        var working = overlay
        if (transform.opacity < 0.999f) {
            val matrix = CIFilter.filterWithName("CIColorMatrix")
            if (matrix != null) {
                matrix.setValue(working, forKey = "inputImage")
                matrix.setValue(
                    CIVector.vectorWithX(0.0, Y = 0.0, Z = 0.0, W = transform.opacity.toDouble()),
                    forKey = "inputAVector"
                )
                matrix.outputImage?.let { working = it }
            }
        }

        var transformed = working.imageByApplyingTransform(
            CGAffineTransformMakeTranslation(-w / 2.0, -h / 2.0)
        )
        if (abs(transform.scale - 1f) > 0.001f) {
            transformed = transformed.imageByApplyingTransform(
                CGAffineTransformMakeScale(transform.scale.toDouble(), transform.scale.toDouble())
            )
        }
        if (abs(transform.rotationDeg) > 0.01f) {
            val rad = -transform.rotationDeg * PI / 180.0
            transformed = transformed.imageByApplyingTransform(CGAffineTransformMakeRotation(rad))
        }
        return transformed.imageByApplyingTransform(
            CGAffineTransformMakeTranslation(targetX, targetY)
        )
    }

    private fun argbToUIColor(argb: Long, opacity: Float): UIColor {
        val a = (((argb ushr 24) and 0xFF) / 255.0) * opacity.coerceIn(0f, 1f)
        val r = ((argb ushr 16) and 0xFF) / 255.0
        val g = ((argb ushr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        return UIColor.colorWithRed(r, green = g, blue = b, alpha = a)
    }

    private suspend fun saveToPhotoLibrary(fileUrl: NSURL): Boolean =
        suspendCancellableCoroutine { cont ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                changeBlock = {
                    PHAssetChangeRequest.creationRequestForAssetFromVideoAtFileURL(fileUrl)
                },
                completionHandler = { success, _ ->
                    if (cont.isActive) cont.resume(success)
                }
            )
        }

    private companion object {
        const val SPEED_RAMP_SLICES = 12
    }
}

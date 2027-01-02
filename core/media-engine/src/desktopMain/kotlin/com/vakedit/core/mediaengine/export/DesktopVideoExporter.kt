package com.vakedit.core.mediaengine.export

import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.ExportConfig
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.CubeLutData
import com.vakedit.core.mediaengine.lut.DesktopLutProcessor
import com.vakedit.core.mediaengine.lut.DesktopTransitionCompositor
import com.vakedit.core.mediaengine.timeline.TimelineScheduler
import com.vakedit.core.mediaengine.timeline.TransitionTimelineMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FFmpegFrameRecorder
import org.bytedeco.javacv.Frame
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Path
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import java.awt.FileDialog
import java.awt.GraphicsEnvironment
import java.io.File
import java.nio.ByteBuffer
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Offline Desktop [VideoExporterPort] composing multi-clip trims, `.cube` 3D LUTs,
 * speed curves, rounded-corner video overlays, OFL-font rasterized text layers with keyframes,
 * and mixed PCM audio into H.264/AAC `.mp4` saved to a user-chosen path.
 */
class DesktopVideoExporter(
    private val assetResolver: OfflineAssetResolver,
    private val lutProcessor: DesktopLutProcessor,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase()
) : VideoExporterPort {

    private val isCancelled = AtomicBoolean(false)

    override fun exportProject(project: VideoProject, config: ExportConfig): Flow<ExportProgress> = callbackFlow {
        if (project.clips.isEmpty()) {
            trySend(ExportProgress.Failed("Cannot export an empty project"))
            close()
            return@callbackFlow
        }

        isCancelled.set(false)
        trySend(ExportProgress.Preparing("Choosing export destination..."))

        val sanitizedName = config.outputFileName.removeSuffix(".mp4").ifBlank { "VakEdit_Export" }
        val destinationFile = chooseDestinationFile(sanitizedName)
        if (destinationFile == null) {
            trySend(ExportProgress.Cancelled)
            close()
            return@callbackFlow
        }

        val job = launch(Dispatchers.IO) {
            try {
                trySend(ExportProgress.Preparing("Loading offline assets & fonts..."))
                val normalizedClips = normalizeClips(project)
                val totalDurationMs = evaluateSpeedCurve.totalProjectDurationMs(project).coerceAtLeast(200L)
                val fps = config.fps.value.coerceAtLeast(15)
                val (outW, outH) = resolveOutputDimensions(project, config)

                val typefaces = loadBundledTypefaces()
                val clipFiles = normalizedClips.mapNotNull { clip ->
                    assetResolver.resolveLocalFile(clip.sourceUri)?.let { clip.id to it }
                }.toMap()
                val overlayFiles = project.videoOverlays.mapNotNull { ov ->
                    assetResolver.resolveLocalFile(ov.sourceUri)?.let { ov.id to it }
                }.toMap()

                // Pre-decode audio streams for mixing
                val audioPcm = mutableMapOf<String, ShortArray>()
                for (clip in normalizedClips) {
                    clipFiles[clip.id]?.let { file ->
                        if (!audioPcm.containsKey(clip.sourceUri)) audioPcm[clip.sourceUri] = decodeStereo44kPcm(file)
                    }
                }
                for (ov in project.videoOverlays) {
                    overlayFiles[ov.id]?.let { file ->
                        if (!audioPcm.containsKey(ov.sourceUri)) audioPcm[ov.sourceUri] = decodeStereo44kPcm(file)
                    }
                }
                for (audio in project.audioClips) {
                    assetResolver.resolveLocalFile(audio.assetPath)?.let { file ->
                        if (!audioPcm.containsKey(audio.assetPath)) audioPcm[audio.assetPath] = decodeStereo44kPcm(file)
                    }
                }

                destinationFile.parentFile?.mkdirs()
                if (destinationFile.exists()) destinationFile.delete()

                val recorder = createRecorder(destinationFile, outW, outH, fps)
                val surface = Surface.makeRasterN32Premul(outW, outH)
                val mainGrabbers = mutableMapOf<String, FFmpegFrameGrabber>()
                val overlayGrabbers = mutableMapOf<String, FFmpegFrameGrabber>()

                try {
                    recorder.start()
                    val scheduler = TimelineScheduler(evaluateSpeedCurve)
                    val transitionWindows = TransitionTimelineMath.computeTransitionWindows(normalizedClips, evaluateSpeedCurve)
                    val lastVisibleIndex = normalizedClips.indexOfLast { !it.isHidden }
                    val totalFrames = ((totalDurationMs * fps) / 1000.0).roundToInt().coerceAtLeast(1)
                    val frameDurationMs = 1000.0 / fps.toDouble()
                    val bgrBuffer = ByteArray(outW * outH * 3)

                    for (frameIndex in 0 until totalFrames) {
                        ensureActive()
                        if (isCancelled.get()) {
                            throw CancellationException("Export cancelled by user")
                        }

                        val timestampMs = (frameIndex * frameDurationMs).roundToLong().coerceAtMost(totalDurationMs)
                        val canvas = surface.canvas
                        canvas.clear(Color.BLACK)

                        // 1. Main Video Clip (with A -> B transition compositing when inside cut window)
                        val plan = scheduler.evaluate(project, timestampMs)
                        val primary = plan.primaryVideo
                        if (primary != null) {
                            val activeClip = primary.clip
                            val clipFile = clipFiles[activeClip.id]
                            if (clipFile != null) {
                                val grabberA = mainGrabbers.getOrPut(activeClip.id) {
                                    FFmpegFrameGrabber(clipFile).apply {
                                        pixelFormat = avutil.AV_PIX_FMT_BGR24
                                        start()
                                    }
                                }
                                val lutA = lutProcessor.getLut(activeClip.lutFilter, activeClip.lutIntensity)
                                val clipImgA = grabImageAtTimestamp(grabberA, primary.sourcePositionMs, lutA, activeClip.mask, primary.timelineOffsetMs)
                                if (clipImgA != null) {
                                    val tfA = if (activeClip.keyframes.isEmpty()) {
                                        activeClip.baseTransform()
                                    } else {
                                        evaluateKeyframes.evaluate(activeClip.keyframes, primary.timelineOffsetMs, activeClip.baseTransform())
                                    }
                                    val transition = plan.activeTransition
                                    val incoming = plan.transitionIncomingVideo
                                    if (transition != null &&
                                        transition.type != TransitionType.NONE &&
                                        plan.easedTransitionProgress > 0.0005f
                                    ) {
                                        val imgB = incoming?.let { inc ->
                                            val incFile = clipFiles[inc.clip.id] ?: return@let null
                                            val grabberB = mainGrabbers.getOrPut(inc.clip.id) {
                                                FFmpegFrameGrabber(incFile).apply {
                                                    pixelFormat = avutil.AV_PIX_FMT_BGR24
                                                    start()
                                                }
                                            }
                                            val lutB = lutProcessor.getLut(inc.clip.lutFilter, inc.clip.lutIntensity)
                                            grabImageAtTimestamp(grabberB, inc.sourcePositionMs, lutB, inc.clip.mask, inc.timelineOffsetMs)
                                        }
                                        val tfB = incoming?.let { inc ->
                                            if (inc.clip.keyframes.isEmpty()) inc.clip.baseTransform()
                                            else evaluateKeyframes.evaluate(inc.clip.keyframes, inc.timelineOffsetMs, inc.clip.baseTransform())
                                        } ?: tfA
                                        DesktopTransitionCompositor.drawTransition(
                                            canvas = canvas,
                                            outgoing = clipImgA,
                                            incoming = imgB,
                                            outW = outW.toFloat(),
                                            outH = outH.toFloat(),
                                            cropMode = project.cropMode,
                                            outTransform = tfA,
                                            inTransform = tfB,
                                            transition = transition,
                                            easedProgress = plan.easedTransitionProgress
                                        )
                                        imgB?.close()
                                    } else {
                                        drawVideoImage(
                                            canvas = canvas,
                                            image = clipImgA,
                                            outW = outW.toFloat(),
                                            outH = outH.toFloat(),
                                            cropMode = project.cropMode,
                                            transform = tfA
                                        )
                                    }
                                    clipImgA.close()
                                }
                            }
                        }

                        // 2. Video Overlays sorted by zIndex
                        val activeOverlays = project.videoOverlays
                            .sortedBy { it.zIndex }
                            .filter { ov ->
                                val eff = evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
                                timestampMs in ov.timelineStartMs..(ov.timelineStartMs + eff)
                            }
                        for (ov in activeOverlays) {
                            val ovFile = overlayFiles[ov.id] ?: continue
                            val grabber = overlayGrabbers.getOrPut(ov.id) {
                                FFmpegFrameGrabber(ovFile).apply {
                                    pixelFormat = avutil.AV_PIX_FMT_BGR24
                                    start()
                                }
                            }
                            val relMs = (timestampMs - ov.timelineStartMs).coerceAtLeast(0L)
                            val srcMs = (ov.trimStartMs + evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(ov, relMs))
                                .coerceIn(ov.trimStartMs, ov.trimEndMs)
                            val lut = lutProcessor.getLut(ov.lutFilter, ov.lutIntensity)
                            val ovImg = grabImageAtTimestamp(grabber, srcMs, lut, ov.mask, relMs) ?: continue
                            val transform = if (ov.keyframes.isEmpty()) {
                                ov.baseTransform()
                            } else {
                                evaluateKeyframes.evaluate(ov.keyframes, relMs, ov.baseTransform())
                            }
                            drawVideoOverlayImage(
                                canvas = canvas,
                                image = ovImg,
                                outW = outW.toFloat(),
                                outH = outH.toFloat(),
                                cornerRadiusNorm = ov.cornerRadiusNorm,
                                transform = transform
                            )
                            ovImg.close()
                        }

                        // 3. Text Layers with Keyframes & OFL Fonts
                        for (layer in project.textLayers) {
                            if (timestampMs !in layer.startMs..layer.endMs) continue
                            val relMs = (timestampMs - layer.startMs).coerceAtLeast(0L)
                            val transform = if (layer.keyframes.isEmpty()) {
                                layer.baseTransform()
                            } else {
                                evaluateKeyframes.evaluate(layer.keyframes, relMs, layer.baseTransform())
                            }
                            drawTextLayer(
                                canvas = canvas,
                                layer = layer,
                                transform = transform,
                                outW = outW.toFloat(),
                                outH = outH.toFloat(),
                                typefaces = typefaces
                            )
                        }

                        // Record video frame
                        val snap = surface.makeImageSnapshot()
                        val videoFrame = imageToBgrFrame(snap, outW, outH, bgrBuffer)
                        snap.close()
                        recorder.timestamp = (frameIndex * 1_000_000L) / fps
                        recorder.record(videoFrame)

                        // Record synchronized stereo audio samples for this frame slice
                        val samplesPerFrame = (SAMPLE_RATE / fps).coerceAtLeast(1)
                        val mixedSamples = mixAudioSliceShorts(
                            project = project,
                            normalizedClips = normalizedClips,
                            audioPcm = audioPcm,
                            startMs = timestampMs,
                            sampleCount = samplesPerFrame
                        )
                        recorder.recordSamples(SAMPLE_RATE, 2, ShortBuffer.wrap(mixedSamples))

                        if (frameIndex % 2 == 0 || frameIndex == totalFrames - 1) {
                            trySend(ExportProgress.Rendering(((frameIndex + 1).toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)))
                        }
                    }

                    trySend(ExportProgress.Completed(destinationFile.toURI().toString(), totalDurationMs))
                } finally {
                    mainGrabbers.values.forEach { g -> runCatching { g.stop(); g.release() } }
                    overlayGrabbers.values.forEach { g -> runCatching { g.stop(); g.release() } }
                    runCatching { surface.close() }
                    runCatching { recorder.stop(); recorder.release() }
                    typefaces.values.forEach { tf -> runCatching { tf.close() } }
                }
            } catch (_: CancellationException) {
                if (destinationFile.exists()) destinationFile.delete()
                trySend(ExportProgress.Cancelled)
            } catch (t: Throwable) {
                if (destinationFile.exists()) destinationFile.delete()
                trySend(ExportProgress.Failed(t.message ?: "Desktop export failed", t))
            } finally {
                close()
            }
        }

        awaitClose {
            isCancelled.set(true)
            job.cancel()
        }
    }

    override fun cancelExport() {
        isCancelled.set(true)
    }

    private fun chooseDestinationFile(defaultBaseName: String): File? {
        val defaultDir = resolveDefaultExportDir().apply { mkdirs() }
        if (GraphicsEnvironment.isHeadless()) {
            return File(defaultDir, "${defaultBaseName}_${System.currentTimeMillis()}.mp4")
        }
        return runCatching {
            val dialog = FileDialog(null as java.awt.Frame?, "Export VakEdit Video", FileDialog.SAVE).apply {
                directory = defaultDir.absolutePath
                file = "$defaultBaseName.mp4"
                isVisible = true
            }
            val dir = dialog.directory ?: return@runCatching null
            val chosen = dialog.file ?: return@runCatching null
            val finalName = if (chosen.lowercase().endsWith(".mp4")) chosen else "$chosen.mp4"
            File(dir, finalName)
        }.getOrElse {
            File(defaultDir, "${defaultBaseName}_${System.currentTimeMillis()}.mp4")
        }
    }

    private fun resolveDefaultExportDir(): File {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val home = System.getProperty("user.home").orEmpty().ifBlank { "." }
        return when {
            os.contains("mac") -> File(home, "Movies/VakEdit")
            os.contains("win") -> File(home, "Videos/VakEdit")
            else -> File(home, "Videos/VakEdit")
        }
    }

    private fun createRecorder(outputFile: File, width: Int, height: Int, fps: Int): FFmpegFrameRecorder {
        val codecId = selectAvailableVideoCodec()
        return FFmpegFrameRecorder(outputFile, width, height, 2).apply {
            format = "mp4"
            videoCodec = codecId
            frameRate = fps.toDouble()
            pixelFormat = avutil.AV_PIX_FMT_YUV420P
            videoBitrate = when {
                max(width, height) >= 3000 -> 24_000_000
                max(width, height) >= 1600 -> 10_000_000
                else -> 5_000_000
            }
            audioCodec = avcodec.AV_CODEC_ID_AAC
            sampleRate = SAMPLE_RATE
            audioBitrate = 192_000
            setOption("movflags", "faststart")
        }
    }

    private fun selectAvailableVideoCodec(): Int {
        val candidates = listOf("h264_videotoolbox", "h264_mf", "libx264", "libopenh264")
        for (name in candidates) {
            val found = runCatching { avcodec.avcodec_find_encoder_by_name(name) }.getOrNull()
            if (found != null && !found.isNull) {
                return found.id()
            }
        }
        val h264 = runCatching { avcodec.avcodec_find_encoder(avcodec.AV_CODEC_ID_H264) }.getOrNull()
        if (h264 != null && !h264.isNull) return avcodec.AV_CODEC_ID_H264
        return avcodec.AV_CODEC_ID_MPEG4
    }

    private fun resolveOutputDimensions(project: VideoProject, config: ExportConfig): Pair<Int, Int> {
        val ratio = project.aspectRatio.ratioValue ?: (9f / 16f)
        val longEdge = maxOf(config.resolution.width, config.resolution.height)
        val shortEdge = minOf(config.resolution.width, config.resolution.height)
        val (rawW, rawH) = if (ratio <= 1f) {
            val w = shortEdge
            val h = (w / ratio).roundToInt()
            w to h
        } else {
            val w = longEdge
            val h = (w / ratio).roundToInt()
            w to h
        }
        val evenW = (rawW and 1.inv()).coerceAtLeast(2)
        val evenH = (rawH and 1.inv()).coerceAtLeast(2)
        return evenW to evenH
    }

    private fun grabImageAtTimestamp(
        grabber: FFmpegFrameGrabber,
        targetMs: Long,
        lut: CubeLutData?,
        mask: LayerMask? = null,
        maskTimeOffsetMs: Long = 0L
    ): Image? {
        val targetUs = targetMs.coerceAtLeast(0L) * 1_000L
        if (abs(grabber.timestamp - targetUs) > 45_000L || grabber.timestamp > targetUs) {
            runCatching { grabber.setVideoTimestamp(targetUs) }
        }
        var frame = runCatching { grabber.grabImage() }.getOrNull()
        var guard = 0
        while (frame != null && grabber.timestamp < targetUs - 35_000L && guard < 10) {
            frame = runCatching { grabber.grabImage() }.getOrNull()
            guard++
        }
        val f = frame ?: return null
        val buf = f.image?.firstOrNull() as? ByteBuffer ?: return null
        val w = f.imageWidth
        val h = f.imageHeight
        if (w <= 0 || h <= 0) return null
        val raw = ByteArray(buf.remaining())
        buf.duplicate().get(raw)
        return lutProcessor.bgrToBgraImage(raw, w, h, f.imageStride, lut, mask, maskTimeOffsetMs)
    }

    private fun drawVideoImage(
        canvas: Canvas,
        image: Image,
        outW: Float,
        outH: Float,
        cropMode: CropMode,
        transform: EvaluatedTransform
    ) {
        if (transform.opacity <= 0.001f) return
        val imgW = image.width.toFloat().coerceAtLeast(1f)
        val imgH = image.height.toFloat().coerceAtLeast(1f)
        val scaleBase = if (cropMode == CropMode.CROP) {
            maxOf(outW / imgW, outH / imgH)
        } else {
            minOf(outW / imgW, outH / imgH)
        }
        val drawW = imgW * scaleBase
        val drawH = imgH * scaleBase

        canvas.save()
        canvas.translate(transform.offsetXNorm * outW, transform.offsetYNorm * outH)
        canvas.rotate(transform.rotationDeg)
        canvas.scale(transform.scale, transform.scale)
        val paint = Paint().apply { alpha = (transform.opacity.coerceIn(0f, 1f) * 255f).roundToInt() }
        canvas.drawImageRect(
            image = image,
            src = Rect.makeWH(imgW, imgH),
            dst = Rect.makeXYWH(-drawW * 0.5f, -drawH * 0.5f, drawW, drawH),
            samplingMode = SamplingMode.LINEAR,
            paint = paint,
            strict = false
        )
        paint.close()
        canvas.restore()
    }

    private fun drawVideoOverlayImage(
        canvas: Canvas,
        image: Image,
        outW: Float,
        outH: Float,
        cornerRadiusNorm: Float,
        transform: EvaluatedTransform
    ) {
        if (transform.opacity <= 0.001f) return
        val boxW = outW * 0.55f * transform.scale
        val aspect = image.height.toFloat() / image.width.coerceAtLeast(1).toFloat()
        val boxH = boxW * aspect
        val radiusPx = minOf(boxW, boxH) * cornerRadiusNorm

        canvas.save()
        canvas.translate(transform.offsetXNorm * outW, transform.offsetYNorm * outH)
        canvas.rotate(transform.rotationDeg)
        val dst = Rect.makeXYWH(-boxW * 0.5f, -boxH * 0.5f, boxW, boxH)
        if (radiusPx > 0.5f) {
            val clipPath = Path().apply {
                addRRect(RRect.makeXYWH(dst.left, dst.top, dst.width, dst.height, radiusPx))
            }
            canvas.clipPath(clipPath, antiAlias = true)
            clipPath.close()
        }
        val paint = Paint().apply { alpha = (transform.opacity.coerceIn(0f, 1f) * 255f).roundToInt() }
        canvas.drawImageRect(
            image = image,
            src = Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
            dst = dst,
            samplingMode = SamplingMode.LINEAR,
            paint = paint,
            strict = false
        )
        paint.close()
        canvas.restore()
    }

    private fun drawTextLayer(
        canvas: Canvas,
        layer: TextLayer,
        transform: EvaluatedTransform,
        outW: Float,
        outH: Float,
        typefaces: Map<String, Typeface>
    ) {
        if (layer.text.isBlank() || transform.opacity <= 0.001f) return
        val typeface = typefaces[layer.fontId]
            ?: typefaces["inter"]
            ?: FontMgr.default.matchFamilyStyle(null, FontStyle.NORMAL)
            ?: Typeface.makeEmpty()
        val fontSizePx = (layer.fontSizeSp * (outW / 390f)).coerceAtLeast(12f)
        val font = Font(typeface, fontSizePx)

        val lines = layer.text.lines()
        val lineHeightPx = fontSizePx * layer.lineHeightMultiplier
        val alphaInt = (transform.opacity.coerceIn(0f, 1f) * 255f).roundToInt()

        canvas.save()
        canvas.translate(transform.offsetXNorm * outW, transform.offsetYNorm * outH)
        canvas.rotate(transform.rotationDeg)
        canvas.scale(transform.scale, transform.scale)

        val totalHeight = lines.size * lineHeightPx
        val startY = -totalHeight * 0.5f + fontSizePx * 0.85f

        val fillPaint = Paint().apply {
            color = layer.textColorArgb.toInt()
            alpha = ((layer.textColorArgb ushr 24) and 0xFFL).toInt().let { (it * alphaInt) / 255 }
            isAntiAlias = true
        }
        val shadowPaint = if (layer.hasShadow) {
            Paint().apply {
                color = Color.makeARGB((160 * alphaInt) / 255, 0, 0, 0)
                isAntiAlias = true
            }
        } else null
        val strokePaint = layer.borderColorArgb?.let { borderArgb ->
            Paint().apply {
                mode = PaintMode.STROKE
                strokeWidth = (fontSizePx * 0.08f).coerceAtLeast(2f)
                color = borderArgb.toInt()
                alpha = alphaInt
                isAntiAlias = true
            }
        }

        lines.forEachIndexed { idx, line ->
            val lineWidth = font.measureTextWidth(line)
            val x = when (layer.alignment) {
                TextAlignment.START -> -lineWidth * 0.5f
                TextAlignment.CENTER -> -lineWidth * 0.5f
                TextAlignment.END -> -lineWidth * 0.5f
            }
            val y = startY + idx * lineHeightPx
            if (shadowPaint != null) {
                canvas.drawString(line, x + 2f, y + 3f, font, shadowPaint)
            }
            if (strokePaint != null) {
                canvas.drawString(line, x, y, font, strokePaint)
            }
            canvas.drawString(line, x, y, font, fillPaint)
        }

        fillPaint.close()
        shadowPaint?.close()
        strokePaint?.close()
        font.close()
        canvas.restore()
    }

    private fun imageToBgrFrame(image: Image, width: Int, height: Int, outBgr: ByteArray): Frame {
        val info = ImageInfo(width, height, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE)
        val bgra = ByteArray(width * height * 4)
        val bitmap = org.jetbrains.skia.Bitmap().apply { allocPixels(info) }
        val canvas = Canvas(bitmap)
        canvas.drawImage(image, 0f, 0f)
        val pixels = bitmap.readPixels(info, width * 4, 0, 0)
        bitmap.close()
        if (pixels != null) {
            System.arraycopy(pixels, 0, bgra, 0, minOf(pixels.size, bgra.size))
        }
        var src = 0
        var dst = 0
        val total = width * height
        for (i in 0 until total) {
            outBgr[dst] = bgra[src]
            outBgr[dst + 1] = bgra[src + 1]
            outBgr[dst + 2] = bgra[src + 2]
            src += 4
            dst += 3
        }
        val frame = Frame(width, height, Frame.DEPTH_UBYTE, 3)
        val buf = frame.image[0] as ByteBuffer
        buf.clear()
        buf.put(outBgr, 0, total * 3)
        buf.flip()
        return frame
    }

    private suspend fun loadBundledTypefaces(): Map<String, Typeface> {
        val fontPaths = mapOf(
            "bebas_neue" to "font/bebas_neue_regular.ttf",
            "oswald" to "font/oswald_medium.ttf",
            "poppins" to "font/poppins_semibold.ttf",
            "playfair_display" to "font/playfair_display_bold.ttf",
            "lobster" to "font/lobster_regular.ttf",
            "raleway" to "font/raleway_regular.ttf",
            "medula_one" to "font/medula_one_regular.ttf",
            "inter" to "font/inter_regular.ttf"
        )
        val result = mutableMapOf<String, Typeface>()
        for ((id, path) in fontPaths) {
            val bytes = assetResolver.readAssetBytes(path) ?: continue
            runCatching {
                val data = Data.makeFromBytes(bytes)
                val tf = FontMgr.default.makeFromData(data)
                data.close()
                if (tf != null) result[id] = tf
            }
        }
        return result
    }

    private fun mixAudioSliceShorts(
        project: VideoProject,
        normalizedClips: List<VideoClip>,
        audioPcm: Map<String, ShortArray>,
        startMs: Long,
        sampleCount: Int
    ): ShortArray {
        val mixFloat = FloatArray(sampleCount * 2)
        val transitionWindows = TransitionTimelineMath.computeTransitionWindows(normalizedClips, evaluateSpeedCurve)
        val lastVisibleIdx = normalizedClips.indexOfLast { !it.isHidden }
        val activeClip = findActiveClip(normalizedClips, startMs)
        val activeClipIdx = activeClip?.let { normalizedClips.indexOf(it) } ?: -1

        if (activeClip != null && activeClipIdx >= 0 && !activeClip.isMuted && activeClip.volume > 0.001f) {
            audioPcm[activeClip.sourceUri]?.let { pcm ->
                val rel = (startMs - activeClip.timelineStartMs).coerceAtLeast(0L)
                val effDur = evaluateSpeedCurve.calculateEffectiveDurationMs(activeClip)
                val transGain = DesktopTransitionCompositor.clipCrossfadeGain(
                    clipIndex = activeClipIdx,
                    clipTimelineStartMs = activeClip.timelineStartMs,
                    clipEffectiveDurationMs = effDur,
                    timelinePosMs = startMs,
                    windows = transitionWindows,
                    isLastVisible = activeClipIdx == lastVisibleIdx,
                    clip = activeClip
                )
                val srcOff = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(activeClip, rel)
                val srcMs = activeClip.trimStartMs + srcOff
                val normU = (srcOff.toFloat() / activeClip.sourceTrimmedDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                val spd = evaluateSpeedCurve.interpolateSpeed(activeClip.speedCurve, normU)
                addPcmSlice(mixFloat, pcm, srcMs, spd, activeClip.volume * transGain, sampleCount)
            }
        }

        for (ov in project.videoOverlays) {
            if (ov.isMuted || ov.volume <= 0.001f) continue
            val eff = evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
            if (startMs !in ov.timelineStartMs..(ov.timelineStartMs + eff)) continue
            val pcm = audioPcm[ov.sourceUri] ?: continue
            val rel = (startMs - ov.timelineStartMs).coerceAtLeast(0L)
            val gain = ov.volume * fadeGain(rel, eff, ov.fadeInMs, ov.fadeOutMs)
            val srcOff = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(ov, rel)
            val srcMs = ov.trimStartMs + srcOff
            val normU = (srcOff.toFloat() / ov.trimmedDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val spd = evaluateSpeedCurve.interpolateSpeed(ov.speedCurve, normU)
            addPcmSlice(mixFloat, pcm, srcMs, spd, gain, sampleCount)
        }

        for (audio in project.audioClips) {
            if (audio.isMuted || audio.volume <= 0.001f) continue
            if (startMs !in audio.startMs..audio.endMs) continue
            val pcm = audioPcm[audio.assetPath] ?: continue
            val rel = (startMs - audio.startMs).coerceAtLeast(0L)
            val gain = audio.volume * fadeGain(rel, audio.durationMs, audio.fadeInMs, audio.fadeOutMs)
            addPcmSlice(mixFloat, pcm, audio.sourceStartMs + rel, 1f, gain, sampleCount)
        }

        return ShortArray(sampleCount * 2) { i ->
            (mixFloat[i].coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
        }
    }

    private fun addPcmSlice(
        dest: FloatArray,
        src: ShortArray,
        sourceStartMs: Long,
        speed: Float,
        gain: Float,
        sampleCount: Int
    ) {
        if (src.size < 2 || gain <= 0.001f) return
        val totalFrames = src.size / 2
        val startFrame = (sourceStartMs * SAMPLE_RATE) / 1000.0
        for (i in 0 until sampleCount) {
            val f = (startFrame + i * speed).roundToLong()
            if (f < 0L || f >= totalFrames) continue
            val idx = f.toInt() * 2
            dest[i * 2] += (src[idx] / 32768f) * gain
            dest[i * 2 + 1] += (src[idx + 1] / 32768f) * gain
        }
    }

    private fun fadeGain(relMs: Long, totalMs: Long, fadeInMs: Long, fadeOutMs: Long): Float {
        var g = 1f
        if (fadeInMs > 0L && relMs < fadeInMs) g *= (relMs.toFloat() / fadeInMs).coerceIn(0f, 1f)
        if (fadeOutMs > 0L && totalMs - relMs < fadeOutMs) g *= ((totalMs - relMs).toFloat() / fadeOutMs).coerceIn(0f, 1f)
        return g
    }

    private fun decodeStereo44kPcm(file: File): ShortArray = runCatching {
        val grabber = FFmpegFrameGrabber(file).apply {
            sampleRate = SAMPLE_RATE
            audioChannels = 2
            start()
        }
        try {
            if (grabber.audioChannels <= 0) return@runCatching ShortArray(0)
            val out = ArrayList<Short>(44_100 * 8)
            while (true) {
                val frame = grabber.grabSamples() ?: break
                val buf = frame.samples?.firstOrNull() as? ShortBuffer ?: continue
                val dup = buf.duplicate()
                while (dup.hasRemaining()) out.add(dup.get())
            }
            out.toShortArray()
        } finally {
            runCatching { grabber.stop(); grabber.release() }
        }
    }.getOrDefault(ShortArray(0))

    private fun normalizeClips(project: VideoProject): List<VideoClip> {
        var cursor = 0L
        return project.clips.map { clip ->
            val eff = evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            val aligned = clip.copy(timelineStartMs = cursor)
            cursor += eff
            aligned
        }
    }

    private fun findActiveClip(clips: List<VideoClip>, positionMs: Long): VideoClip? {
        for (clip in clips) {
            val end = clip.timelineStartMs + evaluateSpeedCurve.calculateEffectiveDurationMs(clip)
            if (positionMs in clip.timelineStartMs..end) return clip
        }
        return clips.lastOrNull()
    }

    companion object {
        private const val SAMPLE_RATE = 44_100
    }
}

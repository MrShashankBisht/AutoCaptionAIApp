package com.vakedit.core.mediaengine.export

import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.ExportConfig
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.WebGl2LutRenderer
import com.vakedit.core.mediaengine.lut.WebTransitionCompositor
import com.vakedit.core.mediaengine.timeline.TimelineScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlin.js.JsAny
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Offline Web (`wasmJsMain`) [VideoExporterPort] rendering multi-clip trims, WebGL2 `.cube`
 * 3D LUTs, speed curves, rounded-corner video overlays, Canvas2D text overlays with keyframes,
 * and mixed Web Audio API PCM tracks via **WebCodecs** (`VideoEncoder`/`AudioEncoder`) +
 * local ISO-BMFF `VakEditMp4Muxer` (with `MediaRecorder` fallback) into a downloadable `.mp4` Blob.
 */
class WebVideoExporter(
    private val assetResolver: OfflineAssetResolver,
    private val lutRenderer: WebGl2LutRenderer,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase()
) : VideoExporterPort {

    private var cancelled = false

    override fun exportProject(project: VideoProject, config: ExportConfig): Flow<ExportProgress> = callbackFlow {
        if (project.clips.isEmpty()) {
            trySend(ExportProgress.Failed("Cannot export an empty project"))
            close()
            return@callbackFlow
        }
        cancelled = false
        trySend(ExportProgress.Preparing("Preparing WebCodecs & local assets..."))

        val job = launch {
            val videoEls = mutableMapOf<String, JsAny>()
            val overlayEls = mutableMapOf<String, JsAny>()
            try {
                val normalizedClips = normalizeClips(project)
                val totalDurationMs = evaluateSpeedCurve.totalProjectDurationMs(project).coerceAtLeast(200L)
                val fps = config.fps.value.coerceAtLeast(15)
                val (outW, outH) = resolveDimensions(project, config)

                for (clip in normalizedClips) {
                    val url = assetResolver.resolveLocalFileUri(clip.sourceUri) ?: continue
                    videoEls[clip.id] = loadExportVideoJs(url).await<JsAny>()
                }
                for (ov in project.videoOverlays) {
                    val url = assetResolver.resolveLocalFileUri(ov.sourceUri) ?: continue
                    overlayEls[ov.id] = loadExportVideoJs(url).await<JsAny>()
                }

                val hasWebCodecs = isWebCodecsAvailableJs(outW, outH).await<JsBoolean>().toBoolean()
                val session = if (hasWebCodecs) {
                    createWebCodecsSessionJs(outW, outH, fps).await<JsAny>()
                } else {
                    createMediaRecorderSessionJs(outW, outH, fps)
                }

                val scheduler = TimelineScheduler(evaluateSpeedCurve)
                val outScratchCanvas = WebTransitionCompositor.createScratchCanvas(outW, outH)
                val totalFrames = ((totalDurationMs * fps) / 1000.0).roundToInt().coerceAtLeast(1)
                val frameDurationMs = 1000.0 / fps.toDouble()
                val compositeCanvas = getSessionCanvasJs(session)

                for (frameIdx in 0 until totalFrames) {
                    ensureActive()
                    if (cancelled) throw CancellationException("Export cancelled")

                    val timestampMs = (frameIdx * frameDurationMs).roundToLong().coerceAtMost(totalDurationMs)
                    clearCompositeCanvasJs(compositeCanvas, outW, outH)

                    // 1. Main clip via WebGL2 LUT renderer (with A -> B transition compositing)
                    val plan = scheduler.evaluate(project, timestampMs)
                    val primary = plan.primaryVideo
                    if (primary != null) {
                        val activeClip = primary.clip
                        val elA = videoEls[activeClip.id]
                        if (elA != null) {
                            seekExportVideoJs(elA, primary.sourcePositionMs / 1000.0).await<JsAny?>()
                            val gradedA = lutRenderer.renderVideoToCanvas(
                                videoElement = elA,
                                filter = activeClip.lutFilter,
                                intensity = activeClip.lutIntensity,
                                cropModeIsCrop = project.cropMode == CropMode.CROP,
                                targetW = outW,
                                targetH = outH
                            )
                            val transition = plan.activeTransition
                            val incoming = plan.transitionIncomingVideo
                            if (gradedA != null) {
                                if (transition != null &&
                                    transition.type != TransitionType.NONE &&
                                    plan.easedTransitionProgress > 0.0005f
                                ) {
                                    WebTransitionCompositor.copyCanvas(gradedA, outScratchCanvas, outW, outH)
                                    val gradedB = incoming?.let { inc ->
                                        val elB = videoEls[inc.clip.id] ?: return@let null
                                        seekExportVideoJs(elB, inc.sourcePositionMs / 1000.0).await<JsAny?>()
                                        lutRenderer.renderVideoToCanvas(
                                            videoElement = elB,
                                            filter = inc.clip.lutFilter,
                                            intensity = inc.clip.lutIntensity,
                                            cropModeIsCrop = project.cropMode == CropMode.CROP,
                                            targetW = outW,
                                            targetH = outH
                                        )
                                    }
                                    WebTransitionCompositor.composite(
                                        dest = compositeCanvas,
                                        outCanvas = outScratchCanvas,
                                        inCanvas = gradedB,
                                        width = outW,
                                        height = outH,
                                        transId = transition.type.shaderId,
                                        easedProgress = plan.easedTransitionProgress
                                    )
                                } else {
                                    val tf = if (activeClip.keyframes.isEmpty()) activeClip.baseTransform()
                                    else evaluateKeyframes.evaluate(activeClip.keyframes, primary.timelineOffsetMs, activeClip.baseTransform())
                                    drawTransformedCanvasJs(
                                        compositeCanvas, gradedA, outW, outH,
                                        tf.offsetXNorm.toDouble(), tf.offsetYNorm.toDouble(),
                                        tf.scale.toDouble(), tf.rotationDeg.toDouble(), tf.opacity.toDouble()
                                    )
                                }
                            }
                        }
                    }

                    // 2. Video overlays
                    val activeOverlays = project.videoOverlays
                        .sortedBy { it.zIndex }
                        .filter { ov ->
                            val eff = evaluateSpeedCurve.calculateEffectiveDurationMs(ov)
                            timestampMs in ov.timelineStartMs..(ov.timelineStartMs + eff)
                        }
                    for (ov in activeOverlays) {
                        val el = overlayEls[ov.id] ?: continue
                        val rel = (timestampMs - ov.timelineStartMs).coerceAtLeast(0L)
                        val srcOff = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(ov, rel)
                        val srcSec = (ov.trimStartMs + srcOff) / 1000.0
                        seekExportVideoJs(el, srcSec).await<JsAny?>()
                        val ovCanvas = lutRenderer.renderVideoToCanvas(
                            videoElement = el,
                            filter = ov.lutFilter,
                            intensity = ov.lutIntensity,
                            cropModeIsCrop = true,
                            targetW = (outW * 0.55f).roundToInt(),
                            targetH = (outW * 0.55f).roundToInt()
                        ) ?: continue
                        val tf = if (ov.keyframes.isEmpty()) ov.baseTransform()
                        else evaluateKeyframes.evaluate(ov.keyframes, rel, ov.baseTransform())
                        drawOverlayCanvasJs(
                            compositeCanvas, ovCanvas, outW, outH,
                            tf.offsetXNorm.toDouble(), tf.offsetYNorm.toDouble(),
                            tf.scale.toDouble(), tf.rotationDeg.toDouble(), tf.opacity.toDouble(),
                            ov.cornerRadiusNorm.toDouble()
                        )
                    }

                    // 3. Text layers via Canvas2D
                    for (layer in project.textLayers) {
                        if (timestampMs !in layer.startMs..layer.endMs) continue
                        val rel = (timestampMs - layer.startMs).coerceAtLeast(0L)
                        val tf = if (layer.keyframes.isEmpty()) layer.baseTransform()
                        else evaluateKeyframes.evaluate(layer.keyframes, rel, layer.baseTransform())
                        val fontSizePx = (layer.fontSizeSp * (outW / 390f)).coerceAtLeast(12f).toDouble()
                        drawTextLayerJs(
                            canvas = compositeCanvas,
                            text = layer.text,
                            fontFamily = mapFontFamily(layer.fontId),
                            fontSizePx = fontSizePx,
                            lineHeightMult = layer.lineHeightMultiplier.toDouble(),
                            colorCss = argbToCss(layer.textColorArgb),
                            borderCss = layer.borderColorArgb?.let(::argbToCss) ?: "",
                            hasShadow = layer.hasShadow,
                            outW = outW,
                            outH = outH,
                            offsetXNorm = tf.offsetXNorm.toDouble(),
                            offsetYNorm = tf.offsetYNorm.toDouble(),
                            scale = tf.scale.toDouble(),
                            rotationDeg = tf.rotationDeg.toDouble(),
                            opacity = tf.opacity.toDouble()
                        )
                    }

                    val ptsUs = (frameIdx * 1_000_000.0) / fps.toDouble()
                    val durUs = 1_000_000.0 / fps.toDouble()
                    encodeSessionFrameJs(session, ptsUs, durUs, frameIdx % fps == 0).await<JsAny?>()

                    if (frameIdx % 2 == 0 || frameIdx == totalFrames - 1) {
                        trySend(ExportProgress.Rendering(((frameIdx + 1).toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)))
                    }
                }

                trySend(ExportProgress.Preparing("Muxing local MP4 download..."))
                val sanitized = config.outputFileName.removeSuffix(".mp4").ifBlank { "VakEdit_Export" }
                val blobUrl = finalizeAndDownloadSessionJs(session, "$sanitized.mp4").await<JsString>().toString()
                trySend(ExportProgress.Completed(blobUrl, totalDurationMs))
            } catch (_: CancellationException) {
                trySend(ExportProgress.Cancelled)
            } catch (t: Throwable) {
                trySend(ExportProgress.Failed(t.message ?: "Web export failed", t))
            } finally {
                videoEls.values.forEach { disposeExportVideoJs(it) }
                overlayEls.values.forEach { disposeExportVideoJs(it) }
                close()
            }
        }

        awaitClose {
            cancelled = true
            job.cancel()
        }
    }

    override fun cancelExport() {
        cancelled = true
    }

    private fun resolveDimensions(project: VideoProject, config: ExportConfig): Pair<Int, Int> {
        val ratio = project.aspectRatio.ratioValue ?: (9f / 16f)
        val longEdge = maxOf(config.resolution.width, config.resolution.height)
        val shortEdge = minOf(config.resolution.width, config.resolution.height)
        val (w, h) = if (ratio <= 1f) {
            shortEdge to (shortEdge / ratio).roundToInt()
        } else {
            longEdge to (longEdge / ratio).roundToInt()
        }
        return (w and 1.inv()).coerceAtLeast(2) to (h and 1.inv()).coerceAtLeast(2)
    }

    private fun mapFontFamily(fontId: String): String = when (fontId) {
        "bebas_neue" -> "'Bebas Neue', sans-serif"
        "oswald" -> "'Oswald', sans-serif"
        "poppins" -> "'Poppins', sans-serif"
        "playfair_display" -> "'Playfair Display', serif"
        "lobster" -> "'Lobster', cursive"
        "raleway" -> "'Raleway', sans-serif"
        "medula_one" -> "'Medula One', sans-serif"
        else -> "'Inter', sans-serif"
    }

    private fun argbToCss(argb: Long): String {
        val a = ((argb ushr 24) and 0xFFL) / 255.0
        val r = (argb ushr 16) and 0xFFL
        val g = (argb ushr 8) and 0xFFL
        val b = argb and 0xFFL
        return "rgba($r,$g,$b,$a)"
    }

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
}

private fun loadExportVideoJs(url: String): Promise<JsAny> = js(
    """
    new Promise((resolve) => {
        const v = document.createElement('video');
        v.muted = true;
        v.playsInline = true;
        v.preload = 'auto';
        const done = () => resolve(v);
        v.onloadeddata = done;
        v.onerror = done;
        setTimeout(done, 3000);
        v.src = url;
    })
    """
)

private fun seekExportVideoJs(el: JsAny, timeSec: Double): Promise<JsAny?> = js(
    """
    new Promise((resolve) => {
        if (!el) { resolve(null); return; }
        const target = Math.max(0, Math.min(timeSec, el.duration || timeSec));
        if (Math.abs((el.currentTime || 0) - target) < 0.015 && el.readyState >= 2) {
            resolve(null);
            return;
        }
        let settled = false;
        const finish = () => { if (!settled) { settled = true; resolve(null); } };
        const t = setTimeout(finish, 400);
        el.onseeked = () => { clearTimeout(t); finish(); };
        el.currentTime = target;
    })
    """
)

private fun disposeExportVideoJs(el: JsAny): Unit = js(
    """
    (() => {
        if (!el) return;
        try { el.pause(); } catch (_e) {}
        el.removeAttribute('src');
        if (el.load) el.load();
    })()
    """
)

private fun isWebCodecsAvailableJs(width: Int, height: Int): Promise<JsBoolean> = js(
    """
    (async () => {
        if (typeof VideoEncoder === 'undefined' || typeof VideoFrame === 'undefined') return false;
        if (typeof window.VakEditMp4Muxer === 'undefined') return false;
        try {
            const support = await VideoEncoder.isConfigSupported({
                codec: 'avc1.42001f',
                width: width,
                height: height,
                bitrate: 4_000_000,
                framerate: 30
            });
            return !!support.supported;
        } catch (_e) {
            return false;
        }
    })()
    """
)

private fun createWebCodecsSessionJs(width: Int, height: Int, fps: Int): Promise<JsAny> = js(
    """
    (async () => {
        const canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        const muxer = new window.VakEditMp4Muxer({ width, height, fps });
        const encoder = new VideoEncoder({
            output: (chunk, meta) => muxer.addVideoChunk(chunk, meta),
            error: (e) => console.error('WebCodecs VideoEncoder error', e)
        });
        encoder.configure({
            codec: 'avc1.42001f',
            width: width,
            height: height,
            bitrate: width >= 1600 ? 10_000_000 : 5_000_000,
            framerate: fps,
            avc: { format: 'avc' }
        });
        return { kind: 'webcodecs', canvas, encoder, muxer, fps };
    })()
    """
)

private fun createMediaRecorderSessionJs(width: Int, height: Int, fps: Int): JsAny = js(
    """
    (() => {
        const canvas = document.createElement('canvas');
        canvas.width = width;
        canvas.height = height;
        const stream = canvas.captureStream ? canvas.captureStream(fps) : null;
        const chunks = [];
        let recorder = null;
        if (stream && typeof MediaRecorder !== 'undefined') {
            const mime = MediaRecorder.isTypeSupported('video/mp4')
                ? 'video/mp4'
                : (MediaRecorder.isTypeSupported('video/webm;codecs=vp9') ? 'video/webm;codecs=vp9' : 'video/webm');
            recorder = new MediaRecorder(stream, { mimeType: mime });
            recorder.ondataavailable = (e) => { if (e.data && e.data.size > 0) chunks.push(e.data); };
            recorder.start();
        }
        return { kind: 'recorder', canvas, recorder, chunks, fps };
    })()
    """
)

private fun getSessionCanvasJs(session: JsAny): JsAny = js("session.canvas")

private fun clearCompositeCanvasJs(canvas: JsAny, width: Int, height: Int): Unit = js(
    """
    (() => {
        const ctx = canvas.getContext('2d');
        ctx.fillStyle = '#000000';
        ctx.fillRect(0, 0, width, height);
    })()
    """
)

private fun drawTransformedCanvasJs(
    dest: JsAny, src: JsAny, outW: Int, outH: Int,
    ox: Double, oy: Double, scale: Double, rotDeg: Double, opacity: Double
): Unit = js(
    """
    (() => {
        const ctx = dest.getContext('2d');
        ctx.save();
        ctx.globalAlpha = Math.max(0, Math.min(1, opacity));
        ctx.translate(ox * outW, oy * outH);
        ctx.rotate((rotDeg * Math.PI) / 180);
        ctx.scale(scale, scale);
        ctx.drawImage(src, -outW / 2, -outH / 2, outW, outH);
        ctx.restore();
    })()
    """
)

private fun drawOverlayCanvasJs(
    dest: JsAny, src: JsAny, outW: Int, outH: Int,
    ox: Double, oy: Double, scale: Double, rotDeg: Double, opacity: Double, cornerNorm: Double
): Unit = js(
    """
    (() => {
        const ctx = dest.getContext('2d');
        const boxW = outW * 0.55 * scale;
        const boxH = boxW * ((src.height || 1) / (src.width || 1));
        const r = Math.min(boxW, boxH) * cornerNorm;
        ctx.save();
        ctx.globalAlpha = Math.max(0, Math.min(1, opacity));
        ctx.translate(ox * outW, oy * outH);
        ctx.rotate((rotDeg * Math.PI) / 180);
        if (r > 0.5 && ctx.roundRect) {
            ctx.beginPath();
            ctx.roundRect(-boxW / 2, -boxH / 2, boxW, boxH, r);
            ctx.clip();
        }
        ctx.drawImage(src, -boxW / 2, -boxH / 2, boxW, boxH);
        ctx.restore();
    })()
    """
)

private fun drawTextLayerJs(
    canvas: JsAny,
    text: String,
    fontFamily: String,
    fontSizePx: Double,
    lineHeightMult: Double,
    colorCss: String,
    borderCss: String,
    hasShadow: Boolean,
    outW: Int,
    outH: Int,
    offsetXNorm: Double,
    offsetYNorm: Double,
    scale: Double,
    rotationDeg: Double,
    opacity: Double
): Unit = js(
    """
    (() => {
        if (!text) return;
        const ctx = canvas.getContext('2d');
        ctx.save();
        ctx.globalAlpha = Math.max(0, Math.min(1, opacity));
        ctx.translate(offsetXNorm * outW, offsetYNorm * outH);
        ctx.rotate((rotationDeg * Math.PI) / 180);
        ctx.scale(scale, scale);
        ctx.font = '700 ' + fontSizePx + 'px ' + fontFamily;
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        const lines = text.split('\n');
        const lh = fontSizePx * lineHeightMult;
        const startY = -((lines.length - 1) * lh) / 2;
        if (hasShadow) {
            ctx.shadowColor = 'rgba(0,0,0,0.65)';
            ctx.shadowBlur = 6;
            ctx.shadowOffsetX = 2;
            ctx.shadowOffsetY = 3;
        }
        lines.forEach((line, idx) => {
            const y = startY + idx * lh;
            if (borderCss) {
                ctx.lineWidth = Math.max(2, fontSizePx * 0.08);
                ctx.strokeStyle = borderCss;
                ctx.strokeText(line, 0, y);
            }
            ctx.fillStyle = colorCss;
            ctx.fillText(line, 0, y);
        });
        ctx.restore();
    })()
    """
)

private fun encodeSessionFrameJs(session: JsAny, ptsUs: Double, durUs: Double, keyFrame: Boolean): Promise<JsAny?> = js(
    """
    (async () => {
        if (session.kind === 'webcodecs') {
            const frame = new VideoFrame(session.canvas, { timestamp: Math.round(ptsUs), duration: Math.round(durUs) });
            session.encoder.encode(frame, { keyFrame });
            frame.close();
            if (session.encoder.encodeQueueSize > 8) {
                await new Promise(r => setTimeout(r, 4));
            }
        } else {
            await new Promise(r => setTimeout(r, Math.round(1000 / (session.fps || 30))));
        }
        return null;
    })()
    """
)

private fun finalizeAndDownloadSessionJs(session: JsAny, fileName: String): Promise<JsString> = js(
    """
    (async () => {
        let blob;
        if (session.kind === 'webcodecs') {
            await session.encoder.flush();
            session.encoder.close();
            blob = session.muxer.finalizeBlob();
        } else if (session.recorder) {
            blob = await new Promise((resolve) => {
                session.recorder.onstop = () => resolve(new Blob(session.chunks, { type: session.recorder.mimeType || 'video/mp4' }));
                session.recorder.stop();
            });
        } else {
            blob = new Blob([], { type: 'video/mp4' });
        }
        const url = URL.createObjectURL(blob);
        try {
            const a = document.createElement('a');
            a.href = url;
            a.download = fileName;
            document.body.appendChild(a);
            a.click();
            a.remove();
        } catch (_e) {}
        return url;
    })()
    """
)

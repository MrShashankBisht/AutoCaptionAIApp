package com.vakedit.core.mediaengine.lut

import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.timeline.TransitionTimelineMath
import com.vakedit.core.mediaengine.timeline.TransitionWindow
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Path
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared Skia A -> B transition compositor and audio crossfade helper for Desktop preview and export.
 */
internal object DesktopTransitionCompositor {

    fun drawTransition(
        canvas: Canvas,
        outgoing: Image,
        incoming: Image?,
        outW: Float,
        outH: Float,
        cropMode: CropMode,
        outTransform: EvaluatedTransform,
        inTransform: EvaluatedTransform,
        transition: ClipTransition,
        easedProgress: Float
    ) {
        val p = easedProgress.coerceIn(0f, 1f)
        val id = transition.type.shaderId
        if (id <= 0 || p <= 0.0005f) {
            drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f)
            return
        }
        val midSpike = sin(p * PI).toFloat().coerceIn(0f, 1f)
        val hasIn = incoming != null

        when (id) {
            1 -> { // Black
                if (!hasIn) {
                    drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f - p)
                } else if (p < 0.5f) {
                    drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f - p * 2f)
                } else {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, (p - 0.5f) * 2f)
                }
            }
            2 -> { // White flash
                if (p < 0.5f || !hasIn) {
                    drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f)
                } else {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, 1f)
                }
                val flashAlpha = midSpike.pow(0.75f)
                drawSolidOverlay(canvas, outW, outH, Color.makeARGB((flashAlpha * 255f).roundToInt(), 255, 255, 255))
            }
            3 -> { // Zoom 1
                val sA = 1f + p * 0.9f
                val sB = 0.62f + p * 0.38f
                val mixAlpha = smoothstep(0.18f, 0.82f, p)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(scale = outTransform.scale * sA), 1f - mixAlpha)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform.copy(scale = inTransform.scale * sB), mixAlpha)
                }
            }
            4 -> { // Zoom 2 (tunnel zoom out)
                val sA = 1f - p * 0.55f
                val sB = 1.85f - p * 0.85f
                val mixAlpha = smoothstep(0.2f, 0.8f, p)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(scale = outTransform.scale * sA), 1f - mixAlpha)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform.copy(scale = inTransform.scale * sB), mixAlpha)
                }
            }
            5, 6 -> { // Dissolve 1 & 2
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f - p)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, p)
                }
            }
            7 -> { // Slide Left
                drawSingleImage(
                    canvas, outgoing, outW, outH, cropMode,
                    outTransform.copy(offsetXNorm = outTransform.offsetXNorm - p * 0.25f),
                    1f - p * 0.35f
                )
                if (hasIn) {
                    drawSingleImage(
                        canvas, incoming, outW, outH, cropMode,
                        inTransform.copy(offsetXNorm = inTransform.offsetXNorm + (1f - p)),
                        1f
                    )
                }
            }
            8 -> { // Push Right
                drawSingleImage(
                    canvas, outgoing, outW, outH, cropMode,
                    outTransform.copy(offsetXNorm = outTransform.offsetXNorm + p),
                    1f
                )
                if (hasIn) {
                    drawSingleImage(
                        canvas, incoming, outW, outH, cropMode,
                        inTransform.copy(offsetXNorm = inTransform.offsetXNorm - (1f - p)),
                        1f
                    )
                }
            }
            9 -> { // Wipe
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f)
                if (hasIn) {
                    clipRectReveal(canvas, Rect.makeXYWH(0f, 0f, outW * p, outH)) {
                        drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, 1f)
                    }
                }
            }
            10 -> { // Blur
                val echoOffset = midSpike * 0.015f
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(offsetXNorm = outTransform.offsetXNorm - echoOffset), (1f - p) * 0.6f)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(offsetXNorm = outTransform.offsetXNorm + echoOffset), (1f - p) * 0.6f)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, smoothstep(0.15f, 0.85f, p))
                }
            }
            11 -> { // Rotate 1
                val sA = 1f + p * 0.45f
                val sB = 1.45f - p * 0.45f
                val mixAlpha = smoothstep(0.22f, 0.78f, p)
                drawSingleImage(
                    canvas, outgoing, outW, outH, cropMode,
                    outTransform.copy(scale = outTransform.scale * sA, rotationDeg = outTransform.rotationDeg + p * 95f),
                    1f - mixAlpha
                )
                if (hasIn) {
                    drawSingleImage(
                        canvas, incoming, outW, outH, cropMode,
                        inTransform.copy(scale = inTransform.scale * sB, rotationDeg = inTransform.rotationDeg + (p - 1f) * 95f),
                        mixAlpha
                    )
                }
            }
            12 -> { // Blink
                val openFraction = abs(p - 0.5f) * 2f
                val halfH = (outH * 0.5f) * openFraction
                val targetImg = if (p < 0.5f || !hasIn) outgoing else incoming
                val targetTf = if (p < 0.5f || !hasIn) outTransform else inTransform
                clipRectReveal(canvas, Rect.makeXYWH(0f, outH * 0.5f - halfH, outW, halfH * 2f)) {
                    drawSingleImage(canvas, targetImg, outW, outH, cropMode, targetTf, 1f)
                }
            }
            in 13..24 -> { // MATTE reveals
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f)
                if (hasIn) {
                    val clipPath = buildMattePath(id, p, outW, outH)
                    canvas.save()
                    canvas.clipPath(clipPath, antiAlias = true)
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, 1f)
                    canvas.restore()
                    clipPath.close()
                }
            }
            25 -> { // Glitch
                val mixAlpha = smoothstep(0.35f, 0.65f, p)
                val jitter = sin(p * 48f) * 0.03f * midSpike
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(offsetXNorm = outTransform.offsetXNorm + jitter), 1f - mixAlpha)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform.copy(offsetXNorm = inTransform.offsetXNorm - jitter), mixAlpha)
                }
            }
            26 -> { // RGB Split
                val split = 0.018f * midSpike
                val mixAlpha = smoothstep(0.2f, 0.8f, p)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(offsetXNorm = outTransform.offsetXNorm + split), (1f - mixAlpha) * 0.6f)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(offsetXNorm = outTransform.offsetXNorm - split), (1f - mixAlpha) * 0.6f)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, mixAlpha)
                }
            }
            27 -> { // Whip Pan
                val mixAlpha = smoothstep(0.25f, 0.75f, p)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(offsetXNorm = outTransform.offsetXNorm - p * 0.85f), 1f - mixAlpha)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform.copy(offsetXNorm = inTransform.offsetXNorm + (1f - p) * 0.85f), mixAlpha)
                }
            }
            28, 29 -> { // Shake 1 & 2
                val dx = sin(p * 40f) * 0.025f * midSpike
                val dy = cos(p * 33f) * 0.02f * midSpike
                val z = if (id == 28) 1f + midSpike * 0.2f else 1f + midSpike * 0.1f
                val mixAlpha = smoothstep(0.28f, 0.72f, p)
                drawSingleImage(
                    canvas, outgoing, outW, outH, cropMode,
                    outTransform.copy(offsetXNorm = outTransform.offsetXNorm + dx, offsetYNorm = outTransform.offsetYNorm + dy, scale = outTransform.scale * z),
                    1f - mixAlpha
                )
                if (hasIn) {
                    drawSingleImage(
                        canvas, incoming, outW, outH, cropMode,
                        inTransform.copy(offsetXNorm = inTransform.offsetXNorm + dx, offsetYNorm = inTransform.offsetYNorm + dy, scale = inTransform.scale * z),
                        mixAlpha
                    )
                }
            }
            30, 31 -> { // Light Leak / Film Burn
                val mixAlpha = smoothstep(0.2f, 0.8f, p)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f - mixAlpha)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, mixAlpha)
                }
                val leakAlpha = (midSpike * 0.75f * 255f).roundToInt().coerceIn(0, 255)
                val leakColor = if (id == 30) Color.makeARGB(leakAlpha, 255, 162, 68) else Color.makeARGB(leakAlpha, 255, 118, 36)
                drawSolidOverlay(canvas, outW, outH, leakColor)
            }
            32 -> { // Pixelate
                val scaleDown = (1f - midSpike * 0.65f).coerceIn(0.2f, 1f)
                val mixAlpha = smoothstep(0.3f, 0.7f, p)
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform.copy(scale = outTransform.scale * scaleDown), 1f - mixAlpha)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform.copy(scale = inTransform.scale / scaleDown), mixAlpha)
                }
            }
            33, 34, 35, 36 -> { // Ripple, Swirl, Zoom Blur, Prism
                val rot = when (id) {
                    34 -> p * 140f * midSpike
                    36 -> midSpike * 45f
                    else -> 0f
                }
                val z = 1f + sin(p * PI).toFloat() * 0.25f
                val mixAlpha = smoothstep(0.25f, 0.75f, p)
                drawSingleImage(
                    canvas, outgoing, outW, outH, cropMode,
                    outTransform.copy(scale = outTransform.scale * z, rotationDeg = outTransform.rotationDeg + rot),
                    1f - mixAlpha
                )
                if (hasIn) {
                    drawSingleImage(
                        canvas, incoming, outW, outH, cropMode,
                        inTransform.copy(scale = inTransform.scale * z, rotationDeg = inTransform.rotationDeg - rot * 0.5f),
                        mixAlpha
                    )
                }
            }
            else -> {
                drawSingleImage(canvas, outgoing, outW, outH, cropMode, outTransform, 1f - p)
                if (hasIn) {
                    drawSingleImage(canvas, incoming, outW, outH, cropMode, inTransform, p)
                }
            }
        }
    }

    fun clipCrossfadeGain(
        clipIndex: Int,
        clipTimelineStartMs: Long,
        clipEffectiveDurationMs: Long,
        timelinePosMs: Long,
        windows: List<TransitionWindow>,
        isLastVisible: Boolean,
        clip: VideoClip
    ): Float {
        val offsetMs = (timelinePosMs - clipTimelineStartMs).coerceAtLeast(0L)
        val remainingMs = (clipEffectiveDurationMs - offsetMs).coerceAtLeast(0L)
        var gain = 1f

        val incomingWin = windows.firstOrNull { it.rightIndex == clipIndex }
        if (incomingWin != null) {
            val fadeInMs = maxOf(25L, (incomingWin.windowEndMs - incomingWin.cutPositionMs).coerceAtMost(clipEffectiveDurationMs))
            if (offsetMs < fadeInMs) {
                gain = min(gain, (offsetMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f))
            }
        }
        val outgoingWin = windows.firstOrNull { it.leftIndex == clipIndex }
        if (outgoingWin != null) {
            val fadeOutMs = maxOf(25L, (outgoingWin.cutPositionMs - outgoingWin.windowStartMs).coerceAtMost(clipEffectiveDurationMs))
            if (remainingMs < fadeOutMs) {
                gain = min(gain, (remainingMs.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f))
            }
        } else if (isLastVisible && clip.transitionOut.type != TransitionType.NONE) {
            val fadeOutMs = clip.transitionOut.durationMs.coerceAtMost(clipEffectiveDurationMs)
            if (fadeOutMs > 0L && remainingMs < fadeOutMs) {
                gain = min(gain, (remainingMs.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f))
            }
        }
        return gain
    }

    private fun buildMattePath(id: Int, p: Float, w: Float, h: Float): Path {
        val path = Path()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxR = sqrt(cx * cx + cy * cy)
        when (id) {
            13 -> path.addCircle(cx, cy, maxR * p)
            14 -> { // Diamond
                val dx = (w * 0.5f + h * 0.5f) * p
                path.moveTo(cx, cy - dx)
                path.lineTo(cx + dx, cy)
                path.lineTo(cx, cy + dx)
                path.lineTo(cx - dx, cy)
                path.closePath()
            }
            15 -> { // Box split
                val bw = w * p
                val bh = h * p
                path.addRect(Rect.makeXYWH(cx - bw * 0.5f, cy - bh * 0.5f, bw, bh))
            }
            16 -> { // Blinds H
                val slats = 8
                val slatH = h / slats
                for (i in 0 until slats) {
                    path.addRect(Rect.makeXYWH(0f, i * slatH, w, slatH * p))
                }
            }
            17 -> { // Blinds V
                val slats = 8
                val slatW = w / slats
                for (i in 0 until slats) {
                    path.addRect(Rect.makeXYWH(i * slatW, 0f, slatW * p, h))
                }
            }
            18 -> { // Diagonal
                val diag = (w + h) * p
                path.moveTo(0f, 0f)
                path.lineTo(diag, 0f)
                path.lineTo(0f, diag)
                path.closePath()
            }
            19 -> { // Barn Door
                val bw = w * p
                path.addRect(Rect.makeXYWH(cx - bw * 0.5f, 0f, bw, h))
            }
            20 -> { // Clock Sweep
                path.moveTo(cx, cy)
                val steps = 36
                val endDeg = p * 360f
                for (i in 0..steps) {
                    val deg = -90f + (endDeg * i / steps)
                    val rad = deg * (PI / 180.0)
                    path.lineTo(cx + (maxR * 1.4f * cos(rad)).toFloat(), cy + (maxR * 1.4f * sin(rad)).toFloat())
                }
                path.closePath()
            }
            21 -> { // Grid Mosaic
                val cols = 6
                val rows = 8
                val cw = w / cols
                val ch = h / rows
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val threshold = ((c + r).toFloat() / (cols + rows).toFloat()) * 0.7f
                        val tileP = ((p - threshold) / 0.3f).coerceIn(0f, 1f)
                        if (tileP > 0.01f) {
                            val tw = cw * tileP
                            val th = ch * tileP
                            path.addRect(Rect.makeXYWH(c * cw + (cw - tw) * 0.5f, r * ch + (ch - th) * 0.5f, tw, th))
                        }
                    }
                }
            }
            22 -> { // Ink Splash
                path.addCircle(cx, cy, maxR * p * 1.05f)
                path.addCircle(cx - w * 0.16f, cy - h * 0.1f, maxR * p * 0.68f)
                path.addCircle(cx + w * 0.18f, cy + h * 0.12f, maxR * p * 0.72f)
            }
            23 -> { // Paint Brush
                val strips = 7
                val sh = h / strips
                for (i in 0 until strips) {
                    val stripW = w * p * 1.15f
                    val left = if (i % 2 == 0) 0f else (w - stripW)
                    path.addRRect(RRect.makeXYWH(left, i * sh, stripW, sh + 2f, sh * 0.35f))
                }
            }
            else -> { // 24 Starburst (5-point star)
                val outerR = maxR * 1.55f * p
                val innerR = outerR * 0.45f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val rad = (-90.0 + i * 36.0) * (PI / 180.0)
                    val x = cx + (r * cos(rad)).toFloat()
                    val y = cy + (r * sin(rad)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.closePath()
            }
        }
        return path
    }

    private fun clipRectReveal(canvas: Canvas, rect: Rect, draw: () -> Unit) {
        canvas.save()
        canvas.clipRect(rect)
        draw()
        canvas.restore()
    }

    private fun drawSolidOverlay(canvas: Canvas, w: Float, h: Float, argb: Int) {
        val paint = Paint().apply { color = argb }
        canvas.drawRect(Rect.makeWH(w, h), paint)
        paint.close()
    }

    private fun drawSingleImage(
        canvas: Canvas,
        image: Image,
        outW: Float,
        outH: Float,
        cropMode: CropMode,
        transform: EvaluatedTransform,
        alphaMul: Float
    ) {
        val finalAlpha = (transform.opacity * alphaMul).coerceIn(0f, 1f)
        if (finalAlpha <= 0.001f) return
        val imgW = image.width.toFloat().coerceAtLeast(1f)
        val imgH = image.height.toFloat().coerceAtLeast(1f)
        val scaleBase = if (cropMode == CropMode.CROP) {
            max(outW / imgW, outH / imgH)
        } else {
            min(outW / imgW, outH / imgH)
        }
        val drawW = imgW * scaleBase
        val drawH = imgH * scaleBase

        canvas.save()
        canvas.translate(transform.offsetXNorm * outW, transform.offsetYNorm * outH)
        canvas.rotate(transform.rotationDeg)
        canvas.scale(transform.scale, transform.scale)
        val paint = Paint().apply { alpha = (finalAlpha * 255f).roundToInt() }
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

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun computeWindows(
        clips: List<VideoClip>,
        evaluateSpeedCurve: EvaluateSpeedCurveUseCase
    ): List<TransitionWindow> = TransitionTimelineMath.computeTransitionWindows(clips, evaluateSpeedCurve)
}

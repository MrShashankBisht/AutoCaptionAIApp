package com.vakedit.core.mediaengine.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import java.io.File
import kotlin.math.roundToInt

/**
 * Renders a [VideoOverlay] track frame-by-frame into a Media3 [BitmapOverlay] with
 * per-overlay trim bounds, speed curve mapping, rounded corners, LUT color grading,
 * and [EvaluateKeyframesUseCase] animated position, scale, rotation, and opacity.
 */
@OptIn(UnstableApi::class)
internal class AndroidVideoOverlayRenderer(
    private val context: Context,
    private val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase(),
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val evaluateMask: EvaluateMaskUseCase = EvaluateMaskUseCase()
) {
    private val transparentOneByOne: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
        }
    }

    fun createOverlay(
        overlay: VideoOverlay,
        resolvedUri: String,
        canvasWidthPx: Int
    ): BitmapOverlay {
        val effectiveDurationMs = evaluateSpeedCurve.calculateEffectiveDurationMs(overlay)
        val startUs = overlay.timelineStartMs * 1_000L
        val endUs = (overlay.timelineStartMs + effectiveDurationMs) * 1_000L
        val baseTransform = overlay.baseTransform()
        val maxFrameDim = (canvasWidthPx * 0.65f).roundToInt().coerceIn(320, 720)

        val retriever = openRetriever(resolvedUri)
        var lastBucketMs = Long.MIN_VALUE
        var lastMaskBucketMs = Long.MIN_VALUE
        var cachedFrame: Bitmap? = null

        val hiddenSettings = OverlaySettings.Builder()
            .setAlphaScale(0f)
            .build()

        return object : BitmapOverlay() {
            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                if (presentationTimeUs !in startUs..endUs || retriever == null) {
                    return transparentOneByOne
                }
                val timeOffsetMs = ((presentationTimeUs - startUs) / 1_000L)
                    .coerceIn(0L, effectiveDurationMs)
                val sourceOffsetMs = evaluateSpeedCurve.mapEffectiveOffsetToSourceOffsetMs(overlay, timeOffsetMs)
                val sourceMs = (overlay.trimStartMs + sourceOffsetMs)
                    .coerceIn(overlay.trimStartMs, overlay.trimEndMs)
                val bucketMs = (sourceMs / FRAME_STEP_MS) * FRAME_STEP_MS
                val maskBucketMs = if (overlay.mask.keyframes.isNotEmpty()) {
                    (timeOffsetMs / FRAME_STEP_MS) * FRAME_STEP_MS
                } else {
                    0L
                }

                if (bucketMs != lastBucketMs || maskBucketMs != lastMaskBucketMs || cachedFrame == null) {
                    lastBucketMs = bucketMs
                    lastMaskBucketMs = maskBucketMs
                    val raw = extractScaledFrame(retriever, bucketMs * 1_000L, maxFrameDim)
                    if (raw != null) {
                        val processed = styleOverlayBitmap(raw, overlay, timeOffsetMs)
                        if (processed !== raw && !raw.isRecycled) {
                            raw.recycle()
                        }
                        cachedFrame?.let { prev ->
                            if (prev !== processed && !prev.isRecycled) prev.recycle()
                        }
                        cachedFrame = processed
                    }
                }
                return cachedFrame ?: transparentOneByOne
            }

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                if (presentationTimeUs !in startUs..endUs) return hiddenSettings
                val timeOffsetMs = ((presentationTimeUs - startUs) / 1_000L).coerceAtLeast(0L)
                val evaluated = evaluateKeyframes.evaluate(overlay.keyframes, timeOffsetMs, baseTransform)
                val bmpWidth = (cachedFrame?.width ?: maxFrameDim).coerceAtLeast(1)
                val scaleFactor = ((evaluated.scale * canvasWidthPx.toFloat()) / bmpWidth.toFloat())
                    .coerceIn(0.05f, 6.0f)
                val ndcX = (evaluated.offsetXNorm * 2f - 1f).coerceIn(-1f, 1f)
                val ndcY = (1f - evaluated.offsetYNorm * 2f).coerceIn(-1f, 1f)

                return OverlaySettings.Builder()
                    .setOverlayFrameAnchor(0f, 0f)
                    .setBackgroundFrameAnchor(ndcX, ndcY)
                    .setScale(scaleFactor, scaleFactor)
                    .setRotationDegrees(-evaluated.rotationDeg)
                    .setAlphaScale(evaluated.opacity)
                    .build()
            }

            override fun release() {
                super.release()
                cachedFrame?.let { if (!it.isRecycled) it.recycle() }
                cachedFrame = null
                runCatching { retriever?.release() }
            }
        }
    }

    private fun openRetriever(uriString: String): MediaMetadataRetriever? = runCatching {
        MediaMetadataRetriever().apply {
            when {
                uriString.startsWith("content://") -> setDataSource(context, Uri.parse(uriString))
                uriString.startsWith("file://") -> {
                    val path = Uri.parse(uriString).path
                    if (path != null && File(path).exists()) setDataSource(path)
                    else setDataSource(context, Uri.parse(uriString))
                }
                else -> setDataSource(uriString)
            }
        }
    }.getOrNull()

    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        maxDimension: Int
    ): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST,
                maxDimension,
                maxDimension
            )
        } else {
            val full = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: return@runCatching null
            val scale = maxDimension.toFloat() / maxOf(full.width, full.height).coerceAtLeast(1)
            if (scale >= 1f) full
            else {
                val w = (full.width * scale).roundToInt().coerceAtLeast(2)
                val h = (full.height * scale).roundToInt().coerceAtLeast(2)
                val scaled = Bitmap.createScaledBitmap(full, w, h, true)
                if (scaled !== full) full.recycle()
                scaled
            }
        }
    }.getOrNull()

    private fun styleOverlayBitmap(source: Bitmap, overlay: VideoOverlay, timeOffsetMs: Long): Bitmap {
        val evaluatedMask = evaluateMask.evaluate(overlay.mask, timeOffsetMs)
        val needsMask = evaluatedMask.shape != MaskShape.NONE
        val needsCorner = overlay.cornerRadiusNorm > 0.005f
        val needsFilter = overlay.lutFilter != LutFilter.NONE && overlay.lutIntensity > 0.01f
        if (!needsCorner && !needsFilter && !needsMask) return source

        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (needsCorner) {
            val minSide = minOf(source.width, source.height).toFloat()
            val radius = (overlay.cornerRadiusNorm * minSide).coerceAtLeast(0f)
            val rect = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
            val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
            canvas.drawPath(path, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }

        if (needsFilter) {
            paint.colorFilter = ColorMatrixColorFilter(buildFilterColorMatrix(overlay.lutFilter, overlay.lutIntensity))
        }

        canvas.drawBitmap(source, 0f, 0f, paint)
        if (needsMask) {
            applyMaskToBitmap(out, evaluatedMask)
        }
        return out
    }

    private fun applyMaskToBitmap(bitmap: Bitmap, mask: com.vakedit.core.domain.model.LayerMask) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val aspect = w.toFloat() / h.toFloat()
        val invW = 1f / w.toFloat()
        val invH = 1f / h.toFloat()
        for (y in 0 until h) {
            val v = (y + 0.5f) * invH
            val rowOffset = y * w
            for (x in 0 until w) {
                val u = (x + 0.5f) * invW
                val maskAlpha = evaluateMask.evaluateMaskAlpha(mask, u, v, aspect)
                if (maskAlpha >= 0.999f) continue
                val idx = rowOffset + x
                if (maskAlpha <= 0.001f) {
                    pixels[idx] = 0
                } else {
                    val c = pixels[idx]
                    val a = ((c ushr 24) and 0xFF)
                    val newA = (a * maskAlpha).roundToInt().coerceIn(0, 255)
                    pixels[idx] = (newA shl 24) or (c and 0x00FFFFFF)
                }
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun buildFilterColorMatrix(filter: LutFilter, intensity: Float): ColorMatrix {
        val target = ColorMatrix()
        when (filter) {
            LutFilter.NONE -> Unit
            LutFilter.MOODY_BW -> target.setSaturation(0f)
            LutFilter.CINEMATIC -> target.setScale(0.95f, 1.02f, 1.08f, 1f)
            LutFilter.FILM -> {
                target.setSaturation(0.85f)
                target.postConcat(ColorMatrix().apply { setScale(1.06f, 1.01f, 0.92f, 1f) })
            }
            LutFilter.SL_KODAK -> target.setScale(1.10f, 1.02f, 0.88f, 1f)
            LutFilter.SL_BLUE -> target.setScale(0.88f, 0.98f, 1.14f, 1f)
        }
        val base = ColorMatrix()
        val a = target.array
        val b = base.array
        val t = intensity.coerceIn(0f, 1f)
        for (i in a.indices) {
            b[i] = b[i] + (a[i] - b[i]) * t
        }
        return ColorMatrix(b)
    }

    private companion object {
        const val FRAME_STEP_MS = 33L
    }
}

package com.vakedit.core.mediaengine.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlaySettings
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Rasterizes [TextLayer] models into transparent [Bitmap]s and wraps them into
 * Media3 [BitmapOverlay] instances gated to each layer's `[startMs, endMs]` window
 * with per-frame [EvaluateKeyframesUseCase] animation support.
 */
@OptIn(UnstableApi::class)
internal class AndroidTextOverlayRenderer(
    private val context: Context,
    private val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase()
) {
    private val transparentOneByOne: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
        }
    }

    fun createOverlay(layer: TextLayer, canvasWidthPx: Int): BitmapOverlay {
        val isAnimatedCaption = layer.captionAnimation != CaptionAnimationStyle.NONE && layer.words.isNotEmpty()
        val staticBitmap = if (!isAnimatedCaption) rasterizeTextLayer(layer, canvasWidthPx, activeWordIdx = -1) else null
        val cachedWordBitmaps = mutableMapOf<Int, Bitmap>()
        val startUs = layer.startMs * 1_000L
        val endUs = layer.endMs * 1_000L
        val baseTransform = layer.baseTransform()

        val hiddenSettings = OverlaySettings.Builder()
            .setAlphaScale(0f)
            .build()

        return object : BitmapOverlay() {
            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                if (layer.isHidden || presentationTimeUs !in startUs..endUs) return transparentOneByOne
                if (!isAnimatedCaption) return staticBitmap ?: transparentOneByOne
                val timeMs = presentationTimeUs / 1_000L
                val activeIdx = layer.words.indexOfFirst { timeMs in it.startMs..it.endMs }
                return cachedWordBitmaps.getOrPut(activeIdx) {
                    rasterizeTextLayer(layer, canvasWidthPx, activeWordIdx = activeIdx)
                }
            }

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                if (layer.isHidden || presentationTimeUs !in startUs..endUs) return hiddenSettings
                val timeOffsetMs = ((presentationTimeUs - startUs) / 1_000L).coerceAtLeast(0L)
                val evaluated = evaluateKeyframes.evaluate(layer.keyframes, timeOffsetMs, baseTransform)
                val ndcX = (evaluated.offsetXNorm * 2f - 1f).coerceIn(-1f, 1f)
                val ndcY = (1f - evaluated.offsetYNorm * 2f).coerceIn(-1f, 1f)
                return OverlaySettings.Builder()
                    .setOverlayFrameAnchor(0f, 0f)
                    .setBackgroundFrameAnchor(ndcX, ndcY)
                    .setScale(evaluated.scale, evaluated.scale)
                    .setRotationDegrees(-evaluated.rotationDeg)
                    .setAlphaScale(evaluated.opacity)
                    .build()
            }

            override fun release() {
                super.release()
                staticBitmap?.let { if (!it.isRecycled) it.recycle() }
                cachedWordBitmaps.values.forEach { if (!it.isRecycled) it.recycle() }
                cachedWordBitmaps.clear()
            }
        }
    }

    internal fun rasterizeTextLayer(
        layer: TextLayer,
        canvasWidthPx: Int,
        activeWordIdx: Int = -1
    ): Bitmap {
        val densityScale = (canvasWidthPx / REFERENCE_VIEWPORT_WIDTH_DP).coerceAtLeast(1f)
        val textSizePx = layer.fontSizeSp * densityScale
        val maxTextWidth = (canvasWidthPx * 0.85f).roundToInt().coerceAtLeast(120)

        val typeface = resolveTypeface(layer.fontId)
        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = textSizePx
            letterSpacing = layer.letterSpacingEm
            color = layer.textColorArgb.toInt()
            if (layer.hasShadow) {
                setShadowLayer(4f * densityScale, 0f, 2f * densityScale, 0xAA000000.toInt())
            }
        }

        val layoutAlign = when (layer.alignment) {
            TextAlignment.START -> Layout.Alignment.ALIGN_NORMAL
            TextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val displayText: CharSequence = if (layer.captionAnimation != CaptionAnimationStyle.NONE && layer.words.isNotEmpty()) {
            val ssb = SpannableStringBuilder()
            val visibleWords = if (layer.captionAnimation == CaptionAnimationStyle.TYPEWRITER && activeWordIdx >= 0) {
                layer.words.take(activeWordIdx + 1)
            } else {
                layer.words
            }
            visibleWords.forEachIndexed { idx, word ->
                val start = ssb.length
                ssb.append(word.text)
                val end = ssb.length
                if (idx == activeWordIdx) {
                    ssb.setSpan(
                        ForegroundColorSpan(layer.highlightColorArgb.toInt()),
                        start,
                        end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    if (layer.captionAnimation == CaptionAnimationStyle.KARAOKE_POP ||
                        layer.captionAnimation == CaptionAnimationStyle.BOUNCE
                    ) {
                        ssb.setSpan(
                            RelativeSizeSpan(1.18f),
                            start,
                            end,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                }
                if (idx < visibleWords.lastIndex) ssb.append(' ')
            }
            if (ssb.isEmpty()) " " else ssb
        } else {
            layer.text
        }

        val textLayout = StaticLayout.Builder
            .obtain(displayText, 0, displayText.length, fillPaint, maxTextWidth)
            .setAlignment(layoutAlign)
            .setLineSpacing(0f, layer.lineHeightMultiplier)
            .setIncludePad(true)
            .build()

        var maxLineWidth = 0f
        for (line in 0 until textLayout.lineCount) {
            maxLineWidth = maxOf(maxLineWidth, textLayout.getLineWidth(line))
        }
        val padding = (16f * densityScale).roundToInt()
        val bmpWidth = (ceil(maxLineWidth).toInt() + padding * 2).coerceIn(2, maxTextWidth + padding * 2)
        val bmpHeight = (textLayout.height + padding * 2).coerceAtLeast(2)

        val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (layer.backgroundColorArgb != null) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layer.backgroundColorArgb!!.toInt()
            }
            val radius = 10f * densityScale
            canvas.drawRoundRect(0f, 0f, bmpWidth.toFloat(), bmpHeight.toFloat(), radius, radius, bgPaint)
        }
        canvas.translate(padding.toFloat() - (maxTextWidth - (bmpWidth - padding * 2)) / 2f, padding.toFloat())

        if (layer.borderColorArgb != null) {
            val strokePaint = TextPaint(fillPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = (3f * densityScale).coerceAtLeast(2f)
                strokeJoin = Paint.Join.ROUND
                color = layer.borderColorArgb!!.toInt()
                clearShadowLayer()
            }
            val strokeLayout = StaticLayout.Builder
                .obtain(displayText, 0, displayText.length, strokePaint, maxTextWidth)
                .setAlignment(layoutAlign)
                .setLineSpacing(0f, layer.lineHeightMultiplier)
                .setIncludePad(true)
                .build()
            strokeLayout.draw(canvas)
        }

        textLayout.draw(canvas)
        return bitmap
    }

    private fun resolveTypeface(fontId: String): Typeface {
        val assetFile = when (fontId.lowercase()) {
            "bebas_neue" -> "bebas_neue_regular.ttf"
            "oswald" -> "oswald_medium.ttf"
            "poppins" -> "poppins_semibold.ttf"
            "playfair_display", "playfair" -> "playfair_display_bold.ttf"
            "lobster" -> "lobster_regular.ttf"
            "raleway" -> "raleway_regular.ttf"
            "medula_one" -> "medula_one_regular.ttf"
            else -> "inter_bold.ttf"
        }
        val candidates = listOf(
            "composeResources/vakedit.core.designsystem.generated.resources/font/$assetFile",
            "composeResources/font/$assetFile",
            "font/$assetFile"
        )
        for (path in candidates) {
            val loaded = runCatching { Typeface.createFromAsset(context.assets, path) }.getOrNull()
            if (loaded != null) return loaded
        }
        return when (fontId.lowercase()) {
            "playfair_display", "playfair" -> Typeface.SERIF
            "lobster" -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            else -> Typeface.DEFAULT_BOLD
        }
    }

    private companion object {
        const val REFERENCE_VIEWPORT_WIDTH_DP = 428f
    }
}

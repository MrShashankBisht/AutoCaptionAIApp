package com.vakedit.server.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.vakedit.server.domain.CaptionMode
import com.vakedit.server.domain.TextAlignment
import com.vakedit.server.domain.UserTextStyleEntity
import com.vakedit.server.whisper.WhisperSegmentDto
import org.springframework.stereotype.Component
import java.util.UUID
import kotlin.math.roundToLong

data class ResolvedCaptionStyle(
    val fontId: String,
    val fontSizeSp: Float,
    val letterSpacingEm: Float,
    val lineHeightMultiplier: Float,
    val alignment: TextAlignment,
    val textColorArgb: Long,
    val borderColorArgb: Long?,
    val hasShadow: Boolean,
    val opacity: Float,
    val scale: Float
)

data class EngineTextLayerPayload(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val fontId: String,
    val fontSizeSp: Float,
    val letterSpacingEm: Float,
    val lineHeightMultiplier: Float,
    val alignment: TextAlignment,
    val textColorArgb: Long,
    val borderColorArgb: Long?,
    val hasShadow: Boolean,
    val opacity: Float,
    val offsetXNorm: Float,
    val offsetYNorm: Float,
    val scale: Float,
    val rotationDeg: Float,
    val trackLane: Int,
    val keyframes: List<Any> = emptyList(),
    val isLocked: Boolean = false
)

data class EngineCaptionWordPayload(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class EngineTranscriptionSegmentPayload(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val words: List<EngineCaptionWordPayload> = emptyList(),
    val hasWordTimestamps: Boolean = words.isNotEmpty()
)

data class EngineTimelinePayload(
    val schemaVersion: Int = 1,
    val projectTitle: String? = null,
    val aspectRatio: String? = null,
    val cropMode: String? = null,
    val captions: List<Any> = emptyList(),
    val textLayers: List<EngineTextLayerPayload> = emptyList(),
    val videoOverlays: List<Any> = emptyList(),
    val audioClips: List<Any> = emptyList(),
    val clipDirectives: List<Any> = emptyList(),
    val segments: List<EngineTranscriptionSegmentPayload> = emptyList()
)

@Component
class CaptionTimelineMapper(
    private val objectMapper: ObjectMapper = ObjectMapper()
) {

    fun mapToEngineTimelineJson(
        jobId: UUID,
        segments: List<WhisperSegmentDto>,
        captionMode: CaptionMode,
        stylePreset: String?,
        customStyle: UserTextStyleEntity?,
        detectedLanguage: String? = null,
        headerText: String? = null
    ): String {
        val payload = mapToEngineTimelinePayload(
            jobId = jobId,
            segments = segments,
            captionMode = captionMode,
            stylePreset = stylePreset,
            customStyle = customStyle,
            detectedLanguage = detectedLanguage,
            headerText = headerText
        )
        return objectMapper.writeValueAsString(payload)
    }

    fun mapToEngineTimelinePayload(
        jobId: UUID,
        segments: List<WhisperSegmentDto>,
        captionMode: CaptionMode,
        stylePreset: String?,
        customStyle: UserTextStyleEntity?,
        detectedLanguage: String? = null,
        headerText: String? = null
    ): EngineTimelinePayload {
        val baseStyle = resolveStyle(stylePreset, customStyle)
        val sortedSegments = segments
            .filter { it.text.isNotBlank() }
            .sortedBy { it.startSec }

        if (sortedSegments.isEmpty()) {
            return EngineTimelinePayload(schemaVersion = 1, textLayers = emptyList())
        }

        val layers = mutableListOf<EngineTextLayerPayload>()
        val jobPrefix = jobId.toString().take(8)

        if (captionMode == CaptionMode.SENTENCE_ONLY || captionMode == CaptionMode.MULTI_LAYER) {
            sortedSegments.forEachIndexed { idx, seg ->
                val startMs = secToMs(seg.startSec)
                val endMs = maxOf(startMs + 200L, secToMs(seg.endSec))
                layers += EngineTextLayerPayload(
                    id = "whisper_s_${jobPrefix}_${idx + 1}",
                    text = seg.text.trim().ifBlank { " " },
                    startMs = startMs,
                    endMs = endMs,
                    fontId = baseStyle.fontId,
                    fontSizeSp = baseStyle.fontSizeSp,
                    letterSpacingEm = baseStyle.letterSpacingEm,
                    lineHeightMultiplier = baseStyle.lineHeightMultiplier,
                    alignment = baseStyle.alignment,
                    textColorArgb = baseStyle.textColorArgb,
                    borderColorArgb = baseStyle.borderColorArgb,
                    hasShadow = baseStyle.hasShadow,
                    opacity = baseStyle.opacity,
                    offsetXNorm = 0.5f,
                    offsetYNorm = 0.80f,
                    scale = baseStyle.scale,
                    rotationDeg = 0f,
                    trackLane = 0
                )
            }
        }

        if (captionMode == CaptionMode.WORD_ONLY || captionMode == CaptionMode.MULTI_LAYER) {
            val wordTrackLane = if (captionMode == CaptionMode.WORD_ONLY) 0 else 1
            val wordOffsetY = if (captionMode == CaptionMode.WORD_ONLY) 0.78f else 0.68f
            val wordColor = if (customStyle != null) baseStyle.textColorArgb else 0xFFFFDF36L
            var wordCounter = 0

            sortedSegments.forEach { seg ->
                val words = seg.words.filter { it.word.isNotBlank() }
                if (words.isNotEmpty()) {
                    words.forEach { w ->
                        wordCounter += 1
                        val startMs = secToMs(w.startSec)
                        val endMs = maxOf(startMs + 80L, secToMs(w.endSec))
                        layers += EngineTextLayerPayload(
                            id = "whisper_w_${jobPrefix}_$wordCounter",
                            text = w.word.trim().ifBlank { " " },
                            startMs = startMs,
                            endMs = endMs,
                            fontId = baseStyle.fontId,
                            fontSizeSp = (baseStyle.fontSizeSp * 1.12f).coerceIn(12f, 120f),
                            letterSpacingEm = baseStyle.letterSpacingEm,
                            lineHeightMultiplier = baseStyle.lineHeightMultiplier,
                            alignment = baseStyle.alignment,
                            textColorArgb = wordColor,
                            borderColorArgb = baseStyle.borderColorArgb ?: 0xFF000000L,
                            hasShadow = true,
                            opacity = baseStyle.opacity,
                            offsetXNorm = 0.5f,
                            offsetYNorm = wordOffsetY,
                            scale = baseStyle.scale,
                            rotationDeg = 0f,
                            trackLane = wordTrackLane
                        )
                    }
                } else {
                    // Synthesize evenly spaced word captions when word timestamps are absent
                    val tokens = seg.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                    val segStart = secToMs(seg.startSec)
                    val segEnd = maxOf(segStart + 200L, secToMs(seg.endSec))
                    val step = ((segEnd - segStart) / tokens.size.coerceAtLeast(1)).coerceAtLeast(80L)
                    tokens.forEachIndexed { idx, token ->
                        wordCounter += 1
                        val wStart = segStart + (idx * step)
                        val wEnd = if (idx == tokens.lastIndex) maxOf(wStart + 80L, segEnd) else wStart + step
                        layers += EngineTextLayerPayload(
                            id = "whisper_w_${jobPrefix}_$wordCounter",
                            text = token,
                            startMs = wStart,
                            endMs = wEnd,
                            fontId = baseStyle.fontId,
                            fontSizeSp = (baseStyle.fontSizeSp * 1.12f).coerceIn(12f, 120f),
                            letterSpacingEm = baseStyle.letterSpacingEm,
                            lineHeightMultiplier = baseStyle.lineHeightMultiplier,
                            alignment = baseStyle.alignment,
                            textColorArgb = wordColor,
                            borderColorArgb = baseStyle.borderColorArgb ?: 0xFF000000L,
                            hasShadow = true,
                            opacity = baseStyle.opacity,
                            offsetXNorm = 0.5f,
                            offsetYNorm = wordOffsetY,
                            scale = baseStyle.scale,
                            rotationDeg = 0f,
                            trackLane = wordTrackLane
                        )
                    }
                }
            }
        }

        if (captionMode == CaptionMode.MULTI_LAYER) {
            val firstStart = secToMs(sortedSegments.first().startSec)
            val totalEnd = maxOf(firstStart + 500L, secToMs(sortedSegments.last().endSec))
            val headerEnd = minOf(totalEnd, maxOf(firstStart + 2500L, 3500L))
            val resolvedHeader = headerText?.trim()?.takeIf { it.isNotEmpty() }
                ?: detectedLanguage?.trim()?.takeIf { it.isNotEmpty() }?.let { "CAPTIONS • ${it.uppercase()}" }
                ?: sortedSegments.first().text.trim().split(Regex("\\s+")).take(4).joinToString(" ").uppercase()
                    .ifBlank { "AUTO CAPTIONS" }

            layers += EngineTextLayerPayload(
                id = "whisper_h_${jobPrefix}_1",
                text = resolvedHeader,
                startMs = firstStart,
                endMs = maxOf(firstStart + 200L, headerEnd),
                fontId = "bebas_neue",
                fontSizeSp = 22f,
                letterSpacingEm = 0.06f,
                lineHeightMultiplier = 1.1f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFFFFFFFFL,
                borderColorArgb = 0xFF7A78FFL,
                hasShadow = true,
                opacity = 0.95f,
                offsetXNorm = 0.5f,
                offsetYNorm = 0.18f,
                scale = 1.0f,
                rotationDeg = 0f,
                trackLane = 2
            )
        }

        val segmentPayloads = sortedSegments.mapIndexed { idx, seg ->
            val segStart = secToMs(seg.startSec)
            val segEnd = maxOf(segStart + 200L, secToMs(seg.endSec))
            val realWords = seg.words
                .filter { it.word.isNotBlank() }
                .mapIndexed { wIdx, w ->
                    val wStart = secToMs(w.startSec)
                    val wEnd = maxOf(wStart + 80L, secToMs(w.endSec))
                    EngineCaptionWordPayload(
                        id = "whisper_seg_${jobPrefix}_${idx + 1}_w_${wIdx + 1}",
                        text = w.word.trim(),
                        startMs = wStart,
                        endMs = wEnd
                    )
                }
            EngineTranscriptionSegmentPayload(
                id = "whisper_seg_${jobPrefix}_${idx + 1}",
                text = seg.text.trim().ifBlank { " " },
                startMs = segStart,
                endMs = segEnd,
                words = realWords,
                hasWordTimestamps = realWords.isNotEmpty()
            )
        }

        return EngineTimelinePayload(
            schemaVersion = 1,
            textLayers = layers,
            segments = segmentPayloads
        )
    }

    fun resolveStyle(stylePreset: String?, customStyle: UserTextStyleEntity?): ResolvedCaptionStyle {
        if (customStyle != null) {
            return ResolvedCaptionStyle(
                fontId = customStyle.fontId.ifBlank { "oswald" },
                fontSizeSp = customStyle.fontSizeSp.coerceIn(8f, 120f),
                letterSpacingEm = customStyle.letterSpacingEm,
                lineHeightMultiplier = customStyle.lineHeightMultiplier.coerceIn(0.5f, 3.0f),
                alignment = customStyle.alignment,
                textColorArgb = customStyle.textColorArgb,
                borderColorArgb = customStyle.borderColorArgb,
                hasShadow = customStyle.hasShadow,
                opacity = customStyle.opacity.coerceIn(0f, 1f),
                scale = customStyle.scale.coerceIn(0.2f, 5.0f)
            )
        }

        return when (stylePreset?.trim()?.lowercase()) {
            "last_shot" -> ResolvedCaptionStyle(
                fontId = "playfair_display",
                fontSizeSp = 28f,
                letterSpacingEm = 0.02f,
                lineHeightMultiplier = 1.2f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFFFFFFFFL,
                borderColorArgb = null,
                hasShadow = true,
                opacity = 1f,
                scale = 1f
            )
            "origin" -> ResolvedCaptionStyle(
                fontId = "lobster",
                fontSizeSp = 28f,
                letterSpacingEm = 0f,
                lineHeightMultiplier = 1.2f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFFFFFFFFL,
                borderColorArgb = 0xFF000000L,
                hasShadow = true,
                opacity = 1f,
                scale = 1f
            )
            "bold_headline" -> ResolvedCaptionStyle(
                fontId = "bebas_neue",
                fontSizeSp = 30f,
                letterSpacingEm = 0.04f,
                lineHeightMultiplier = 1.15f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFFFFDF36L,
                borderColorArgb = 0xFF000000L,
                hasShadow = false,
                opacity = 1f,
                scale = 1f
            )
            "clean_sans" -> ResolvedCaptionStyle(
                fontId = "poppins",
                fontSizeSp = 26f,
                letterSpacingEm = 0f,
                lineHeightMultiplier = 1.2f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFFFFFFFFL,
                borderColorArgb = null,
                hasShadow = false,
                opacity = 1f,
                scale = 1f
            )
            "neon_purple" -> ResolvedCaptionStyle(
                fontId = "oswald",
                fontSizeSp = 28f,
                letterSpacingEm = 0.02f,
                lineHeightMultiplier = 1.2f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFF7A78FFL,
                borderColorArgb = 0xFFFFFFFFL,
                hasShadow = true,
                opacity = 1f,
                scale = 1f
            )
            else -> ResolvedCaptionStyle(
                fontId = "oswald",
                fontSizeSp = 28f,
                letterSpacingEm = 0f,
                lineHeightMultiplier = 1.2f,
                alignment = TextAlignment.CENTER,
                textColorArgb = 0xFFFFFFFFL,
                borderColorArgb = 0xFF000000L,
                hasShadow = true,
                opacity = 1f,
                scale = 1f
            )
        }
    }

    private fun secToMs(sec: Double): Long = (sec * 1000.0).roundToLong().coerceAtLeast(0L)
}

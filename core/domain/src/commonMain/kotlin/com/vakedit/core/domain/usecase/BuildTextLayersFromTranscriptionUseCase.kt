package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.CaptionWord
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextApplicationMode
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.TranscriptionSegmentItem

/**
 * Converts reviewed [TranscriptionSegmentItem]s into independent timeline [TextLayer]s
 * according to the selected [TextApplicationMode] (Single Layer, Sentence Multilayer,
 * or Word Multilayer).
 */
class BuildTextLayersFromTranscriptionUseCase(
    private val idGenerator: () -> String = DefaultLayerIdGenerator
) {
    fun buildLayers(
        segments: List<TranscriptionSegmentItem>,
        mode: TextApplicationMode,
        applySelectedOnly: Boolean = false,
        targetTrackLane: Int = 0,
        stylePreset: TextStylePreset? = TextStylePreset.BOLD_HEADLINE,
        savedStyle: SavedTextStyle? = null,
        captionAnimation: CaptionAnimationStyle = CaptionAnimationStyle.NONE,
        offsetYNorm: Float = 0.78f
    ): Result<List<TextLayer>> {
        val chosen = segments
            .filter { (!applySelectedOnly || it.isSelected) && it.text.isNotBlank() }
            .sortedBy { it.startMs }

        if (chosen.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one non-empty transcription segment"))
        }

        val resolvedFontId = savedStyle?.fontId?.ifBlank { TextLayer.DEFAULT_FONT_ID }
            ?: stylePreset?.fontId
            ?: TextLayer.DEFAULT_FONT_ID
        val resolvedFontSizeSp = savedStyle?.fontSizeSp?.coerceIn(8f, 120f) ?: 26f
        val resolvedLetterSpacing = savedStyle?.letterSpacingEm ?: 0f
        val resolvedLineHeight = savedStyle?.lineHeightMultiplier?.coerceIn(0.5f, 3.0f) ?: 1.2f
        val resolvedAlignment = savedStyle?.alignment ?: TextAlignment.CENTER
        val resolvedColor = savedStyle?.textColorArgb ?: stylePreset?.textColorArgb ?: 0xFFFFFFFFL
        val resolvedBorder = savedStyle?.borderColorArgb ?: stylePreset?.borderColorArgb
        val resolvedShadow = savedStyle?.hasShadow ?: stylePreset?.hasShadow ?: true
        val resolvedOpacity = savedStyle?.opacity?.coerceIn(0f, 1f) ?: 1.0f
        val resolvedScale = savedStyle?.scale?.coerceIn(0.2f, 5.0f) ?: 1.0f
        val safeLane = targetTrackLane.coerceAtLeast(0)

        return when (mode) {
            TextApplicationMode.SINGLE_LAYER -> {
                val startMs = chosen.minOf { it.startMs }.coerceAtLeast(0L)
                val endMs = chosen.maxOf { it.endMs }.coerceAtLeast(startMs + TextLayer.MIN_DURATION_MS)
                val combinedText = chosen.joinToString(" ") { it.text.trim() }
                val combinedWords = chosen.flatMap { it.words }.sortedBy { it.startMs }
                val layer = TextLayer(
                    id = idGenerator(),
                    text = combinedText,
                    startMs = startMs,
                    endMs = endMs,
                    fontId = resolvedFontId,
                    fontSizeSp = resolvedFontSizeSp,
                    letterSpacingEm = resolvedLetterSpacing,
                    lineHeightMultiplier = resolvedLineHeight,
                    alignment = resolvedAlignment,
                    textColorArgb = resolvedColor,
                    borderColorArgb = resolvedBorder,
                    hasShadow = resolvedShadow,
                    opacity = resolvedOpacity,
                    offsetXNorm = 0.5f,
                    offsetYNorm = offsetYNorm,
                    scale = resolvedScale,
                    trackLane = safeLane,
                    words = combinedWords,
                    captionAnimation = captionAnimation
                )
                Result.success(listOf(layer))
            }

            TextApplicationMode.SENTENCE_MULTILAYER -> {
                val layers = chosen.map { seg ->
                    val startMs = seg.startMs.coerceAtLeast(0L)
                    val endMs = seg.endMs.coerceAtLeast(startMs + TextLayer.MIN_DURATION_MS)
                    TextLayer(
                        id = idGenerator(),
                        text = seg.text.trim(),
                        startMs = startMs,
                        endMs = endMs,
                        fontId = resolvedFontId,
                        fontSizeSp = resolvedFontSizeSp,
                        letterSpacingEm = resolvedLetterSpacing,
                        lineHeightMultiplier = resolvedLineHeight,
                        alignment = resolvedAlignment,
                        textColorArgb = resolvedColor,
                        borderColorArgb = resolvedBorder,
                        hasShadow = resolvedShadow,
                        opacity = resolvedOpacity,
                        offsetXNorm = 0.5f,
                        offsetYNorm = offsetYNorm,
                        scale = resolvedScale,
                        trackLane = safeLane,
                        words = seg.words,
                        captionAnimation = captionAnimation
                    )
                }
                Result.success(layers)
            }

            TextApplicationMode.WORD_MULTILAYER -> {
                val segmentsWithWords = chosen.filter { it.hasWordTimestamps && it.words.isNotEmpty() }
                if (segmentsWithWords.isEmpty()) {
                    return Result.failure(
                        IllegalStateException(
                            "Word-level timestamps are unavailable for this transcription. " +
                                "Use Sentence Layers or Single Layer mode instead."
                        )
                    )
                }
                // Re-align edited segment text to its words when the word count matches,
                // otherwise use the segment's word tokens directly.
                val wordLayers = mutableListOf<TextLayer>()
                segmentsWithWords.forEach { seg ->
                    val editedTokens = seg.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                    val sourceWords = seg.words.sortedBy { it.startMs }
                    sourceWords.forEachIndexed { idx, w ->
                        val wordText = if (editedTokens.size == sourceWords.size) {
                            editedTokens[idx]
                        } else {
                            w.text.trim()
                        }
                        if (wordText.isNotBlank()) {
                            val wStart = w.startMs.coerceAtLeast(0L)
                            val wEnd = w.endMs.coerceAtLeast(wStart + 80L)
                            wordLayers += TextLayer(
                                id = idGenerator(),
                                text = wordText,
                                startMs = wStart,
                                endMs = wEnd,
                                fontId = resolvedFontId,
                                fontSizeSp = (resolvedFontSizeSp * 1.1f).coerceIn(12f, 120f),
                                letterSpacingEm = resolvedLetterSpacing,
                                lineHeightMultiplier = resolvedLineHeight,
                                alignment = resolvedAlignment,
                                textColorArgb = resolvedColor,
                                borderColorArgb = resolvedBorder ?: 0xFF000000L,
                                hasShadow = resolvedShadow,
                                opacity = resolvedOpacity,
                                offsetXNorm = 0.5f,
                                offsetYNorm = offsetYNorm,
                                scale = resolvedScale,
                                trackLane = safeLane,
                                words = listOf(
                                    CaptionWord(
                                        id = "${w.id}_w",
                                        text = wordText,
                                        startMs = wStart,
                                        endMs = wEnd
                                    )
                                ),
                                captionAnimation = captionAnimation
                            )
                        }
                    }
                }
                if (wordLayers.isEmpty()) {
                    return Result.failure(
                        IllegalStateException("No word-level timestamps were found in the selected segments.")
                    )
                }
                Result.success(wordLayers)
            }
        }
    }

    private object DefaultLayerIdGenerator : () -> String {
        private var seq = 0L
        override fun invoke(): String {
            seq += 1L
            return "txt_stt_$seq"
        }
    }
}

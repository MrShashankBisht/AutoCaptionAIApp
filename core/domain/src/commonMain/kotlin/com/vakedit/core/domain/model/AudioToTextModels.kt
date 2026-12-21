package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * How generated transcription segments are converted into timeline [TextLayer] elements.
 */
@Serializable
enum class TextApplicationMode(
    val displayName: String,
    val description: String
) {
    SINGLE_LAYER(
        displayName = "Single Layer",
        description = "Apply the entire transcription as one continuous text layer"
    ),
    SENTENCE_MULTILAYER(
        displayName = "Sentence Layers",
        description = "Create an independent text layer for each sentence"
    ),
    WORD_MULTILAYER(
        displayName = "Word Layers",
        description = "Create an independent text layer for each word"
    )
}

/**
 * Lifecycle state of an Audio-to-Text transcription job in the editor.
 */
enum class TranscriptionJobStatus {
    IDLE,
    PREPARING_AUDIO,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED
}

/**
 * Editable transcription segment produced by Whisper or on-device speech recognition.
 */
@Serializable
data class TranscriptionSegmentItem(
    val id: String,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val words: List<CaptionWord> = emptyList(),
    val hasWordTimestamps: Boolean = words.isNotEmpty(),
    val isSelected: Boolean = true
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Supported language options for Audio-to-Text transcription.
 */
data class TranscriptionLanguageOption(
    val code: String,
    val label: String
)

object AudioToTextLanguages {
    val supported: List<TranscriptionLanguageOption> = listOf(
        TranscriptionLanguageOption("auto", "Auto Detect"),
        TranscriptionLanguageOption("en", "English"),
        TranscriptionLanguageOption("es", "Spanish"),
        TranscriptionLanguageOption("fr", "French"),
        TranscriptionLanguageOption("de", "German"),
        TranscriptionLanguageOption("hi", "Hindi"),
        TranscriptionLanguageOption("ja", "Japanese"),
        TranscriptionLanguageOption("ko", "Korean"),
        TranscriptionLanguageOption("zh", "Chinese"),
        TranscriptionLanguageOption("pt", "Portuguese"),
        TranscriptionLanguageOption("it", "Italian"),
        TranscriptionLanguageOption("ar", "Arabic"),
        TranscriptionLanguageOption("ru", "Russian")
    )
}

/**
 * Persistent draft state for the Audio-to-Text panel so switching editor panels preserves
 * transcription results, edits, and multilayer configuration.
 */
data class AudioToTextDraft(
    val sourceLabel: String = "",
    val sourceId: String? = null,
    val languageMode: String = "auto",
    val detectedLanguage: String? = null,
    val status: TranscriptionJobStatus = TranscriptionJobStatus.IDLE,
    val progressMessage: String? = null,
    val errorMessage: String? = null,
    val engineUsed: String? = null,
    val segments: List<TranscriptionSegmentItem> = emptyList(),
    val applicationMode: TextApplicationMode = TextApplicationMode.SENTENCE_MULTILAYER,
    val applySelectedOnly: Boolean = false,
    val targetTrackLane: Int = 0,
    val defaultStylePreset: TextStylePreset? = TextStylePreset.BOLD_HEADLINE,
    val defaultSavedStyleId: String? = null,
    val captionAnimation: CaptionAnimationStyle = CaptionAnimationStyle.NONE,
    val hasWordLevelTimestamps: Boolean = false
) {
    val isRunning: Boolean
        get() = status == TranscriptionJobStatus.PREPARING_AUDIO || status == TranscriptionJobStatus.PROCESSING

    val selectedCount: Int
        get() = segments.count { it.isSelected }
}

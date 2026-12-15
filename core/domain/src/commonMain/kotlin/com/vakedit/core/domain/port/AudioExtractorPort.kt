package com.vakedit.core.domain.port

/**
 * Result of extracting the audio track from a local video clip/overlay into a standalone
 * local audio file so it can be edited on its own parallel audio timeline track.
 */
data class ExtractedAudioResult(
    val audioUri: String,
    val durationMs: Long,
    val title: String
)

/**
 * Platform-backed offline audio extractor (`MediaExtractor`/`MediaMuxer` on Android,
 * `AVAssetExportSession` on iOS).
 */
interface AudioExtractorPort {
    suspend fun extractAudioFromVideo(
        sourceUri: String,
        outputId: String,
        title: String = "Extracted Audio"
    ): Result<ExtractedAudioResult>
}

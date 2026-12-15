package com.vakedit.core.domain.port

/**
 * Platform-backed thumbnail frame extractor for timeline filmstrips and project cover cards.
 * Returns encoded PNG/JPEG bytes keyed by (sourceUri, timestampMs).
 */
data class ExtractedFrame(
    val sourceUri: String,
    val timestampMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val imageBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExtractedFrame) return false
        return sourceUri == other.sourceUri &&
            timestampMs == other.timestampMs &&
            widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            imageBytes.contentEquals(other.imageBytes)
    }

    override fun hashCode(): Int {
        var result = sourceUri.hashCode()
        result = 31 * result + timestampMs.hashCode()
        result = 31 * result + widthPx
        result = 31 * result + heightPx
        result = 31 * result + imageBytes.contentHashCode()
        return result
    }
}

interface FrameExtractorPort {
    /** Extracts a single frame near [timestampMs] scaled to [targetWidthPx] x [targetHeightPx]. */
    suspend fun extractFrame(
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int = 120,
        targetHeightPx: Int = 160
    ): Result<ExtractedFrame>

    /** Batch-extracts evenly spaced filmstrip frames for a timeline clip. */
    suspend fun extractFilmstrip(
        sourceUri: String,
        startMs: Long,
        endMs: Long,
        frameCount: Int,
        targetWidthPx: Int = 96,
        targetHeightPx: Int = 128
    ): List<ExtractedFrame>

    fun clearCache()
}

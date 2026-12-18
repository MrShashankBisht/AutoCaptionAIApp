package com.vakedit.previewcatalog.fake

import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import kotlin.math.abs

/**
 * Deterministic offline [FrameExtractorPort] generating valid synthetic PNG frames
 * for `:preview-catalog` filmstrips and project cards.
 */
class FakeFrameExtractorPort : FrameExtractorPort {

    private val cache = mutableMapOf<String, ExtractedFrame>()

    override suspend fun extractFrame(
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Result<ExtractedFrame> {
        val key = "$sourceUri@$timestampMs:${targetWidthPx}x$targetHeightPx"
        val frame = cache.getOrPut(key) {
            val seed = abs(sourceUri.hashCode() + (timestampMs / 250L).toInt() * 31)
            val r = (40 + (seed % 140)).toByte()
            val g = (35 + ((seed / 7) % 130)).toByte()
            val b = (90 + ((seed / 13) % 155)).toByte()
            val pngBytes = encodeSolidPng(
                width = targetWidthPx.coerceIn(1, 32),
                height = targetHeightPx.coerceIn(1, 32),
                r = r,
                g = g,
                b = b
            )
            ExtractedFrame(
                sourceUri = sourceUri,
                timestampMs = timestampMs,
                widthPx = targetWidthPx,
                heightPx = targetHeightPx,
                imageBytes = pngBytes
            )
        }
        return Result.success(frame)
    }

    override suspend fun extractFilmstrip(
        sourceUri: String,
        startMs: Long,
        endMs: Long,
        frameCount: Int,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): List<ExtractedFrame> {
        if (frameCount <= 0) return emptyList()
        val span = (endMs - startMs).coerceAtLeast(1L)
        return (0 until frameCount).map { index ->
            val timestamp = if (frameCount == 1) {
                startMs
            } else {
                startMs + (span * index) / (frameCount - 1)
            }
            extractFrame(sourceUri, timestamp, targetWidthPx, targetHeightPx).getOrThrow()
        }
    }

    override fun clearCache() {
        cache.clear()
    }

    /**
     * Produces a valid uncompressed RGBA PNG byte array in pure Kotlin.
     */
    private fun encodeSolidPng(
        width: Int,
        height: Int,
        r: Byte,
        g: Byte,
        b: Byte
    ): ByteArray {
        val rowBytes = 1 + width * 4
        val rawImage = ByteArray(rowBytes * height)
        for (y in 0 until height) {
            val rowStart = y * rowBytes
            rawImage[rowStart] = 0 // Filter type 0 (None)
            for (x in 0 until width) {
                val px = rowStart + 1 + x * 4
                rawImage[px] = r
                rawImage[px + 1] = g
                rawImage[px + 2] = b
                rawImage[px + 3] = 0xFF.toByte()
            }
        }

        val zlibStream = buildUncompressedZlib(rawImage)
        val ihdrData = ByteArray(13).apply {
            writeIntBE(0, width)
            writeIntBE(4, height)
            this[8] = 8 // bit depth
            this[9] = 6 // RGBA
            this[10] = 0 // compression
            this[11] = 0 // filter
            this[12] = 0 // interlace
        }

        val signature = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47,
            0x0D, 0x0A, 0x1A, 0x0A
        )
        val ihdrChunk = pngChunk("IHDR", ihdrData)
        val idatChunk = pngChunk("IDAT", zlibStream)
        val iendChunk = pngChunk("IEND", ByteArray(0))

        return signature + ihdrChunk + idatChunk + iendChunk
    }

    private fun buildUncompressedZlib(raw: ByteArray): ByteArray {
        val adler = adler32(raw)
        val len = raw.size
        val nlen = len xor 0xFFFF
        val out = ByteArray(2 + 5 + len + 4)
        out[0] = 0x78.toByte()
        out[1] = 0x01.toByte()
        out[2] = 0x01.toByte() // BFINAL = 1, BTYPE = 00 (no compression)
        out[3] = (len and 0xFF).toByte()
        out[4] = ((len ushr 8) and 0xFF).toByte()
        out[5] = (nlen and 0xFF).toByte()
        out[6] = ((nlen ushr 8) and 0xFF).toByte()
        raw.copyInto(out, destinationOffset = 7)
        out.writeIntBE(7 + len, adler)
        return out
    }

    private fun pngChunk(type: String, data: ByteArray): ByteArray {
        val typeBytes = type.encodeToByteArray()
        val chunk = ByteArray(4 + 4 + data.size + 4)
        chunk.writeIntBE(0, data.size)
        typeBytes.copyInto(chunk, destinationOffset = 4)
        data.copyInto(chunk, destinationOffset = 8)
        val crc = crc32(chunk, 4, 4 + data.size)
        chunk.writeIntBE(8 + data.size, crc)
        return chunk
    }

    private fun ByteArray.writeIntBE(offset: Int, value: Int) {
        this[offset] = ((value ushr 24) and 0xFF).toByte()
        this[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        this[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        this[offset + 3] = (value and 0xFF).toByte()
    }

    private fun adler32(data: ByteArray): Int {
        var a = 1
        var b = 0
        for (byte in data) {
            a = (a + (byte.toInt() and 0xFF)) % 65521
            b = (b + a) % 65521
        }
        return (b shl 16) or a
    }

    private fun crc32(data: ByteArray, offset: Int, length: Int): Int {
        var crc = -1
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 1) != 0) (crc ushr 1) xor 0xEDB88320.toInt() else (crc ushr 1)
            }
        }
        return crc.inv()
    }
}

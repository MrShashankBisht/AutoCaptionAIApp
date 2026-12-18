package com.vakedit.core.mediaengine.frame

import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Desktop offline frame extractor backed by JavaCV [FFmpegFrameGrabber] with a
 * 32 MB access-order in-memory LRU cache and persistent JPEG disk cache under OS cache dir.
 */
class DesktopFrameExtractor(
    private val assetResolver: OfflineAssetResolver
) : FrameExtractorPort {

    private val memoryMutex = Mutex()
    private val memoryCache = object : LinkedHashMap<String, ExtractedFrame>(64, 0.75f, true) {
        private var currentBytes = 0
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ExtractedFrame>): Boolean {
            val shouldRemove = currentBytes > MEMORY_CACHE_MAX_BYTES
            if (shouldRemove) {
                currentBytes -= eldest.value.imageBytes.size
            }
            return shouldRemove
        }

        override fun put(key: String, value: ExtractedFrame): ExtractedFrame? {
            val prev = super.put(key, value)
            if (prev != null) currentBytes -= prev.imageBytes.size
            currentBytes += value.imageBytes.size
            return prev
        }
    }

    private val diskCacheDir: File by lazy {
        File(OfflineAssetResolver.resolveCacheBaseDir(), "frames").apply { mkdirs() }
    }

    override suspend fun extractFrame(
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Result<ExtractedFrame> = withContext(Dispatchers.IO) {
        val key = buildCacheKey(sourceUri, timestampMs, targetWidthPx, targetHeightPx)
        memoryMutex.withLock { memoryCache[key] }?.let { return@withContext Result.success(it) }

        readFromDiskCache(key, sourceUri, timestampMs, targetWidthPx, targetHeightPx)?.let { cached ->
            memoryMutex.withLock { memoryCache[key] = cached }
            return@withContext Result.success(cached)
        }

        val resolvedFile = assetResolver.resolveLocalFile(sourceUri)
            ?: return@withContext Result.failure(IllegalArgumentException("Unable to resolve local media: $sourceUri"))

        runCatching {
            val frame = if (isImageFile(resolvedFile)) {
                extractFromImageFile(resolvedFile, sourceUri, timestampMs, targetWidthPx, targetHeightPx)
            } else {
                extractWithGrabber(resolvedFile, sourceUri, listOf(timestampMs), targetWidthPx, targetHeightPx)
                    .first()
            }
            memoryMutex.withLock { memoryCache[key] = frame }
            writeToDiskCache(key, frame.imageBytes)
            frame
        }
    }

    override suspend fun extractFilmstrip(
        sourceUri: String,
        startMs: Long,
        endMs: Long,
        frameCount: Int,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): List<ExtractedFrame> = withContext(Dispatchers.IO) {
        if (frameCount <= 0) return@withContext emptyList()
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart)
        val span = (safeEnd - safeStart).coerceAtLeast(1L)

        val timestamps = List(frameCount) { index ->
            if (frameCount == 1) safeStart
            else safeStart + (span * index) / (frameCount - 1)
        }

        val results = MutableList(frameCount) { idx ->
            ExtractedFrame(sourceUri, timestamps[idx], targetWidthPx, targetHeightPx, ByteArray(0))
        }
        val uncachedIndices = ArrayList<Int>()

        timestamps.forEachIndexed { idx, ts ->
            val key = buildCacheKey(sourceUri, ts, targetWidthPx, targetHeightPx)
            val cached = memoryMutex.withLock { memoryCache[key] }
                ?: readFromDiskCache(key, sourceUri, ts, targetWidthPx, targetHeightPx)?.also {
                    memoryMutex.withLock { memoryCache[key] = it }
                }
            if (cached != null) {
                results[idx] = cached
            } else {
                uncachedIndices.add(idx)
            }
        }

        if (uncachedIndices.isEmpty()) return@withContext results

        val resolvedFile = assetResolver.resolveLocalFile(sourceUri) ?: return@withContext results
        runCatching {
            if (isImageFile(resolvedFile)) {
                val baseFrame = extractFromImageFile(resolvedFile, sourceUri, safeStart, targetWidthPx, targetHeightPx)
                for (idx in uncachedIndices) {
                    val ts = timestamps[idx]
                    val f = baseFrame.copy(timestampMs = ts)
                    val key = buildCacheKey(sourceUri, ts, targetWidthPx, targetHeightPx)
                    memoryMutex.withLock { memoryCache[key] = f }
                    writeToDiskCache(key, f.imageBytes)
                    results[idx] = f
                }
            } else {
                val targetTs = uncachedIndices.map { timestamps[it] }
                val extracted = extractWithGrabber(resolvedFile, sourceUri, targetTs, targetWidthPx, targetHeightPx)
                extracted.forEachIndexed { i, frame ->
                    val origIdx = uncachedIndices[i]
                    val key = buildCacheKey(sourceUri, frame.timestampMs, targetWidthPx, targetHeightPx)
                    memoryMutex.withLock { memoryCache[key] = frame }
                    writeToDiskCache(key, frame.imageBytes)
                    results[origIdx] = frame
                }
            }
        }
        results
    }

    override fun clearCache() {
        memoryCache.clear()
        diskCacheDir.listFiles()?.forEach { it.delete() }
    }

    private fun extractWithGrabber(
        file: File,
        sourceUri: String,
        timestampsMs: List<Long>,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): List<ExtractedFrame> {
        val grabber = FFmpegFrameGrabber(file).apply {
            pixelFormat = avutil.AV_PIX_FMT_BGR24
            start()
        }
        return try {
            val out = ArrayList<ExtractedFrame>(timestampsMs.size)
            for (tsMs in timestampsMs) {
                runCatching { grabber.setVideoTimestamp(tsMs.coerceAtLeast(0L) * 1_000L) }
                val frame = grabber.grabImage() ?: continue
                val jpeg = encodeScaledJpeg(frame, targetWidthPx, targetHeightPx)
                if (jpeg.isNotEmpty()) {
                    out.add(
                        ExtractedFrame(
                            sourceUri = sourceUri,
                            timestampMs = tsMs,
                            widthPx = targetWidthPx,
                            heightPx = targetHeightPx,
                            imageBytes = jpeg
                        )
                    )
                }
            }
            out
        } finally {
            runCatching { grabber.stop() }
            runCatching { grabber.release() }
        }
    }

    private fun extractFromImageFile(
        file: File,
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): ExtractedFrame {
        val sourceImg = Image.makeFromEncoded(file.readBytes())
        val jpeg = scaleImageToJpeg(sourceImg, targetWidthPx, targetHeightPx)
        sourceImg.close()
        return ExtractedFrame(sourceUri, timestampMs, targetWidthPx, targetHeightPx, jpeg)
    }

    private fun encodeScaledJpeg(frame: Frame, targetW: Int, targetH: Int): ByteArray {
        val buf = frame.image?.firstOrNull() as? ByteBuffer ?: return ByteArray(0)
        val w = frame.imageWidth
        val h = frame.imageHeight
        if (w <= 0 || h <= 0) return ByteArray(0)
        val stride = frame.imageStride
        val raw = ByteArray(buf.remaining())
        buf.duplicate().get(raw)

        val bgra = ByteArray(w * h * 4)
        var dst = 0
        for (y in 0 until h) {
            var src = y * stride
            for (x in 0 until w) {
                if (src + 2 < raw.size) {
                    bgra[dst] = raw[src]
                    bgra[dst + 1] = raw[src + 1]
                    bgra[dst + 2] = raw[src + 2]
                    bgra[dst + 3] = 0xFF.toByte()
                }
                src += 3
                dst += 4
            }
        }
        val image = Image.makeRaster(
            ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE),
            bgra,
            w * 4
        )
        return try {
            scaleImageToJpeg(image, targetW, targetH)
        } finally {
            image.close()
        }
    }

    private fun scaleImageToJpeg(image: Image, targetW: Int, targetH: Int): ByteArray {
        val w = targetW.coerceAtLeast(16)
        val h = targetH.coerceAtLeast(16)
        val bitmap = Bitmap().apply {
            allocPixels(ImageInfo.makeN32Premul(w, h))
        }
        val canvas = Canvas(bitmap)
        val srcAspect = image.width.toFloat() / image.height.coerceAtLeast(1).toFloat()
        val dstAspect = w.toFloat() / h.toFloat()
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = image.height * dstAspect
            val left = (image.width - cropW) * 0.5f
            Rect.makeXYWH(left, 0f, cropW, image.height.toFloat())
        } else {
            val cropH = image.width / dstAspect
            val top = (image.height - cropH) * 0.5f
            Rect.makeXYWH(0f, top, image.width.toFloat(), cropH)
        }
        canvas.drawImageRect(
            image = image,
            src = srcRect,
            dst = Rect.makeWH(w.toFloat(), h.toFloat()),
            samplingMode = SamplingMode.LINEAR,
            paint = null,
            strict = false
        )
        val scaledImage = Image.makeFromBitmap(bitmap)
        val encoded = scaledImage.encodeToData(EncodedImageFormat.JPEG, 82)?.bytes ?: ByteArray(0)
        scaledImage.close()
        bitmap.close()
        return encoded
    }

    private fun readFromDiskCache(
        key: String,
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): ExtractedFrame? {
        val file = File(diskCacheDir, "$key.jpg")
        if (!file.isFile || file.length() == 0L) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return ExtractedFrame(sourceUri, timestampMs, targetWidthPx, targetHeightPx, bytes)
    }

    private fun writeToDiskCache(key: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        runCatching { File(diskCacheDir, "$key.jpg").writeBytes(bytes) }
    }

    private fun buildCacheKey(sourceUri: String, timestampMs: Long, w: Int, h: Int): String {
        val raw = "$sourceUri@$timestampMs#${w}x$h"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.encodeToByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun isImageFile(file: File): Boolean =
        file.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp", "bmp")

    companion object {
        private const val MEMORY_CACHE_MAX_BYTES = 32 * 1024 * 1024
    }
}

package com.vakedit.core.mediaengine.frame

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * Offline frame extractor backed by [MediaMetadataRetriever] with an in-memory [LruCache]
 * and local disk cache for instant timeline filmstrip scrolling.
 */
class AndroidFrameExtractor(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver
) : FrameExtractorPort {

    private val memoryCache = object : LruCache<String, ExtractedFrame>(MEMORY_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: ExtractedFrame): Int =
            value.imageBytes.size.coerceAtLeast(1)
    }

    private val diskCacheDir: File by lazy {
        File(context.cacheDir, "vakedit_frames").apply { mkdirs() }
    }

    override suspend fun extractFrame(
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Result<ExtractedFrame> = withContext(Dispatchers.IO) {
        val key = buildCacheKey(sourceUri, timestampMs, targetWidthPx, targetHeightPx)
        memoryCache.get(key)?.let { return@withContext Result.success(it) }

        readFromDiskCache(key, sourceUri, timestampMs, targetWidthPx, targetHeightPx)?.let { cached ->
            memoryCache.put(key, cached)
            return@withContext Result.success(cached)
        }

        val resolvedUri = assetResolver.resolveLocalFileUri(sourceUri) ?: sourceUri
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                configureDataSource(retriever, resolvedUri)
                val frame = extractSingleBitmap(retriever, sourceUri, timestampMs, targetWidthPx, targetHeightPx)
                memoryCache.put(key, frame)
                writeToDiskCache(key, frame.imageBytes)
                frame
            } finally {
                runCatching { retriever.release() }
            }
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

        val results = ArrayList<ExtractedFrame>(frameCount)
        val uncachedIndices = ArrayList<Int>()

        timestamps.forEachIndexed { index, ts ->
            val key = buildCacheKey(sourceUri, ts, targetWidthPx, targetHeightPx)
            val cached = memoryCache.get(key)
                ?: readFromDiskCache(key, sourceUri, ts, targetWidthPx, targetHeightPx)?.also {
                    memoryCache.put(key, it)
                }
            if (cached != null) {
                results.add(cached)
            } else {
                results.add(ExtractedFrame(sourceUri, ts, targetWidthPx, targetHeightPx, ByteArray(0)))
                uncachedIndices.add(index)
            }
        }

        if (uncachedIndices.isEmpty()) return@withContext results

        val resolvedUri = assetResolver.resolveLocalFileUri(sourceUri) ?: sourceUri
        val retriever = MediaMetadataRetriever()
        try {
            configureDataSource(retriever, resolvedUri)
            for (index in uncachedIndices) {
                val ts = timestamps[index]
                val key = buildCacheKey(sourceUri, ts, targetWidthPx, targetHeightPx)
                val extracted = runCatching {
                    extractSingleBitmap(retriever, sourceUri, ts, targetWidthPx, targetHeightPx)
                }.getOrNull()
                if (extracted != null) {
                    memoryCache.put(key, extracted)
                    writeToDiskCache(key, extracted.imageBytes)
                    results[index] = extracted
                }
            }
        } catch (_: Throwable) {
            // Return whatever cached/extracted frames succeeded
        } finally {
            runCatching { retriever.release() }
        }

        results.filter { it.imageBytes.isNotEmpty() }
    }

    override fun clearCache() {
        memoryCache.evictAll()
        diskCacheDir.listFiles()?.forEach { it.delete() }
    }

    private fun configureDataSource(retriever: MediaMetadataRetriever, resolvedUri: String) {
        when {
            resolvedUri.startsWith("content://") -> {
                retriever.setDataSource(context, Uri.parse(resolvedUri))
            }
            resolvedUri.startsWith("file://") -> {
                val path = Uri.parse(resolvedUri).path ?: resolvedUri.removePrefix("file://")
                retriever.setDataSource(path)
            }
            else -> {
                retriever.setDataSource(resolvedUri)
            }
        }
    }

    private fun extractSingleBitmap(
        retriever: MediaMetadataRetriever,
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): ExtractedFrame {
        val timeUs = timestampMs.coerceAtLeast(0L) * 1_000L
        val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetWidthPx,
                targetHeightPx
            )
        } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } ?: error("Failed to decode frame at ${timestampMs}ms from $sourceUri")

        val scaledBitmap = if (rawBitmap.width > targetWidthPx * 2 || rawBitmap.height > targetHeightPx * 2) {
            Bitmap.createScaledBitmap(rawBitmap, targetWidthPx, targetHeightPx, true).also {
                if (it !== rawBitmap) rawBitmap.recycle()
            }
        } else {
            rawBitmap
        }

        val out = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        val width = scaledBitmap.width
        val height = scaledBitmap.height
        scaledBitmap.recycle()

        return ExtractedFrame(
            sourceUri = sourceUri,
            timestampMs = timestampMs,
            widthPx = width,
            heightPx = height,
            imageBytes = out.toByteArray()
        )
    }

    private fun readFromDiskCache(
        key: String,
        sourceUri: String,
        timestampMs: Long,
        widthPx: Int,
        heightPx: Int
    ): ExtractedFrame? {
        val file = File(diskCacheDir, "$key.jpg")
        if (!file.isFile) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        return ExtractedFrame(sourceUri, timestampMs, widthPx, heightPx, bytes)
    }

    private fun writeToDiskCache(key: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        runCatching {
            File(diskCacheDir, "$key.jpg").writeBytes(bytes)
        }
    }

    private fun buildCacheKey(
        sourceUri: String,
        timestampMs: Long,
        widthPx: Int,
        heightPx: Int
    ): String {
        val raw = "$sourceUri|$timestampMs|$widthPx|$heightPx"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    private companion object {
        const val MEMORY_CACHE_MAX_BYTES = 24 * 1024 * 1024
        const val JPEG_QUALITY = 85
    }
}

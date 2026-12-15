package com.vakedit.core.mediaengine.frame

import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.asset.toByteArray
import com.vakedit.core.mediaengine.asset.toNSData
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAssetImageGenerator
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation

/**
 * Offline iOS frame extractor powered by [AVAssetImageGenerator] with memory LRU + disk cache.
 */
@OptIn(ExperimentalForeignApi::class)
class IosFrameExtractor(
    private val assetResolver: OfflineAssetResolver
) : FrameExtractorPort {

    private val lock = NSLock()
    private val memoryCache = LinkedHashMap<String, ExtractedFrame>(64, 0.75f)
    private var memoryBytes = 0L

    private val diskCacheDir: String by lazy {
        val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String ?: ""
        val dir = "$caches/vakedit_frames"
        NSFileManager.defaultManager.createDirectoryAtPath(dir, true, null, null)
        dir
    }

    override suspend fun extractFrame(
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Result<ExtractedFrame> = withContext(Dispatchers.IO) {
        val key = cacheKey(sourceUri, timestampMs, targetWidthPx, targetHeightPx)
        getFromMemory(key)?.let { return@withContext Result.success(it) }
        readFromDisk(key, sourceUri, timestampMs, targetWidthPx, targetHeightPx)?.let { cached ->
            putInMemory(key, cached)
            return@withContext Result.success(cached)
        }

        val avAsset = assetResolver.resolveAvAsset(sourceUri)
            ?: return@withContext Result.failure(IllegalArgumentException("Cannot load AVAsset for $sourceUri"))

        runCatching {
            val generator = AVAssetImageGenerator(asset = avAsset).apply {
                appliesPreferredTrackTransform = true
                maximumSize = CGSizeMake(targetWidthPx.toDouble(), targetHeightPx.toDouble())
                requestedTimeToleranceBefore = CMTimeMake(0, 1000)
                requestedTimeToleranceAfter = CMTimeMake(0, 1000)
            }
            val cmTime = CMTimeMake(timestampMs.coerceAtLeast(0L), 1000)
            val cgImage = generator.copyCGImageAtTime(cmTime, actualTime = null, error = null)
                ?: error("AVAssetImageGenerator failed at ${timestampMs}ms for $sourceUri")
            try {
                val uiImage = UIImage.imageWithCGImage(cgImage)
                val jpegData = UIImageJPEGRepresentation(uiImage, 0.85)
                    ?: error("UIImageJPEGRepresentation returned null")
                val bytes = jpegData.toByteArray()
                val frame = ExtractedFrame(
                    sourceUri = sourceUri,
                    timestampMs = timestampMs,
                    widthPx = targetWidthPx,
                    heightPx = targetHeightPx,
                    imageBytes = bytes
                )
                putInMemory(key, frame)
                writeToDisk(key, bytes)
                frame
            } finally {
                CGImageRelease(cgImage)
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

        val frames = ArrayList<ExtractedFrame>(frameCount)
        val missingIndices = ArrayList<Int>()
        timestamps.forEachIndexed { index, ts ->
            val key = cacheKey(sourceUri, ts, targetWidthPx, targetHeightPx)
            val cached = getFromMemory(key) ?: readFromDisk(key, sourceUri, ts, targetWidthPx, targetHeightPx)?.also {
                putInMemory(key, it)
            }
            if (cached != null) {
                frames.add(cached)
            } else {
                frames.add(ExtractedFrame(sourceUri, ts, targetWidthPx, targetHeightPx, ByteArray(0)))
                missingIndices.add(index)
            }
        }

        if (missingIndices.isEmpty()) return@withContext frames

        val avAsset = assetResolver.resolveAvAsset(sourceUri)
            ?: return@withContext frames.filter { it.imageBytes.isNotEmpty() }

        val generator = AVAssetImageGenerator(asset = avAsset).apply {
            appliesPreferredTrackTransform = true
            maximumSize = CGSizeMake(targetWidthPx.toDouble(), targetHeightPx.toDouble())
            requestedTimeToleranceBefore = CMTimeMake(33, 1000)
            requestedTimeToleranceAfter = CMTimeMake(33, 1000)
        }

        for (index in missingIndices) {
            val ts = timestamps[index]
            val key = cacheKey(sourceUri, ts, targetWidthPx, targetHeightPx)
            val cgImage = generator.copyCGImageAtTime(CMTimeMake(ts, 1000), actualTime = null, error = null)
            if (cgImage != null) {
                try {
                    val uiImage = UIImage.imageWithCGImage(cgImage)
                    val bytes = UIImageJPEGRepresentation(uiImage, 0.85)?.toByteArray()
                    if (bytes != null && bytes.isNotEmpty()) {
                        val frame = ExtractedFrame(sourceUri, ts, targetWidthPx, targetHeightPx, bytes)
                        putInMemory(key, frame)
                        writeToDisk(key, bytes)
                        frames[index] = frame
                    }
                } finally {
                    CGImageRelease(cgImage)
                }
            }
        }
        frames.filter { it.imageBytes.isNotEmpty() }
    }

    override fun clearCache() {
        lock.lock()
        try {
            memoryCache.clear()
            memoryBytes = 0L
        } finally {
            lock.unlock()
        }
        NSFileManager.defaultManager.removeItemAtPath(diskCacheDir, error = null)
        NSFileManager.defaultManager.createDirectoryAtPath(diskCacheDir, true, null, null)
    }

    private fun getFromMemory(key: String): ExtractedFrame? {
        lock.lock()
        return try {
            val existing = memoryCache.remove(key) ?: return null
            memoryCache[key] = existing
            existing
        } finally {
            lock.unlock()
        }
    }

    private fun putInMemory(key: String, frame: ExtractedFrame) {
        lock.lock()
        try {
            memoryCache.remove(key)?.let { old -> memoryBytes -= old.imageBytes.size }
            memoryCache[key] = frame
            memoryBytes += frame.imageBytes.size
            while (memoryBytes > MAX_MEMORY_BYTES && memoryCache.isNotEmpty()) {
                val eldestKey = memoryCache.keys.first()
                val removed = memoryCache.remove(eldestKey)
                if (removed != null) memoryBytes -= removed.imageBytes.size
            }
        } finally {
            lock.unlock()
        }
    }

    private fun readFromDisk(
        key: String,
        sourceUri: String,
        ts: Long,
        widthPx: Int,
        heightPx: Int
    ): ExtractedFrame? {
        val path = "$diskCacheDir/$key.jpg"
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return null
        val bytes = NSData.dataWithContentsOfFile(path)?.toByteArray() ?: return null
        if (bytes.isEmpty()) return null
        return ExtractedFrame(sourceUri, ts, widthPx, heightPx, bytes)
    }

    private fun writeToDisk(key: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        bytes.toNSData().writeToFile("$diskCacheDir/$key.jpg", atomically = true)
    }

    private fun cacheKey(sourceUri: String, ts: Long, w: Int, h: Int): String {
        val raw = "$sourceUri|$ts|$w|$h"
        var hash = 1125899906842597L
        for (ch in raw) {
            hash = 31L * hash + ch.code.toLong()
        }
        return "${hash.toULong().toString(16)}_${raw.length}"
    }

    private companion object {
        const val MAX_MEMORY_BYTES = 24L * 1024L * 1024L
    }
}

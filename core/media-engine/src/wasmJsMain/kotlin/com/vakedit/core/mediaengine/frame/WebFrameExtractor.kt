package com.vakedit.core.mediaengine.frame

import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.asset.uint8ToByteArray
import kotlinx.coroutines.await
import kotlin.js.JsAny
import kotlin.js.Promise

/**
 * Web (`wasmJsMain`) offline frame extractor using an offscreen `<video>` + `<canvas>` sampler
 * with a 32 MB access-order in-memory LRU cache for smooth timeline filmstrips.
 */
class WebFrameExtractor(
    private val assetResolver: OfflineAssetResolver
) : FrameExtractorPort {

    private val memoryCache = linkedMapOf<String, ExtractedFrame>()
    private var totalCacheBytes = 0

    private fun getCached(key: String): ExtractedFrame? {
        val hit = memoryCache.remove(key) ?: return null
        memoryCache[key] = hit
        return hit
    }

    private fun putCached(key: String, frame: ExtractedFrame) {
        memoryCache.remove(key)?.let { totalCacheBytes -= it.imageBytes.size }
        memoryCache[key] = frame
        totalCacheBytes += frame.imageBytes.size
        while (totalCacheBytes > MEMORY_CACHE_MAX_BYTES && memoryCache.isNotEmpty()) {
            val oldestKey = memoryCache.keys.first()
            memoryCache.remove(oldestKey)?.let { totalCacheBytes -= it.imageBytes.size }
        }
    }

    override suspend fun extractFrame(
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int,
        targetHeightPx: Int
    ): Result<ExtractedFrame> {
        val key = "$sourceUri@$timestampMs#${targetWidthPx}x$targetHeightPx"
        getCached(key)?.let { return Result.success(it) }

        val resolvedUrl = assetResolver.resolveLocalFileUri(sourceUri)
            ?: return Result.failure(IllegalArgumentException("Unable to resolve web media: $sourceUri"))

        return runCatching {
            val uint8 = extractVideoFrameJpegJs(
                url = resolvedUrl,
                timestampSec = (timestampMs.coerceAtLeast(0L) / 1000.0),
                targetW = targetWidthPx.coerceAtLeast(16),
                targetH = targetHeightPx.coerceAtLeast(16)
            ).await<JsAny?>() ?: error("Unable to sample video frame at ${timestampMs}ms")
            val bytes = uint8ToByteArray(uint8)
            val frame = ExtractedFrame(
                sourceUri = sourceUri,
                timestampMs = timestampMs,
                widthPx = targetWidthPx,
                heightPx = targetHeightPx,
                imageBytes = bytes
            )
            putCached(key, frame)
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
    ): List<ExtractedFrame> {
        if (frameCount <= 0) return emptyList()
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart)
        val span = (safeEnd - safeStart).coerceAtLeast(1L)
        val out = ArrayList<ExtractedFrame>(frameCount)
        for (i in 0 until frameCount) {
            val ts = if (frameCount == 1) safeStart else safeStart + (span * i) / (frameCount - 1)
            val frame = extractFrame(sourceUri, ts, targetWidthPx, targetHeightPx).getOrNull()
                ?: ExtractedFrame(sourceUri, ts, targetWidthPx, targetHeightPx, ByteArray(0))
            out.add(frame)
        }
        return out
    }

    override fun clearCache() {
        memoryCache.clear()
        totalCacheBytes = 0
    }

    companion object {
        private const val MEMORY_CACHE_MAX_BYTES = 32 * 1024 * 1024
    }
}

private fun extractVideoFrameJpegJs(
    url: String,
    timestampSec: Double,
    targetW: Int,
    targetH: Int
): Promise<JsAny?> = js(
    """
    new Promise((resolve) => {
        const video = document.createElement('video');
        video.muted = true;
        video.playsInline = true;
        video.preload = 'auto';
        let settled = false;
        const finish = (val) => {
            if (settled) return;
            settled = true;
            video.removeAttribute('src');
            video.load();
            resolve(val);
        };
        const timer = setTimeout(() => finish(null), 5000);
        video.onerror = () => { clearTimeout(timer); finish(null); };
        video.onloadeddata = () => {
            const clamped = Math.min(Math.max(0, timestampSec), Math.max(0, (video.duration || 0) - 0.05));
            video.currentTime = clamped;
        };
        video.onseeked = () => {
            clearTimeout(timer);
            try {
                const canvas = document.createElement('canvas');
                canvas.width = targetW;
                canvas.height = targetH;
                const ctx = canvas.getContext('2d');
                const vw = video.videoWidth || targetW;
                const vh = video.videoHeight || targetH;
                const scale = Math.max(targetW / vw, targetH / vh);
                const dw = vw * scale;
                const dh = vh * scale;
                ctx.drawImage(video, (targetW - dw) / 2, (targetH - dh) / 2, dw, dh);
                canvas.toBlob(async (blob) => {
                    if (!blob) { finish(null); return; }
                    finish(new Uint8Array(await blob.arrayBuffer()));
                }, 'image/jpeg', 0.8);
            } catch (_e) {
                finish(null);
            }
        };
        video.src = url;
    })
    """
)

package com.vakedit.core.mediaengine.audio

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.ExtractedAudioResult
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAssetExportPresetAppleM4A
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVFileTypeAppleM4A
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.tracksWithMediaType
import platform.CoreMedia.CMTimeGetSeconds
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import kotlin.coroutines.resume
import kotlin.math.roundToLong

/**
 * Offline iOS audio extractor using [AVAssetExportSession] (`AVAssetExportPresetAppleM4A`)
 * saving persistent `.m4a` files under `Documents/extracted_audio/`.
 */
@OptIn(ExperimentalForeignApi::class)
class IosAudioExtractor(
    private val assetResolver: OfflineAssetResolver
) : AudioExtractorPort {

    @Suppress("UNCHECKED_CAST")
    override suspend fun extractAudioFromVideo(
        sourceUri: String,
        outputId: String,
        title: String
    ): Result<ExtractedAudioResult> = withContext(Dispatchers.IO) {
        val asset = assetResolver.resolveAvAsset(sourceUri)
            ?: return@withContext Result.failure(IllegalStateException("Unable to load video asset"))

        val audioTracks = asset.tracksWithMediaType(AVMediaTypeAudio)
        if (audioTracks.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("This video has no audio track to extract."))
        }

        val durSec = CMTimeGetSeconds(asset.duration)
        val durationMs = if (durSec.isNaN() || durSec <= 0.0) 1_000L else (durSec * 1000.0).roundToLong().coerceAtLeast(200L)

        val docs = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String
            ?: return@withContext Result.failure(IllegalStateException("Documents directory unavailable"))

        val outDir = "$docs/extracted_audio"
        val fm = NSFileManager.defaultManager
        fm.createDirectoryAtPath(outDir, withIntermediateDirectories = true, attributes = null, error = null)

        val safeId = outputId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
        val outPath = "$outDir/extracted_${safeId}.m4a"
        fm.removeItemAtPath(outPath, error = null)
        val outUrl = NSURL.fileURLWithPath(outPath)

        val session = AVAssetExportSession.exportSessionWithAsset(
            asset = asset,
            presetName = AVAssetExportPresetAppleM4A
        ) ?: return@withContext Result.failure(IllegalStateException("Failed to initialize audio export session"))

        session.outputURL = outUrl
        session.outputFileType = AVFileTypeAppleM4A

        val success = suspendCancellableCoroutine { cont ->
            session.exportAsynchronouslyWithCompletionHandler {
                if (cont.isActive) {
                    cont.resume(session.status == AVAssetExportSessionStatusCompleted)
                }
            }
            cont.invokeOnCancellation {
                session.cancelExport()
            }
        }

        if (success) {
            Result.success(
                ExtractedAudioResult(
                    audioUri = outUrl.absoluteString ?: outPath,
                    durationMs = durationMs,
                    title = title
                )
            )
        } else {
            fm.removeItemAtPath(outPath, error = null)
            Result.failure(IllegalStateException(session.error?.localizedDescription ?: "Audio extraction failed"))
        }
    }
}

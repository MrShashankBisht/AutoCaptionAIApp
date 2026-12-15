package com.vakedit.core.mediaengine.asset

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAsset
import platform.AVFoundation.AVURLAsset
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToFile
import platform.Photos.PHAsset
import platform.Photos.PHImageManager
import platform.Photos.PHVideoRequestOptions
import platform.Photos.PHVideoRequestOptionsDeliveryModeHighQualityFormat
import platform.posix.memcpy
import kotlin.coroutines.resume

@OptIn(ExperimentalForeignApi::class)
actual class OfflineAssetResolver(
    private val delegate: BundledAssetDelegate? = null
) {
    actual suspend fun readAssetBytes(assetPath: String): ByteArray? = withContext(Dispatchers.IO) {
        delegate?.readBytes(assetPath)?.let { return@withContext it }

        if (assetPath.startsWith("file://")) {
            val url = NSURL.URLWithString(assetPath) ?: return@withContext null
            return@withContext NSData.dataWithContentsOfURL(url)?.toByteArray()
        }

        if (NSFileManager.defaultManager.fileExistsAtPath(assetPath)) {
            return@withContext NSData.dataWithContentsOfFile(assetPath)?.toByteArray()
        }

        val bundlePath = findInBundle(assetPath) ?: return@withContext null
        NSData.dataWithContentsOfFile(bundlePath)?.toByteArray()
    }

    actual suspend fun resolveLocalFileUri(assetPath: String): String? = withContext(Dispatchers.IO) {
        if (assetPath.startsWith("file://") || assetPath.startsWith("ph://")) {
            return@withContext assetPath
        }
        if (NSFileManager.defaultManager.fileExistsAtPath(assetPath)) {
            return@withContext NSURL.fileURLWithPath(assetPath).absoluteString
        }

        delegate?.resolveUri(assetPath)?.let { resolved ->
            if (resolved.startsWith("file://")) return@withContext resolved
        }

        findInBundle(assetPath)?.let { bundlePath ->
            return@withContext NSURL.fileURLWithPath(bundlePath).absoluteString
        }

        val bytes = readAssetBytes(assetPath) ?: return@withContext null
        val safeName = assetPath.replace('/', '_').replace('\\', '_')
        val tempDir = "${NSTemporaryDirectory()}vakedit_assets"
        NSFileManager.defaultManager.createDirectoryAtPath(
            path = tempDir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null
        )
        val outPath = "$tempDir/$safeName"
        if (!NSFileManager.defaultManager.fileExistsAtPath(outPath)) {
            bytes.toNSData().writeToFile(outPath, atomically = true)
        }
        NSURL.fileURLWithPath(outPath).absoluteString
    }

    internal suspend fun resolveAvAsset(sourceUri: String): AVAsset? {
        if (sourceUri.startsWith(PH_SCHEME)) {
            val localId = sourceUri.removePrefix(PH_SCHEME)
            return requestPhVideoAsset(localId)
        }
        val resolved = resolveLocalFileUri(sourceUri) ?: sourceUri
        val url = if (resolved.startsWith("file://")) {
            NSURL.URLWithString(resolved)
        } else {
            NSURL.fileURLWithPath(resolved)
        } ?: return null
        return AVURLAsset.URLAssetWithURL(url, options = null)
    }

    private suspend fun requestPhVideoAsset(localIdentifier: String): AVAsset? =
        suspendCancellableCoroutine { cont ->
            val fetchResult = PHAsset.fetchAssetsWithLocalIdentifiers(listOf(localIdentifier), null)
            val asset = fetchResult.firstObject as? PHAsset
            if (asset == null) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }
            val options = PHVideoRequestOptions().apply {
                networkAccessAllowed = false
                deliveryMode = PHVideoRequestOptionsDeliveryModeHighQualityFormat
            }
            val requestId = PHImageManager.defaultManager().requestAVAssetForVideo(
                asset = asset,
                options = options
            ) { avAsset, _, _ ->
                if (cont.isActive) cont.resume(avAsset)
            }
            cont.invokeOnCancellation {
                PHImageManager.defaultManager().cancelImageRequest(requestId)
            }
        }

    private fun findInBundle(assetPath: String): String? {
        val bundle = NSBundle.mainBundle
        val candidates = listOf(
            assetPath,
            "compose-resources/$assetPath",
            "compose-resources/composeResources/vakedit.core.designsystem.generated.resources/$assetPath",
            "composeResources/vakedit.core.designsystem.generated.resources/$assetPath"
        )
        for (candidate in candidates) {
            val direct = bundle.pathForResource(candidate, ofType = null)
            if (direct != null) return direct
        }
        return null
    }

    companion object {
        const val PH_SCHEME = "ph://"
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    val result = ByteArray(size)
    result.usePinned { pinned ->
        memcpy(pinned.addressOf(0), bytes, length)
    }
    return result
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

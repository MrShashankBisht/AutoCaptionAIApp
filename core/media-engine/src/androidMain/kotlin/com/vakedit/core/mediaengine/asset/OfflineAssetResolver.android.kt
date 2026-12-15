package com.vakedit.core.mediaengine.asset

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

actual class OfflineAssetResolver(
    private val context: Context,
    private val delegate: BundledAssetDelegate? = null
) {
    private val assetCacheDir: File by lazy {
        File(context.cacheDir, "vakedit_assets").apply { mkdirs() }
    }

    actual suspend fun readAssetBytes(assetPath: String): ByteArray? = withContext(Dispatchers.IO) {
        delegate?.readBytes(assetPath)?.let { return@withContext it }

        if (assetPath.startsWith("content://") || assetPath.startsWith("file://")) {
            return@withContext runCatching {
                context.contentResolver.openInputStream(Uri.parse(assetPath))?.use { it.readBytes() }
            }.getOrNull()
        }

        val directFile = File(assetPath)
        if (directFile.isFile) {
            return@withContext runCatching { directFile.readBytes() }.getOrNull()
        }

        val candidatePaths = listOf(
            assetPath,
            "composeResources/vakedit.core.designsystem.generated.resources/$assetPath",
            "composeResources/$assetPath"
        )
        for (candidate in candidatePaths) {
            val bytes = runCatching {
                context.assets.open(candidate).use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) return@withContext bytes
        }
        null
    }

    actual suspend fun resolveLocalFileUri(assetPath: String): String? = withContext(Dispatchers.IO) {
        if (assetPath.startsWith("content://") || assetPath.startsWith("file://")) {
            return@withContext assetPath
        }
        val directFile = File(assetPath)
        if (directFile.isFile) {
            return@withContext Uri.fromFile(directFile).toString()
        }

        delegate?.resolveUri(assetPath)?.let { resolved ->
            if (resolved.startsWith("file://") || resolved.startsWith("content://")) {
                return@withContext resolved
            }
        }

        val safeName = assetPath.replace('/', '_').replace('\\', '_')
        val cachedFile = File(assetCacheDir, safeName)
        if (cachedFile.isFile && cachedFile.length() > 0L) {
            return@withContext Uri.fromFile(cachedFile).toString()
        }

        val bytes = readAssetBytes(assetPath) ?: return@withContext null
        runCatching {
            FileOutputStream(cachedFile).use { it.write(bytes) }
            Uri.fromFile(cachedFile).toString()
        }.getOrNull()
    }
}

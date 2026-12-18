package com.vakedit.core.mediaengine.asset

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI

actual class OfflineAssetResolver(
    private val delegate: BundledAssetDelegate? = null
) {
    private val assetCacheDir: File by lazy {
        File(resolveCacheBaseDir(), "assets").apply { mkdirs() }
    }

    actual suspend fun readAssetBytes(assetPath: String): ByteArray? = withContext(Dispatchers.IO) {
        delegate?.readBytes(assetPath)?.let { return@withContext it }

        if (assetPath.startsWith("file://")) {
            return@withContext runCatching {
                File(URI(assetPath)).takeIf { it.isFile }?.readBytes()
            }.getOrNull()
        }

        val directFile = File(assetPath)
        if (directFile.isFile) {
            return@withContext runCatching { directFile.readBytes() }.getOrNull()
        }

        val candidates = listOf(
            assetPath,
            "composeResources/vakedit.core.designsystem.generated.resources/$assetPath",
            "composeResources/$assetPath"
        )
        val loader = OfflineAssetResolver::class.java.classLoader
        for (candidate in candidates) {
            val bytes = runCatching {
                loader?.getResourceAsStream(candidate)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null) return@withContext bytes
        }
        null
    }

    actual suspend fun resolveLocalFileUri(assetPath: String): String? = withContext(Dispatchers.IO) {
        if (assetPath.startsWith("file://")) {
            val file = runCatching { File(URI(assetPath)) }.getOrNull()
            if (file != null && file.isFile) return@withContext file.toURI().toString()
            return@withContext assetPath
        }
        val directFile = File(assetPath)
        if (directFile.isFile) {
            return@withContext directFile.toURI().toString()
        }

        val safeName = assetPath.replace('/', '_').replace('\\', '_')
        val cachedFile = File(assetCacheDir, safeName)
        if (cachedFile.isFile && cachedFile.length() > 0L) {
            return@withContext cachedFile.toURI().toString()
        }

        val bytes = readAssetBytes(assetPath) ?: return@withContext null
        runCatching {
            cachedFile.writeBytes(bytes)
            cachedFile.toURI().toString()
        }.getOrNull()
    }

    suspend fun resolveLocalFile(assetPath: String): File? {
        val uri = resolveLocalFileUri(assetPath) ?: return null
        return if (uri.startsWith("file://")) {
            runCatching { File(URI(uri)) }.getOrNull()
        } else {
            File(uri).takeIf { it.isFile }
        }
    }

    companion object {
        fun resolveCacheBaseDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val home = System.getProperty("user.home").orEmpty().ifBlank { "." }
            return when {
                os.contains("mac") -> File(home, "Library/Caches/VakEdit")
                os.contains("win") -> {
                    val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                        ?: File(home, "AppData/Local").absolutePath
                    File(localAppData, "VakEdit/Cache")
                }
                else -> {
                    val xdgCache = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(home, ".cache").absolutePath
                    File(xdgCache, "VakEdit")
                }
            }
        }

        fun resolveAppDataBaseDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val home = System.getProperty("user.home").orEmpty().ifBlank { "." }
            return when {
                os.contains("mac") -> File(home, "Library/Application Support/VakEdit")
                os.contains("win") -> {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                        ?: File(home, "AppData/Roaming").absolutePath
                    File(appData, "VakEdit")
                }
                else -> {
                    val xdgData = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(home, ".local/share").absolutePath
                    File(xdgData, "VakEdit")
                }
            }
        }
    }
}

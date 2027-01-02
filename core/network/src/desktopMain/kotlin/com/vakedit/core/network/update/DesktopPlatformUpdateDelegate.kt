package com.vakedit.core.network.update

import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateStatus
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.security.MessageDigest

internal class DesktopPlatformUpdateDelegate : PlatformUpdateDelegate {

    override val osSubTarget: String = run {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        when {
            os.contains("mac") -> "macos"
            os.contains("win") -> "windows"
            else -> "linux"
        }
    }

    private fun resolveUpdatesDir(): File {
        val home = System.getProperty("user.home").orEmpty().ifBlank { "." }
        val base = when (osSubTarget) {
            "macos" -> File(home, "Library/Caches/VakEdit/updates")
            "windows" -> File(System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() } ?: "$home/AppData/Local", "VakEdit/updates")
            else -> File(System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.cache", "VakEdit/updates")
        }
        base.mkdirs()
        return base
    }

    override suspend fun requiresExternalBrowserFallback(release: AppUpdateReleaseInfo): Boolean {
        val url = release.downloadUrl.orEmpty().lowercase()
        return url.isBlank() ||
            (!url.endsWith(".dmg") && !url.endsWith(".msi") && !url.endsWith(".exe") &&
                !url.endsWith(".deb") && !url.endsWith(".appimage") && !url.endsWith(".pkg"))
    }

    override suspend fun downloadAndVerifyPackage(
        httpClient: HttpClient,
        release: AppUpdateReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = release.downloadUrl?.takeIf { it.isNotBlank() }
                ?: error("Missing desktop update download URL")
            val dir = resolveUpdatesDir()
            val ext = url.substringBefore('?').substringAfterLast('.', "bin").lowercase()
            val targetFile = File(dir, "vakedit-${release.latestVersionCode}.$ext")
            val tempFile = File(dir, "vakedit-${release.latestVersionCode}.$ext.part")

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L

            httpClient.prepareGet(url).execute { response ->
                if (!response.status.isSuccess()) {
                    error("Download failed with HTTP ${response.status.value}")
                }
                val total = response.contentLength() ?: release.fileSizeBytes ?: 0L
                val channel = response.bodyAsChannel()
                val buffer = ByteArray(16 * 1024)

                tempFile.outputStream().use { out ->
                    while (!channel.isClosedForRead) {
                        val read = channel.readAvailable(buffer, 0, buffer.size)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                }
            }

            if (downloaded <= 0L) {
                tempFile.delete()
                error("Downloaded update file was empty")
            }

            val expectedSha = release.sha256?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            if (expectedSha != null) {
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (actualSha != expectedSha) {
                    tempFile.delete()
                    error("Update integrity verification failed (SHA-256 mismatch)")
                }
            }

            if (targetFile.exists()) targetFile.delete()
            check(tempFile.renameTo(targetFile) || tempFile.copyTo(targetFile, overwrite = true).also { tempFile.delete() }.exists()) {
                "Failed to finalize downloaded installer"
            }
            targetFile.absolutePath
        }
    }

    override suspend fun installOrOpenPackage(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<AppUpdateStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val file = localPackagePath?.let { File(it) }?.takeIf { it.isFile }
            if (file != null && Desktop.isDesktopSupported()) {
                val desktop = Desktop.getDesktop()
                when {
                    desktop.isSupported(Desktop.Action.OPEN) -> desktop.open(file)
                    desktop.isSupported(Desktop.Action.BROWSE_FILE_DIR) -> desktop.browseFileDirectory(file)
                    desktop.isSupported(Desktop.Action.BROWSE) -> {
                        val fallbackUrl = release.downloadUrl ?: release.storeUrl ?: error("No update URL")
                        desktop.browse(URI(fallbackUrl))
                    }
                    else -> error("Desktop installer launch unsupported on this OS")
                }
                AppUpdateStatus.Installing(release)
            } else {
                val targetUrl = release.downloadUrl ?: release.storeUrl ?: error("No update URL available")
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI(targetUrl))
                    AppUpdateStatus.UpToDate(
                        currentVersionName = release.latestVersionName,
                        currentVersionCode = release.latestVersionCode
                    )
                } else {
                    error("Browser launch unsupported on this desktop environment")
                }
            }
        }
    }

    override suspend fun completePendingUpdate(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<Unit> = installOrOpenPackage(release, localPackagePath).map {}
}

package com.vakedit.core.network.update

import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.UpdateDeliveryChannel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PlatformUpdateManifestDto(
    val latestVersionName: String,
    val latestVersionCode: Long,
    val minSupportedVersionCode: Long = 1L,
    val mandatory: Boolean = false,
    val releaseNotes: List<String> = emptyList(),
    val downloadUrl: String? = null,
    val macOsDownloadUrl: String? = null,
    val windowsDownloadUrl: String? = null,
    val linuxDownloadUrl: String? = null,
    val storeUrl: String? = null,
    val sha256: String? = null,
    val macOsSha256: String? = null,
    val windowsSha256: String? = null,
    val linuxSha256: String? = null,
    val fileSizeBytes: Long? = null,
    val publishedAtIso: String? = null
)

@Serializable
data class AppUpdateManifestDto(
    val schemaVersion: Int = 1,
    val environment: String = "production",
    val android: PlatformUpdateManifestDto? = null,
    val androidDev: PlatformUpdateManifestDto? = null,
    val androidStaging: PlatformUpdateManifestDto? = null,
    val desktop: PlatformUpdateManifestDto? = null,
    val ios: PlatformUpdateManifestDto? = null,
    val web: PlatformUpdateManifestDto? = null
)

@Serializable
data class GitHubReleaseAssetDto(
    val name: String,
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
    val digest: String? = null
)

@Serializable
data class GitHubLatestReleaseDto(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubReleaseAssetDto> = emptyList()
)

internal object AppUpdateManifestMapper {

    fun selectPlatformManifest(
        manifest: AppUpdateManifestDto,
        platformTarget: String,
        envName: String
    ): PlatformUpdateManifestDto? {
        return when (platformTarget.lowercase()) {
            "android" -> when (envName.lowercase()) {
                "development", "dev" -> manifest.androidDev ?: manifest.android
                "staging" -> manifest.androidStaging ?: manifest.android
                else -> manifest.android
            }
            "ios" -> manifest.ios
            "web" -> manifest.web
            else -> manifest.desktop
        }
    }

    fun toReleaseInfo(
        dto: PlatformUpdateManifestDto,
        platformTarget: String,
        osSubTarget: String
    ): AppUpdateReleaseInfo {
        val channel = when (platformTarget.lowercase()) {
            "android" -> UpdateDeliveryChannel.DIRECT_APK
            "ios" -> UpdateDeliveryChannel.APP_STORE
            "web" -> UpdateDeliveryChannel.PWA_SERVICE_WORKER
            else -> UpdateDeliveryChannel.DESKTOP_RELEASE
        }
        val resolvedDownload = when {
            platformTarget.equals("desktop", ignoreCase = true) && osSubTarget == "macos" ->
                dto.macOsDownloadUrl ?: dto.downloadUrl
            platformTarget.equals("desktop", ignoreCase = true) && osSubTarget == "windows" ->
                dto.windowsDownloadUrl ?: dto.downloadUrl
            platformTarget.equals("desktop", ignoreCase = true) && osSubTarget == "linux" ->
                dto.linuxDownloadUrl ?: dto.downloadUrl
            else -> dto.downloadUrl
        }
        val resolvedSha = when {
            platformTarget.equals("desktop", ignoreCase = true) && osSubTarget == "macos" ->
                dto.macOsSha256 ?: dto.sha256
            platformTarget.equals("desktop", ignoreCase = true) && osSubTarget == "windows" ->
                dto.windowsSha256 ?: dto.sha256
            platformTarget.equals("desktop", ignoreCase = true) && osSubTarget == "linux" ->
                dto.linuxSha256 ?: dto.sha256
            else -> dto.sha256
        }
        return AppUpdateReleaseInfo(
            latestVersionName = dto.latestVersionName,
            latestVersionCode = dto.latestVersionCode,
            minSupportedVersionCode = dto.minSupportedVersionCode,
            isMandatory = dto.mandatory,
            releaseNotes = dto.releaseNotes,
            downloadUrl = resolvedDownload,
            storeUrl = dto.storeUrl,
            sha256 = resolvedSha?.removePrefix("sha256:")?.lowercase(),
            fileSizeBytes = dto.fileSizeBytes,
            publishedAtIso = dto.publishedAtIso,
            channel = channel
        )
    }

    fun fromGitHubRelease(
        release: GitHubLatestReleaseDto,
        platformTarget: String,
        osSubTarget: String,
        envName: String
    ): AppUpdateReleaseInfo? {
        if (release.draft) return null
        val cleanTag = release.tagName.trim().removePrefix("v").removePrefix("V")
        val plusSplit = cleanTag.split('+', limit = 2)
        val versionName = plusSplit.first().substringBefore('-').ifBlank { cleanTag }
        val explicitCode = plusSplit.getOrNull(1)?.toLongOrNull()
        val parsedSemverCode = parseSemverTuple(versionName)?.let { (maj, min, patch) ->
            maj * 1_000_000L + min * 1_000L + patch
        } ?: return null
        val versionCode = explicitCode ?: parsedSemverCode

        val asset = pickGitHubAsset(release.assets, platformTarget, osSubTarget, envName)
        val notes = release.body.orEmpty()
            .lines()
            .map { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("• ") }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .take(6)

        val channel = when (platformTarget.lowercase()) {
            "android" -> UpdateDeliveryChannel.DIRECT_APK
            "ios" -> UpdateDeliveryChannel.APP_STORE
            "web" -> UpdateDeliveryChannel.PWA_SERVICE_WORKER
            else -> UpdateDeliveryChannel.DESKTOP_RELEASE
        }

        return AppUpdateReleaseInfo(
            latestVersionName = versionName,
            latestVersionCode = versionCode,
            minSupportedVersionCode = 1L,
            isMandatory = false,
            releaseNotes = notes,
            downloadUrl = asset?.browserDownloadUrl ?: release.htmlUrl,
            storeUrl = release.htmlUrl,
            sha256 = asset?.digest?.removePrefix("sha256:")?.lowercase(),
            fileSizeBytes = asset?.size?.takeIf { it > 0L },
            publishedAtIso = release.publishedAt,
            channel = channel
        )
    }

    private fun pickGitHubAsset(
        assets: List<GitHubReleaseAssetDto>,
        platformTarget: String,
        osSubTarget: String,
        envName: String
    ): GitHubReleaseAssetDto? {
        if (assets.isEmpty()) return null
        return when (platformTarget.lowercase()) {
            "android" -> {
                val envToken = when (envName.lowercase()) {
                    "development", "dev" -> "development"
                    "staging" -> "staging"
                    else -> "production"
                }
                assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) &&
                        it.name.contains(envToken, ignoreCase = true) &&
                        it.name.contains("release", ignoreCase = true)
                } ?: assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            }
            "desktop" -> when (osSubTarget) {
                "macos" -> assets.firstOrNull { it.name.endsWith(".dmg", ignoreCase = true) }
                "windows" -> assets.firstOrNull {
                    it.name.endsWith(".msi", ignoreCase = true) || it.name.endsWith(".exe", ignoreCase = true)
                }
                else -> assets.firstOrNull {
                    it.name.endsWith(".deb", ignoreCase = true) || it.name.endsWith(".AppImage", ignoreCase = true)
                }
            }
            else -> null
        }
    }

    fun isUpdateNewer(
        candidateVersionName: String,
        candidateVersionCode: Long,
        currentVersionName: String,
        currentVersionCode: Long
    ): Boolean {
        val candidateSemver = parseSemverTuple(candidateVersionName)
        val currentSemver = parseSemverTuple(currentVersionName)
        if (candidateSemver != null && currentSemver != null) {
            val cmp = compareSemver(candidateSemver, currentSemver)
            if (cmp != 0) return cmp > 0
            // Same semver string (e.g. both "1.0.0"): only update if candidate has an explicit higher versionCode
            return candidateVersionCode > currentVersionCode &&
                candidateVersionCode != semverAsLong(candidateSemver)
        }
        return candidateVersionCode > currentVersionCode
    }

    private fun semverAsLong(t: Triple<Long, Long, Long>): Long =
        t.first * 1_000_000L + t.second * 1_000L + t.third

    private fun parseSemverTuple(raw: String): Triple<Long, Long, Long>? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        val parts = cleaned.split('.')
        if (parts.isEmpty()) return null
        val major = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val minor = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val patch = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        return Triple(major, minor, patch)
    }

    private fun compareSemver(a: Triple<Long, Long, Long>, b: Triple<Long, Long, Long>): Int {
        if (a.first != b.first) return a.first.compareTo(b.first)
        if (a.second != b.second) return a.second.compareTo(b.second)
        return a.third.compareTo(b.third)
    }
}

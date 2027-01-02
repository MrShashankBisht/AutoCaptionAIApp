package com.vakedit.core.network.update

import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateStatus
import io.ktor.client.HttpClient
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

internal class IosPlatformUpdateDelegate : PlatformUpdateDelegate {
    override val osSubTarget: String = "ios"

    override suspend fun requiresExternalBrowserFallback(release: AppUpdateReleaseInfo): Boolean = true

    override suspend fun downloadAndVerifyPackage(
        httpClient: HttpClient,
        release: AppUpdateReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<String> = Result.failure(UnsupportedOperationException("iOS updates use the App Store"))

    override suspend fun installOrOpenPackage(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<AppUpdateStatus> = runCatching {
        val rawUrl = release.storeUrl?.takeIf { it.isNotBlank() }
            ?: release.downloadUrl?.takeIf { it.isNotBlank() }
            ?: error("App Store URL unavailable")
        val nsUrl = NSURL.URLWithString(rawUrl) ?: error("Invalid App Store URL: $rawUrl")
        UIApplication.sharedApplication.openURL(nsUrl, emptyMap<Any?, Any?>(), null)
        AppUpdateStatus.UpToDate(
            currentVersionName = release.latestVersionName,
            currentVersionCode = release.latestVersionCode
        )
    }

    override suspend fun completePendingUpdate(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<Unit> = installOrOpenPackage(release, localPackagePath).map {}
}

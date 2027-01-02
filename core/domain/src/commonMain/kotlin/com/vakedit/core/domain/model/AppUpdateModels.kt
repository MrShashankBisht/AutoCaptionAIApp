package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Distribution channel used by the in-app auto-updater for the active platform/build.
 */
@Serializable
enum class UpdateDeliveryChannel {
    GOOGLE_PLAY,
    DIRECT_APK,
    DESKTOP_RELEASE,
    APP_STORE,
    PWA_SERVICE_WORKER
}

/**
 * Normalized release metadata describing an available update for the active platform.
 */
@Serializable
data class AppUpdateReleaseInfo(
    val latestVersionName: String,
    val latestVersionCode: Long,
    val minSupportedVersionCode: Long = 1L,
    val isMandatory: Boolean = false,
    val releaseNotes: List<String> = emptyList(),
    val downloadUrl: String? = null,
    val storeUrl: String? = null,
    val sha256: String? = null,
    val fileSizeBytes: Long? = null,
    val publishedAtIso: String? = null,
    val channel: UpdateDeliveryChannel = UpdateDeliveryChannel.DIRECT_APK
)

/**
 * Lifecycle state of VakEdit's in-app auto-update check, download, verification, and installation.
 */
sealed interface AppUpdateStatus {
    data object Idle : AppUpdateStatus

    data object Checking : AppUpdateStatus

    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Long,
        val checkedAtEpochMs: Long? = null
    ) : AppUpdateStatus

    data class UpdateAvailable(
        val release: AppUpdateReleaseInfo,
        val isMandatory: Boolean,
        val requiresExternalBrowserOnly: Boolean = false
    ) : AppUpdateStatus

    data class Downloading(
        val release: AppUpdateReleaseInfo,
        val progress: Float,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L
    ) : AppUpdateStatus

    data class ReadyToInstall(
        val release: AppUpdateReleaseInfo,
        val localPackagePath: String? = null,
        val requiresAppRestart: Boolean = false
    ) : AppUpdateStatus

    data class Installing(
        val release: AppUpdateReleaseInfo
    ) : AppUpdateStatus

    data class PermissionRequired(
        val release: AppUpdateReleaseInfo,
        val message: String
    ) : AppUpdateStatus

    data class Failed(
        val message: String,
        val canRetry: Boolean = true,
        val release: AppUpdateReleaseInfo? = null
    ) : AppUpdateStatus
}

/**
 * Immutable UI/domain state exposed by [com.vakedit.core.domain.port.AppUpdatePort].
 */
data class AppUpdateState(
    val currentVersionName: String = "1.0.0",
    val currentVersionCode: Long = 1L,
    val platformTarget: String = "desktop",
    val status: AppUpdateStatus = AppUpdateStatus.Idle,
    val isModalVisible: Boolean = false,
    val isBannerDismissed: Boolean = false,
    val lastCheckedAtEpochMs: Long? = null
) {
    val activeRelease: AppUpdateReleaseInfo?
        get() = when (val s = status) {
            is AppUpdateStatus.UpdateAvailable -> s.release
            is AppUpdateStatus.Downloading -> s.release
            is AppUpdateStatus.ReadyToInstall -> s.release
            is AppUpdateStatus.Installing -> s.release
            is AppUpdateStatus.PermissionRequired -> s.release
            is AppUpdateStatus.Failed -> s.release
            else -> null
        }

    val isMandatoryUpdate: Boolean
        get() = when (val s = status) {
            is AppUpdateStatus.UpdateAvailable -> s.isMandatory
            is AppUpdateStatus.Downloading -> s.release.isMandatory || currentVersionCode < s.release.minSupportedVersionCode
            is AppUpdateStatus.ReadyToInstall -> s.release.isMandatory || currentVersionCode < s.release.minSupportedVersionCode
            is AppUpdateStatus.Installing -> s.release.isMandatory || currentVersionCode < s.release.minSupportedVersionCode
            is AppUpdateStatus.PermissionRequired -> s.release.isMandatory || currentVersionCode < s.release.minSupportedVersionCode
            else -> false
        }
}

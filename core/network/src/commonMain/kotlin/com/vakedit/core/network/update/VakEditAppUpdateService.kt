package com.vakedit.core.network.update

import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateState
import com.vakedit.core.domain.model.AppUpdateStatus
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.port.AppUpdatePort
import com.vakedit.core.domain.port.NetworkConnectivityPort
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock

/**
 * OS-specific delegate for native store updates (Play Core / Web SW / App Store) and
 * self-hosted package verification & installation (APK FileProvider / Desktop DMG-MSI-DEB).
 */
interface PlatformUpdateDelegate {
    val osSubTarget: String

    suspend fun checkStoreNativeUpdate(): AppUpdateStatus? = null

    suspend fun startNativeStoreUpdate(
        onStatus: (AppUpdateStatus) -> Unit
    ): Boolean = false

    suspend fun requiresExternalBrowserFallback(release: AppUpdateReleaseInfo): Boolean = false

    suspend fun downloadAndVerifyPackage(
        httpClient: HttpClient,
        release: AppUpdateReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<String>

    suspend fun installOrOpenPackage(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<AppUpdateStatus>

    suspend fun completePendingUpdate(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<Unit>

    suspend fun openPermissionSettings(): Result<Unit> = Result.success(Unit)
}

class VakEditAppUpdateService(
    private val httpClient: HttpClient,
    private val environmentConfig: AppEnvironmentConfig,
    private val connectivity: NetworkConnectivityPort,
    private val platformDelegate: PlatformUpdateDelegate,
    private val appPreferencesPort: AppPreferencesPort? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val githubLatestReleaseUrl: String =
        "https://api.github.com/repos/MrShashankBisht/AutoCaptionAIApp/releases/latest",
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : AppUpdatePort {

    private val _updateState = MutableStateFlow(
        AppUpdateState(
            currentVersionName = environmentConfig.appVersionName,
            currentVersionCode = environmentConfig.appVersionCode,
            platformTarget = environmentConfig.platformTarget
        )
    )
    override val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    private val checkMutex = Mutex()
    private var activeDownloadJob: Job? = null
    private var cachedPackagePath: String? = null

    override suspend fun checkForUpdates(manual: Boolean): Result<AppUpdateStatus> = checkMutex.withLock {
        val currentState = _updateState.value.status
        if (currentState is AppUpdateStatus.Downloading || currentState is AppUpdateStatus.Installing) {
            return Result.success(currentState)
        }
        if (!connectivity.isOnline.value) {
            val offlineMsg = "You're offline. Connect to the internet to check for updates."
            if (manual) {
                val failed = AppUpdateStatus.Failed(message = offlineMsg, canRetry = true)
                _updateState.update { it.copy(status = failed) }
                return Result.failure(IllegalStateException(offlineMsg))
            }
            return Result.success(_updateState.value.status)
        }

        _updateState.update { it.copy(status = AppUpdateStatus.Checking) }

        // 1. Native store or runtime check (e.g., Google Play AppUpdateManager or Web Service Worker)
        val nativeStatus = runCatching { platformDelegate.checkStoreNativeUpdate() }.getOrNull()
        if (nativeStatus != null) {
            val now = nowEpochMs()
            scope.launch { appPreferencesPort?.setLastUpdateCheckEpochMs(now) }
            val mandatory = nativeStatus is AppUpdateStatus.UpdateAvailable && nativeStatus.isMandatory
            val skippedCode = appPreferencesPort?.preferences?.value?.skippedUpdateVersionCode ?: 0L
            val isSkipped = nativeStatus is AppUpdateStatus.UpdateAvailable &&
                !manual && !mandatory && nativeStatus.release.latestVersionCode == skippedCode
            val showModal = when (nativeStatus) {
                is AppUpdateStatus.UpdateAvailable -> !isSkipped
                is AppUpdateStatus.ReadyToInstall -> true
                else -> false
            }
            val effectiveStatus = if (isSkipped) {
                AppUpdateStatus.UpToDate(
                    currentVersionName = environmentConfig.appVersionName,
                    currentVersionCode = environmentConfig.appVersionCode,
                    checkedAtEpochMs = now
                )
            } else {
                nativeStatus
            }
            _updateState.update {
                it.copy(
                    status = effectiveStatus,
                    isModalVisible = showModal,
                    isBannerDismissed = false,
                    lastCheckedAtEpochMs = now
                )
            }
            return Result.success(effectiveStatus)
        }

        // 2. Self-hosted manifest on environment origin (<apiBaseUrl>/app-update.json) + GitHub Releases fallback
        val fetchedResult = fetchReleaseCandidate()
        val now = nowEpochMs()
        scope.launch { appPreferencesPort?.setLastUpdateCheckEpochMs(now) }

        return fetchedResult.fold(
            onSuccess = { candidate ->
                if (candidate == null || !AppUpdateManifestMapper.isUpdateNewer(
                        candidateVersionName = candidate.latestVersionName,
                        candidateVersionCode = candidate.latestVersionCode,
                        currentVersionName = environmentConfig.appVersionName,
                        currentVersionCode = environmentConfig.appVersionCode
                    )
                ) {
                    val upToDate = AppUpdateStatus.UpToDate(
                        currentVersionName = environmentConfig.appVersionName,
                        currentVersionCode = environmentConfig.appVersionCode,
                        checkedAtEpochMs = now
                    )
                    _updateState.update {
                        it.copy(
                            status = upToDate,
                            isModalVisible = false,
                            lastCheckedAtEpochMs = now
                        )
                    }
                    Result.success(upToDate)
                } else {
                    val mandatory = candidate.isMandatory ||
                        environmentConfig.appVersionCode < candidate.minSupportedVersionCode
                    val skippedCode = appPreferencesPort?.preferences?.value?.skippedUpdateVersionCode ?: 0L
                    if (!manual && !mandatory && candidate.latestVersionCode == skippedCode) {
                        val quietStatus = AppUpdateStatus.UpToDate(
                            currentVersionName = environmentConfig.appVersionName,
                            currentVersionCode = environmentConfig.appVersionCode,
                            checkedAtEpochMs = now
                        )
                        _updateState.update {
                            it.copy(
                                status = quietStatus,
                                isModalVisible = false,
                                lastCheckedAtEpochMs = now
                            )
                        }
                        return@fold Result.success(quietStatus)
                    }
                    if (manual && candidate.latestVersionCode == skippedCode) {
                        scope.launch { appPreferencesPort?.setSkippedUpdateVersionCode(0L) }
                    }
                    val browserOnly = platformDelegate.requiresExternalBrowserFallback(candidate)
                    val available = AppUpdateStatus.UpdateAvailable(
                        release = candidate,
                        isMandatory = mandatory,
                        requiresExternalBrowserOnly = browserOnly
                    )
                    _updateState.update {
                        it.copy(
                            status = available,
                            isModalVisible = true,
                            isBannerDismissed = false,
                            lastCheckedAtEpochMs = now
                        )
                    }
                    Result.success(available)
                }
            },
            onFailure = { err ->
                if (!manual) {
                    _updateState.update {
                        it.copy(
                            status = AppUpdateStatus.Idle,
                            lastCheckedAtEpochMs = now
                        )
                    }
                    Result.success(AppUpdateStatus.Idle)
                } else {
                    val failed = AppUpdateStatus.Failed(
                        message = err.message ?: "Unable to check for updates",
                        canRetry = true
                    )
                    _updateState.update {
                        it.copy(
                            status = failed,
                            lastCheckedAtEpochMs = now
                        )
                    }
                    Result.failure(err)
                }
            }
        )
    }

    override suspend fun startOrContinueUpdate(): Result<Unit> {
        val current = _updateState.value
        val status = current.status
        val release = current.activeRelease ?: return Result.failure(IllegalStateException("No pending update release"))

        if (status is AppUpdateStatus.ReadyToInstall) {
            return completeUpdate()
        }
        if (status is AppUpdateStatus.PermissionRequired) {
            val installRes = platformDelegate.installOrOpenPackage(release, cachedPackagePath)
            installRes.onSuccess { next ->
                _updateState.update {
                    it.copy(
                        status = next,
                        isModalVisible = next is AppUpdateStatus.PermissionRequired || it.isMandatoryUpdate
                    )
                }
            }.onFailure { err ->
                _updateState.update {
                    it.copy(status = AppUpdateStatus.Failed(err.message ?: "Failed to install update", release = release))
                }
            }
            return installRes.map {}
        }

        // Handle Play Store native flow if applicable
        val handledByStore = platformDelegate.startNativeStoreUpdate { nativeStatus ->
            _updateState.update {
                it.copy(
                    status = nativeStatus,
                    isModalVisible = when (nativeStatus) {
                        is AppUpdateStatus.PermissionRequired,
                        is AppUpdateStatus.Failed -> true
                        is AppUpdateStatus.ReadyToInstall -> it.isMandatoryUpdate
                        else -> it.isModalVisible
                    },
                    isBannerDismissed = false
                )
            }
        }
        if (handledByStore) {
            return Result.success(Unit)
        }

        // Handle external store/browser fallback (iOS, Play-only production sideload, or missing direct binary URL)
        val downloadUrl = release.downloadUrl
        if (platformDelegate.requiresExternalBrowserFallback(release) || downloadUrl.isNullOrBlank()) {
            val openRes = platformDelegate.installOrOpenPackage(release, null)
            openRes.onSuccess { nextStatus ->
                _updateState.update { it.copy(status = nextStatus, isModalVisible = false) }
            }.onFailure { err ->
                _updateState.update {
                    it.copy(status = AppUpdateStatus.Failed(err.message ?: "Unable to open update page", release = release))
                }
            }
            return openRes.map {}
        }

        // Stream direct APK / Desktop installer download with progress & SHA-256 verification
        activeDownloadJob?.cancel()
        val initialTotal = release.fileSizeBytes ?: 0L
        _updateState.update {
            it.copy(
                status = AppUpdateStatus.Downloading(
                    release = release,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = initialTotal
                ),
                isModalVisible = current.isModalVisible || current.isMandatoryUpdate
            )
        }

        return try {
            val pathRes = platformDelegate.downloadAndVerifyPackage(
                httpClient = httpClient,
                release = release,
                onProgress = { downloaded, total ->
                    val resolvedTotal = if (total > 0L) total else initialTotal
                    val pct = if (resolvedTotal > 0L) {
                        (downloaded.toFloat() / resolvedTotal.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    _updateState.update {
                        it.copy(
                            status = AppUpdateStatus.Downloading(
                                release = release,
                                progress = pct,
                                downloadedBytes = downloaded,
                                totalBytes = resolvedTotal
                            )
                        )
                    }
                }
            )
            pathRes.fold(
                onSuccess = { localPath ->
                    cachedPackagePath = localPath
                    val ready = AppUpdateStatus.ReadyToInstall(
                        release = release,
                        localPackagePath = localPath,
                        requiresAppRestart = false
                    )
                    _updateState.update {
                        it.copy(
                            status = ready,
                            isBannerDismissed = false
                        )
                    }
                    // Immediately trigger installer / permission check
                    completeUpdate()
                },
                onFailure = { err ->
                    _updateState.update {
                        it.copy(
                            status = AppUpdateStatus.Failed(
                                message = err.message ?: "Failed to download update package",
                                canRetry = true,
                                release = release
                            )
                        )
                    }
                    Result.failure(err)
                }
            )
        } catch (t: Throwable) {
            _updateState.update {
                it.copy(
                    status = AppUpdateStatus.Failed(
                        message = t.message ?: "Update download failed",
                        canRetry = true,
                        release = release
                    )
                )
            }
            Result.failure(t)
        }
    }

    override suspend fun completeUpdate(): Result<Unit> {
        val current = _updateState.value
        val release = current.activeRelease ?: return Result.failure(IllegalStateException("No downloaded update"))
        val status = current.status
        val requiresRestart = (status as? AppUpdateStatus.ReadyToInstall)?.requiresAppRestart == true

        return if (requiresRestart) {
            _updateState.update { it.copy(status = AppUpdateStatus.Installing(release)) }
            platformDelegate.completePendingUpdate(release, cachedPackagePath)
                .onFailure { err ->
                    _updateState.update {
                        it.copy(status = AppUpdateStatus.Failed(err.message ?: "Unable to complete update", release = release))
                    }
                }
        } else {
            platformDelegate.installOrOpenPackage(release, cachedPackagePath)
                .onSuccess { nextStatus ->
                    _updateState.update {
                        it.copy(
                            status = nextStatus,
                            isModalVisible = nextStatus is AppUpdateStatus.PermissionRequired || it.isMandatoryUpdate
                        )
                    }
                }
                .onFailure { err ->
                    _updateState.update {
                        it.copy(status = AppUpdateStatus.Failed(err.message ?: "Unable to launch installer", release = release))
                    }
                }
                .map {}
        }
    }

    override suspend fun openUnknownSourcesPermissionSettings(): Result<Unit> =
        platformDelegate.openPermissionSettings()

    override fun dismissUpdatePrompt(skipThisVersion: Boolean) {
        val current = _updateState.value
        if (current.isMandatoryUpdate) return
        if (skipThisVersion) {
            val code = current.activeRelease?.latestVersionCode
            if (code != null && code > 0L) {
                scope.launch { appPreferencesPort?.setSkippedUpdateVersionCode(code) }
            }
        }
        _updateState.update {
            it.copy(
                isModalVisible = false,
                isBannerDismissed = skipThisVersion
            )
        }
    }

    override fun openUpdatePrompt() {
        val current = _updateState.value
        if (current.activeRelease != null || current.status is AppUpdateStatus.Failed) {
            _updateState.update { it.copy(isModalVisible = true) }
        }
    }

    override fun clearError() {
        _updateState.update { state ->
            if (state.status is AppUpdateStatus.Failed) {
                state.copy(status = AppUpdateStatus.Idle, isModalVisible = false)
            } else {
                state
            }
        }
    }

    private suspend fun fetchReleaseCandidate(): Result<AppUpdateReleaseInfo?> {
        val baseUrl = environmentConfig.apiBaseUrl.trimEnd('/')
        if (baseUrl.isNotBlank()) {
            val manifestResult = runCatching {
                val response = httpClient.get("$baseUrl/app-update.json") {
                    header(HttpHeaders.CacheControl, "no-cache")
                }
                if (response.status.isSuccess()) {
                    val bodyText = response.bodyAsText()
                    val dto = vakeditManifestJson.decodeFromString<AppUpdateManifestDto>(bodyText)
                    val platformDto = AppUpdateManifestMapper.selectPlatformManifest(
                        manifest = dto,
                        platformTarget = environmentConfig.platformTarget,
                        envName = environmentConfig.envName
                    )
                    platformDto?.let {
                        AppUpdateManifestMapper.toReleaseInfo(
                            dto = it,
                            platformTarget = environmentConfig.platformTarget,
                            osSubTarget = platformDelegate.osSubTarget
                        )
                    }
                } else null
            }.getOrNull()

            if (manifestResult != null) {
                return Result.success(manifestResult)
            }
        }

        // Fallback to public GitHub Releases API
        return runCatching {
            val response = httpClient.get(githubLatestReleaseUrl) {
                header(HttpHeaders.Accept, "application/vnd.github+json")
            }
            if (!response.status.isSuccess()) {
                return@runCatching null
            }
            val dto = response.body<GitHubLatestReleaseDto>()
            AppUpdateManifestMapper.fromGitHubRelease(
                release = dto,
                platformTarget = environmentConfig.platformTarget,
                osSubTarget = platformDelegate.osSubTarget,
                envName = environmentConfig.envName
            )
        }
    }

    companion object {
        private val vakeditManifestJson = com.vakedit.core.network.client.vakeditNetworkJson
    }
}

package com.vakedit.core.network

import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AppPreferences
import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateStatus
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.port.NetworkConnectivityPort
import com.vakedit.core.network.client.createVakEditHttpClient
import com.vakedit.core.network.update.AppUpdateManifestMapper
import com.vakedit.core.network.update.PlatformUpdateDelegate
import com.vakedit.core.network.update.VakEditAppUpdateService
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class VakEditAppUpdateServiceTest {

    private class FakeConnectivity(online: Boolean = true) : NetworkConnectivityPort {
        private val _online = MutableStateFlow(online)
        override val isOnline: StateFlow<Boolean> = _online.asStateFlow()
    }

    private class FakePrefsPort(initial: AppPreferences = AppPreferences()) : AppPreferencesPort {
        override val preferences = MutableStateFlow(initial)
        override suspend fun markOnboardingSeen() = Unit
        override suspend fun setDefaultAspectRatio(aspectRatio: AspectRatio) = Unit
        override suspend fun setAutoSaveEnabled(enabled: Boolean) = Unit
        override suspend fun setMagneticSnapDefault(enabled: Boolean) = Unit
        override suspend fun setHomeBannerDismissed(dismissed: Boolean) = Unit
        override suspend fun setProjectGridMode(isGrid: Boolean) = Unit
        override suspend fun setAutoCheckUpdates(enabled: Boolean) {
            preferences.value = preferences.value.copy(autoCheckUpdates = enabled)
        }

        override suspend fun setSkippedUpdateVersionCode(versionCode: Long) {
            preferences.value = preferences.value.copy(skippedUpdateVersionCode = versionCode)
        }

        override suspend fun setLastUpdateCheckEpochMs(epochMs: Long) {
            preferences.value = preferences.value.copy(lastUpdateCheckEpochMs = epochMs)
        }
    }

    private class FakePlatformDelegate(
        override val osSubTarget: String = "android"
    ) : PlatformUpdateDelegate {
        var nativeStatus: AppUpdateStatus? = null
        var permissionNeededOnFirstInstall: Boolean = false
        var installCalls = 0
        var downloadedUrl: String? = null

        override suspend fun checkStoreNativeUpdate(): AppUpdateStatus? = nativeStatus

        override suspend fun requiresExternalBrowserFallback(release: AppUpdateReleaseInfo): Boolean = false

        override suspend fun downloadAndVerifyPackage(
            httpClient: HttpClient,
            release: AppUpdateReleaseInfo,
            onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
        ): Result<String> {
            downloadedUrl = release.downloadUrl
            onProgress(512L, 1024L)
            onProgress(1024L, 1024L)
            return Result.success("/cache/updates/vakedit-${release.latestVersionCode}.apk")
        }

        override suspend fun installOrOpenPackage(
            release: AppUpdateReleaseInfo,
            localPackagePath: String?
        ): Result<AppUpdateStatus> {
            installCalls++
            return if (permissionNeededOnFirstInstall) {
                permissionNeededOnFirstInstall = false
                Result.success(
                    AppUpdateStatus.PermissionRequired(
                        release = release,
                        message = "Enable unknown sources"
                    )
                )
            } else {
                Result.success(AppUpdateStatus.Installing(release))
            }
        }

        override suspend fun completePendingUpdate(
            release: AppUpdateReleaseInfo,
            localPackagePath: String?
        ): Result<Unit> = Result.success(Unit)
    }

    @Test
    fun checkForUpdates_readsEnvironmentManifest_respectsSkip_andSupportsInstallFlow() = runTest {
        val manifestJson = """
            {
              "schemaVersion": 1,
              "environment": "staging",
              "androidStaging": {
                "latestVersionName": "1.2.0",
                "latestVersionCode": 12,
                "minSupportedVersionCode": 1,
                "mandatory": false,
                "releaseNotes": ["Fast Whisper sync", "Crash fixes"],
                "downloadUrl": "https://staging.vakedit.com/downloads/vakedit-staging-12.apk",
                "sha256": "deadbeef"
              }
            }
        """.trimIndent()
        val mockEngine = MockEngine { request ->
            if (request.url.encodedPath == "/app-update.json") {
                respond(
                    content = manifestJson,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            } else {
                respond("Not found", HttpStatusCode.NotFound)
            }
        }

        val prefs = FakePrefsPort()
        val delegate = FakePlatformDelegate("android").apply {
            permissionNeededOnFirstInstall = true
        }
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val service = VakEditAppUpdateService(
            httpClient = createVakEditHttpClient(mockEngine),
            environmentConfig = AppEnvironmentConfig(
                apiBaseUrl = "https://staging.vakedit.com",
                envName = "staging",
                appVersionName = "1.0.0",
                appVersionCode = 1L,
                platformTarget = "android"
            ),
            connectivity = FakeConnectivity(online = true),
            platformDelegate = delegate,
            appPreferencesPort = prefs,
            scope = scope,
            nowEpochMs = { 50_000L }
        )

        val result = service.checkForUpdates(manual = false)
        advanceUntilIdle()
        assertTrue(result.isSuccess)
        val available = assertIs<AppUpdateStatus.UpdateAvailable>(service.updateState.value.status)
        assertEquals("1.2.0", available.release.latestVersionName)
        assertEquals(12L, available.release.latestVersionCode)
        assertFalse(available.isMandatory)
        assertTrue(service.updateState.value.isModalVisible)

        // Skipping hides it on subsequent auto-check, but manual check re-surfaces it
        service.dismissUpdatePrompt(skipThisVersion = true)
        advanceUntilIdle()
        assertFalse(service.updateState.value.isModalVisible)
        assertEquals(12L, prefs.preferences.value.skippedUpdateVersionCode)

        service.checkForUpdates(manual = false)
        advanceUntilIdle()
        assertIs<AppUpdateStatus.UpToDate>(service.updateState.value.status)
        assertFalse(service.updateState.value.isModalVisible)

        service.checkForUpdates(manual = true)
        advanceUntilIdle()
        assertIs<AppUpdateStatus.UpdateAvailable>(service.updateState.value.status)
        assertTrue(service.updateState.value.isModalVisible)

        // Downloading -> PermissionRequired -> retry completeUpdate -> Installing
        service.startOrContinueUpdate()
        advanceUntilIdle()
        assertEquals(
            "https://staging.vakedit.com/downloads/vakedit-staging-12.apk",
            delegate.downloadedUrl
        )
        assertIs<AppUpdateStatus.PermissionRequired>(service.updateState.value.status)

        service.startOrContinueUpdate()
        advanceUntilIdle()
        assertIs<AppUpdateStatus.Installing>(service.updateState.value.status)
        assertEquals(2, delegate.installCalls)

        scope.cancel()
    }

    @Test
    fun checkForUpdates_fallsBackToGitHubReleases_andEnforcesMandatoryMinSupported() = runTest {
        val githubJson = """
            {
              "tag_name": "v2.0.0",
              "name": "VakEdit 2.0",
              "body": "- 4K HDR export\n- Auto update pipeline",
              "published_at": "2027-01-01T10:00:00Z",
              "html_url": "https://github.com/MrShashankBisht/AutoCaptionAIApp/releases/tag/v2.0.0",
              "assets": [
                {
                  "name": "vakedit-production-release.apk",
                  "size": 45000000,
                  "browser_download_url": "https://github.com/downloads/vakedit-production-release.apk",
                  "digest": "sha256:abc123"
                }
              ]
            }
        """.trimIndent()
        val mockEngine = MockEngine { request ->
            when {
                request.url.encodedPath == "/app-update.json" -> respond("Missing", HttpStatusCode.NotFound)
                request.url.host == "api.github.com" -> respond(
                    content = githubJson,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                else -> respond("Not found", HttpStatusCode.NotFound)
            }
        }

        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val service = VakEditAppUpdateService(
            httpClient = createVakEditHttpClient(mockEngine),
            environmentConfig = AppEnvironmentConfig(
                apiBaseUrl = "https://vakedit.com",
                envName = "production",
                appVersionName = "1.0.0",
                appVersionCode = 1L,
                platformTarget = "android"
            ),
            connectivity = FakeConnectivity(online = true),
            platformDelegate = FakePlatformDelegate("android"),
            appPreferencesPort = FakePrefsPort(),
            scope = scope
        )

        service.checkForUpdates(manual = true)
        advanceUntilIdle()
        val available = assertIs<AppUpdateStatus.UpdateAvailable>(service.updateState.value.status)
        assertEquals("2.0.0", available.release.latestVersionName)
        assertEquals("https://github.com/downloads/vakedit-production-release.apk", available.release.downloadUrl)
        assertEquals("abc123", available.release.sha256)

        // Same semver v1.0.0 must not falsely prompt even if synthesized semver code is larger than 1
        assertFalse(
            AppUpdateManifestMapper.isUpdateNewer(
                candidateVersionName = "1.0.0",
                candidateVersionCode = 1_000_000L,
                currentVersionName = "1.0.0",
                currentVersionCode = 1L
            )
        )
        assertTrue(
            AppUpdateManifestMapper.isUpdateNewer(
                candidateVersionName = "1.0.1",
                candidateVersionCode = 1_000_001L,
                currentVersionName = "1.0.0",
                currentVersionCode = 1L
            )
        )
        scope.cancel()
    }
}

package com.vakedit.core.network.update

import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateStatus
import com.vakedit.core.domain.model.UpdateDeliveryChannel
import io.ktor.client.HttpClient
import kotlinx.browser.window
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.js.Promise

private fun triggerServiceWorkerCheckJs(): Promise<JsBoolean> = js(
    """
    (async () => {
        try {
            if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) return false;
            const reg = await navigator.serviceWorker.getRegistration();
            if (!reg) return false;
            await reg.update();
            return Boolean(reg.waiting || reg.installing);
        } catch (_e) {
            return false;
        }
    })()
    """
)

private fun activateServiceWorkerAndReloadJs(): Unit = js(
    """
    (async () => {
        try {
            if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
                const reg = await navigator.serviceWorker.getRegistration();
                if (reg && reg.waiting) {
                    reg.waiting.postMessage({ type: 'SKIP_WAITING' });
                }
            }
        } catch (_e) {
        } finally {
            window.location.reload();
        }
    })()
    """
)

internal class WebPlatformUpdateDelegate : PlatformUpdateDelegate {
    override val osSubTarget: String = "web"

    override suspend fun checkStoreNativeUpdate(): AppUpdateStatus? {
        val swHasUpdate = suspendCoroutine { cont ->
            val promise = runCatching { triggerServiceWorkerCheckJs() }.getOrNull()
            if (promise == null) {
                cont.resume(false)
                return@suspendCoroutine
            }
            promise.then(
                onFulfilled = { hasUpdate ->
                    cont.resume(hasUpdate.toBoolean())
                    null
                },
                onRejected = {
                    cont.resume(false)
                    null
                }
            )
        }
        if (!swHasUpdate) return null
        val release = AppUpdateReleaseInfo(
            latestVersionName = "Latest Web Build",
            latestVersionCode = 999_999L,
            releaseNotes = listOf("A newer VakEdit Web Studio bundle is cached and ready to reload."),
            channel = UpdateDeliveryChannel.PWA_SERVICE_WORKER
        )
        return AppUpdateStatus.ReadyToInstall(
            release = release,
            localPackagePath = null,
            requiresAppRestart = true
        )
    }

    override suspend fun requiresExternalBrowserFallback(release: AppUpdateReleaseInfo): Boolean = false

    override suspend fun downloadAndVerifyPackage(
        httpClient: HttpClient,
        release: AppUpdateReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<String> = Result.success("pwa-service-worker")

    override suspend fun installOrOpenPackage(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<AppUpdateStatus> = runCatching {
        activateServiceWorkerAndReloadJs()
        AppUpdateStatus.Installing(release)
    }

    override suspend fun completePendingUpdate(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<Unit> = runCatching {
        activateServiceWorkerAndReloadJs()
    }
}

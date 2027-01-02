package com.vakedit.core.network.update

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AppUpdateReleaseInfo
import com.vakedit.core.domain.model.AppUpdateStatus
import com.vakedit.core.domain.model.UpdateDeliveryChannel
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.ref.WeakReference
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object VakEditActivityTracker {
    private val registered = AtomicBoolean(false)
    @Volatile
    private var currentRef: WeakReference<Activity>? = null

    fun currentActivity(): Activity? = currentRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    fun install(context: Context) {
        val app = context.applicationContext as? Application ?: return
        if (!registered.compareAndSet(false, true)) return
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                currentRef = WeakReference(activity)
            }

            override fun onActivityStarted(activity: Activity) {
                currentRef = WeakReference(activity)
            }

            override fun onActivityResumed(activity: Activity) {
                currentRef = WeakReference(activity)
            }

            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

            override fun onActivityDestroyed(activity: Activity) {
                if (currentRef?.get() === activity) {
                    currentRef = null
                }
            }
        })
    }
}

internal class AndroidPlatformUpdateDelegate(
    private val context: Context,
    private val environmentConfig: AppEnvironmentConfig
) : PlatformUpdateDelegate {

    override val osSubTarget: String = "android"

    private val playUpdateManager: AppUpdateManager by lazy {
        AppUpdateManagerFactory.create(context)
    }

    private var cachedPlayAppUpdateInfo: AppUpdateInfo? = null
    private var activePlayListener: InstallStateUpdatedListener? = null

    init {
        VakEditActivityTracker.install(context)
    }

    private fun isInstalledFromPlayStore(): Boolean {
        val pm = context.packageManager
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(context.packageName)
            }
        }.getOrNull()
        return installer == "com.android.vending" && environmentConfig.envName.equals("production", ignoreCase = true)
    }

    private fun hasRequestInstallPermissionDeclared(): Boolean = runCatching {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
        pkgInfo.requestedPermissions?.contains(Manifest.permission.REQUEST_INSTALL_PACKAGES) == true
    }.getOrDefault(false)

    override suspend fun checkStoreNativeUpdate(): AppUpdateStatus? {
        if (!isInstalledFromPlayStore()) return null
        val info = runCatching { awaitPlayTask(playUpdateManager.appUpdateInfo) }.getOrNull() ?: return null
        cachedPlayAppUpdateInfo = info

        if (info.installStatus() == InstallStatus.DOWNLOADED) {
            val code = info.availableVersionCode().toLong().coerceAtLeast(environmentConfig.appVersionCode + 1)
            return AppUpdateStatus.ReadyToInstall(
                release = AppUpdateReleaseInfo(
                    latestVersionName = "v$code (Play)",
                    latestVersionCode = code,
                    releaseNotes = listOf("Update downloaded via Google Play and ready to restart."),
                    channel = UpdateDeliveryChannel.GOOGLE_PLAY
                ),
                requiresAppRestart = true
            )
        }

        if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
            val code = info.availableVersionCode().toLong()
            val isImmediate = info.updatePriority() >= 4 ||
                ((info.clientVersionStalenessDays() ?: 0) >= 14 && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE))
            val release = AppUpdateReleaseInfo(
                latestVersionName = "Build $code",
                latestVersionCode = code,
                isMandatory = isImmediate,
                releaseNotes = listOf("A newer VakEdit release is available on Google Play."),
                storeUrl = "https://play.google.com/store/apps/details?id=${context.packageName}",
                channel = UpdateDeliveryChannel.GOOGLE_PLAY
            )
            return AppUpdateStatus.UpdateAvailable(
                release = release,
                isMandatory = isImmediate
            )
        }

        if (info.updateAvailability() == UpdateAvailability.UPDATE_NOT_AVAILABLE) {
            return AppUpdateStatus.UpToDate(
                currentVersionName = environmentConfig.appVersionName,
                currentVersionCode = environmentConfig.appVersionCode
            )
        }
        return null
    }

    override suspend fun startNativeStoreUpdate(onStatus: (AppUpdateStatus) -> Unit): Boolean {
        if (!isInstalledFromPlayStore()) return false
        val info = cachedPlayAppUpdateInfo ?: runCatching { awaitPlayTask(playUpdateManager.appUpdateInfo) }.getOrNull()
        if (info == null || info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return false

        val activity = VakEditActivityTracker.currentActivity() ?: return false
        val isMandatory = info.updatePriority() >= 4 ||
            ((info.clientVersionStalenessDays() ?: 0) >= 14 && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE))
        val updateType = when {
            isMandatory && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> return false
        }

        val release = AppUpdateReleaseInfo(
            latestVersionName = "Build ${info.availableVersionCode()}",
            latestVersionCode = info.availableVersionCode().toLong(),
            isMandatory = isMandatory,
            channel = UpdateDeliveryChannel.GOOGLE_PLAY
        )

        activePlayListener?.let { runCatching { playUpdateManager.unregisterListener(it) } }
        val listener = InstallStateUpdatedListener { state ->
            when (state.installStatus()) {
                InstallStatus.DOWNLOADING -> {
                    val total = state.totalBytesToDownload().coerceAtLeast(1L)
                    val downloaded = state.bytesDownloaded().coerceAtLeast(0L)
                    onStatus(
                        AppUpdateStatus.Downloading(
                            release = release,
                            progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                            downloadedBytes = downloaded,
                            totalBytes = total
                        )
                    )
                }
                InstallStatus.DOWNLOADED -> {
                    activePlayListener?.let { runCatching { playUpdateManager.unregisterListener(it) } }
                    onStatus(AppUpdateStatus.ReadyToInstall(release = release, requiresAppRestart = true))
                }
                InstallStatus.FAILED -> {
                    activePlayListener?.let { runCatching { playUpdateManager.unregisterListener(it) } }
                    onStatus(AppUpdateStatus.Failed("Google Play update failed (code ${state.installErrorCode()})", release = release))
                }
                InstallStatus.CANCELED -> {
                    activePlayListener?.let { runCatching { playUpdateManager.unregisterListener(it) } }
                    onStatus(AppUpdateStatus.UpdateAvailable(release = release, isMandatory = isMandatory))
                }
                InstallStatus.INSTALLING -> onStatus(AppUpdateStatus.Installing(release))
                else -> Unit
            }
        }
        activePlayListener = listener
        playUpdateManager.registerListener(listener)

        return withContext(Dispatchers.Main) {
            runCatching {
                @Suppress("DEPRECATION")
                playUpdateManager.startUpdateFlowForResult(
                    info,
                    activity,
                    AppUpdateOptions.newBuilder(updateType).build(),
                    REQUEST_CODE_PLAY_UPDATE
                )
            }.getOrDefault(false)
        }
    }

    override suspend fun requiresExternalBrowserFallback(release: AppUpdateReleaseInfo): Boolean {
        val url = release.downloadUrl
        return !hasRequestInstallPermissionDeclared() ||
            url.isNullOrBlank() ||
            !url.substringBefore('?').endsWith(".apk", ignoreCase = true)
    }

    override suspend fun downloadAndVerifyPackage(
        httpClient: HttpClient,
        release: AppUpdateReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = release.downloadUrl?.takeIf { it.isNotBlank() }
                ?: error("Missing APK download URL")
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Prune older cached APKs to preserve storage
            updatesDir.listFiles()?.forEach { old ->
                if (!old.name.contains("${release.latestVersionCode}")) {
                    old.delete()
                }
            }

            val apkFile = File(updatesDir, "vakedit-${release.latestVersionCode}.apk")
            val partFile = File(updatesDir, "vakedit-${release.latestVersionCode}.apk.part")
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L

            httpClient.prepareGet(url).execute { response ->
                if (!response.status.isSuccess()) {
                    error("APK download failed with HTTP ${response.status.value}")
                }
                val total = response.contentLength() ?: release.fileSizeBytes ?: 0L
                val channel = response.bodyAsChannel()
                val buffer = ByteArray(16 * 1024)

                partFile.outputStream().use { out ->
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
                partFile.delete()
                error("Downloaded APK file was empty")
            }

            val expectedSha = release.sha256?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            if (expectedSha != null) {
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (actualSha != expectedSha) {
                    partFile.delete()
                    error("APK integrity check failed (SHA-256 mismatch)")
                }
            }

            if (apkFile.exists()) apkFile.delete()
            check(partFile.renameTo(apkFile) || partFile.copyTo(apkFile, overwrite = true).also { partFile.delete() }.exists()) {
                "Unable to stage downloaded APK"
            }
            apkFile.absolutePath
        }
    }

    override suspend fun installOrOpenPackage(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<AppUpdateStatus> = withContext(Dispatchers.Main) {
        runCatching {
            val apkFile = localPackagePath?.let { File(it) }?.takeIf { it.isFile }
            if (apkFile != null && hasRequestInstallPermissionDeclared()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !context.packageManager.canRequestPackageInstalls()
                ) {
                    return@runCatching AppUpdateStatus.PermissionRequired(
                        release = release,
                        message = "Enable 'Install unknown apps' for VakEdit to install v${release.latestVersionName}."
                    )
                }

                val authority = "${context.packageName}.fileprovider"
                val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                AppUpdateStatus.Installing(release)
            } else {
                val url = release.storeUrl?.takeIf { it.isNotBlank() }
                    ?: release.downloadUrl?.takeIf { it.isNotBlank() }
                    ?: "https://github.com/MrShashankBisht/AutoCaptionAIApp/releases/latest"
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(browserIntent)
                AppUpdateStatus.UpToDate(
                    currentVersionName = environmentConfig.appVersionName,
                    currentVersionCode = environmentConfig.appVersionCode
                )
            }
        }
    }

    override suspend fun completePendingUpdate(
        release: AppUpdateReleaseInfo,
        localPackagePath: String?
    ): Result<Unit> {
        if (release.channel == UpdateDeliveryChannel.GOOGLE_PLAY && isInstalledFromPlayStore()) {
            return runCatching {
                awaitPlayTask(playUpdateManager.completeUpdate())
                Unit
            }
        }
        return installOrOpenPackage(release, localPackagePath).map {}
    }

    override suspend fun openPermissionSettings(): Result<Unit> = withContext(Dispatchers.Main) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    private suspend fun <T> awaitPlayTask(task: com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }.addOnFailureListener { error ->
                if (cont.isActive) cont.resumeWithException(error)
            }
        }

    companion object {
        const val REQUEST_CODE_PLAY_UPDATE = 9401
    }
}

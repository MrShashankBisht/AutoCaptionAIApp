package com.vakedit.core.domain.port

import com.vakedit.core.domain.model.AppUpdateState
import com.vakedit.core.domain.model.AppUpdateStatus
import kotlinx.coroutines.flow.StateFlow

/**
 * Platform-agnostic contract for checking, downloading, verifying, and installing app updates.
 */
interface AppUpdatePort {
    val updateState: StateFlow<AppUpdateState>

    /**
     * Checks whether a newer app version is available.
     * When [manual] is false (startup auto-check), non-mandatory versions skipped by the user stay quiet.
     */
    suspend fun checkForUpdates(manual: Boolean = false): Result<AppUpdateStatus>

    /**
     * Starts downloading or installing the currently available update (or launches store/browser flow).
     */
    suspend fun startOrContinueUpdate(): Result<Unit>

    /**
     * Finishes installing an already-downloaded update (Play Store restart, APK installer launch, or PWA reload).
     */
    suspend fun completeUpdate(): Result<Unit>

    /**
     * Opens system permission settings when user consent is required to install packages (e.g. Android unknown sources).
     */
    suspend fun openUnknownSourcesPermissionSettings(): Result<Unit> = Result.success(Unit)

    /**
     * Dismisses the update dialog; optionally persists [skipThisVersion] if the update is non-mandatory.
     */
    fun dismissUpdatePrompt(skipThisVersion: Boolean = false)

    /**
     * Re-opens the update modal from a banner or Settings row.
     */
    fun openUpdatePrompt()

    /**
     * Dismisses any non-blocking error banner or failed check status.
     */
    fun clearError()
}

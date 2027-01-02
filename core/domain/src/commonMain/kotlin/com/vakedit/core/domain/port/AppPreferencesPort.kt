package com.vakedit.core.domain.port

import com.vakedit.core.domain.model.AppPreferences
import com.vakedit.core.domain.model.AspectRatio
import kotlinx.coroutines.flow.StateFlow

interface AppPreferencesPort {
    val preferences: StateFlow<AppPreferences>
    suspend fun markOnboardingSeen()
    suspend fun setDefaultAspectRatio(aspectRatio: AspectRatio)
    suspend fun setAutoSaveEnabled(enabled: Boolean)
    suspend fun setMagneticSnapDefault(enabled: Boolean)
    suspend fun setHomeBannerDismissed(dismissed: Boolean)
    suspend fun setProjectGridMode(isGrid: Boolean)
    suspend fun setAutoCheckUpdates(enabled: Boolean) = Unit
    suspend fun setSkippedUpdateVersionCode(versionCode: Long) = Unit
    suspend fun setLastUpdateCheckEpochMs(epochMs: Long) = Unit
}

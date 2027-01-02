package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Local-first user preferences persisted across launches.
 */
@Serializable
data class AppPreferences(
    val hasSeenOnboarding: Boolean = false,
    val defaultAspectRatio: AspectRatio = AspectRatio.RATIO_9_16,
    val autoSaveEnabled: Boolean = true,
    val magneticSnapDefault: Boolean = true,
    val isHomeBannerDismissed: Boolean = false,
    val isProjectGridMode: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val skippedUpdateVersionCode: Long = 0L,
    val lastUpdateCheckEpochMs: Long = 0L
)

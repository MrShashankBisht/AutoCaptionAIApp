package com.vakedit.core.mediaengine.preview

/**
 * Rollout controls for migrating the editor from the legacy Media3 player to the advanced engine.
 * Keep the advanced path disabled until the device matrix and export/preview regression suite pass.
 */
data class AndroidPreviewFeatureFlags(
    val useAdvancedPreview: Boolean = false
)

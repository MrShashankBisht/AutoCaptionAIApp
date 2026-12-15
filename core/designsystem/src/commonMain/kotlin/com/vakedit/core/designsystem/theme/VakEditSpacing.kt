package com.vakedit.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 4dp grid spacing and Figma component sizing tokens.
 */
@Immutable
data class VakEditSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val screenHorizontal: Dp = 31.dp,
    val modalHorizontal: Dp = 38.dp,
    val ctaHorizontal: Dp = 48.dp,
    val gridGutter: Dp = 8.dp,
    val topBarHeight: Dp = 56.dp,
    val commitButtonSize: Dp = 36.dp,
    val primaryCtaHeight: Dp = 61.dp,
    val compactPillHeight: Dp = 35.dp,
    val compactPillWidth: Dp = 94.dp,
    val segmentedControlWidth: Dp = 208.dp,
    val floatingDockWidth: Dp = 269.dp,
    val floatingDockHeight: Dp = 87.dp,
    val floatingDockFabSize: Dp = 60.dp,
    val dockIconSize: Dp = 24.dp,
    val modalCardWidth: Dp = 351.dp,
    val modalCardHeight: Dp = 245.dp,
    val modalBadgeSize: Dp = 46.dp,
    val selectionBadgeSize: Dp = 22.dp,
    val selectionBadgeOffset: Dp = 6.dp,
    val speedAddFabSize: Dp = 48.dp,
    val sliderTrackHeight: Dp = 3.dp,
    val sliderThumbSize: Dp = 14.dp,
    val sliderLabelWidth: Dp = 44.dp,
    val timelineVideoTrackHeight: Dp = 56.dp,
    val timelineTextTrackHeight: Dp = 32.dp,
    val timelineAudioTrackHeight: Dp = 48.dp,
    val timelinePlayheadWidth: Dp = 2.dp,
    val magneticSnapThreshold: Dp = 8.dp
) {
    companion object {
        val Default = VakEditSpacing()
    }
}

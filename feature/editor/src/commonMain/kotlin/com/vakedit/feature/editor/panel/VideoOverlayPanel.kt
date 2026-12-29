package com.vakedit.feature.editor.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDownToLine
import com.composables.icons.lucide.ArrowUpToLine
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.CircleDot
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Diamond
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.vakedit.core.designsystem.component.VakEditBottomToolBar
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditToolItem
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.KeyframeEasing
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoOverlaySubTab
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import kotlin.math.roundToInt

/**
 * Multi-overlay editor panel allowing users to add multiple video overlays and edit each
 * overlay's visual settings, separate audio (volume, mute, fade in/out), LUT filter, and keyframes.
 */
@Composable
fun VideoOverlayPanel(
    overlays: List<VideoOverlay>,
    selectedOverlay: VideoOverlay?,
    activeSubTab: VideoOverlaySubTab,
    currentPositionMs: Long,
    totalDurationMs: Long,
    selectedEasing: KeyframeEasing,
    evaluateKeyframes: EvaluateKeyframesUseCase,
    onSelectSubTab: (VideoOverlaySubTab) -> Unit,
    onSelectOverlay: (String) -> Unit,
    onAddOverlayClick: () -> Unit,
    onPreviewOverlay: ((VideoOverlay) -> VideoOverlay) -> Unit,
    onCommitOverlay: (busyLabel: String?, (VideoOverlay) -> VideoOverlay) -> Unit,
    onCommitSliderChange: (busyLabel: String?) -> Unit,
    onSelectOverlayFilter: (String, LutFilter) -> Unit,
    onDuplicateOverlay: (String) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    onBringToFront: (String) -> Unit,
    onSendToBack: (String) -> Unit,
    onSelectEasing: (KeyframeEasing) -> Unit,
    onToggleKeyframe: () -> Unit,
    onPreviousKeyframe: () -> Unit,
    onNextKeyframe: () -> Unit,
    onUpdateKeyframeTransform: ((EvaluatedTransform) -> EvaluatedTransform) -> Unit,
    onApplyKeyframePreset: (KeyframeAnimationPreset) -> Unit,
    modifier: Modifier = Modifier,
    onToggleLock: ((String) -> Unit)? = null,
    onOpenMask: (() -> Unit)? = null,
    onExtractOverlayAudio: (() -> Unit)? = null,
    onPreviewSpeedCurve: ((String, List<SpeedPoint>) -> Unit)? = null,
    onCommitSpeedCurve: ((String, List<SpeedPoint>) -> Unit)? = null,
    onApplyQuickSpeed: ((String, Float) -> Unit)? = null,
    onPlayheadScrub: ((Long) -> Unit)? = null,
    evaluateSpeedCurve: EvaluateSpeedCurveUseCase = androidx.compose.runtime.remember { EvaluateSpeedCurveUseCase() },
    enableVerticalScroll: Boolean = true
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
    ) {
        // Overlay list selector + "+ Add Video" button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = spacing.lg, vertical = spacing.sm)
        ) {
            VakEditPillButton(
                text = "Add Video",
                leadingIcon = Lucide.Plus,
                variant = VakEditPillVariant.Primary,
                size = VakEditPillSize.Compact,
                onClick = onAddOverlayClick
            )

            overlays.forEach { ov ->
                val isSelected = ov.id == selectedOverlay?.id
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(shapes.sm)
                        .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.sm
                        )
                        .clickable { onSelectOverlay(ov.id) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = if (ov.isMuted) Lucide.VolumeX else Lucide.Film,
                        contentDescription = null,
                        tint = if (isSelected) colors.accentPurple else colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = ov.title,
                        style = typography.labelMedium,
                        color = if (isSelected) colors.accentPurple else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (selectedOverlay == null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (enableVerticalScroll) Modifier.weight(1f) else Modifier.padding(vertical = spacing.xl))
                    .padding(horizontal = spacing.xl)
            ) {
                Text(
                    text = "Add one or more video overlays to layer PiP clips with independent audio, filters, and keyframes.",
                    style = typography.labelRegular,
                    color = colors.textSecondary
                )
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (enableVerticalScroll) {
                            Modifier.weight(1f).verticalScroll(rememberScrollState())
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = spacing.lg, vertical = spacing.xs)
            ) {
                when (activeSubTab) {
                    VideoOverlaySubTab.SETTINGS -> {
                        // Quick actions: Front / Back / Copy / Lock / Delete
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                OverlayActionChip(
                                    icon = Lucide.ArrowUpToLine,
                                    label = "Front",
                                    onClick = { onBringToFront(selectedOverlay.id) }
                                )
                                OverlayActionChip(
                                    icon = Lucide.ArrowDownToLine,
                                    label = "Back",
                                    onClick = { onSendToBack(selectedOverlay.id) }
                                )
                                OverlayActionChip(
                                    icon = Lucide.Copy,
                                    label = "Copy",
                                    onClick = { onDuplicateOverlay(selectedOverlay.id) }
                                )
                                if (onToggleLock != null) {
                                    OverlayActionChip(
                                        icon = if (selectedOverlay.isLocked) Lucide.Lock else Lucide.LockOpen,
                                        label = if (selectedOverlay.isLocked) "Unlock" else "Lock",
                                        onClick = { onToggleLock(selectedOverlay.id) }
                                    )
                                }
                                if (onOpenMask != null) {
                                    OverlayActionChip(
                                        icon = Lucide.CircleDot,
                                        label = "Mask",
                                        onClick = onOpenMask
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteOverlay(selectedOverlay.id) },
                                enabled = !selectedOverlay.isLocked,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Lucide.Trash2,
                                    contentDescription = "Delete overlay",
                                    tint = if (selectedOverlay.isLocked) colors.textDisabled else colors.destructiveRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Timeline start placement quick buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Start: ${formatSecShort(selectedOverlay.timelineStartMs)}",
                                style = typography.labelMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            OverlayActionChip(
                                icon = null,
                                label = "-0.5s",
                                onClick = {
                                    onCommitOverlay(null) { ov ->
                                        ov.copy(timelineStartMs = (ov.timelineStartMs - 500L).coerceAtLeast(0L))
                                    }
                                }
                            )
                            OverlayActionChip(
                                icon = null,
                                label = "At Playhead",
                                onClick = {
                                    onCommitOverlay("Updating overlay timing...") { ov ->
                                        val maxStart = (totalDurationMs - VideoOverlay.MIN_DURATION_MS).coerceAtLeast(0L)
                                        ov.copy(timelineStartMs = currentPositionMs.coerceIn(0L, maxStart))
                                    }
                                }
                            )
                            OverlayActionChip(
                                icon = null,
                                label = "+0.5s",
                                onClick = {
                                    onCommitOverlay(null) { ov ->
                                        val maxStart = (totalDurationMs - VideoOverlay.MIN_DURATION_MS).coerceAtLeast(0L)
                                        ov.copy(timelineStartMs = (ov.timelineStartMs + 500L).coerceIn(0L, maxStart))
                                    }
                                }
                            )
                        }

                        VakEditLabeledSlider(
                            value = selectedOverlay.scale,
                            onValueChange = { s -> onPreviewOverlay { it.copy(scale = s) } },
                            onValueChangeFinished = { onCommitSliderChange(null) },
                            valueRange = VideoOverlay.MIN_SCALE..VideoOverlay.MAX_SCALE,
                            defaultValue = 0.45f,
                            leadingIcon = Lucide.Maximize2,
                            valueFormatter = { "${(it * 100f).roundToInt()}%" }
                        )
                        VakEditLabeledSlider(
                            value = selectedOverlay.opacity,
                            onValueChange = { op -> onPreviewOverlay { it.copy(opacity = op) } },
                            onValueChangeFinished = { onCommitSliderChange(null) },
                            valueRange = 0.05f..1f,
                            defaultValue = 1f,
                            leadingIcon = Lucide.Eye,
                            valueFormatter = { "${(it * 100f).roundToInt()}%" }
                        )
                        VakEditLabeledSlider(
                            value = selectedOverlay.rotationDeg,
                            onValueChange = { deg -> onPreviewOverlay { it.copy(rotationDeg = deg) } },
                            onValueChangeFinished = { onCommitSliderChange(null) },
                            valueRange = -180f..180f,
                            defaultValue = 0f,
                            leadingIcon = Lucide.RotateCw,
                            valueFormatter = { "${it.roundToInt()}°" }
                        )
                        VakEditLabeledSlider(
                            value = selectedOverlay.cornerRadiusNorm,
                            onValueChange = { rad -> onPreviewOverlay { it.copy(cornerRadiusNorm = rad) } },
                            onValueChangeFinished = { onCommitSliderChange(null) },
                            valueRange = 0f..0.5f,
                            defaultValue = 0.06f,
                            leadingIcon = Lucide.Square,
                            valueFormatter = { "${(it * 200f).roundToInt()}%" }
                        )
                    }

                    VideoOverlaySubTab.AUDIO -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.md)
                                .background(colors.surfaceCard)
                                .border(1.dp, colors.borderSubtle, shapes.md)
                                .padding(spacing.md)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${selectedOverlay.title} Audio",
                                    style = typography.bodyMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (selectedOverlay.isMuted) "Muted" else "Volume ${(selectedOverlay.volume * 100).roundToInt()}%",
                                    style = typography.labelRegular,
                                    color = colors.textSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                VakEditPillButton(
                                    text = if (selectedOverlay.isMuted) "Unmute" else "Mute",
                                    leadingIcon = if (selectedOverlay.isMuted) Lucide.VolumeX else Lucide.Volume2,
                                    variant = if (selectedOverlay.isMuted) VakEditPillVariant.Destructive else VakEditPillVariant.Secondary,
                                    size = VakEditPillSize.Compact,
                                    onClick = {
                                        onCommitOverlay(null) { ov ->
                                            ov.copy(isMuted = !ov.isMuted)
                                        }
                                    }
                                )
                                if (onExtractOverlayAudio != null) {
                                    VakEditPillButton(
                                        text = "Extract",
                                        leadingIcon = Lucide.AudioLines,
                                        variant = VakEditPillVariant.Outline,
                                        size = VakEditPillSize.Compact,
                                        enabled = !selectedOverlay.isLocked,
                                        onClick = onExtractOverlayAudio
                                    )
                                }
                            }
                        }

                        VakEditLabeledSlider(
                            value = if (selectedOverlay.isMuted) 0f else selectedOverlay.volume,
                            onValueChange = { vol ->
                                onPreviewOverlay { it.copy(volume = vol, isMuted = false) }
                            },
                            onValueChangeFinished = { onCommitSliderChange(null) },
                            valueRange = 0f..1f,
                            defaultValue = 1f,
                            leadingIcon = Lucide.Volume2,
                            valueFormatter = { "${(it * 100f).roundToInt()}%" }
                        )

                        VakEditLabeledSlider(
                            value = selectedOverlay.fadeInMs / 1000f,
                            onValueChange = { sec ->
                                onPreviewOverlay { it.copy(fadeInMs = (sec * 1000f).roundToInt().toLong()) }
                            },
                            onValueChangeFinished = { onCommitSliderChange(null) },
                            valueRange = 0f..3f,
                            defaultValue = 0f,
                            label = "Fade In",
                            valueFormatter = { "${((it * 10f).roundToInt() / 10f)}s" }
                        )

                        VakEditLabeledSlider(
                            value = selectedOverlay.fadeOutMs / 1000f,
                            onValueChange = { sec ->
                                onPreviewOverlay { it.copy(fadeOutMs = (sec * 1000f).roundToInt().toLong()) }
                            },
                            onValueChangeFinished = { onCommitSliderChange(null) },
                            valueRange = 0f..3f,
                            defaultValue = 0f,
                            label = "Fade Out",
                            valueFormatter = { "${((it * 10f).roundToInt() / 10f)}s" }
                        )
                    }

                    VideoOverlaySubTab.FILTER -> {
                        FilterPanel(
                            selectedFilter = selectedOverlay.lutFilter,
                            intensity = selectedOverlay.lutIntensity,
                            onSelectFilter = { filter -> onSelectOverlayFilter(selectedOverlay.id, filter) },
                            onIntensityPreview = { intensity ->
                                onPreviewOverlay { it.copy(lutIntensity = intensity) }
                            },
                            onIntensityCommit = { onCommitSliderChange("Applying overlay filter...") }
                        )
                    }

                    VideoOverlaySubTab.SPEED -> {
                        SpeedPanel(
                            overlay = selectedOverlay,
                            timelinePositionMs = currentPositionMs,
                            onCurvePreview = { curve -> onPreviewSpeedCurve?.invoke(selectedOverlay.id, curve) },
                            onCurveCommit = { curve -> onCommitSpeedCurve?.invoke(selectedOverlay.id, curve) },
                            onApplyQuickSpeed = { factor -> onApplyQuickSpeed?.invoke(selectedOverlay.id, factor) },
                            onPlayheadScrub = { targetMs -> onPlayheadScrub?.invoke(targetMs) },
                            evaluateSpeedCurve = evaluateSpeedCurve
                        )
                    }

                    VideoOverlaySubTab.ANIMATE -> {
                        val ovEffDur = evaluateSpeedCurve.calculateEffectiveDurationMs(selectedOverlay)
                        val relOffsetMs = (currentPositionMs - selectedOverlay.timelineStartMs)
                            .coerceIn(0L, ovEffDur)
                        val evaluated = evaluateKeyframes.evaluate(
                            selectedOverlay.keyframes,
                            relOffsetMs,
                            selectedOverlay.baseTransform()
                        )
                        KeyframeControlsSection(
                            keyframes = selectedOverlay.keyframes,
                            currentOffsetMs = relOffsetMs,
                            evaluatedTransform = evaluated,
                            selectedEasing = selectedEasing,
                            evaluateKeyframes = evaluateKeyframes,
                            onSelectEasing = onSelectEasing,
                            onToggleKeyframe = onToggleKeyframe,
                            onPreviousKeyframe = onPreviousKeyframe,
                            onNextKeyframe = onNextKeyframe,
                            onUpdateTransformAtPlayhead = onUpdateKeyframeTransform,
                            onApplyPreset = onApplyKeyframePreset
                        )
                    }
                }
            }
        }

        // Sub-tabs bar (Settings | Audio | Filter | Speed | Animate)
        VakEditBottomToolBar {
            VideoOverlaySubTab.entries.forEach { tab ->
                val icon = when (tab) {
                    VideoOverlaySubTab.SETTINGS -> Lucide.SlidersHorizontal
                    VideoOverlaySubTab.AUDIO -> Lucide.Volume2
                    VideoOverlaySubTab.FILTER -> Lucide.Sparkles
                    VideoOverlaySubTab.SPEED -> Lucide.Gauge
                    VideoOverlaySubTab.ANIMATE -> Lucide.Diamond
                }
                VakEditToolItem(
                    icon = icon,
                    label = tab.label,
                    isSelected = activeSubTab == tab,
                    showActiveDot = true,
                    onClick = { onSelectSubTab(tab) }
                )
            }
        }
    }
}

@Composable
private fun OverlayActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(shapes.sm)
            .background(colors.surfaceCard)
            .border(1.dp, colors.borderSubtle, shapes.sm)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.textPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = typography.microBadge,
            color = colors.textPrimary
        )
    }
}

private fun formatSecShort(ms: Long): String {
    val tenths = (ms / 100L).toInt()
    return "${tenths / 10}.${tenths % 10}s"
}

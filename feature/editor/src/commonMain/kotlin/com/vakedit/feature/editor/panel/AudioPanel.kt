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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditSegmentedControl
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.AudioPanelTab
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.feature.editor.model.BundledAudioCatalog
import com.vakedit.feature.editor.model.BundledAudioItem
import kotlin.math.roundToInt

/**
 * Multi-track Offline Audio & SFX panel.
 *
 * Allows adding multiple bundled or device-local audio files and editing each audio clip
 * separately (volume, mute, fade in/out, timeline placement, duration, duplicate, delete).
 */
@Composable
fun AudioPanel(
    audioClips: List<AudioClip>,
    selectedAudioClip: AudioClip?,
    activeTab: AudioPanelTab,
    currentPositionMs: Long,
    totalDurationMs: Long,
    hasMediaPermission: Boolean,
    deviceAudioItems: List<LocalAudioItem>,
    onTabChange: (AudioPanelTab) -> Unit,
    onSelectAudioClip: (String) -> Unit,
    onAddAudio: (BundledAudioItem) -> Unit,
    onAddDeviceAudio: (LocalAudioItem) -> Unit,
    onBrowseAudioFile: () -> Unit,
    onRequestMediaPermission: () -> Unit,
    onPreviewVolume: (audioId: String, volume: Float) -> Unit,
    onPreviewAudioProperties: (audioId: String, (AudioClip) -> AudioClip) -> Unit,
    onCommitAudioProperties: (audioId: String, (AudioClip) -> AudioClip) -> Unit,
    onCommitAudioChange: () -> Unit,
    onToggleMute: (audioId: String) -> Unit,
    onDuplicateAudio: (audioId: String) -> Unit,
    onDeleteAudio: (audioId: String) -> Unit,
    modifier: Modifier = Modifier,
    selectedVideoClip: VideoClip? = null,
    onPreviewVideoVolume: ((clipId: String, volume: Float) -> Unit)? = null,
    onCommitVideoVolume: (() -> Unit)? = null,
    onToggleVideoMute: ((clipId: String) -> Unit)? = null,
    onExtractVideoAudio: (() -> Unit)? = null,
    onToggleAudioLock: ((audioId: String) -> Unit)? = null,
    isAutoCaptionRunning: Boolean = false,
    autoCaptionStatus: String? = null,
    onTranscribeAudioToText: ((audioId: String) -> Unit)? = null,
    enableVerticalScroll: Boolean = true
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    var selectedCategory by remember { mutableStateOf<AudioCategory?>(null) }

    val availableBundled = remember(activeTab, selectedCategory) {
        if (activeTab == AudioPanelTab.EFFECT) {
            BundledAudioCatalog.SfxClips
        } else {
            val cat = selectedCategory
            if (cat == null) BundledAudioCatalog.MusicTracks
            else BundledAudioCatalog.MusicTracks.filter { it.category == cat }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .then(if (enableVerticalScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = spacing.lg, vertical = spacing.sm)
    ) {
        // Base Video Sound Controls (Volume / Mute / Extract Audio to separate timeline)
        if (selectedVideoClip != null && onPreviewVideoVolume != null && onCommitVideoVolume != null && onToggleVideoMute != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.borderSubtle, shapes.md)
                    .padding(spacing.md)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(shapes.sm)
                            .background(colors.surfaceElevated)
                    ) {
                        Icon(
                            imageVector = Lucide.Film,
                            contentDescription = null,
                            tint = colors.accentPurple,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(spacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Video Clip Sound",
                            style = typography.labelMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (selectedVideoClip.isMuted) "Muted" else "Volume ${(selectedVideoClip.volume * 100f).roundToInt()}%",
                            style = typography.microBadge,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = { onToggleVideoMute(selectedVideoClip.id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (selectedVideoClip.isMuted) Lucide.VolumeX else Lucide.Volume2,
                            contentDescription = if (selectedVideoClip.isMuted) "Unmute video" else "Mute video",
                            tint = if (selectedVideoClip.isMuted) colors.destructiveRed else colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (onExtractVideoAudio != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        VakEditPillButton(
                            text = "Extract",
                            leadingIcon = Lucide.AudioLines,
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            enabled = !selectedVideoClip.isLocked,
                            onClick = onExtractVideoAudio
                        )
                    }
                }
                VakEditLabeledSlider(
                    value = if (selectedVideoClip.isMuted) 0f else selectedVideoClip.volume,
                    onValueChange = { vol -> onPreviewVideoVolume(selectedVideoClip.id, vol) },
                    onValueChangeFinished = onCommitVideoVolume,
                    valueRange = 0f..1f,
                    defaultValue = 1.0f,
                    leadingIcon = Lucide.Volume2,
                    valueFormatter = { "${(it * 100f).roundToInt()}%" }
                )
            }
        }

        // Multi-Audio Project Track Selector (switch between any added audio files)
        if (audioClips.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                audioClips.forEachIndexed { idx, clip ->
                    val isSelected = clip.id == selectedAudioClip?.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(shapes.sm)
                            .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                                shape = shapes.sm
                            )
                            .clickable { onSelectAudioClip(clip.id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (clip.isMuted) Lucide.VolumeX else Lucide.Music,
                            contentDescription = null,
                            tint = if (isSelected) colors.accentPurple else colors.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${idx + 1}. ${clip.title}",
                            style = typography.microBadge,
                            color = if (isSelected) colors.accentPurple else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Selected Audio Clip Separate Editor Card
        if (selectedAudioClip != null) {
            if (isAutoCaptionRunning || autoCaptionStatus != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.sm)
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.accentPurple, shapes.sm)
                        .padding(horizontal = spacing.md, vertical = spacing.sm)
                ) {
                    if (isAutoCaptionRunning) {
                        CircularProgressIndicator(
                            color = colors.accentPurple,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = autoCaptionStatus ?: "Transcribing audio to text...",
                        style = typography.labelMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.borderSubtle, shapes.md)
                    .padding(spacing.md)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(shapes.sm)
                            .background(colors.accentPurple)
                    ) {
                        Icon(
                            imageVector = when {
                                selectedAudioClip.category == AudioCategory.EXTRACTED -> Lucide.AudioLines
                                selectedAudioClip.isSfx -> Lucide.Sparkles
                                else -> Lucide.Music
                            },
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(spacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedAudioClip.title,
                            style = typography.bodyMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedAudioClip.category.label} • ${formatAudioSec(selectedAudioClip.startMs)}–${formatAudioSec(selectedAudioClip.endMs)}",
                            style = typography.microBadge,
                            color = colors.textSecondary
                        )
                    }
                    if (onToggleAudioLock != null) {
                        IconButton(
                            onClick = { onToggleAudioLock(selectedAudioClip.id) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedAudioClip.isLocked) Lucide.Lock else Lucide.LockOpen,
                                contentDescription = if (selectedAudioClip.isLocked) "Unlock audio" else "Lock audio",
                                tint = if (selectedAudioClip.isLocked) colors.accentPurple else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { onToggleMute(selectedAudioClip.id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (selectedAudioClip.isMuted) Lucide.VolumeX else Lucide.Volume2,
                            contentDescription = if (selectedAudioClip.isMuted) "Unmute audio" else "Mute audio",
                            tint = if (selectedAudioClip.isMuted) colors.destructiveRed else colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDuplicateAudio(selectedAudioClip.id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Copy,
                            contentDescription = "Duplicate audio",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDeleteAudio(selectedAudioClip.id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Trash2,
                            contentDescription = "Remove audio",
                            tint = colors.destructiveRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                VakEditLabeledSlider(
                    value = if (selectedAudioClip.isMuted) 0f else selectedAudioClip.volume,
                    onValueChange = { vol -> onPreviewVolume(selectedAudioClip.id, vol) },
                    onValueChangeFinished = onCommitAudioChange,
                    valueRange = 0f..1f,
                    defaultValue = 0.8f,
                    leadingIcon = Lucide.Volume2,
                    valueFormatter = { "${(it * 100f).roundToInt()}%" }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        VakEditLabeledSlider(
                            value = selectedAudioClip.fadeInMs / 1000f,
                            onValueChange = { sec ->
                                onPreviewAudioProperties(selectedAudioClip.id) {
                                    it.copy(fadeInMs = (sec * 1000f).roundToInt().toLong())
                                }
                            },
                            onValueChangeFinished = onCommitAudioChange,
                            valueRange = 0f..3f,
                            defaultValue = 0.5f,
                            label = "In",
                            valueFormatter = { "${((it * 10f).roundToInt() / 10f)}s" }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        VakEditLabeledSlider(
                            value = selectedAudioClip.fadeOutMs / 1000f,
                            onValueChange = { sec ->
                                onPreviewAudioProperties(selectedAudioClip.id) {
                                    it.copy(fadeOutMs = (sec * 1000f).roundToInt().toLong())
                                }
                            },
                            onValueChangeFinished = onCommitAudioChange,
                            valueRange = 0f..3f,
                            defaultValue = 0.8f,
                            label = "Out",
                            valueFormatter = { "${((it * 10f).roundToInt() / 10f)}s" }
                        )
                    }
                }

                // Separate timing placement controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    AudioAdjustChip("Start -0.5s") {
                        onCommitAudioProperties(selectedAudioClip.id) { c ->
                            val newStart = (c.startMs - 500L).coerceAtLeast(0L)
                            val dur = c.durationMs
                            c.copy(startMs = newStart, endMs = newStart + dur)
                        }
                    }
                    AudioAdjustChip("At Playhead") {
                        onCommitAudioProperties(selectedAudioClip.id) { c ->
                            val maxStart = (totalDurationMs - AudioClip.MIN_DURATION_MS).coerceAtLeast(0L)
                            val newStart = currentPositionMs.coerceIn(0L, maxStart)
                            val dur = c.durationMs
                            c.copy(startMs = newStart, endMs = newStart + dur)
                        }
                    }
                    AudioAdjustChip("Start +0.5s") {
                        onCommitAudioProperties(selectedAudioClip.id) { c ->
                            val newStart = c.startMs + 500L
                            val dur = c.durationMs
                            c.copy(startMs = newStart, endMs = newStart + dur)
                        }
                    }
                    AudioAdjustChip("Dur -0.5s") {
                        onCommitAudioProperties(selectedAudioClip.id) { c ->
                            val nextEnd = (c.endMs - 500L).coerceAtLeast(c.startMs + AudioClip.MIN_DURATION_MS)
                            c.copy(endMs = nextEnd)
                        }
                    }
                    AudioAdjustChip("Dur +0.5s") {
                        onCommitAudioProperties(selectedAudioClip.id) { c ->
                            val maxEnd = c.startMs + (c.sourceDurationMs - c.sourceStartMs).coerceAtLeast(c.durationMs + 500L)
                            val nextEnd = (c.endMs + 500L).coerceAtMost(maxEnd)
                            c.copy(endMs = nextEnd)
                        }
                    }
                }

                if (onTranscribeAudioToText != null) {
                    VakEditPillButton(
                        text = if (isAutoCaptionRunning) "Transcribing Audio..." else "Audio to Text (Auto Captions)",
                        leadingIcon = Lucide.Sparkles,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        enabled = !isAutoCaptionRunning,
                        onClick = { onTranscribeAudioToText(selectedAudioClip.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Music | Effect | Device segmented pill
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            VakEditSegmentedControl(
                options = AudioPanelTab.entries,
                selectedOption = activeTab,
                onOptionSelected = onTabChange,
                labelProvider = { it.label }
            )
        }

        when (activeTab) {
            AudioPanelTab.MUSIC, AudioPanelTab.EFFECT -> {
                if (activeTab == AudioPanelTab.MUSIC) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        val categories: List<AudioCategory?> = listOf(
                            null,
                            AudioCategory.MOOD,
                            AudioCategory.HARMONY,
                            AudioCategory.TRAVEL
                        )
                        categories.forEach { category ->
                            val isSelected = selectedCategory == category
                            Box(
                                modifier = Modifier
                                    .clip(shapes.sm)
                                    .background(if (isSelected) colors.surfaceSegmentedActive else colors.surfaceCard)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) colors.borderWhite else colors.borderSubtle,
                                        shape = shapes.sm
                                    )
                                    .clickable { selectedCategory = category }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = category?.label ?: "All",
                                    style = if (isSelected) typography.labelMedium else typography.labelRegular,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    availableBundled.forEach { item ->
                        AddableAudioCard(
                            title = item.title,
                            subtitle = item.subtitle,
                            onAdd = { onAddAudio(item) }
                        )
                    }
                }
            }

            AudioPanelTab.DEVICE -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VakEditPillButton(
                        text = "Browse Audio File",
                        leadingIcon = Lucide.FolderOpen,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        onClick = onBrowseAudioFile
                    )
                    if (!hasMediaPermission) {
                        VakEditPillButton(
                            text = "Grant Media Access",
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            onClick = onRequestMediaPermission
                        )
                    }
                }

                if (deviceAudioItems.isEmpty()) {
                    Text(
                        text = "Tap \"Browse Audio File\" to import any local MP3, WAV, or M4A audio file from device storage.",
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        deviceAudioItems.forEach { audio ->
                            AddableAudioCard(
                                title = audio.title,
                                subtitle = "${audio.artist} • ${formatAudioSec(audio.durationMs)}",
                                onAdd = { onAddDeviceAudio(audio) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddableAudioCard(
    title: String,
    subtitle: String,
    onAdd: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(210.dp)
            .clip(shapes.md)
            .background(colors.surfaceCard)
            .border(1.dp, colors.borderSubtle, shapes.md)
            .clickable(onClick = onAdd)
            .padding(spacing.md)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = typography.microBadge,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(spacing.sm))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.accentPurple)
        ) {
            Icon(
                imageVector = Lucide.Plus,
                contentDescription = "Add $title",
                tint = colors.textPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun AudioAdjustChip(
    label: String,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Box(
        modifier = Modifier
            .clip(shapes.sm)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSubtle, shapes.sm)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = typography.microBadge,
            color = colors.textPrimary
        )
    }
}

private fun formatAudioSec(ms: Long): String {
    val tenths = (ms / 100L).toInt()
    return "${tenths / 10}.${tenths % 10}s"
}

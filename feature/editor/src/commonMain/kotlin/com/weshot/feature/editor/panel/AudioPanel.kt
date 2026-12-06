package com.weshot.feature.editor.panel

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
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Volume2
import com.weshot.core.designsystem.component.WeshotLabeledSlider
import com.weshot.core.designsystem.component.WeshotSegmentedControl
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.domain.model.AudioCategory
import com.weshot.core.domain.model.AudioClip
import com.weshot.feature.editor.model.BundledAudioCatalog
import com.weshot.feature.editor.model.BundledAudioItem
import kotlin.math.roundToInt

private enum class AudioModeTab(val label: String, val isSfx: Boolean) {
    MUSIC("Music", false),
    EFFECT("Effect", true)
}

/**
 * Offline Audio & SFX panel matching Figma Frame 11.
 *
 * Displays the active [AudioClip] card (volume slider, fade toggle, remove),
 * `Music | Effect` segmented pill, mood category filter, and bundled CC0 track cards.
 */
@Composable
fun AudioPanel(
    selectedAudioClip: AudioClip?,
    isSfxMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    onAddAudio: (BundledAudioItem) -> Unit,
    onPreviewVolume: (audioId: String, volume: Float) -> Unit,
    onCommitAudioChange: () -> Unit,
    onToggleFade: (audioId: String) -> Unit,
    onDeleteAudio: (audioId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    var selectedCategory by remember { mutableStateOf<AudioCategory?>(null) }

    val availableItems = remember(isSfxMode, selectedCategory) {
        if (isSfxMode) {
            BundledAudioCatalog.SfxClips
        } else {
            val cat = selectedCategory
            if (cat == null) BundledAudioCatalog.MusicTracks
            else BundledAudioCatalog.MusicTracks.filter { it.category == cat }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .padding(horizontal = spacing.lg, vertical = spacing.md)
    ) {
        // Now-Playing / Selected Audio Clip Card (Figma Frame 11 12dp-radius #272729 card)
        if (selectedAudioClip != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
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
                            .size(36.dp)
                            .clip(shapes.sm)
                            .background(colors.accentPurple)
                    ) {
                        Icon(
                            imageVector = if (selectedAudioClip.isSfx) Lucide.Sparkles else Lucide.Music,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(spacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedAudioClip.title,
                            style = typography.bodyMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selectedAudioClip.category.label} • Offline CC0",
                            style = typography.labelRegular,
                            color = colors.textSecondary
                        )
                    }
                    val hasFade = selectedAudioClip.fadeInMs > 0L || selectedAudioClip.fadeOutMs > 0L
                    Box(
                        modifier = Modifier
                            .clip(shapes.sm)
                            .background(if (hasFade) colors.accentPurple.copy(alpha = 0.22f) else colors.surfaceElevated)
                            .border(
                                1.dp,
                                if (hasFade) colors.accentPurple else colors.borderSubtle,
                                shapes.sm
                            )
                            .clickable { onToggleFade(selectedAudioClip.id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (hasFade) "Fade On" else "Fade Off",
                            style = typography.microBadge,
                            color = if (hasFade) colors.accentPurple else colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = { onDeleteAudio(selectedAudioClip.id) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Trash2,
                            contentDescription = "Remove audio",
                            tint = colors.destructiveRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                WeshotLabeledSlider(
                    value = selectedAudioClip.volume,
                    onValueChange = { vol -> onPreviewVolume(selectedAudioClip.id, vol) },
                    onValueChangeFinished = onCommitAudioChange,
                    valueRange = 0f..1f,
                    defaultValue = 0.8f,
                    leadingIcon = Lucide.Volume2,
                    valueFormatter = { "${(it * 100f).roundToInt()}%" }
                )
            }
        }

        // Music | Effect segmented pill
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            WeshotSegmentedControl(
                options = AudioModeTab.entries,
                selectedOption = if (isSfxMode) AudioModeTab.EFFECT else AudioModeTab.MUSIC,
                onOptionSelected = { onModeChange(it.isSfx) },
                labelProvider = { it.label }
            )
        }

        if (!isSfxMode) {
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
                            .padding(horizontal = 14.dp, vertical = 8.dp)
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

        // Bundled CC0 tracks row
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            availableItems.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .width(210.dp)
                        .clip(shapes.md)
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.borderSubtle, shapes.md)
                        .clickable { onAddAudio(item) }
                        .padding(spacing.md)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = typography.labelMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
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
                            contentDescription = "Add ${item.title}",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

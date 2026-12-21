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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditSegmentedControl
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AudioToTextDraft
import com.vakedit.core.domain.model.AudioToTextLanguages
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.TextApplicationMode
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.TranscriptionJobStatus

/**
 * Full Audio-to-Text transcription, review, and multilayer configuration panel.
 * Integrates seamlessly with VakEdit's dark editor design system.
 */
@Composable
fun AudioToTextReviewPanel(
    draft: AudioToTextDraft,
    onSelectLanguage: (String) -> Unit,
    onStartTranscription: () -> Unit,
    onCancelTranscription: () -> Unit,
    onRetryTranscription: () -> Unit,
    onEditSegmentText: (segmentId: String, newText: String) -> Unit,
    onToggleSegmentSelected: (segmentId: String) -> Unit,
    onSelectAllSegments: (Boolean) -> Unit,
    onSelectApplicationMode: (TextApplicationMode) -> Unit,
    onToggleApplySelectedOnly: (Boolean) -> Unit,
    onSelectTargetTrackLane: (Int) -> Unit,
    onSelectStylePreset: (TextStylePreset?) -> Unit,
    onSelectCaptionAnimation: (CaptionAnimationStyle) -> Unit,
    onApplyToTimeline: () -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.md)
            .background(colors.surfaceCard)
            .border(1.dp, colors.borderSubtle, shapes.md)
            .padding(spacing.md)
    ) {
        // Header row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Icon(
                    imageVector = Lucide.Sparkles,
                    contentDescription = null,
                    tint = colors.accentPurple,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Audio to Text",
                    style = typography.bodyMedium,
                    color = colors.textPrimary
                )
                val detectedLang = draft.detectedLanguage
                if (!detectedLang.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(colors.surfaceSegmentedActive)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = detectedLang.uppercase(),
                            style = typography.microBadge,
                            color = colors.accentPurple
                        )
                    }
                }
            }
            if (onClose != null) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Close Audio to Text",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onClose)
                )
            }
        }

        // Language selector chips
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Icon(
                imageVector = Lucide.Languages,
                contentDescription = "Language",
                tint = colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            AudioToTextLanguages.supported.forEach { lang ->
                val selected = draft.languageMode == lang.code
                Box(
                    modifier = Modifier
                        .clip(shapes.pill)
                        .background(if (selected) colors.accentPurple else colors.backgroundPrimary)
                        .border(
                            1.dp,
                            if (selected) colors.accentPurple else colors.borderSubtle,
                            shapes.pill
                        )
                        .clickable(enabled = !draft.isRunning) { onSelectLanguage(lang.code) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = lang.label,
                        style = typography.labelMedium,
                        color = colors.textPrimary
                    )
                }
            }
        }

        // Action row: Transcribe / Cancel / Retry
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (draft.isRunning) {
                VakEditPillButton(
                    text = "Cancel",
                    leadingIcon = Lucide.X,
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onCancelTranscription
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    CircularProgressIndicator(
                        color = colors.accentPurple,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = draft.progressMessage ?: "Transcribing audio...",
                        style = typography.labelMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                VakEditPillButton(
                    text = if (draft.segments.isEmpty()) "Transcribe Audio" else "Re-Transcribe",
                    leadingIcon = Lucide.Sparkles,
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    onClick = onStartTranscription
                )
                if (draft.status == TranscriptionJobStatus.FAILED || draft.status == TranscriptionJobStatus.CANCELLED) {
                    VakEditPillButton(
                        text = "Retry",
                        leadingIcon = Lucide.RefreshCw,
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
                        onClick = onRetryTranscription
                    )
                }
            }
        }

        // Error banner
        val errMsg = draft.errorMessage
        if (!errMsg.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.sm)
                    .background(colors.backgroundPrimary)
                    .border(1.dp, colors.destructiveRed, shapes.sm)
                    .padding(spacing.sm)
            ) {
                Text(
                    text = errMsg,
                    style = typography.labelMedium,
                    color = colors.destructiveRed
                )
            }
        }

        // Reviewable & Editable Segments List + Multilayer Configuration
        if (draft.segments.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Segments (${draft.selectedCount}/${draft.segments.size} selected)",
                    style = typography.labelMedium,
                    color = colors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        text = "Select All",
                        style = typography.labelMedium,
                        color = colors.accentPurple,
                        modifier = Modifier.clickable { onSelectAllSegments(true) }
                    )
                    Text(
                        text = "•",
                        style = typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "Deselect",
                        style = typography.labelMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.clickable { onSelectAllSegments(false) }
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                draft.segments.forEach { seg ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.sm)
                            .background(colors.backgroundPrimary)
                            .border(
                                1.dp,
                                if (seg.isSelected) colors.accentPurple.copy(alpha = 0.6f) else colors.borderSubtle,
                                shapes.sm
                            )
                            .padding(horizontal = spacing.xs, vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = seg.isSelected,
                            onCheckedChange = { onToggleSegmentSelected(seg.id) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = colors.accentPurple,
                                uncheckedColor = colors.textSecondary
                            ),
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${formatTimecode(seg.startMs)} – ${formatTimecode(seg.endMs)}",
                                style = typography.microBadge,
                                color = colors.textSecondary
                            )
                            OutlinedTextField(
                                value = seg.text,
                                onValueChange = { onEditSegmentText(seg.id, it) },
                                singleLine = false,
                                maxLines = 3,
                                textStyle = typography.bodyMedium.copy(color = colors.textPrimary),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accentPurple,
                                    unfocusedBorderColor = colors.borderSubtle,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Multilayer Mode Configuration
            Text(
                text = "Apply Mode",
                style = typography.labelMedium,
                color = colors.textSecondary
            )
            VakEditSegmentedControl(
                options = TextApplicationMode.entries,
                selectedOption = draft.applicationMode,
                onOptionSelected = onSelectApplicationMode,
                labelProvider = { it.displayName }
            )

            val wordTimestampsMissing = draft.applicationMode == TextApplicationMode.WORD_MULTILAYER &&
                !draft.hasWordLevelTimestamps
            if (wordTimestampsMissing) {
                Text(
                    text = "Word-level timestamps are unavailable for this transcription. Choose Sentence Layers or Single Layer mode.",
                    style = typography.labelRegular,
                    color = colors.destructiveRed
                )
            }

            // Scope (All vs Selected) & Target Track
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                listOf(false to "All Segments", true to "Selected Only").forEach { (selectedOnly, label) ->
                    val active = draft.applySelectedOnly == selectedOnly
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (active) colors.surfaceSegmentedActive else colors.backgroundPrimary)
                            .border(1.dp, if (active) colors.accentPurple else colors.borderSubtle, shapes.pill)
                            .clickable { onToggleApplySelectedOnly(selectedOnly) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(label, style = typography.labelMedium, color = colors.textPrimary)
                    }
                }

                Icon(
                    imageVector = Lucide.Layers,
                    contentDescription = "Track",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
                (0..3).forEach { lane ->
                    val active = draft.targetTrackLane == lane
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (active) colors.surfaceSegmentedActive else colors.backgroundPrimary)
                            .border(1.dp, if (active) colors.accentPurple else colors.borderSubtle, shapes.pill)
                            .clickable { onSelectTargetTrackLane(lane) }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text("Track ${lane + 1}", style = typography.labelMedium, color = colors.textPrimary)
                    }
                }
            }

            // Default Style & Animation
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                TextStylePreset.entries.forEach { preset ->
                    val active = draft.defaultStylePreset == preset
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (active) colors.accentPurple else colors.backgroundPrimary)
                            .border(1.dp, if (active) colors.accentPurple else colors.borderSubtle, shapes.pill)
                            .clickable { onSelectStylePreset(preset) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(preset.displayName, style = typography.labelMedium, color = colors.textPrimary)
                    }
                }
                CaptionAnimationStyle.entries.forEach { anim ->
                    val active = draft.captionAnimation == anim
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (active) colors.surfaceSegmentedActive else colors.backgroundPrimary)
                            .border(1.dp, if (active) colors.accentPurple else colors.borderSubtle, shapes.pill)
                            .clickable { onSelectCaptionAnimation(anim) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(anim.displayName, style = typography.labelMedium, color = colors.textPrimary)
                    }
                }
            }

            // Apply to Timeline CTA
            VakEditPillButton(
                text = "Apply to Timeline",
                leadingIcon = Lucide.Check,
                variant = VakEditPillVariant.Primary,
                enabled = !wordTimestampsMissing && (!draft.applySelectedOnly || draft.selectedCount > 0),
                onClick = onApplyToTimeline,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (safe % 1000L) / 100L
    return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}.$tenths"
}

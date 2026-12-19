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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.component.VakEditLabeledSlider
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditPrimaryCta
import com.vakedit.core.designsystem.component.VakEditSubPanelHeader
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.AudioDuckingConfig
import com.vakedit.core.domain.model.AudioFxConfig
import com.vakedit.core.domain.model.BlendMode
import com.vakedit.core.domain.model.ChromaKeyConfig
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.EffectCategory
import com.vakedit.core.domain.model.HslBand
import com.vakedit.core.domain.model.HslBandAdjustment
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.model.ProColorGrade
import com.vakedit.core.domain.model.ProjectSnapshot
import com.vakedit.core.domain.model.StabilizationConfig
import com.vakedit.core.domain.model.StickerKind
import com.vakedit.core.domain.model.TrackType
import com.vakedit.core.domain.model.TransitionAlignment
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VakProjectTemplate
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoEffectType
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.VoiceEffectPreset
import com.vakedit.core.domain.port.BatchExportItem
import com.vakedit.core.domain.port.ExportFormat
import com.vakedit.core.domain.port.SilenceCutCandidate
import kotlin.math.roundToInt

@Composable
fun ProPanelContainer(
    title: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceElevated)
            .padding(horizontal = spacing.lg, vertical = spacing.md)
    ) {
        VakEditSubPanelHeader(
            title = title,
            onCancel = onDone,
            onCommit = onDone
        )
        Spacer(Modifier.height(spacing.sm))
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            content()
        }
    }
}

@Composable
private fun ProSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit
) {
    VakEditLabeledSlider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        label = label,
        valueFormatter = { valueLabel }
    )
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    Box(
        modifier = Modifier
            .clip(shapes.pill)
            .background(if (selected) colors.accentPurple else colors.surfaceCard)
            .border(1.dp, if (selected) colors.accentPurple else colors.borderSubtle, shapes.pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = typography.labelMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
fun TransitionsPanel(
    clip: VideoClip?,
    onSetTransition: (String, ClipTransition, Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProPanelContainer(title = "Transitions", onDone = onDone, modifier = modifier) {
        if (clip == null) {
            Text("Select a video clip", color = VakEditTheme.colors.textSecondary)
            return@ProPanelContainer
        }
        val current = clip.transitionOut
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            TransitionType.entries.forEach { t ->
                FilterChipPill(
                    label = t.displayName,
                    selected = current.type == t,
                    onClick = { onSetTransition(clip.id, current.copy(type = t), false) }
                )
            }
        }
        ProSlider(
            label = "Duration",
            value = current.durationMs.toFloat(),
            valueRange = 100f..3000f,
            valueLabel = "${((current.durationMs / 100f).roundToInt() / 10.0)}s",
            onValueChange = { ms -> onSetTransition(clip.id, current.copy(durationMs = ms.toLong()), false) }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TransitionAlignment.entries.forEach { align ->
                FilterChipPill(
                    label = align.displayName,
                    selected = current.alignment == align,
                    onClick = { onSetTransition(clip.id, current.copy(alignment = align), false) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VakEditPillButton(
                text = "Apply to All Cuts",
                variant = VakEditPillVariant.Secondary,
                size = VakEditPillSize.Compact,
                onClick = { onSetTransition(clip.id, current, true) }
            )
            VakEditPillButton(
                text = "Remove",
                variant = VakEditPillVariant.Outline,
                size = VakEditPillSize.Compact,
                onClick = { onSetTransition(clip.id, ClipTransition(), false) }
            )
        }
    }
}

@Composable
fun MaskingPanel(
    clip: VideoClip?,
    onUpdateMask: (String, LayerMask) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProPanelContainer(title = "Masking & Feathering", onDone = onDone, modifier = modifier) {
        if (clip == null) {
            Text("Select a video clip", color = VakEditTheme.colors.textSecondary)
            return@ProPanelContainer
        }
        val mask = clip.mask
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            MaskShape.entries.forEach { shape ->
                FilterChipPill(
                    label = shape.displayName,
                    selected = mask.shape == shape,
                    onClick = { onUpdateMask(clip.id, mask.copy(shape = shape)) }
                )
            }
        }
        ProSlider(
            label = "Feather",
            value = mask.feather,
            valueRange = 0.01f..0.45f,
            valueLabel = "${(mask.feather * 100).roundToInt()}%",
            onValueChange = { onUpdateMask(clip.id, mask.copy(feather = it)) }
        )
        ProSlider(
            label = "Scale",
            value = mask.scale,
            valueRange = 0.25f..2.5f,
            valueLabel = "${(mask.scale * 100).roundToInt()}%",
            onValueChange = { onUpdateMask(clip.id, mask.copy(scale = it)) }
        )
        ProSlider(
            label = "Rotation",
            value = mask.rotationDeg,
            valueRange = -180f..180f,
            valueLabel = "${mask.rotationDeg.roundToInt()}°",
            onValueChange = { onUpdateMask(clip.id, mask.copy(rotationDeg = it)) }
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Invert Mask", color = VakEditTheme.colors.textPrimary, style = VakEditTheme.typography.labelMedium)
            Switch(checked = mask.invert, onCheckedChange = { onUpdateMask(clip.id, mask.copy(invert = it)) })
        }
    }
}

@Composable
fun BlendOpacityPanel(
    clip: VideoClip?,
    onUpdateBlend: (String, BlendMode, Float) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProPanelContainer(title = "Blend Mode & Opacity", onDone = onDone, modifier = modifier) {
        if (clip == null) {
            Text("Select a clip", color = VakEditTheme.colors.textSecondary)
            return@ProPanelContainer
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            BlendMode.entries.forEach { mode ->
                FilterChipPill(
                    label = mode.displayName,
                    selected = clip.blendMode == mode,
                    onClick = { onUpdateBlend(clip.id, mode, clip.opacity) }
                )
            }
        }
        ProSlider(
            label = "Opacity",
            value = clip.opacity,
            valueRange = 0f..1f,
            valueLabel = "${(clip.opacity * 100).roundToInt()}%",
            onValueChange = { onUpdateBlend(clip.id, clip.blendMode, it) }
        )
    }
}

@Composable
fun ProTimelineQuickBar(
    project: VideoProject,
    onToggleSnap: () -> Unit,
    onToggleRipple: () -> Unit,
    onToggleProxy: () -> Unit,
    onGroupCompound: () -> Unit,
    onToggleTrackLock: (TrackType) -> Unit,
    onToggleTrackMute: (TrackType) -> Unit,
    modifier: Modifier = Modifier
) {
    val v1Locked = project.trackHeaders.firstOrNull { it.type == TrackType.VIDEO }?.isLocked == true
    val a1Muted = project.trackHeaders.firstOrNull { it.type == TrackType.AUDIO }?.isMuted == true
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .background(VakEditTheme.colors.backgroundPrimary)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        FilterChipPill("Snap", project.magneticSnapEnabled, onToggleSnap)
        FilterChipPill("Ripple", project.rippleDeleteEnabled, onToggleRipple)
        FilterChipPill("Proxy", project.proxyModeEnabled, onToggleProxy)
        FilterChipPill("Group (${project.compoundGroups.size})", false, onGroupCompound)
        FilterChipPill("V1 Lock", v1Locked) { onToggleTrackLock(TrackType.VIDEO) }
        FilterChipPill("A1 Mute", a1Muted) { onToggleTrackMute(TrackType.AUDIO) }
    }
}

@Composable
fun ProColorPanel(
    clip: VideoClip?,
    beforeAfterSplitX: Float,
    onUpdateColor: (String, ProColorGrade) -> Unit,
    onUpdateStabilization: (String, StabilizationConfig) -> Unit,
    onSplitChange: (Float) -> Unit,
    onSavePreset: (String, ProColorGrade) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf("Basic") }
    var selectedHslBand by remember { mutableStateOf(HslBand.RED) }
    ProPanelContainer(title = "Pro Color, Wheels, HSL & Stabilize", onDone = onDone, modifier = modifier) {
        if (clip == null) {
            Text("Select a video clip", color = VakEditTheme.colors.textSecondary)
            return@ProPanelContainer
        }
        val g = clip.colorGrade
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Basic", "Wheels", "HSL", "Stabilize").forEach { tab ->
                FilterChipPill(tab, activeTab == tab) { activeTab = tab }
            }
        }
        ProSlider("Before/After Wipe", beforeAfterSplitX, 0f..1f, "${(beforeAfterSplitX * 100).roundToInt()}%", onSplitChange)
        when (activeTab) {
            "Basic" -> {
                ProSlider("Exposure", g.exposure, -1f..1f, "${(g.exposure * 100).roundToInt()}", { onUpdateColor(clip.id, g.copy(exposure = it)) })
                ProSlider("Contrast", g.contrast, 0.5f..1.5f, "${(g.contrast * 100).roundToInt()}%", { onUpdateColor(clip.id, g.copy(contrast = it)) })
                ProSlider("Highlights", g.highlights, -1f..1f, "${(g.highlights * 100).roundToInt()}", { onUpdateColor(clip.id, g.copy(highlights = it)) })
                ProSlider("Shadows", g.shadows, -1f..1f, "${(g.shadows * 100).roundToInt()}", { onUpdateColor(clip.id, g.copy(shadows = it)) })
                ProSlider("Temperature", g.temperature, -1f..1f, "${(g.temperature * 100).roundToInt()}", { onUpdateColor(clip.id, g.copy(temperature = it)) })
                ProSlider("Saturation", g.saturation, 0f..2f, "${(g.saturation * 100).roundToInt()}%", { onUpdateColor(clip.id, g.copy(saturation = it)) })
            }
            "Wheels" -> {
                ProSlider("Lift Luma", g.colorWheels.liftLuma, -0.5f..0.5f, "${(g.colorWheels.liftLuma * 100).roundToInt()}", {
                    onUpdateColor(clip.id, g.copy(colorWheels = g.colorWheels.copy(liftLuma = it)))
                })
                ProSlider("Gamma Luma", g.colorWheels.gammaLuma, -0.5f..0.5f, "${(g.colorWheels.gammaLuma * 100).roundToInt()}", {
                    onUpdateColor(clip.id, g.copy(colorWheels = g.colorWheels.copy(gammaLuma = it)))
                })
                ProSlider("Gain Luma", g.colorWheels.gainLuma, -0.5f..0.5f, "${(g.colorWheels.gainLuma * 100).roundToInt()}", {
                    onUpdateColor(clip.id, g.copy(colorWheels = g.colorWheels.copy(gainLuma = it)))
                })
            }
            "HSL" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    HslBand.entries.forEach { band ->
                        FilterChipPill(band.displayName, selectedHslBand == band) { selectedHslBand = band }
                    }
                }
                val adj = g.hslAdjustments[selectedHslBand] ?: HslBandAdjustment()
                ProSlider("Hue", adj.hueShiftDeg, -45f..45f, "${adj.hueShiftDeg.roundToInt()}°") {
                    onUpdateColor(clip.id, g.copy(hslAdjustments = g.hslAdjustments + (selectedHslBand to adj.copy(hueShiftDeg = it))))
                }
                ProSlider("Sat", adj.saturationScale, 0f..2f, "${(adj.saturationScale * 100).roundToInt()}%") {
                    onUpdateColor(clip.id, g.copy(hslAdjustments = g.hslAdjustments + (selectedHslBand to adj.copy(saturationScale = it))))
                }
                ProSlider("Lum", adj.luminanceShift, -0.5f..0.5f, "${(adj.luminanceShift * 100).roundToInt()}") {
                    onUpdateColor(clip.id, g.copy(hslAdjustments = g.hslAdjustments + (selectedHslBand to adj.copy(luminanceShift = it))))
                }
            }
            else -> {
                ProSlider("Stabilization", clip.stabilization.strength, 0f..1f, "${(clip.stabilization.strength * 100).roundToInt()}%", {
                    onUpdateStabilization(clip.id, clip.stabilization.copy(enabled = it > 0.01f, strength = it))
                })
                ProSlider("Motion Blur", clip.stabilization.motionBlurStrength, 0f..1f, "${(clip.stabilization.motionBlurStrength * 100).roundToInt()}%", {
                    onUpdateStabilization(clip.id, clip.stabilization.copy(motionBlurStrength = it))
                })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VakEditPillButton(
                text = "Save Preset",
                variant = VakEditPillVariant.Secondary,
                size = VakEditPillSize.Compact,
                onClick = { onSavePreset("Grade ${clip.id.takeLast(4)}", g) }
            )
            VakEditPillButton(
                text = "Reset All",
                variant = VakEditPillVariant.Outline,
                size = VakEditPillSize.Compact,
                onClick = { onUpdateColor(clip.id, ProColorGrade()) }
            )
        }
    }
}

@Composable
fun VideoEffectsPanel(
    clip: VideoClip?,
    onAddEffect: (String, VideoEffectType) -> Unit,
    onUpdateEffect: (String, String, Float) -> Unit,
    onRemoveEffect: (String, String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCat by remember { mutableStateOf<EffectCategory?>(null) }
    ProPanelContainer(title = "Video Effects Library", onDone = onDone, modifier = modifier) {
        if (clip == null) {
            Text("Select a video clip", color = VakEditTheme.colors.textSecondary)
            return@ProPanelContainer
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChipPill("All", selectedCat == null) { selectedCat = null }
            EffectCategory.entries.forEach { cat ->
                FilterChipPill(cat.displayName, selectedCat == cat) { selectedCat = cat }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            VideoEffectType.entries.filter { selectedCat == null || it.category == selectedCat }.forEach { fx ->
                FilterChipPill("+ ${fx.displayName}", clip.effects.any { it.type == fx }) {
                    onAddEffect(clip.id, fx)
                }
            }
        }
        clip.effects.forEach { inst ->
            Column(modifier = Modifier.fillMaxWidth().clip(VakEditTheme.shapes.md).background(VakEditTheme.colors.surfaceCard).padding(8.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(inst.type.displayName, color = VakEditTheme.colors.textPrimary, style = VakEditTheme.typography.labelMedium)
                    VakEditPillButton(text = "Remove", variant = VakEditPillVariant.Outline, size = VakEditPillSize.Compact, onClick = { onRemoveEffect(clip.id, inst.id) })
                }
                ProSlider("Intensity", inst.intensity, 0f..1f, "${(inst.intensity * 100).roundToInt()}%") {
                    onUpdateEffect(clip.id, inst.id, it)
                }
            }
        }
    }
}

@Composable
fun ChromaKeyPanel(
    clip: VideoClip?,
    onUpdateChromaKey: (String, ChromaKeyConfig) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProPanelContainer(title = "Chroma Key & AI Background", onDone = onDone, modifier = modifier) {
        if (clip == null) {
            Text("Select a video clip", color = VakEditTheme.colors.textSecondary)
            return@ProPanelContainer
        }
        val ck = clip.chromaKey
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Enable Chroma Key", color = VakEditTheme.colors.textPrimary)
            Switch(checked = ck.enabled, onCheckedChange = { onUpdateChromaKey(clip.id, ck.copy(enabled = it)) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(0xFF00B140L to "Green", 0xFF0047BBL to "Blue", 0xFF101010L to "Black").forEach { (col, name) ->
                FilterChipPill(name, ck.keyColorArgb == col) {
                    onUpdateChromaKey(clip.id, ck.copy(enabled = true, keyColorArgb = col))
                }
            }
        }
        ProSlider("Similarity", ck.similarity, 0.05f..0.8f, "${(ck.similarity * 100).roundToInt()}%") {
            onUpdateChromaKey(clip.id, ck.copy(similarity = it))
        }
        ProSlider("Edge Refinement", ck.edgeRefinement, 0.02f..0.5f, "${(ck.edgeRefinement * 100).roundToInt()}%") {
            onUpdateChromaKey(clip.id, ck.copy(edgeRefinement = it))
        }
        ProSlider("Spill Suppression", ck.spillSuppression, 0f..1f, "${(ck.spillSuppression * 100).roundToInt()}%") {
            onUpdateChromaKey(clip.id, ck.copy(spillSuppression = it))
        }
    }
}

@Composable
fun SmartReframePanel(
    currentRatio: AspectRatio,
    onApplyReframe: (AspectRatio) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProPanelContainer(title = "Smart Reframe & Subject Tracking", onDone = onDone, modifier = modifier) {
        Text("Auto-center subject across target aspect ratios:", color = VakEditTheme.colors.textSecondary, style = VakEditTheme.typography.labelRegular)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf(AspectRatio.RATIO_9_16, AspectRatio.RATIO_1_1, AspectRatio.RATIO_4_5, AspectRatio.RATIO_16_9).forEach { ratio ->
                FilterChipPill(ratio.label, currentRatio == ratio) { onApplyReframe(ratio) }
            }
        }
    }
}

@Composable
fun ProAudioPanel(
    selectedAudio: AudioClip?,
    audioDucking: AudioDuckingConfig,
    isRecordingVoiceover: Boolean,
    currentPositionMs: Long,
    onStartVoiceover: () -> Unit,
    onStopVoiceover: () -> Unit,
    onDetectBeats: (String) -> Unit,
    onUpdateDucking: (AudioDuckingConfig) -> Unit,
    onUpdateFx: (String, AudioFxConfig) -> Unit,
    onAddVolumeKeyframe: (String, Long, Float) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    ProPanelContainer(title = "Audio Pro DSP, Voiceover & Beats", onDone = onDone, modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VakEditPrimaryCta(
                text = if (isRecordingVoiceover) "Stop Voiceover" else "Record Voiceover",
                onClick = if (isRecordingVoiceover) onStopVoiceover else onStartVoiceover
            )
            if (selectedAudio != null) {
                VakEditPillButton(text = "Detect Beats", variant = VakEditPillVariant.Secondary, size = VakEditPillSize.Compact, onClick = {
                    onDetectBeats(selectedAudio.id)
                })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Auto-Duck Music on Speech", color = VakEditTheme.colors.textPrimary)
            Switch(checked = audioDucking.enabled, onCheckedChange = { onUpdateDucking(audioDucking.copy(enabled = it)) })
        }
        if (audioDucking.enabled) {
            ProSlider("Duck Strength", audioDucking.strengthDb, -24f..-3f, "${audioDucking.strengthDb.roundToInt()} dB") {
                onUpdateDucking(audioDucking.copy(strengthDb = it))
            }
        }
        if (selectedAudio != null) {
            val fx = selectedAudio.fxConfig
            ProSlider("Denoise / Voice Isolation", fx.denoiseStrength, 0f..1f, "${(fx.denoiseStrength * 100).roundToInt()}%") {
                onUpdateFx(selectedAudio.id, fx.copy(denoiseStrength = it))
            }
            ProSlider("Echo Mix", fx.echoMix, 0f..0.7f, "${(fx.echoMix * 100).roundToInt()}%") {
                onUpdateFx(selectedAudio.id, fx.copy(echoMix = it))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                VoiceEffectPreset.entries.forEach { preset ->
                    FilterChipPill(preset.displayName, fx.voicePreset == preset) {
                        onUpdateFx(selectedAudio.id, fx.copy(voicePreset = preset))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("-14 LUFS Normalize", color = VakEditTheme.colors.textPrimary)
                Switch(checked = fx.normalizeLufs, onCheckedChange = { onUpdateFx(selectedAudio.id, fx.copy(normalizeLufs = it)) })
            }
            VakEditPillButton(text = "+ Volume Keyframe @ Playhead", variant = VakEditPillVariant.Secondary, size = VakEditPillSize.Compact, onClick = {
                onAddVolumeKeyframe(selectedAudio.id, (currentPositionMs - selectedAudio.startMs).coerceAtLeast(0L), selectedAudio.volume)
            })
        }
    }
}

@Composable
fun StickersAndTtsPanel(
    onAddSticker: (String, String, StickerKind) -> Unit,
    onGenerateTts: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    var ttsText by remember { mutableStateOf("Welcome to VakEdit") }
    ProPanelContainer(title = "Stickers, Lower-Thirds & TTS", onDone = onDone, modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf(
                Triple("stk_fire", "🔥 Fire", StickerKind.STICKER),
                Triple("stk_subscribe", "Subscribe Lower-Third", StickerKind.LOWER_THIRD),
                Triple("stk_blur", "Face Blur Box", StickerKind.BLUR_MOSAIC),
                Triple("stk_sparkle", "✨ Sparkle GIF", StickerKind.GIF)
            ).forEach { (id, label, kind) ->
                FilterChipPill(label, false) { onAddSticker(id, label, kind) }
            }
        }
        OutlinedTextField(
            value = ttsText,
            onValueChange = { ttsText = it },
            label = { Text("Text-to-Speech Script") },
            modifier = Modifier.fillMaxWidth()
        )
        VakEditPrimaryCta(text = "Generate TTS Voice", onClick = { onGenerateTts(ttsText) })
    }
}

@Composable
fun AiSmartToolsPanel(
    candidates: List<SilenceCutCandidate>,
    onScanSilence: () -> Unit,
    onApplyCuts: (Set<String>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIds = remember(candidates) { mutableStateListOf<String>().apply { addAll(candidates.map { it.id }) } }
    ProPanelContainer(title = "AI Smart Cut & Enhancement", onDone = onDone, modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VakEditPrimaryCta(text = "Scan Silence & Fillers", onClick = onScanSilence)
            if (candidates.isNotEmpty()) {
                VakEditPillButton(text = "Apply ${selectedIds.size} Cuts", variant = VakEditPillVariant.Secondary, size = VakEditPillSize.Compact, onClick = {
                    onApplyCuts(selectedIds.toSet())
                })
            }
        }
        candidates.forEach { cand ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Checkbox(
                    checked = cand.id in selectedIds,
                    onCheckedChange = { checked -> if (checked) selectedIds.add(cand.id) else selectedIds.remove(cand.id) }
                )
                Text("${cand.reason} (${cand.startMs}ms - ${cand.endMs}ms)", color = VakEditTheme.colors.textPrimary, style = VakEditTheme.typography.labelRegular)
            }
        }
    }
}

@Composable
fun VersionHistoryAndTemplatesPanel(
    snapshots: List<ProjectSnapshot>,
    templates: List<VakProjectTemplate>,
    onSaveSnapshot: (String) -> Unit,
    onRestoreSnapshot: (ProjectSnapshot) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    var snapLabel by remember { mutableStateOf("Checkpoint") }
    ProPanelContainer(title = "Version History & Templates", onDone = onDone, modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VakEditPillButton(text = "Save Snapshot", variant = VakEditPillVariant.Secondary, size = VakEditPillSize.Compact, onClick = { onSaveSnapshot(snapLabel) })
            VakEditPillButton(text = "Save .vak Template", variant = VakEditPillVariant.Outline, size = VakEditPillSize.Compact, onClick = { onSaveTemplate("My Template") })
        }
        snapshots.take(6).forEach { snap ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().clip(VakEditTheme.shapes.sm).background(VakEditTheme.colors.surfaceCard).padding(8.dp)
            ) {
                Text("${snap.label} (${if (snap.isAutoSave) "Auto" else "Manual"})", color = VakEditTheme.colors.textPrimary)
                VakEditPillButton(text = "Restore", variant = VakEditPillVariant.Secondary, size = VakEditPillSize.Compact, onClick = { onRestoreSnapshot(snap) })
            }
        }
        if (templates.isNotEmpty()) {
            Text("Saved Templates (${templates.size})", color = VakEditTheme.colors.textSecondary)
        }
    }
}

@Composable
fun BatchExportPanel(
    batchStatus: String?,
    onStartBatchExport: (List<BatchExportItem>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    var export916 by remember { mutableStateOf(true) }
    var export11 by remember { mutableStateOf(true) }
    var export169 by remember { mutableStateOf(false) }
    ProPanelContainer(title = "Batch & Multi-Aspect Export", onDone = onDone, modifier = modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChipPill("9:16 Vertical", export916) { export916 = !export916 }
            FilterChipPill("1:1 Square", export11) { export11 = !export11 }
            FilterChipPill("16:9 Wide", export169) { export169 = !export169 }
        }
        if (batchStatus != null) {
            Text(batchStatus, color = VakEditTheme.colors.accentPurple)
        }
        VakEditPrimaryCta(
            text = "Start Batch Export",
            onClick = {
                val items = buildList {
                    if (export916) add(BatchExportItem("b1", AspectRatio.RATIO_9_16, ExportFormat.MP4_H264))
                    if (export11) add(BatchExportItem("b2", AspectRatio.RATIO_1_1, ExportFormat.MP4_H264))
                    if (export169) add(BatchExportItem("b3", AspectRatio.RATIO_16_9, ExportFormat.MP4_H264))
                }
                onStartBatchExport(items)
            }
        )
    }
}

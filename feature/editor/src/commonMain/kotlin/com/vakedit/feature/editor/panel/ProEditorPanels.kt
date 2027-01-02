package com.vakedit.feature.editor.panel

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Ban
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LockOpen
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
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
import com.vakedit.core.domain.model.ProColorGrade
import com.vakedit.core.domain.model.ProjectSnapshot
import com.vakedit.core.domain.model.StabilizationConfig
import com.vakedit.core.domain.model.StickerKind
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.domain.model.TrackType
import com.vakedit.core.domain.model.TransitionAlignment
import com.vakedit.core.domain.model.TransitionCategory
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VakProjectTemplate
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoEffectType
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.VoiceEffectPreset
import com.vakedit.core.domain.port.BatchExportItem
import com.vakedit.core.domain.port.ExportFormat
import com.vakedit.core.domain.port.SilenceCutCandidate
import com.vakedit.feature.editor.TransitionCutContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
    cutContext: TransitionCutContext? = null,
    onPreviewTransition: (String, ClipTransition, Boolean) -> Unit,
    onApplyToAllCuts: (ClipTransition) -> Unit,
    onCancel: () -> Unit,
    onCommit: () -> Unit,
    enableVerticalScroll: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    if (clip == null) {
        ProPanelContainer(title = "Transitions", onDone = onCancel, modifier = modifier) {
            Text(
                text = "Add or split a clip to add a transition",
                style = typography.bodyMedium,
                color = colors.textSecondary
            )
        }
        return
    }

    val current = clip.transitionOut
    var selectedCategory by remember(clip.id, cutContext?.leftClipId) {
        mutableStateOf(current.type.category ?: TransitionCategory.BASE)
    }
    val categoryTransitions = remember(selectedCategory) {
        TransitionType.byCategory(selectedCategory)
    }
    val formattedDuration = remember(current.durationMs) {
        val tenths = (current.durationMs / 100f).roundToInt()
        val whole = tenths / 10
        val frac = tenths % 10
        "$whole.${frac}s"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceElevated)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (enableVerticalScroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = spacing.lg, vertical = spacing.md)
        ) {
            // Top VN-style category tabs (Base | Matte | Effect) + cut badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    TransitionCategory.entries.forEach { category ->
                        val active = category == selectedCategory
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedCategory = category }
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = category.displayName,
                                style = typography.bodyMedium,
                                color = if (active) colors.textPrimary else colors.textSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(2.dp)
                                    .clip(shapes.pill)
                                    .background(if (active) colors.accentPurple else Color.Transparent)
                            )
                        }
                    }
                }
                if (cutContext != null) {
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(colors.surfaceCard)
                            .border(1.dp, colors.borderSubtle, shapes.pill)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${cutContext.leftClipLabel} ⇄ ${cutContext.rightClipLabel}",
                            style = typography.microBadge,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            // Horizontal scrollable effect cards: None + 12 category cards
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 2.dp)
            ) {
                TransitionCardItem(
                    label = "None",
                    selected = current.type == TransitionType.NONE,
                    onClick = {
                        onPreviewTransition(clip.id, ClipTransition(), false)
                    },
                    iconContent = { isSel ->
                        Icon(
                            imageVector = Lucide.Ban,
                            contentDescription = "No transition",
                            tint = if (isSel) colors.accentPurple else colors.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                )
                categoryTransitions.forEach { transitionType ->
                    val isSelected = current.type == transitionType
                    TransitionCardItem(
                        label = transitionType.displayName,
                        selected = isSelected,
                        onClick = {
                            val nextDuration = if (current.type == TransitionType.NONE) {
                                transitionType.defaultDurationMs
                            } else {
                                current.durationMs.coerceIn(100L, 3000L)
                            }
                            onPreviewTransition(
                                clip.id,
                                current.copy(
                                    type = transitionType,
                                    durationMs = nextDuration,
                                    easing = transitionType.defaultEasing
                                ),
                                true
                            )
                        },
                        iconContent = { isSel ->
                            TransitionEffectGlyph(
                                type = transitionType,
                                primaryColor = if (isSel) colors.textPrimary else colors.textSecondary,
                                accentColor = colors.accentPurple
                            )
                        }
                    )
                }
            }

            // Duration slider row (0.1s .. 3.0s)
            VakEditLabeledSlider(
                value = current.durationMs.toFloat().coerceIn(100f, 3000f),
                onValueChange = { ms ->
                    onPreviewTransition(
                        clip.id,
                        current.copy(durationMs = ms.roundToInt().toLong().coerceIn(100L, 3000L)),
                        false
                    )
                },
                valueRange = 100f..3000f,
                label = "Duration",
                valueFormatter = { formattedDuration }
            )

            // Alignment selector chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Alignment",
                    style = typography.labelMedium,
                    color = colors.textSecondary
                )
                Spacer(Modifier.width(4.dp))
                TransitionAlignment.entries.forEach { align ->
                    FilterChipPill(
                        label = align.displayName,
                        selected = current.alignment == align,
                        onClick = {
                            onPreviewTransition(clip.id, current.copy(alignment = align), false)
                        }
                    )
                }
            }
        }

        // VN-style Bottom Action Bar (X Cancel | CheckCheck Apply All Cuts | Check Confirm)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.borderSubtle.copy(alpha = 0.6f))
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(colors.surfaceDarkest)
                .padding(horizontal = spacing.lg)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Cancel transitions",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(shapes.pill)
                    .clickable { onApplyToAllCuts(current) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(modifier = Modifier.width(22.dp).height(18.dp)) {
                    Icon(
                        imageVector = Lucide.Check,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp).align(Alignment.CenterStart)
                    )
                    Icon(
                        imageVector = Lucide.Check,
                        contentDescription = null,
                        tint = colors.accentPurple,
                        modifier = Modifier.size(16.dp).offset(x = 6.dp).align(Alignment.CenterStart)
                    )
                }
                Text(
                    text = "Apply All",
                    style = typography.labelMedium,
                    color = colors.textPrimary
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(shapes.circle)
                    .background(colors.accentPurple)
                    .clickable(onClick = onCommit)
            ) {
                Icon(
                    imageVector = Lucide.Check,
                    contentDescription = "Apply transition",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TransitionCardItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    iconContent: @Composable (Boolean) -> Unit
) {
    val colors = VakEditTheme.colors
    val typography = VakEditTheme.typography
    val cardShape = RoundedCornerShape(10.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(66.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(cardShape)
                .background(if (selected) colors.surfaceElevated else colors.surfaceCard)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) colors.accentPurple else colors.borderSubtle,
                    shape = cardShape
                )
        ) {
            iconContent(selected)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = typography.microBadge,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TransitionEffectGlyph(
    type: TransitionType,
    primaryColor: Color,
    accentColor: Color
) {
    Canvas(modifier = Modifier.size(32.dp)) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        when (type) {
            TransitionType.FADE -> {
                drawRoundRect(
                    color = primaryColor.copy(alpha = 0.28f),
                    size = Size(w * 0.48f, h * 0.72f),
                    topLeft = Offset(w * 0.1f, h * 0.14f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = Color.Black,
                    size = Size(w * 0.48f, h * 0.72f),
                    topLeft = Offset(w * 0.42f, h * 0.14f),
                    cornerRadius = CornerRadius(4f, 4f),
                    style = stroke
                )
            }
            TransitionType.WHITE_FLASH -> {
                drawCircle(color = primaryColor.copy(alpha = 0.25f), radius = w * 0.38f)
                drawStarRays(cx, cy, w * 0.4f, primaryColor)
            }
            TransitionType.ZOOM -> {
                drawRect(color = primaryColor, topLeft = Offset(w * 0.14f, h * 0.14f), size = Size(w * 0.72f, h * 0.72f), style = stroke)
                drawRect(color = accentColor, topLeft = Offset(w * 0.3f, h * 0.3f), size = Size(w * 0.4f, h * 0.4f), style = stroke)
            }
            TransitionType.ZOOM_OUT_TUNNEL -> {
                drawCircle(color = primaryColor, radius = w * 0.42f, style = stroke)
                drawCircle(color = accentColor, radius = w * 0.24f, style = stroke)
                drawCircle(color = primaryColor, radius = w * 0.08f)
            }
            TransitionType.DISSOLVE, TransitionType.CROSSFADE -> {
                drawRect(color = primaryColor.copy(alpha = 0.5f), topLeft = Offset(w * 0.12f, h * 0.18f), size = Size(w * 0.46f, h * 0.54f), style = stroke)
                drawRect(color = accentColor, topLeft = Offset(w * 0.42f, h * 0.28f), size = Size(w * 0.46f, h * 0.54f), style = stroke)
            }
            TransitionType.SLIDE, TransitionType.PUSH_RIGHT -> {
                val offset = if (type == TransitionType.SLIDE) -1 else 1
                drawLine(primaryColor, Offset(w * 0.18f, cy), Offset(w * 0.82f, cy), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                val tipX = if (offset < 0) w * 0.18f else w * 0.82f
                val backX = tipX - offset * w * 0.22f
                drawLine(accentColor, Offset(tipX, cy), Offset(backX, cy - h * 0.2f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(accentColor, Offset(tipX, cy), Offset(backX, cy + h * 0.2f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            TransitionType.WIPE -> {
                drawRect(color = primaryColor.copy(alpha = 0.45f), size = Size(w * 0.8f, h * 0.7f), topLeft = Offset(w * 0.1f, h * 0.15f), style = stroke)
                drawRect(color = accentColor.copy(alpha = 0.65f), size = Size(w * 0.4f, h * 0.7f), topLeft = Offset(w * 0.1f, h * 0.15f))
            }
            TransitionType.BLUR -> {
                drawCircle(color = primaryColor.copy(alpha = 0.25f), radius = w * 0.4f)
                drawCircle(color = primaryColor.copy(alpha = 0.5f), radius = w * 0.26f)
                drawCircle(color = accentColor, radius = w * 0.12f)
            }
            TransitionType.SPIN -> {
                drawArc(color = primaryColor, startAngle = -60f, sweepAngle = 250f, useCenter = false, topLeft = Offset(w * 0.16f, h * 0.16f), size = Size(w * 0.68f, h * 0.68f), style = stroke)
                drawCircle(color = accentColor, radius = 3.dp.toPx(), center = Offset(cx + w * 0.2f, h * 0.18f))
            }
            TransitionType.BLINK -> {
                drawRect(color = primaryColor, topLeft = Offset(w * 0.1f, h * 0.16f), size = Size(w * 0.8f, h * 0.16f))
                drawRect(color = primaryColor, topLeft = Offset(w * 0.1f, h * 0.68f), size = Size(w * 0.8f, h * 0.16f))
                drawCircle(color = accentColor, radius = w * 0.1f)
            }
            TransitionType.MATTE_CIRCLE -> {
                drawCircle(color = primaryColor, radius = w * 0.36f, style = stroke)
                drawCircle(color = accentColor.copy(alpha = 0.45f), radius = w * 0.22f)
            }
            TransitionType.MATTE_DIAMOND -> {
                val p = Path().apply {
                    moveTo(cx, h * 0.1f); lineTo(w * 0.9f, cy); lineTo(cx, h * 0.9f); lineTo(w * 0.1f, cy); close()
                }
                drawPath(p, accentColor.copy(alpha = 0.35f))
                drawPath(p, primaryColor, style = stroke)
            }
            TransitionType.MATTE_RECTANGLE -> {
                drawRect(color = primaryColor, topLeft = Offset(w * 0.14f, h * 0.22f), size = Size(w * 0.72f, h * 0.56f), style = stroke)
                drawRect(color = accentColor.copy(alpha = 0.45f), topLeft = Offset(w * 0.28f, h * 0.34f), size = Size(w * 0.44f, h * 0.32f))
            }
            TransitionType.MATTE_BLINDS_H -> {
                for (i in 0..3) {
                    val y = h * (0.16f + i * 0.2f)
                    drawLine(if (i % 2 == 0) primaryColor else accentColor, Offset(w * 0.14f, y), Offset(w * 0.86f, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            TransitionType.MATTE_BLINDS_V -> {
                for (i in 0..3) {
                    val x = w * (0.16f + i * 0.2f)
                    drawLine(if (i % 2 == 0) primaryColor else accentColor, Offset(x, h * 0.14f), Offset(x, h * 0.86f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            TransitionType.MATTE_DIAGONAL -> {
                val p = Path().apply { moveTo(w * 0.12f, h * 0.12f); lineTo(w * 0.88f, h * 0.12f); lineTo(w * 0.12f, h * 0.88f); close() }
                drawPath(p, accentColor.copy(alpha = 0.5f))
                drawLine(primaryColor, Offset(w * 0.14f, h * 0.86f), Offset(w * 0.86f, h * 0.14f), strokeWidth = 2.dp.toPx())
            }
            TransitionType.MATTE_BARN_DOOR -> {
                drawRect(color = accentColor.copy(alpha = 0.45f), topLeft = Offset(w * 0.32f, h * 0.14f), size = Size(w * 0.36f, h * 0.72f))
                drawLine(primaryColor, Offset(w * 0.32f, h * 0.14f), Offset(w * 0.32f, h * 0.86f), strokeWidth = 2.dp.toPx())
                drawLine(primaryColor, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f, h * 0.86f), strokeWidth = 2.dp.toPx())
            }
            TransitionType.MATTE_RADIAL_CLOCK -> {
                drawCircle(color = primaryColor.copy(alpha = 0.4f), radius = w * 0.38f, style = stroke)
                drawArc(color = accentColor.copy(alpha = 0.6f), startAngle = -90f, sweepAngle = 210f, useCenter = true, topLeft = Offset(w * 0.12f, h * 0.12f), size = Size(w * 0.76f, h * 0.76f))
            }
            TransitionType.MATTE_GRID -> {
                for (r in 0..2) for (c in 0..2) {
                    val col = if ((r + c) % 2 == 0) accentColor else primaryColor.copy(alpha = 0.45f)
                    drawRect(color = col, topLeft = Offset(w * (0.16f + c * 0.24f), h * (0.16f + r * 0.24f)), size = Size(w * 0.18f, h * 0.18f))
                }
            }
            TransitionType.MATTE_INK -> {
                drawCircle(color = accentColor.copy(alpha = 0.6f), radius = w * 0.26f, center = Offset(cx, cy))
                drawCircle(color = primaryColor, radius = w * 0.14f, center = Offset(cx - w * 0.18f, cy - h * 0.14f))
                drawCircle(color = primaryColor, radius = w * 0.12f, center = Offset(cx + w * 0.18f, cy + h * 0.15f))
            }
            TransitionType.MATTE_BRUSH -> {
                for (i in 0..2) {
                    val y = h * (0.24f + i * 0.25f)
                    drawLine(if (i == 1) accentColor else primaryColor, Offset(w * (0.12f + i * 0.06f), y), Offset(w * (0.86f - (2 - i) * 0.06f), y), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            TransitionType.MATTE_STAR -> {
                val p = Path()
                val outer = w * 0.42f
                val inner = outer * 0.45f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outer else inner
                    val rad = (-90.0 + i * 36.0) * (PI / 180.0)
                    val px = cx + (r * cos(rad)).toFloat()
                    val py = cy + (r * sin(rad)).toFloat()
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close()
                drawPath(p, accentColor.copy(alpha = 0.45f))
                drawPath(p, primaryColor, style = stroke)
            }
            TransitionType.GLITCH -> {
                drawRect(color = primaryColor, topLeft = Offset(w * 0.16f, h * 0.2f), size = Size(w * 0.54f, h * 0.14f))
                drawRect(color = accentColor, topLeft = Offset(w * 0.3f, h * 0.44f), size = Size(w * 0.54f, h * 0.14f))
                drawRect(color = primaryColor, topLeft = Offset(w * 0.12f, h * 0.68f), size = Size(w * 0.46f, h * 0.14f))
            }
            TransitionType.FX_RGB_SPLIT -> {
                drawCircle(color = Color(0xFFFF5252), radius = w * 0.22f, center = Offset(cx - 4.dp.toPx(), cy), style = stroke)
                drawCircle(color = Color(0xFF40C4FF), radius = w * 0.22f, center = Offset(cx + 4.dp.toPx(), cy), style = stroke)
            }
            TransitionType.WHIP_PAN -> {
                for (i in 0..2) {
                    val y = h * (0.28f + i * 0.22f)
                    drawLine(if (i == 1) accentColor else primaryColor, Offset(w * 0.12f, y), Offset(w * 0.88f, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            TransitionType.FX_SHAKE_1, TransitionType.FX_SHAKE_2 -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, cy)
                    lineTo(w * 0.32f, h * 0.22f)
                    lineTo(w * 0.5f, h * 0.78f)
                    lineTo(w * 0.68f, h * 0.22f)
                    lineTo(w * 0.86f, cy)
                }
                drawPath(p, if (type == TransitionType.FX_SHAKE_1) accentColor else primaryColor, style = stroke)
            }
            TransitionType.FX_LIGHT_LEAK, TransitionType.FX_FILM_BURN -> {
                drawCircle(color = Color(0xFFFFAB40).copy(alpha = 0.65f), radius = w * 0.34f, center = Offset(w * 0.68f, h * 0.32f))
                drawCircle(color = primaryColor, radius = w * 0.16f, center = Offset(cx, cy), style = stroke)
            }
            TransitionType.FX_PIXELATE -> {
                for (i in 0..2) {
                    drawRect(color = if (i == 1) accentColor else primaryColor, topLeft = Offset(w * (0.2f + i * 0.22f), h * (0.58f - i * 0.18f)), size = Size(w * 0.2f, h * 0.2f))
                }
            }
            TransitionType.FX_RIPPLE -> {
                drawCircle(color = primaryColor, radius = w * 0.4f, style = stroke)
                drawCircle(color = accentColor, radius = w * 0.24f, style = stroke)
                drawCircle(color = primaryColor, radius = w * 0.08f, style = stroke)
            }
            TransitionType.FX_SWIRL -> {
                drawArc(color = primaryColor, startAngle = 0f, sweepAngle = 240f, useCenter = false, topLeft = Offset(w * 0.15f, h * 0.15f), size = Size(w * 0.7f, h * 0.7f), style = stroke)
                drawArc(color = accentColor, startAngle = 140f, sweepAngle = 220f, useCenter = false, topLeft = Offset(w * 0.3f, h * 0.3f), size = Size(w * 0.4f, h * 0.4f), style = stroke)
            }
            TransitionType.FX_ZOOM_BLUR -> {
                drawStarRays(cx, cy, w * 0.42f, accentColor)
                drawCircle(color = primaryColor, radius = w * 0.12f)
            }
            TransitionType.FX_KALEIDOSCOPE, TransitionType.NONE -> {
                val p = Path()
                for (i in 0 until 6) {
                    val rad = (i * 60.0) * (PI / 180.0)
                    val px = cx + (w * 0.38f * cos(rad)).toFloat()
                    val py = cy + (w * 0.38f * sin(rad)).toFloat()
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close()
                drawPath(p, accentColor.copy(alpha = 0.35f))
                drawPath(p, primaryColor, style = stroke)
            }
        }
    }
}

private fun DrawScope.drawStarRays(cx: Float, cy: Float, r: Float, color: Color) {
    for (i in 0 until 8) {
        val rad = (i * 45.0) * (PI / 180.0)
        val x2 = cx + (r * cos(rad)).toFloat()
        val y2 = cy + (r * sin(rad)).toFloat()
        drawLine(color = color, start = Offset(cx, cy), end = Offset(x2, y2), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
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
    modifier: Modifier = Modifier,
    selectedSticker: StickerLayer? = null,
    onToggleStickerLock: ((String) -> Unit)? = null,
    onDuplicateSticker: ((String) -> Unit)? = null,
    onDeleteSticker: ((String) -> Unit)? = null
) {
    var ttsText by remember { mutableStateOf("Welcome to VakEdit") }
    ProPanelContainer(title = "Stickers, Lower-Thirds & TTS", onDone = onDone, modifier = modifier) {
        if (selectedSticker != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VakEditTheme.shapes.sm)
                    .background(VakEditTheme.colors.surfaceCard)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = selectedSticker.label,
                    style = VakEditTheme.typography.labelMedium,
                    color = VakEditTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                onToggleStickerLock?.let { toggleLock ->
                    IconButton(onClick = { toggleLock(selectedSticker.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (selectedSticker.isLocked) Lucide.Lock else Lucide.LockOpen,
                            contentDescription = "Lock sticker",
                            tint = VakEditTheme.colors.accentPurple,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                onDuplicateSticker?.let { dup ->
                    IconButton(onClick = { dup(selectedSticker.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Lucide.Copy,
                            contentDescription = "Duplicate sticker",
                            tint = VakEditTheme.colors.textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                onDeleteSticker?.let { del ->
                    IconButton(onClick = { del(selectedSticker.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Lucide.Trash2,
                            contentDescription = "Delete sticker",
                            tint = VakEditTheme.colors.destructiveRed,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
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

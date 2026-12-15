package com.vakedit.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Applies Figma Frame 5's `50.dp` backdrop blur when [isModalVisible] is true.
 */
fun Modifier.vakeditModalBlurBackdrop(isModalVisible: Boolean): Modifier =
    if (isModalVisible) this.blur(50.dp) else this

/**
 * Light-card destructive confirmation modal matching Figma Frame 5 (`Are you sure?`).
 */
@Composable
fun VakEditConfirmDialog(
    visible: Boolean,
    title: String = "Are you sure?",
    message: String = "Your recent changes won't be saved if you exit now.",
    confirmLabel: String = "I'm sure",
    cancelLabel: String = "Cancel",
    icon: ImageVector = Lucide.Trash2,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(colors.badgeScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = spacing.modalHorizontal)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .widthIn(max = spacing.modalCardWidth)
                .fillMaxWidth()
                .defaultMinSize(minHeight = spacing.modalCardHeight)
                .clip(shapes.dialog)
                .background(colors.surfaceLightModal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = spacing.xl, vertical = spacing.xl)
        ) {
            // 46dp #FFE5E5 circle + #FF0000 trash icon
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(spacing.modalBadgeSize)
                    .clip(shapes.circle)
                    .background(colors.destructiveTint)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.destructiveRed,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.height(spacing.lg))

            Text(
                text = title,
                style = typography.dialogTitle,
                color = colors.textOnLight,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(spacing.sm))

            Text(
                text = message,
                style = typography.bodyRegular,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(spacing.xl))

            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VakEditPillButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    variant = VakEditPillVariant.Dark,
                    size = VakEditPillSize.Compact
                )
                VakEditPillButton(
                    text = cancelLabel,
                    onClick = onDismiss,
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact
                )
            }
        }
    }
}

package com.vakedit.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Consistent `X` cancel + centered bold title + `✓` circular commit header
 * shared across Media, Canvas, Filter, Speed, Text, and Audio sub-panels
 * (Figma Frames 3, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15).
 */
@Composable
fun VakEditSubPanelHeader(
    title: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onCommit: (() -> Unit)? = null,
    commitEnabled: Boolean = true,
    commitHighlighted: Boolean = true,
    leadingAction: (@Composable () -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(spacing.topBarHeight)
            .padding(horizontal = spacing.lg)
    ) {
        // Leading close / custom button
        Box(modifier = Modifier.align(Alignment.CenterStart)) {
            if (leadingAction != null) {
                leadingAction()
            } else {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Lucide.X,
                        contentDescription = "Cancel",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Centered panel title
        Text(
            text = title,
            style = typography.screenTitle,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 48.dp)
        )

        // Trailing commit check circle / custom button
        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            if (trailingAction != null) {
                trailingAction()
            } else if (onCommit != null) {
                val badgeBg = when {
                    !commitEnabled -> colors.surfaceElevated
                    commitHighlighted -> colors.accentPurple
                    else -> colors.surfaceControlPill
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(spacing.commitButtonSize)
                        .clip(shapes.circle)
                        .background(badgeBg)
                        .clickable(
                            enabled = commitEnabled,
                            role = Role.Button,
                            onClick = onCommit
                        )
                ) {
                    Icon(
                        imageVector = Lucide.Check,
                        contentDescription = "Commit",
                        tint = if (commitEnabled) colors.textPrimary else colors.textDisabled,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(spacing.commitButtonSize))
            }
        }
    }
}

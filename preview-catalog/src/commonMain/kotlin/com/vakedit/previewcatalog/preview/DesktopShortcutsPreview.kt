package com.vakedit.previewcatalog.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scissors
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.component.VakEditContextMenu
import com.vakedit.core.designsystem.component.VakEditContextMenuAction
import com.vakedit.core.designsystem.component.vakeditInteractiveHover
import com.vakedit.core.designsystem.component.vakeditSecondaryClick
import com.vakedit.core.designsystem.theme.VakEditTheme
import org.jetbrains.compose.ui.tooling.preview.Preview

private data class ShortcutLegend(
    val keys: String,
    val action: String
)

private val DesktopShortcuts = listOf(
    ShortcutLegend("Space", "Play / Pause"),
    ShortcutLegend("Cmd/Ctrl + Z", "Undo"),
    ShortcutLegend("Cmd/Ctrl + Shift + Z", "Redo"),
    ShortcutLegend("S", "Split at Playhead"),
    ShortcutLegend("Delete / Backspace", "Remove Selected"),
    ShortcutLegend("Left / Right", "Step 1 Frame"),
    ShortcutLegend("Cmd/Ctrl + E", "Open Export")
)

/**
 * Isolated showcase verifying desktop/web keyboard shortcut bindings and right-click
 * context menu ergonomics (`Split`, `Duplicate`, `Reset Speed`, `Delete`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopShortcutsShowcase(
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    var lastTriggeredAction by remember { mutableStateOf("Right-click the clip card or click a shortcut chip") }
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.lg)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSubtle, shapes.lg)
            .padding(spacing.lg)
    ) {
        Text(
            text = "Desktop & Web Keyboard Shortcuts",
            style = typography.screenTitle,
            color = colors.textPrimary
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            DesktopShortcuts.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(shapes.sm)
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.borderSubtle, shapes.sm)
                        .vakeditInteractiveHover(shapes.sm)
                        .clickable { lastTriggeredAction = "Triggered: ${item.action} (${item.keys})" }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(shapes.xs)
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = item.keys,
                            style = typography.microBadge,
                            color = colors.accentPurple
                        )
                    }
                    Text(
                        text = item.action,
                        style = typography.labelRegular,
                        color = colors.textPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .background(colors.surfaceTimelineTrack)
                    .border(1.dp, colors.accentPurple.copy(alpha = 0.7f), shapes.md)
                    .vakeditSecondaryClick { menuExpanded = true }
                    .clickable { menuExpanded = true }
                    .padding(horizontal = spacing.md, vertical = spacing.md)
            ) {
                Text(
                    text = "Sample Timeline Clip (Right-click or Click for Context Menu)",
                    style = typography.labelMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = lastTriggeredAction,
                    style = typography.microBadge,
                    color = colors.accentMagenta
                )
            }

            VakEditContextMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                actions = listOf(
                    VakEditContextMenuAction("Split", icon = Lucide.Scissors) {
                        lastTriggeredAction = "Context Action: Split at playhead"
                    },
                    VakEditContextMenuAction("Duplicate", icon = Lucide.Copy) {
                        lastTriggeredAction = "Context Action: Duplicate item"
                    },
                    VakEditContextMenuAction("Reset Speed", icon = Lucide.Gauge) {
                        lastTriggeredAction = "Context Action: Reset speed curve to 1x"
                    },
                    VakEditContextMenuAction("Delete", icon = Lucide.Trash2, isDestructive = true) {
                        lastTriggeredAction = "Context Action: Delete item"
                    }
                )
            )
        }
    }
}

@Preview
@Composable
fun DesktopShortcutsPreview() {
    VakEditTheme {
        DesktopShortcutsShowcase(modifier = Modifier.padding(16.dp))
    }
}

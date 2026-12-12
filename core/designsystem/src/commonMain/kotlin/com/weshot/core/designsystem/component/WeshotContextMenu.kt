package com.weshot.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.weshot.core.designsystem.theme.WeshotTheme

data class WeshotContextMenuAction(
    val label: String,
    val icon: ImageVector? = null,
    val isDestructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/**
 * Desktop/Web right-click & overflow context menu styled with WESHOT dark studio tokens.
 */
@Composable
fun WeshotContextMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    actions: List<WeshotContextMenuAction>,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
            .background(colors.surfaceElevated, shapes.sm)
            .border(1.dp, colors.borderSubtle, shapes.sm)
    ) {
        actions.forEach { action ->
            val tint = when {
                !action.enabled -> colors.textDisabled
                action.isDestructive -> colors.destructiveRed
                else -> colors.textPrimary
            }
            DropdownMenuItem(
                enabled = action.enabled,
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (action.icon != null) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = action.label,
                            style = typography.labelMedium,
                            color = tint
                        )
                    }
                },
                onClick = {
                    onDismissRequest()
                    action.onClick()
                }
            )
        }
    }
}

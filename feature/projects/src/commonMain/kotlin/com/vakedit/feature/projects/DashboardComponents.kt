package com.vakedit.feature.projects

import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.User
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.vakeditInteractiveHover
import com.vakedit.core.designsystem.component.vakeditSecondaryClick
import com.vakedit.core.designsystem.theme.VakEditTheme

@Composable
internal fun DashboardTab.iconVector(): ImageVector = when (this) {
    DashboardTab.HOME -> Lucide.House
    DashboardTab.SEARCH -> Lucide.Search
    DashboardTab.TUTORIALS -> Lucide.BookOpen
    DashboardTab.PROFILE -> Lucide.User
}

/**
 * 4-tab Bottom Navigation Bar matching Figma `02 · Component Library` (`BottomNavBar`).
 */
@Composable
internal fun VakEditBottomNavBar(
    activeTab: DashboardTab,
    onSelectTab: (DashboardTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceElevated)
    ) {
        HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 8.dp)
        ) {
            DashboardTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shapes.sm)
                        .clickable(role = Role.Tab) { onSelectTab(tab) }
                        .padding(vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = tab.iconVector(),
                        contentDescription = tab.label,
                        tint = if (isSelected) colors.accentPurple else colors.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = typography.microBadge,
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 16.dp, height = 3.dp)
                            .clip(shapes.circle)
                            .background(if (isSelected) colors.accentPurple else Color.Transparent)
                    )
                }
            }
        }
    }
}

/**
 * Adaptive Navigation Rail for Tablet & Desktop viewports (`Medium` / `Expanded`).
 */
@Composable
internal fun VakEditNavigationRail(
    activeTab: DashboardTab,
    onSelectTab: (DashboardTab) -> Unit,
    onCreateNewProject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSubtle)
            .padding(vertical = 18.dp, horizontal = 8.dp)
    ) {
        DashboardTab.entries.forEach { tab ->
            val isSelected = tab == activeTab
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .background(if (isSelected) colors.surfaceControlPill else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelectTab(tab) }
                    .padding(vertical = 10.dp, horizontal = 6.dp)
            ) {
                Icon(
                    imageVector = tab.iconVector(),
                    contentDescription = tab.label,
                    tint = if (isSelected) colors.accentPurple else colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tab.label,
                    style = typography.microBadge,
                    color = if (isSelected) colors.textPrimary else colors.textSecondary,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        VakEditPillButton(
            text = "+ New",
            variant = VakEditPillVariant.Primary,
            size = VakEditPillSize.Compact,
            onClick = onCreateNewProject,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun DashboardSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
            Text(
                text = placeholder,
                style = typography.bodyRegular,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Lucide.Search,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Clear search",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onQueryChange("") }
                )
            }
        },
        textStyle = typography.bodyRegular.copy(color = colors.textPrimary),
        shape = shapes.pill,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceElevated,
            unfocusedContainerColor = colors.surfaceElevated,
            focusedBorderColor = colors.accentPurple,
            unfocusedBorderColor = colors.borderSubtle,
            cursorColor = colors.accentPurple,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun FolderTileCard(
    folder: FolderUiModel,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    var menuExpanded by remember { mutableStateOf(false) }
    val folderColor = Color(folder.colorHex)

    Box(
        modifier = modifier
            .width(96.dp)
            .clip(shapes.md)
            .background(if (isSelected) colors.surfaceControlPill else colors.surfaceElevated)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                shape = shapes.md
            )
            .vakeditInteractiveHover(shapes.md)
            .vakeditSecondaryClick(folder.id) {
                if (!folder.isSystem) menuExpanded = true
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        if (!folder.isSystem) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(
                    imageVector = Lucide.Ellipsis,
                    contentDescription = "Folder options",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { menuExpanded = true }
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.surfaceLightModal,
                    shape = shapes.sm
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename Folder", style = typography.labelMedium, color = colors.textOnLight) },
                        leadingIcon = {
                            Icon(Lucide.Pencil, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                        },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Folder", style = typography.labelMedium, color = colors.destructiveRed) },
                        leadingIcon = {
                            Icon(Lucide.Trash2, contentDescription = null, tint = colors.destructiveRed, modifier = Modifier.size(16.dp))
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(width = 56.dp, height = 44.dp)
            ) {
                Icon(
                    imageVector = Lucide.Folder,
                    contentDescription = folder.name,
                    tint = folderColor,
                    modifier = Modifier.size(40.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .clip(shapes.sm)
                        .background(colors.badgeScrim)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = folder.projectCount.toString(),
                        style = typography.microBadge,
                        color = colors.textPrimary
                    )
                }
            }
            Text(
                text = folder.name,
                style = typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ProjectListRowCard(
    project: ProjectCardUiModel,
    thumbnail: ImageBitmap?,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.md)
            .background(if (isSelected) colors.surfaceControlPill else colors.surfaceElevated)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                shape = shapes.md
            )
            .vakeditInteractiveHover(shapes.md)
            .vakeditSecondaryClick(project.id) { menuExpanded = true }
            .clickable {
                if (isMultiSelectMode) onToggleSelect() else onOpen()
            }
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(shapes.sm)
                .background(colors.surfaceCard)
        ) {
            if (thumbnail != null) {
                ComposeImage(
                    bitmap = thumbnail,
                    contentDescription = project.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1F223D), Color(0xFF141524))
                            )
                        )
                ) {
                    Icon(
                        imageVector = Lucide.Play,
                        contentDescription = null,
                        tint = colors.textPrimary.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(shapes.sm)
                    .background(colors.badgeScrim)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = project.formattedDuration,
                    style = typography.microBadge,
                    color = colors.textPrimary
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = project.title,
                style = typography.bodyMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Lucide.Folder,
                    contentDescription = null,
                    tint = colors.accentPurple,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = project.folderName,
                    style = typography.labelRegular,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (project.isSyncedToCloud) colors.statusIndicatorGreen
                            else colors.statusIndicatorAmber
                        )
                )
                Text(
                    text = "${project.clipCount} clip${if (project.clipCount == 1) "" else "s"} • ${project.aspectRatioLabel}",
                    style = typography.labelRegular,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isMultiSelectMode) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.accentPurple else colors.surfaceCard)
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) colors.accentPurple else colors.borderMuted,
                        shape = CircleShape
                    )
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Lucide.Check,
                        contentDescription = "Selected",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else {
            Box {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable { menuExpanded = true }
                ) {
                    Icon(
                        imageVector = Lucide.Ellipsis,
                        contentDescription = "Project options",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                ProjectContextDropdownMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onMoveToFolder = onMoveToFolder,
                    onRename = onRename,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete
                )
            }
        }
    }
}

@Composable
internal fun ProjectGridTileCard(
    project: ProjectCardUiModel,
    thumbnail: ImageBitmap?,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(shapes.lg)
            .background(colors.surfaceCard)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) colors.accentPurple else colors.borderSubtle.copy(alpha = 0.7f),
                shape = shapes.lg
            )
            .vakeditInteractiveHover(shapes.lg)
            .vakeditSecondaryClick(project.id) { menuExpanded = true }
            .clickable {
                if (isMultiSelectMode) onToggleSelect() else onOpen()
            }
    ) {
        if (thumbnail != null) {
            ComposeImage(
                bitmap = thumbnail,
                contentDescription = project.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(Color(0xFF1F223D), Color(0xFF0B0B0F))))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.15f),
                        0.5f to Color.Transparent,
                        1.0f to colors.backgroundScrimDark.copy(alpha = 0.94f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(shapes.pill)
                .background(colors.badgeScrim)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = project.folderName,
                style = typography.microBadge,
                color = colors.textPrimary
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            if (isMultiSelectMode) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) colors.accentPurple else colors.badgeScrim)
                        .border(1.5.dp, colors.borderWhite, CircleShape)
                ) {
                    if (isSelected) {
                        Icon(Lucide.Check, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(14.dp))
                    }
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.badgeScrim)
                        .clickable { menuExpanded = true }
                ) {
                    Icon(Lucide.Ellipsis, contentDescription = "Project options", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                }
                ProjectContextDropdownMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onMoveToFolder = onMoveToFolder,
                    onRename = onRename,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                text = project.title,
                style = typography.screenTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${project.formattedDate} • ${project.clipCount} clip${if (project.clipCount == 1) "" else "s"}",
                    style = typography.labelRegular,
                    color = colors.textSecondary
                )
                Box(
                    modifier = Modifier
                        .clip(shapes.sm)
                        .background(colors.badgeScrim)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = project.formattedDuration,
                        style = typography.microBadge,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectContextDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onMoveToFolder: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceLightModal,
        shape = shapes.sm
    ) {
        DropdownMenuItem(
            text = { Text("Move to Folder", style = typography.labelMedium, color = colors.textOnLight) },
            leadingIcon = { Icon(Lucide.FolderInput, contentDescription = null, tint = colors.accentPurple, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onMoveToFolder() }
        )
        DropdownMenuItem(
            text = { Text("Rename", style = typography.labelMedium, color = colors.textOnLight) },
            leadingIcon = { Icon(Lucide.Pencil, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onRename() }
        )
        DropdownMenuItem(
            text = { Text("Duplicate", style = typography.labelMedium, color = colors.textOnLight) },
            leadingIcon = { Icon(Lucide.Copy, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onDuplicate() }
        )
        DropdownMenuItem(
            text = { Text("Move to Trash", style = typography.labelMedium, color = colors.destructiveRed) },
            leadingIcon = { Icon(Lucide.Trash2, contentDescription = null, tint = colors.destructiveRed, modifier = Modifier.size(16.dp)) },
            onClick = { onDismiss(); onDelete() }
        )
    }
}

@Composable
internal fun SettingsMenuRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingValue: String? = null,
    isDestructive: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.md)
            .background(colors.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (isDestructive) colors.destructiveRed.copy(alpha = 0.7f) else colors.borderSubtle,
                shape = shapes.md
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDestructive) colors.destructiveRed else colors.textPrimary,
                modifier = Modifier.size(19.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = typography.bodyMedium,
                    color = if (isDestructive) colors.destructiveRed else colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = typography.labelRegular,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (trailingContent != null) {
            trailingContent()
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!trailingValue.isNullOrBlank()) {
                    Text(
                        text = trailingValue,
                        style = typography.labelRegular,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = Lucide.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun FolderNameModal(
    title: String,
    confirmLabel: String,
    initialValue: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    var draftName by remember(initialValue) { mutableStateOf(initialValue) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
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
            modifier = Modifier
                .widthIn(max = spacing.modalCardWidth)
                .fillMaxWidth()
                .clip(shapes.dialog)
                .background(colors.surfaceLightModal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(spacing.xl)
        ) {
            Text(text = title, style = typography.dialogTitle, color = colors.textOnLight)
            Spacer(modifier = Modifier.height(spacing.md))
            OutlinedTextField(
                value = draftName,
                onValueChange = { draftName = it },
                singleLine = true,
                placeholder = { Text("Folder name (e.g. Reels, Client)") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textOnLight,
                    unfocusedTextColor = colors.textOnLight,
                    focusedBorderColor = colors.accentPurple,
                    unfocusedBorderColor = colors.borderMuted,
                    cursorColor = colors.accentPurple
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(spacing.xl))
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.md, Alignment.End),
                modifier = Modifier.fillMaxWidth()
            ) {
                VakEditPillButton(
                    text = "Cancel",
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onDismiss
                )
                VakEditPillButton(
                    text = confirmLabel,
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    enabled = draftName.isNotBlank(),
                    onClick = { onConfirm(draftName) }
                )
            }
        }
    }
}

@Composable
internal fun MoveToFolderModal(
    projectCount: Int,
    folders: List<FolderUiModel>,
    onSelectFolder: (String) -> Unit,
    onCreateNewFolder: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .clip(shapes.dialog)
                .background(colors.surfaceCard)
                .border(1.dp, colors.borderSubtle, shapes.dialog)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(spacing.xl)
        ) {
            Text(
                text = "Move $projectCount project${if (projectCount == 1) "" else "s"} to folder",
                style = typography.dialogTitle,
                color = colors.textPrimary
            )
            folders.forEach { folder ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.sm)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, shapes.sm)
                        .clickable { onSelectFolder(folder.id) }
                        .padding(horizontal = 12.dp, vertical = 11.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.Folder,
                            contentDescription = null,
                            tint = Color(folder.colorHex),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = folder.name,
                            style = typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = "${folder.projectCount} project${if (folder.projectCount == 1) "" else "s"}",
                        style = typography.labelRegular,
                        color = colors.textSecondary
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                VakEditPillButton(
                    text = "New Folder",
                    leadingIcon = Lucide.FolderPlus,
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onCreateNewFolder
                )
                VakEditPillButton(
                    text = "Cancel",
                    variant = VakEditPillVariant.Dark,
                    size = VakEditPillSize.Compact,
                    onClick = onDismiss
                )
            }
        }
    }
}

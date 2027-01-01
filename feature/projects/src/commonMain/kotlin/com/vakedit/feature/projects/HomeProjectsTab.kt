package com.vakedit.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.FolderInput
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.List
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.SquareCheck
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.adaptive.LocalVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.VakEditWindowSizeClass
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.util.toImageBitmapOrNull

/**
 * Home Projects Tab matching Figma `48 · Home — Projects & Folders (v2)` and
 * `49 · Home — Folder View & Multi-Select`.
 */
@Composable
internal fun HomeProjectsTab(
    state: ProjectsUiState,
    onOpenProject: (String) -> Unit,
    onCreateNewProject: (folderId: String) -> Unit,
    onAccountClick: () -> Unit,
    onSyncClick: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (HomeProjectFilter) -> Unit,
    onDismissBanner: () -> Unit,
    onBannerAction: () -> Unit,
    onSelectFolder: (String?) -> Unit,
    onOpenNewFolder: () -> Unit,
    onRenameFolder: (FolderUiModel) -> Unit,
    onDeleteFolder: (FolderUiModel) -> Unit,
    onToggleMultiSelect: () -> Unit,
    onToggleProjectSelect: (String) -> Unit,
    onMoveSelectedToFolder: () -> Unit,
    onTrashSelected: () -> Unit,
    onToggleGridMode: () -> Unit,
    onMoveSingleToFolder: (ProjectCardUiModel) -> Unit,
    onRenameProject: (ProjectCardUiModel) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (ProjectCardUiModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val windowSizeClass = LocalVakEditWindowSizeClass.current

    val activeFolder = state.activeFolder
    val visibleProjects = state.filteredProjects
    val groupedByDate = remember(visibleProjects) {
        visibleProjects.groupBy { it.dateGroupLabel }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        // Header: "Projects" (or "<- FolderName") + Cloud Sync + New Folder
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(spacing.topBarHeight)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (activeFolder != null) {
                    IconButton(
                        onClick = { onSelectFolder(null) },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Lucide.ChevronLeft,
                            contentDescription = "Back to all folders",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = activeFolder?.name ?: "Projects",
                    style = typography.heroTitle,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(shapes.sm)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, shapes.sm)
                        .clickable(enabled = !state.isSyncing) {
                            if (state.session != null) onSyncClick() else onAccountClick()
                        }
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            color = colors.accentPurple,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (state.session != null) Lucide.RefreshCw else Lucide.Cloud,
                            contentDescription = when {
                                !state.isOnline -> "Offline (${state.pendingSyncCount} queued)"
                                state.session != null -> "Sync Cloud"
                                else -> "Cloud Sign In"
                            },
                            tint = when {
                                !state.isOnline -> colors.statusIndicatorAmber
                                state.session != null -> colors.accentPurple
                                else -> colors.textSecondary
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(shapes.sm)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, shapes.sm)
                        .clickable(onClick = onOpenNewFolder)
                ) {
                    Icon(
                        imageVector = Lucide.FolderPlus,
                        contentDescription = "New Folder",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Search input
        DashboardSearchBar(
            query = state.searchQuery,
            onQueryChange = onSearchChange,
            placeholder = "Search projects & folders..."
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (state.isMultiSelectMode) {
            MultiSelectActionBar(
                selectedCount = state.selectedProjectIds.size,
                onMoveClick = onMoveSelectedToFolder,
                onTrashClick = onTrashSelected,
                onDoneClick = onToggleMultiSelect
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (visibleProjects.isEmpty() && state.folders.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                CircularProgressIndicator(color = colors.accentPurple)
            }
        } else if (state.isGridMode || windowSizeClass != VakEditWindowSizeClass.Compact) {
            // Grid layout with top folders & filters header
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (windowSizeClass == VakEditWindowSizeClass.Compact) 160.dp else 260.dp),
                contentPadding = PaddingValues(bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    HomeDashboardSectionsHeader(
                        state = state,
                        activeFolder = activeFolder,
                        visibleCount = visibleProjects.size,
                        onDismissBanner = onDismissBanner,
                        onBannerAction = onBannerAction,
                        onSelectFilter = onSelectFilter,
                        onSelectFolder = onSelectFolder,
                        onOpenNewFolder = onOpenNewFolder,
                        onRenameFolder = onRenameFolder,
                        onDeleteFolder = onDeleteFolder,
                        onToggleMultiSelect = onToggleMultiSelect,
                        onToggleGridMode = onToggleGridMode
                    )
                }
                if (visibleProjects.isEmpty()) {
                    item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        EmptyFolderProjectsNotice(
                            folderName = activeFolder?.name,
                            searchQuery = state.searchQuery,
                            onCreateClick = { onCreateNewProject(activeFolder?.id ?: "default") }
                        )
                    }
                } else {
                    gridItems(visibleProjects, key = { it.id }) { project ->
                        val bitmap = remember(state.thumbnails[project.id]) {
                            state.thumbnails[project.id]?.toImageBitmapOrNull()
                        }
                        ProjectGridTileCard(
                            project = project,
                            thumbnail = bitmap,
                            isMultiSelectMode = state.isMultiSelectMode,
                            isSelected = project.id in state.selectedProjectIds,
                            onOpen = { onOpenProject(project.id) },
                            onToggleSelect = { onToggleProjectSelect(project.id) },
                            onMoveToFolder = { onMoveSingleToFolder(project) },
                            onRename = { onRenameProject(project) },
                            onDuplicate = { onDuplicateProject(project.id) },
                            onDelete = { onDeleteProject(project) }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                item(key = "home_header_sections") {
                    HomeDashboardSectionsHeader(
                        state = state,
                        activeFolder = activeFolder,
                        visibleCount = visibleProjects.size,
                        onDismissBanner = onDismissBanner,
                        onBannerAction = onBannerAction,
                        onSelectFilter = onSelectFilter,
                        onSelectFolder = onSelectFolder,
                        onOpenNewFolder = onOpenNewFolder,
                        onRenameFolder = onRenameFolder,
                        onDeleteFolder = onDeleteFolder,
                        onToggleMultiSelect = onToggleMultiSelect,
                        onToggleGridMode = onToggleGridMode
                    )
                }
                if (visibleProjects.isEmpty()) {
                    item(key = "home_empty") {
                        EmptyFolderProjectsNotice(
                            folderName = activeFolder?.name,
                            searchQuery = state.searchQuery,
                            onCreateClick = { onCreateNewProject(activeFolder?.id ?: "default") }
                        )
                    }
                } else {
                    groupedByDate.forEach { (dateLabel, itemsInGroup) ->
                        item(key = "grp_$dateLabel") {
                            Text(
                                text = dateLabel,
                                style = typography.microBadge,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(itemsInGroup, key = { it.id }) { project ->
                            val bitmap = remember(state.thumbnails[project.id]) {
                                state.thumbnails[project.id]?.toImageBitmapOrNull()
                            }
                            ProjectListRowCard(
                                project = project,
                                thumbnail = bitmap,
                                isMultiSelectMode = state.isMultiSelectMode,
                                isSelected = project.id in state.selectedProjectIds,
                                onOpen = { onOpenProject(project.id) },
                                onToggleSelect = { onToggleProjectSelect(project.id) },
                                onMoveToFolder = { onMoveSingleToFolder(project) },
                                onRename = { onRenameProject(project) },
                                onDuplicate = { onDuplicateProject(project.id) },
                                onDelete = { onDeleteProject(project) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeDashboardSectionsHeader(
    state: ProjectsUiState,
    activeFolder: FolderUiModel?,
    visibleCount: Int,
    onDismissBanner: () -> Unit,
    onBannerAction: () -> Unit,
    onSelectFilter: (HomeProjectFilter) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onOpenNewFolder: () -> Unit,
    onRenameFolder: (FolderUiModel) -> Unit,
    onDeleteFolder: (FolderUiModel) -> Unit,
    onToggleMultiSelect: () -> Unit,
    onToggleGridMode: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Dismissible AI Promo Banner (matching Screenshot 1 & Figma 48)
        if (!state.isBannerDismissed && activeFolder == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF231E40), Color(0xFF272434))
                        )
                    )
                    .border(1.dp, colors.accentPurple, shapes.md)
                    .clickable(onClick = onBannerAction)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(shapes.sm)
                        .background(colors.accentPurple)
                ) {
                    Icon(
                        imageVector = Lucide.Sparkles,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Auto-Edit with Whisper AI",
                        style = typography.bodyMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Transcribe speech to timed captions & LUTs",
                        style = typography.microBadge,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Lucide.ChevronRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Dismiss banner",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable(onClick = onDismissBanner)
                )
            }
        }

        // Filter category strip tabs
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            HomeProjectFilter.entries.forEach { filter ->
                val isSelected = filter == state.homeFilter
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onSelectFilter(filter) }
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = filter.label,
                        style = if (isSelected) typography.labelMedium else typography.labelRegular,
                        color = if (isSelected) colors.textPrimary else colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(2.dp)
                            .background(if (isSelected) colors.accentPurple else Color.Transparent)
                    )
                }
            }
        }

        // Folders Shelf (shown when viewing top-level Projects)
        if (activeFolder == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Folders",
                    style = typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "+ New Folder",
                    style = typography.labelMedium,
                    color = colors.accentPurple,
                    modifier = Modifier
                        .clip(shapes.pill)
                        .clickable(onClick = onOpenNewFolder)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(state.folders, key = { it.id }) { folder ->
                    FolderTileCard(
                        folder = folder,
                        isSelected = state.selectedFolderId == folder.id,
                        onClick = { onSelectFolder(folder.id) },
                        onRename = { onRenameFolder(folder) },
                        onDelete = { onDeleteFolder(folder) }
                    )
                }
            }
        }

        // Projects Section Header with Multi-Select & List/Grid View Toggles
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "${activeFolder?.name ?: "All"} ($visibleCount)",
                style = typography.bodyMedium,
                color = colors.textPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Lucide.SquareCheck,
                    contentDescription = "Select multiple projects",
                    tint = if (state.isMultiSelectMode) colors.accentPurple else colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(onClick = onToggleMultiSelect)
                )
                Icon(
                    imageVector = if (state.isGridMode) Lucide.List else Lucide.LayoutGrid,
                    contentDescription = if (state.isGridMode) "Switch to list view" else "Switch to grid view",
                    tint = colors.textPrimary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(onClick = onToggleGridMode)
                )
            }
        }
    }
}

@Composable
private fun MultiSelectActionBar(
    selectedCount: Int,
    onMoveClick: () -> Unit,
    onTrashClick: () -> Unit,
    onDoneClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.md)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.accentPurple, shapes.md)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = "$selectedCount selected",
            style = typography.bodyMedium,
            color = colors.textPrimary
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VakEditPillButton(
                text = "Move",
                leadingIcon = Lucide.FolderInput,
                variant = VakEditPillVariant.Primary,
                size = VakEditPillSize.Compact,
                enabled = selectedCount > 0,
                onClick = onMoveClick
            )
            VakEditPillButton(
                text = "Trash",
                leadingIcon = Lucide.Trash2,
                variant = VakEditPillVariant.Destructive,
                size = VakEditPillSize.Compact,
                enabled = selectedCount > 0,
                onClick = onTrashClick
            )
            VakEditPillButton(
                text = "Done",
                variant = VakEditPillVariant.Outline,
                size = VakEditPillSize.Compact,
                onClick = onDoneClick
            )
        }
    }
}

@Composable
private fun EmptyFolderProjectsNotice(
    folderName: String?,
    searchQuery: String,
    onCreateClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val typography = VakEditTheme.typography

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 16.dp)
    ) {
        Text(
            text = when {
                searchQuery.isNotBlank() -> "No matching projects"
                folderName != null -> "No projects in $folderName"
                else -> "No Projects Yet"
            },
            style = typography.heroSubtitle,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (searchQuery.isNotBlank()) {
                "Try a different project title or folder name."
            } else {
                "Create a new project or move existing drafts into this folder."
            },
            style = typography.bodyRegular,
            color = colors.textSecondary
        )
        if (searchQuery.isBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            VakEditPillButton(
                text = "New Project",
                leadingIcon = Lucide.Plus,
                variant = VakEditPillVariant.Primary,
                size = VakEditPillSize.Compact,
                onClick = onCreateClick
            )
        }
    }
}

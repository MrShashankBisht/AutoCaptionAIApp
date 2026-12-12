package com.weshot.feature.projects

import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Video
import com.weshot.core.designsystem.adaptive.LocalWeshotWindowSizeClass
import com.weshot.core.designsystem.adaptive.WeshotWindowSizeClass
import com.weshot.core.designsystem.component.BlockingLoaderOverlay
import com.weshot.core.designsystem.component.WeshotConfirmDialog
import com.weshot.core.designsystem.component.WeshotPillButton
import com.weshot.core.designsystem.component.WeshotPillSize
import com.weshot.core.designsystem.component.WeshotPillVariant
import com.weshot.core.designsystem.component.weshotInteractiveHover
import com.weshot.core.designsystem.component.weshotModalBlurBackdrop
import com.weshot.core.designsystem.component.weshotSecondaryClick
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.designsystem.util.toImageBitmapOrNull
import org.koin.compose.viewmodel.koinViewModel

/**
 * Offline WESHOT Projects Dashboard matching Figma Frame 4.
 *
 * Displays saved Room KMP draft cards with cover thumbnails, `...` context actions
 * (Rename, Duplicate, Delete), a bottom floating blurred dock with `+` FAB, and
 * `WeshotConfirmDialog` delete confirmation.
 */
@Composable
fun ProjectsDashboardScreen(
    onOpenProject: (String) -> Unit,
    onCreateNewProject: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPreviewCatalog: (() -> Unit)? = null,
    viewModel: ProjectsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val typography = WeshotTheme.typography

    val hasModalOpen = state.pendingDeleteProject != null || state.pendingRenameProject != null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .weshotModalBlurBackdrop(isModalVisible = hasModalOpen)
                .statusBarsPadding()
        ) {
            DashboardTopBar(
                onOpenPreviewCatalog = onOpenPreviewCatalog,
                onCreateClick = onCreateNewProject
            )

            when {
                state.isLoading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        CircularProgressIndicator(color = colors.accentPurple)
                    }
                }
                state.projects.isEmpty() -> {
                    EmptyProjectsState(
                        onCreateClick = onCreateNewProject,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = spacing.screenHorizontal)
                    )
                }
                else -> {
                    val windowSizeClass = LocalWeshotWindowSizeClass.current
                    if (windowSizeClass == WeshotWindowSizeClass.Compact) {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = spacing.screenHorizontal,
                                end = spacing.screenHorizontal,
                                top = spacing.md,
                                bottom = 140.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.lg),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = state.projects,
                                key = { it.id }
                            ) { project ->
                                val thumbBytes = state.thumbnails[project.id]
                                val bitmap = remember(thumbBytes) { thumbBytes?.toImageBitmapOrNull() }
                                ProjectDraftCard(
                                    project = project,
                                    thumbnail = bitmap,
                                    onOpen = { onOpenProject(project.id) },
                                    onRename = { viewModel.requestRename(project) },
                                    onDuplicate = { viewModel.duplicateProject(project.id) },
                                    onDelete = { viewModel.requestDelete(project) }
                                )
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 300.dp),
                                contentPadding = PaddingValues(
                                    start = spacing.screenHorizontal,
                                    end = spacing.screenHorizontal,
                                    top = spacing.md,
                                    bottom = 140.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(spacing.lg),
                                verticalArrangement = Arrangement.spacedBy(spacing.lg),
                                modifier = Modifier
                                    .widthIn(max = 1360.dp)
                                    .fillMaxSize()
                            ) {
                                gridItems(
                                    items = state.projects,
                                    key = { it.id }
                                ) { project ->
                                    val thumbBytes = state.thumbnails[project.id]
                                    val bitmap = remember(thumbBytes) { thumbBytes?.toImageBitmapOrNull() }
                                    ProjectDraftCard(
                                        project = project,
                                        thumbnail = bitmap,
                                        onOpen = { onOpenProject(project.id) },
                                        onRename = { viewModel.requestRename(project) },
                                        onDuplicate = { viewModel.duplicateProject(project.id) },
                                        onDelete = { viewModel.requestDelete(project) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom scroll fade overlay (#121317 edge gradient)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            colors.backgroundFadeEdge.copy(alpha = 0.85f),
                            colors.backgroundPrimary
                        )
                    )
                )
        )

        // Floating blurred dock (269 x 87 dp, 43.5 dp radius, 60 dp #7A78FF + FAB)
        FloatingDashboardDock(
            onCreateClick = onCreateNewProject,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = spacing.xl)
        )

        state.errorMessage?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp, start = spacing.lg, end = spacing.lg)
                    .clip(WeshotTheme.shapes.md)
                    .background(colors.destructiveTint)
                    .clickable { viewModel.clearError() }
                    .padding(horizontal = spacing.md, vertical = spacing.sm)
            ) {
                Text(
                    text = message,
                    style = typography.labelMedium,
                    color = colors.destructiveRed
                )
            }
        }

        // Rename modal
        state.pendingRenameProject?.let { target ->
            RenameProjectDialog(
                initialTitle = target.title,
                onConfirm = viewModel::confirmRename,
                onDismiss = viewModel::dismissRename
            )
        }

        // Delete confirmation modal
        WeshotConfirmDialog(
            visible = state.pendingDeleteProject != null,
            title = "Are you sure?",
            message = "Delete \"${state.pendingDeleteProject?.title.orEmpty()}\"? This project draft will be permanently removed.",
            confirmLabel = "I'm sure",
            cancelLabel = "Cancel",
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete
        )

        BlockingLoaderOverlay(
            visible = state.isLoading,
            message = "Loading projects..."
        )
    }
}

@Composable
private fun DashboardTopBar(
    onOpenPreviewCatalog: (() -> Unit)?,
    onCreateClick: () -> Unit
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(spacing.topBarHeight)
            .padding(horizontal = spacing.screenHorizontal)
    ) {
        // Offline studio badge + #34C759 green status dot (Figma Frame 4)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Box(modifier = Modifier.size(40.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(shapes.circle)
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.borderSubtle, shapes.circle)
                ) {
                    Icon(
                        imageVector = Lucide.Film,
                        contentDescription = "Offline Studio",
                        tint = colors.accentPurple,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(10.dp)
                        .clip(shapes.circle)
                        .background(colors.backgroundPrimary)
                        .padding(2.dp)
                        .clip(shapes.circle)
                        .background(colors.statusIndicatorGreen)
                )
            }
        }

        // Studio header title
        Text(
            text = "Studio",
            style = typography.brandHeader,
            color = colors.textPrimary,
            modifier = Modifier.align(Alignment.Center)
        )

        // Right quick actions
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            if (onOpenPreviewCatalog != null) {
                IconButton(
                    onClick = onOpenPreviewCatalog,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Lucide.Layers,
                        contentDescription = "Preview Catalog",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = onCreateClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Lucide.Plus,
                    contentDescription = "New Project",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ProjectDraftCard(
    project: ProjectCardUiModel,
    thumbnail: ImageBitmap?,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .clip(shapes.lg)
            .background(colors.surfaceCard)
            .border(1.dp, colors.borderSubtle.copy(alpha = 0.7f), shapes.lg)
            .weshotInteractiveHover(shapes.lg)
            .weshotSecondaryClick(project.id) { menuExpanded = true }
            .clickable(onClick = onOpen)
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
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF1F223D),
                                Color(0xFF141524),
                                Color(0xFF0B0B0F)
                            )
                        )
                    )
            )
        }

        // Bottom #0B0B0B gradient scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.12f),
                        0.45f to Color.Transparent,
                        1.0f to colors.backgroundScrimDark.copy(alpha = 0.94f)
                    )
                )
        )

        // Centered 42dp translucent play icon
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .size(42.dp)
                .clip(shapes.circle)
                .background(colors.badgeScrim)
                .border(1.dp, colors.borderWhite.copy(alpha = 0.35f), shapes.circle)
        ) {
            Icon(
                imageVector = Lucide.Play,
                contentDescription = "Open ${project.title}",
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }

        // Top-right 27dp "..." context menu trigger + white 8dp-radius popover
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(spacing.md)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(27.dp)
                    .clip(shapes.circle)
                    .background(colors.badgeScrim)
                    .clickable { menuExpanded = true }
            ) {
                Icon(
                    imageVector = Lucide.Ellipsis,
                    contentDescription = "Project options",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = colors.surfaceLightModal,
                shape = shapes.sm
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Rename",
                            style = typography.labelMedium,
                            color = colors.textOnLight
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Lucide.Pencil,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Duplicate",
                            style = typography.labelMedium,
                            color = colors.textOnLight
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Lucide.Copy,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDuplicate()
                    }
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Delete",
                            style = typography.labelMedium,
                            color = colors.destructiveRed
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Lucide.Trash2,
                            contentDescription = null,
                            tint = colors.destructiveRed,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }

        // Bottom metadata: 30sp Bold title + Date + Duration pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(spacing.lg)
        ) {
            Text(
                text = project.title,
                style = typography.projectCardTitle,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${project.formattedDate} • ${project.clipCount} clip${if (project.clipCount == 1) "" else "s"}",
                    style = typography.bodyMedium,
                    color = colors.textSecondary
                )
                Box(
                    modifier = Modifier
                        .clip(shapes.lg)
                        .background(colors.badgeScrim)
                        .padding(horizontal = spacing.sm, vertical = 3.dp)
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
private fun FloatingDashboardDock(
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = modifier
            .size(width = spacing.floatingDockWidth, height = spacing.floatingDockHeight)
            .clip(shapes.dock)
            .background(colors.surfaceElevated.copy(alpha = 0.88f))
            .border(1.dp, colors.borderSubtle, shapes.dock)
            .padding(horizontal = spacing.lg)
    ) {
        IconButton(
            onClick = onCreateClick,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Lucide.Video,
                contentDescription = "Import Video",
                tint = colors.textPrimary,
                modifier = Modifier.size(spacing.dockIconSize)
            )
        }

        // Center 60dp #7A78FF + FAB
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(spacing.floatingDockFabSize)
                .clip(CircleShape)
                .background(colors.accentPurple)
                .clickable(onClick = onCreateClick)
        ) {
            Icon(
                imageVector = Lucide.Plus,
                contentDescription = "Create New Project",
                tint = colors.textPrimary,
                modifier = Modifier.size(28.dp)
            )
        }

        IconButton(
            onClick = onCreateClick,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Lucide.Image,
                contentDescription = "Import Photo",
                tint = colors.textPrimary,
                modifier = Modifier.size(spacing.dockIconSize)
            )
        }
    }
}

@Composable
private fun EmptyProjectsState(
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val typography = WeshotTheme.typography

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
    ) {
        Text(
            text = "No Offline Drafts Yet",
            style = typography.heroTitle,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        Text(
            text = "Pick videos or photos from your device storage to start editing 100% offline.",
            style = typography.bodyRegular,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(spacing.xl))
        WeshotPillButton(
            text = "New Project",
            leadingIcon = Lucide.Plus,
            onClick = onCreateClick
        )
    }
}

@Composable
private fun RenameProjectDialog(
    initialTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    var draftTitle by remember(initialTitle) { mutableStateOf(initialTitle) }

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
            Text(
                text = "Rename Project",
                style = typography.dialogTitle,
                color = colors.textOnLight
            )
            Spacer(modifier = Modifier.height(spacing.md))
            OutlinedTextField(
                value = draftTitle,
                onValueChange = { draftTitle = it },
                singleLine = true,
                placeholder = { Text("Project title") },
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
                WeshotPillButton(
                    text = "Cancel",
                    variant = WeshotPillVariant.Outline,
                    size = WeshotPillSize.Compact,
                    onClick = onDismiss
                )
                WeshotPillButton(
                    text = "Save",
                    variant = WeshotPillVariant.Dark,
                    size = WeshotPillSize.Compact,
                    enabled = draftTitle.isNotBlank(),
                    onClick = { onConfirm(draftTitle) }
                )
            }
        }
    }
}

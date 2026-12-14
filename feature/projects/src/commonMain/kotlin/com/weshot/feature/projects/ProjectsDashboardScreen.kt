package com.weshot.feature.projects

import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.User
import com.composables.icons.lucide.Video
import com.weshot.core.domain.model.AuthSession
import com.weshot.core.domain.port.AutoSyncStatus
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

    val hasModalOpen = state.pendingDeleteProject != null ||
        state.pendingRenameProject != null ||
        state.showAccountDialog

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
                session = state.session,
                isOnline = state.isOnline,
                pendingSyncCount = state.pendingSyncCount,
                isSyncing = state.isSyncing,
                onAccountClick = viewModel::openAccountDialog,
                onSyncClick = viewModel::syncNow,
                onOpenPreviewCatalog = onOpenPreviewCatalog,
                onCreateClick = onCreateNewProject
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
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

        state.syncStatusMessage?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp, start = spacing.lg, end = spacing.lg)
                    .clip(WeshotTheme.shapes.md)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.accentPurple, WeshotTheme.shapes.md)
                    .clickable { viewModel.clearSyncStatus() }
                    .padding(horizontal = spacing.md, vertical = spacing.sm)
            ) {
                Text(
                    text = message,
                    style = typography.labelMedium,
                    color = colors.textPrimary
                )
            }
        }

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

        // Account & Cloud Sync modal
        if (state.showAccountDialog) {
            AccountAndSyncDialog(
                session = state.session,
                isOnline = state.isOnline,
                autoSyncStatus = state.autoSyncStatus,
                pendingSyncCount = state.pendingSyncCount,
                environmentName = state.environmentName,
                apiBaseUrl = state.apiBaseUrl,
                isBusy = state.isAuthBusy || state.isSyncing,
                errorMessage = state.errorMessage,
                statusMessage = state.syncStatusMessage,
                onClearError = viewModel::clearError,
                onGoogleSignIn = viewModel::signInWithGoogle,
                onUpdateProfile = viewModel::updateProfile,
                onSyncNow = viewModel::syncNow,
                onLogout = viewModel::logout,
                onDismiss = viewModel::dismissAccountDialog
            )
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
    session: AuthSession?,
    isOnline: Boolean,
    pendingSyncCount: Int,
    isSyncing: Boolean,
    onAccountClick: () -> Unit,
    onSyncClick: () -> Unit,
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
        // Profile / Cloud Account badge + status dot (Figma Frame 4)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .clickable(onClick = onAccountClick)
        ) {
            Box(modifier = Modifier.size(40.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(shapes.circle)
                        .background(colors.surfaceCard)
                        .border(
                            width = 1.dp,
                            color = if (session != null) colors.accentPurple else colors.borderSubtle,
                            shape = shapes.circle
                        )
                ) {
                    Icon(
                        imageVector = if (session != null) Lucide.User else Lucide.Film,
                        contentDescription = "Cloud Account",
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
                        .background(
                            when {
                                !isOnline -> Color(0xFFFFB020)
                                session != null -> colors.statusIndicatorGreen
                                else -> colors.textMuted
                            }
                        )
                )
            }
        }

        // Studio header title
        Text(
            text = "WESHOT",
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
            IconButton(
                onClick = if (session != null) onSyncClick else onAccountClick,
                enabled = !isSyncing,
                modifier = Modifier.size(36.dp)
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        color = colors.accentPurple,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (session != null) Lucide.RefreshCw else Lucide.Cloud,
                        contentDescription = when {
                            !isOnline -> "Offline ($pendingSyncCount queued)"
                            session != null -> "Sync Cloud"
                            else -> "Cloud Sign In"
                        },
                        tint = when {
                            !isOnline -> Color(0xFFFFB020)
                            session != null -> colors.accentPurple
                            else -> colors.textSecondary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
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

@Composable
private fun AccountAndSyncDialog(
    session: AuthSession?,
    isOnline: Boolean,
    autoSyncStatus: AutoSyncStatus,
    pendingSyncCount: Int,
    environmentName: String,
    apiBaseUrl: String,
    isBusy: Boolean,
    errorMessage: String?,
    statusMessage: String?,
    onClearError: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onSyncNow: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    var editDisplayName by remember(session?.user?.displayName) {
        mutableStateOf(session?.user?.displayName.orEmpty())
    }
    var editBio by remember(session?.user?.bio) {
        mutableStateOf(session?.user?.bio.orEmpty())
    }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.badgeScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = spacing.modalHorizontal, vertical = spacing.lg)
    ) {
        val boundedMaxHeight = (maxHeight - 16.dp).coerceAtLeast(240.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(spacing.md),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .heightIn(max = boundedMaxHeight)
                .clip(shapes.dialog)
                .background(colors.surfaceLightModal)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(spacing.xl)
        ) {
            Text(
                text = if (session == null) "WESHOT Cloud Sign In" else "WESHOT Cloud & Profile",
                style = typography.dialogTitle,
                color = colors.textOnLight
            )
            Text(
                text = "Env: $environmentName • $apiBaseUrl",
                style = typography.microBadge,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    !isOnline && pendingSyncCount > 0 ->
                        "Offline • $pendingSyncCount local change(s) queued (will auto-sync when online)"
                    !isOnline -> "Offline • Changes save locally and sync automatically when online"
                    autoSyncStatus == AutoSyncStatus.SYNCING -> "Online • Syncing with WESHOT Cloud..."
                    pendingSyncCount > 0 -> "Online • $pendingSyncCount pending change(s) to sync"
                    else -> "Online • Local and cloud data are in sync"
                },
                style = typography.microBadge,
                color = if (isOnline) colors.accentPurple else Color(0xFFB45309)
            )

            if (!errorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.sm)
                        .background(colors.destructiveTint)
                        .border(1.dp, colors.destructiveRed.copy(alpha = 0.6f), shapes.sm)
                        .clickable(onClick = onClearError)
                        .padding(horizontal = spacing.md, vertical = spacing.sm)
                ) {
                    Text(
                        text = errorMessage,
                        style = typography.labelMedium,
                        color = colors.destructiveRed
                    )
                }
            } else if (!statusMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.sm)
                        .background(colors.accentPurple.copy(alpha = 0.12f))
                        .border(1.dp, colors.accentPurple.copy(alpha = 0.5f), shapes.sm)
                        .padding(horizontal = spacing.md, vertical = spacing.sm)
                ) {
                    Text(
                        text = statusMessage,
                        style = typography.labelMedium,
                        color = colors.textOnLight
                    )
                }
            }

            if (session == null) {
                Text(
                    text = "Offline editing works without signing in. Continue with Google to sync projects, text styles, and run AI Auto Captions.",
                    style = typography.labelRegular,
                    color = colors.textSecondary
                )
                WeshotPillButton(
                    text = if (isBusy) "Opening Google..." else "Continue with Google",
                    variant = WeshotPillVariant.Primary,
                    size = WeshotPillSize.Large,
                    enabled = !isBusy,
                    onClick = onGoogleSignIn,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    WeshotPillButton(
                        text = "Close",
                        variant = WeshotPillVariant.Outline,
                        size = WeshotPillSize.Compact,
                        onClick = onDismiss
                    )
                }
            } else {
                Text(
                    text = "${session.user.email} (${session.user.linkedProviders.joinToString(", ")})",
                    style = typography.labelMedium,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = editDisplayName,
                    onValueChange = { editDisplayName = it },
                    singleLine = true,
                    label = { Text("Display Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textOnLight,
                        unfocusedTextColor = colors.textOnLight,
                        focusedBorderColor = colors.accentPurple,
                        unfocusedBorderColor = colors.borderMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editBio,
                    onValueChange = { editBio = it },
                    maxLines = 2,
                    label = { Text("Bio") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textOnLight,
                        unfocusedTextColor = colors.textOnLight,
                        focusedBorderColor = colors.accentPurple,
                        unfocusedBorderColor = colors.borderMuted
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    WeshotPillButton(
                        text = "Save Profile",
                        variant = WeshotPillVariant.Dark,
                        size = WeshotPillSize.Compact,
                        enabled = !isBusy && editDisplayName.isNotBlank(),
                        onClick = { onUpdateProfile(editDisplayName, editBio) },
                        modifier = Modifier.weight(1f)
                    )
                    WeshotPillButton(
                        text = if (isBusy) "Syncing..." else "Sync Now",
                        leadingIcon = Lucide.RefreshCw,
                        variant = WeshotPillVariant.Primary,
                        size = WeshotPillSize.Compact,
                        enabled = !isBusy,
                        onClick = onSyncNow,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    WeshotPillButton(
                        text = "Sign Out",
                        leadingIcon = Lucide.LogOut,
                        variant = WeshotPillVariant.Outline,
                        size = WeshotPillSize.Compact,
                        enabled = !isBusy,
                        onClick = onLogout
                    )
                    WeshotPillButton(
                        text = "Done",
                        variant = WeshotPillVariant.Dark,
                        size = WeshotPillSize.Compact,
                        onClick = onDismiss
                    )
                }
            }
        }
    }
}

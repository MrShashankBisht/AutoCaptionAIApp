package com.vakedit.feature.projects

import androidx.compose.foundation.Image as ComposeImage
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.vakedit.core.designsystem.adaptive.LocalVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.VakEditWindowSizeClass
import com.vakedit.core.designsystem.component.BlockingLoaderOverlay
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.VakEditPrimaryCta
import com.vakedit.core.designsystem.component.VakEditSegmentedControl
import com.vakedit.core.designsystem.component.VakEditSubPanelHeader
import com.vakedit.core.designsystem.component.vakeditInteractiveHover
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.util.toImageBitmapOrNull
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.MediaType
import com.vakedit.feature.projects.util.formatDurationMmSs
import com.vakedit.feature.projects.util.rememberMediaPermissionRequester
import org.koin.compose.viewmodel.koinViewModel

/**
 * 100% Offline Media Picker matching Figma `08 · Media Picker — Recents` & `09 · Media Picker — Albums`.
 */
@Composable
fun MediaPickerScreen(
    onBack: () -> Unit,
    onProjectCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
    addToProjectId: String? = null,
    targetFolderId: String = ProjectFolder.DEFAULT_ID,
    templateId: String? = null,
    onClipsAdded: () -> Unit = {},
    viewModel: MediaPickerViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val requestPermission = rememberMediaPermissionRequester { granted ->
        viewModel.onPermissionResult(granted)
    }

    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            VakEditSubPanelHeader(
                title = if (addToProjectId != null) "Add Clips" else "Media",
                onCancel = onBack,
                trailingAction = if (state.canImportLocalFiles) {
                    {
                        VakEditPillButton(
                            text = "Import",
                            leadingIcon = Lucide.FolderOpen,
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            onClick = viewModel::importLocalFiles
                        )
                    }
                } else {
                    null
                }
            )

            // Recents | Albums segmented pill (ADR-001)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.screenHorizontal, vertical = spacing.sm)
            ) {
                VakEditSegmentedControl(
                    options = MediaPickerTab.entries,
                    selectedOption = state.activeTab,
                    onOptionSelected = viewModel::selectTab,
                    labelProvider = { it.label }
                )
            }

            if (state.hasPermission && state.activeTab == MediaPickerTab.ALBUMS && state.albums.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = spacing.lg, vertical = spacing.sm)
                ) {
                    AlbumChip(
                        label = "All",
                        count = null,
                        selected = state.selectedAlbumId == null,
                        onClick = { viewModel.selectAlbum(null) }
                    )
                    state.albums.forEach { album ->
                        AlbumChip(
                            label = album.name,
                            count = album.itemCount,
                            selected = state.selectedAlbumId == album.id,
                            onClick = { viewModel.selectAlbum(album.id) }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    !state.hasPermission -> {
                        MediaPermissionEmptyState(
                            onGrantPermission = requestPermission,
                            onUseDemoClip = {
                                if (addToProjectId != null) {
                                    viewModel.addBundledDemoClipToProject(addToProjectId, onClipsAdded)
                                } else {
                                    viewModel.createProjectWithBundledDemoClip(
                                        targetFolderId = targetFolderId,
                                        templateId = templateId,
                                        onProjectCreated = onProjectCreated
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = spacing.screenHorizontal)
                        )
                    }
                    state.isLoading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            CircularProgressIndicator(color = colors.accentPurple)
                        }
                    }
                    state.mediaItems.isEmpty() -> {
                        EmptyGalleryState(
                            onUseDemoClip = {
                                if (addToProjectId != null) {
                                    viewModel.addBundledDemoClipToProject(addToProjectId, onClipsAdded)
                                } else {
                                    viewModel.createProjectWithBundledDemoClip(
                                        targetFolderId = targetFolderId,
                                        templateId = templateId,
                                        onProjectCreated = onProjectCreated
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = spacing.screenHorizontal)
                        )
                    }
                    else -> {
                        val sizeClass = LocalVakEditWindowSizeClass.current
                        val gridColumns = when (sizeClass) {
                            VakEditWindowSizeClass.Compact -> GridCells.Fixed(3)
                            VakEditWindowSizeClass.Medium -> GridCells.Adaptive(minSize = 140.dp)
                            VakEditWindowSizeClass.Expanded -> GridCells.Adaptive(minSize = 160.dp)
                        }
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyVerticalGrid(
                                columns = gridColumns,
                                contentPadding = PaddingValues(
                                    start = spacing.lg,
                                    end = spacing.lg,
                                    top = spacing.sm,
                                    bottom = 120.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(spacing.gridGutter),
                                verticalArrangement = Arrangement.spacedBy(spacing.gridGutter),
                                modifier = Modifier
                                    .widthIn(max = 1200.dp)
                                    .fillMaxSize()
                            ) {
                                items(
                                    items = state.mediaItems,
                                    key = { it.id }
                                ) { item ->
                                    val thumbBytes = state.thumbnails[item.id]
                                    val bitmap = remember(thumbBytes) { thumbBytes?.toImageBitmapOrNull() }
                                    MediaGridTile(
                                        item = item,
                                        thumbnail = bitmap,
                                        selectionOrder = state.selectionOrderOf(item.id),
                                        onClick = { viewModel.toggleSelection(item.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky #7A78FF Create / Add CTA pill (Figma Frame 3)
        if (state.hasPermission && state.mediaItems.isNotEmpty()) {
            val count = state.selectedItemIds.size
            val ctaText = when {
                state.isCreatingProject -> if (addToProjectId != null) "Adding..." else "Creating..."
                addToProjectId != null && count > 0 -> "Add ($count)"
                addToProjectId != null -> "Add"
                count > 0 -> "Create ($count)"
                else -> "Create"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                colors.backgroundPrimary.copy(alpha = 0.92f),
                                colors.backgroundPrimary
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.ctaHorizontal, vertical = spacing.lg)
            ) {
                VakEditPrimaryCta(
                    text = ctaText,
                    enabled = count > 0 && !state.isCreatingProject,
                    onClick = {
                        if (addToProjectId != null) {
                            viewModel.addClipsToProject(addToProjectId, onClipsAdded)
                        } else {
                            viewModel.createProjectFromSelection(
                                targetFolderId = targetFolderId,
                                templateId = templateId,
                                onProjectCreated = onProjectCreated
                            )
                        }
                    }
                )
            }
        }

        state.errorMessage?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp, start = spacing.lg, end = spacing.lg)
                    .clip(shapes.md)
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

        BlockingLoaderOverlay(
            visible = (state.hasPermission && state.isLoading) || state.isCreatingProject,
            message = when {
                state.isCreatingProject && addToProjectId != null -> "Adding clips..."
                state.isCreatingProject -> "Creating project..."
                else -> "Loading local media..."
            }
        )
    }
}

@Composable
private fun AlbumChip(
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(shapes.sm)
            .background(if (selected) colors.surfaceSegmentedActive else colors.surfaceCard)
            .border(
                width = 1.dp,
                color = if (selected) colors.accentPurple else colors.borderSubtle,
                shape = shapes.sm
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = if (count != null) "$label ($count)" else label,
            style = if (selected) typography.labelMedium else typography.labelRegular,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MediaGridTile(
    item: LocalMediaItem,
    thumbnail: androidx.compose.ui.graphics.ImageBitmap?,
    selectionOrder: Int?,
    onClick: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val isSelected = selectionOrder != null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shapes.sm)
            .background(colors.surfaceCard)
            .border(
                width = if (isSelected) 2.dp else 0.5.dp,
                color = if (isSelected) colors.accentPurple else colors.borderSubtle,
                shape = shapes.sm
            )
            .vakeditInteractiveHover(shapes.sm)
            .clickable(onClick = onClick)
    ) {
        if (thumbnail != null) {
            ComposeImage(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = if (item.type == MediaType.VIDEO) Lucide.Film else Lucide.Image,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Top-right 22dp #7A78FF numbered order badge
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(spacing.selectionBadgeOffset)
                .size(spacing.selectionBadgeSize)
                .clip(CircleShape)
                .background(if (isSelected) colors.accentPurple else colors.badgeScrim)
                .border(
                    width = 1.5.dp,
                    color = if (isSelected) colors.accentPurple else colors.borderWhite.copy(alpha = 0.8f),
                    shape = CircleShape
                )
        ) {
            if (selectionOrder != null) {
                Text(
                    text = selectionOrder.toString(),
                    style = typography.microBadge,
                    color = colors.textPrimary
                )
            }
        }

        // Bottom-left duration badge (#000000 50% pill) for videos
        if (item.type == MediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(spacing.selectionBadgeOffset)
                    .clip(shapes.lg)
                    .background(colors.badgeScrim)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = formatDurationMmSs(item.durationMs),
                    style = typography.microBadge,
                    color = colors.textPrimary
                )
            }
        }
    }
}

@Composable
private fun MediaPermissionEmptyState(
    onGrantPermission: () -> Unit,
    onUseDemoClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(shapes.circle)
                .background(colors.surfaceCard)
        ) {
            Icon(
                imageVector = Lucide.FolderOpen,
                contentDescription = null,
                tint = colors.accentPurple,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(spacing.lg))
        Text(
            text = "Access Local Media",
            style = typography.heroTitle,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        Text(
            text = "This app reads videos and photos directly from your device storage. Nothing ever leaves your device.",
            style = typography.bodyRegular,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.xl))
        VakEditPrimaryCta(
            text = "Allow Gallery Access",
            onClick = onGrantPermission
        )
        Spacer(modifier = Modifier.height(spacing.md))
        VakEditPillButton(
            text = "Start with Offline Demo Clip",
            leadingIcon = Lucide.Sparkles,
            variant = VakEditPillVariant.Outline,
            size = VakEditPillSize.Compact,
            onClick = onUseDemoClip
        )
    }
}

@Composable
private fun EmptyGalleryState(
    onUseDemoClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
    ) {
        Text(
            text = "No Local Videos Found",
            style = typography.heroTitle,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        Text(
            text = "Add videos to this device or launch a fresh project with the bundled LIGHTHOUSE clip.",
            style = typography.bodyRegular,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.xl))
        VakEditPrimaryCta(
            text = "Use Bundled Demo Clip",
            leadingIcon = Lucide.Sparkles,
            onClick = onUseDemoClip
        )
    }
}

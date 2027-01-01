package com.vakedit.feature.projects

import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.component.VakEditConfirmDialog
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.vakeditModalBlurBackdrop
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.util.toImageBitmapOrNull
import org.koin.compose.viewmodel.koinViewModel

/**
 * Project Trash Screen matching Figma `53 · Project Trash (Recover & Purge)`.
 */
@Composable
fun ProjectTrashScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProjectsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val hasModalOpen = state.pendingPermanentDeleteProject != null || state.showEmptyTrashConfirm

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .vakeditModalBlurBackdrop(isModalVisible = hasModalOpen)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .height(VakEditTheme.spacing.topBarHeight)
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Lucide.ChevronLeft,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = "Project Trash (${state.trashedProjects.size})",
                        style = typography.dialogTitle,
                        color = colors.textPrimary
                    )
                }
                if (state.trashedProjects.isNotEmpty()) {
                    Text(
                        text = "Empty Trash",
                        style = typography.labelMedium,
                        color = colors.destructiveRed,
                        modifier = Modifier
                            .clip(shapes.pill)
                            .clickable(onClick = viewModel::requestEmptyTrash)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (state.trashedProjects.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 460.dp)
                        .padding(horizontal = 32.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(shapes.circle)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSubtle, shapes.circle)
                    ) {
                        Icon(
                            imageVector = Lucide.Trash2,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Trash is Empty",
                        style = typography.heroSubtitle,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Deleted projects appear here so you can restore them anytime or delete them permanently.",
                        style = typography.bodyRegular,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                ) {
                    item(key = "trash_info") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.md)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.borderSubtle, shapes.md)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Deleted drafts remain here until you restore them back to their folder or permanently delete them.",
                                style = typography.labelRegular,
                                color = colors.textSecondary
                            )
                        }
                    }

                    items(state.trashedProjects, key = { it.id }) { project ->
                        val bitmap = remember(state.thumbnails[project.id]) {
                            state.thumbnails[project.id]?.toImageBitmapOrNull()
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.md)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.borderSubtle, shapes.md)
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(shapes.sm)
                                        .background(colors.surfaceCard)
                                ) {
                                    if (bitmap != null) {
                                        ComposeImage(
                                            bitmap = bitmap,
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
                                                    Brush.linearGradient(listOf(Color(0xFF1F223D), Color(0xFF141524)))
                                                )
                                        ) {
                                            Icon(
                                                imageVector = Lucide.Play,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = project.title,
                                        style = typography.bodyMedium,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "From ${project.folderName} • Deleted ${project.deletedAtFormatted ?: "recently"} • ${project.formattedDuration}",
                                        style = typography.labelRegular,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                VakEditPillButton(
                                    text = "Restore",
                                    leadingIcon = Lucide.RotateCcw,
                                    variant = VakEditPillVariant.Primary,
                                    size = VakEditPillSize.Compact,
                                    onClick = { viewModel.restoreFromTrash(project.id) },
                                    modifier = Modifier.weight(1f)
                                )
                                VakEditPillButton(
                                    text = "Delete Forever",
                                    leadingIcon = Lucide.Trash2,
                                    variant = VakEditPillVariant.Outline,
                                    size = VakEditPillSize.Compact,
                                    onClick = { viewModel.requestPermanentDelete(project) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        VakEditConfirmDialog(
            visible = state.pendingPermanentDeleteProject != null,
            title = "Delete permanently?",
            message = "Permanently remove \"${state.pendingPermanentDeleteProject?.title.orEmpty()}\"? This cannot be undone.",
            confirmLabel = "Delete",
            cancelLabel = "Cancel",
            onConfirm = viewModel::confirmPermanentDelete,
            onDismiss = viewModel::dismissPermanentDelete
        )

        VakEditConfirmDialog(
            visible = state.showEmptyTrashConfirm,
            title = "Empty Project Trash?",
            message = "Permanently remove all ${state.trashedProjects.size} trashed project(s)? This cannot be undone.",
            confirmLabel = "Empty Trash",
            cancelLabel = "Cancel",
            onConfirm = viewModel::confirmEmptyTrash,
            onDismiss = viewModel::dismissEmptyTrash
        )
    }
}

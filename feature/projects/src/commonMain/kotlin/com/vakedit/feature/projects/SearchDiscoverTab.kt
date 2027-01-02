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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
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
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.LayoutTemplate
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.designsystem.util.toImageBitmapOrNull

/**
 * Search & Discover Templates screen matching Figma `50 · Search & Discover Templates`
 * and User Reference Image 3. Searches templates, LUT styles, folders, and local projects.
 */
@Composable
internal fun SearchDiscoverTab(
    state: ProjectsUiState,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onUseTemplate: (templateId: String) -> Unit,
    onCreateBlankProject: () -> Unit,
    onOpenProject: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onTryWhisperStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val query = state.discoverSearchQuery.trim()
    val matchingTemplates = remember(query, state.selectedDiscoverCategory) {
        DiscoverAndTutorialsCatalog.Templates.filter { tpl ->
            val matchesCat = state.selectedDiscoverCategory == "All" ||
                tpl.category.equals(state.selectedDiscoverCategory, ignoreCase = true)
            val matchesQ = query.isEmpty() ||
                tpl.title.contains(query, ignoreCase = true) ||
                tpl.category.contains(query, ignoreCase = true) ||
                tpl.subtitle.contains(query, ignoreCase = true) ||
                tpl.lutFilter.displayName.contains(query, ignoreCase = true)
            matchesCat && matchesQ
        }
    }
    val matchingProjects = remember(query, state.projects) {
        if (query.isEmpty()) emptyList()
        else state.projects.filter {
            it.title.contains(query, ignoreCase = true) || it.folderName.contains(query, ignoreCase = true)
        }
    }
    val matchingFolders = remember(query, state.folders) {
        if (query.isEmpty()) emptyList()
        else state.folders.filter { it.name.contains(query, ignoreCase = true) }
    }
    val matchingSavedTemplates = remember(query, state.savedTemplates) {
        state.savedTemplates.filter {
            query.isEmpty() || it.name.contains(query, ignoreCase = true) || it.description.contains(query, ignoreCase = true)
        }
    }

    val featuredTemplate = DiscoverAndTutorialsCatalog.Templates.first()

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "discover_top") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(VakEditTheme.spacing.topBarHeight)
            ) {
                Text(
                    text = "Discover",
                    style = typography.heroTitle,
                    color = colors.textPrimary
                )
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
                            .clickable(onClick = onCreateBlankProject)
                    ) {
                        Icon(
                            imageVector = Lucide.Plus,
                            contentDescription = "New Project",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        item(key = "discover_search") {
            DashboardSearchBar(
                query = state.discoverSearchQuery,
                onQueryChange = onQueryChange,
                placeholder = "Search templates, LUTs & projects..."
            )
        }

        item(key = "discover_categories") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                DiscoverAndTutorialsCatalog.Categories.forEach { cat ->
                    val isSelected = cat == state.selectedDiscoverCategory
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (isSelected) colors.accentPurple else colors.surfaceElevated)
                            .border(1.dp, if (isSelected) colors.accentPurple else colors.borderSubtle, shapes.pill)
                            .clickable { onSelectCategory(cat) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = cat,
                            style = typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        // Spotlight hero banner (when not actively typing a search query)
        if (query.isEmpty() && state.selectedDiscoverCategory == "All") {
            item(key = "discover_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clip(shapes.lg)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF3E2920), Color(0xFF1D1836), Color(0xFF12121A))
                            )
                        )
                        .border(1.dp, colors.borderSubtle, shapes.lg)
                        .clickable { onUseTemplate(featuredTemplate.id) }
                        .padding(18.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "FEATURED TEMPLATE PACK",
                                style = typography.microBadge,
                                color = colors.accentPurple
                            )
                            Text(
                                text = featuredTemplate.title,
                                style = typography.heroSubtitle,
                                color = colors.textPrimary
                            )
                            Text(
                                text = featuredTemplate.subtitle,
                                style = typography.labelRegular,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        VakEditPillButton(
                            text = "Use Template",
                            variant = VakEditPillVariant.Primary,
                            size = VakEditPillSize.Compact,
                            onClick = { onUseTemplate(featuredTemplate.id) }
                        )
                    }
                }
            }

            item(key = "discover_category_cards") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(DiscoverAndTutorialsCatalog.Templates.take(4), key = { "cat_${it.id}" }) { tpl ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .width(110.dp)
                                .clickable { onUseTemplate(tpl.id) }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 110.dp, height = 96.dp)
                                    .clip(shapes.md)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                Color(tpl.captionColorArgb).copy(alpha = 0.25f),
                                                colors.surfaceCard
                                            )
                                        )
                                    )
                                    .border(1.dp, colors.borderSubtle, shapes.md)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = tpl.captionHeadline,
                                    style = typography.labelMedium,
                                    color = Color(tpl.captionColorArgb),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = tpl.category,
                                style = typography.labelMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item(key = "discover_whisper_strip") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.md)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, shapes.md)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(shapes.sm)
                                .background(colors.surfaceCard)
                        ) {
                            Icon(
                                imageVector = Lucide.Sparkles,
                                contentDescription = null,
                                tint = colors.accentPurple,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Whisper AI Auto-Captions",
                                style = typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Word-level karaoke styles & presets",
                                style = typography.microBadge,
                                color = colors.textSecondary
                            )
                        }
                    }
                    VakEditPillButton(
                        text = "Try Now",
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        onClick = onTryWhisperStudio
                    )
                }
            }
        }

        // Unified Search Results: matching Folders & Local Projects when query is active
        if (matchingFolders.isNotEmpty()) {
            item(key = "search_folders_head") {
                Text(
                    text = "Folders (${matchingFolders.size})",
                    style = typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
            items(matchingFolders, key = { "sf_${it.id}" }) { folder ->
                SettingsMenuRow(
                    icon = Lucide.Folder,
                    title = folder.name,
                    trailingValue = "${folder.projectCount} projects",
                    onClick = { onOpenFolder(folder.id) }
                )
            }
        }

        if (matchingProjects.isNotEmpty()) {
            item(key = "search_projects_head") {
                Text(
                    text = "Your Projects (${matchingProjects.size})",
                    style = typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
            items(matchingProjects, key = { "sp_${it.id}" }) { project ->
                val bitmap = remember(state.thumbnails[project.id]) {
                    state.thumbnails[project.id]?.toImageBitmapOrNull()
                }
                ProjectListRowCard(
                    project = project,
                    thumbnail = bitmap,
                    isMultiSelectMode = false,
                    isSelected = false,
                    onOpen = { onOpenProject(project.id) },
                    onToggleSelect = {},
                    onMoveToFolder = {},
                    onRename = {},
                    onDuplicate = {},
                    onDelete = {}
                )
            }
        }

        // User-saved .vak Templates
        if (matchingSavedTemplates.isNotEmpty()) {
            item(key = "saved_tpl_head") {
                Text(
                    text = "My Saved .vak Templates (${matchingSavedTemplates.size})",
                    style = typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
            items(matchingSavedTemplates, key = { "sv_${it.id}" }) { saved ->
                SettingsMenuRow(
                    icon = Lucide.LayoutTemplate,
                    title = saved.name,
                    subtitle = "${saved.aspectRatio.label} • ${saved.clipSlots} slot(s) • ${saved.description}",
                    trailingValue = "Use",
                    onClick = onCreateBlankProject
                )
            }
        }

        // Built-in Templates Section
        item(key = "templates_head") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Templates (${matchingTemplates.size})",
                    style = typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = if (state.selectedDiscoverCategory != "All") "Show All" else "Tap to use",
                    style = typography.labelRegular,
                    color = colors.textSecondary,
                    modifier = if (state.selectedDiscoverCategory != "All") {
                        Modifier.clickable { onSelectCategory("All") }
                    } else Modifier
                )
            }
        }

        if (matchingTemplates.isEmpty() && matchingProjects.isEmpty() && matchingFolders.isEmpty()) {
            item(key = "discover_empty") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                ) {
                    Text(
                        text = "No results for \"$query\"",
                        style = typography.heroSubtitle,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Try searching \"Captions\", \"Travel\", \"Cinematic\", or a project name.",
                        style = typography.bodyRegular,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            items(matchingTemplates.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    pair.forEach { tpl ->
                        DiscoverTemplateCard(
                            template = tpl,
                            onClick = { onUseTemplate(tpl.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverTemplateCard(
    template: DiscoverTemplateItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(shapes.md)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.borderSubtle, shapes.md)
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(shapes.sm)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(template.captionColorArgb).copy(alpha = 0.22f),
                            colors.surfaceCard
                        )
                    )
                )
                .padding(8.dp)
        ) {
            Text(
                text = template.captionHeadline,
                style = typography.screenTitle,
                color = Color(template.captionColorArgb),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clip(shapes.sm)
                    .background(colors.badgeScrim)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = template.aspectRatio.label,
                    style = typography.microBadge,
                    color = colors.textPrimary
                )
            }
        }
        Text(
            text = template.title,
            style = typography.labelMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${template.clipSlots} clips • ${template.durationHint} • ${template.lutFilter.displayName}",
            style = typography.microBadge,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

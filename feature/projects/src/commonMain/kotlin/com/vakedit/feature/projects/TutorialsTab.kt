package com.vakedit.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.X
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Tutorials Tab matching Figma `51 · Tutorials Hub`.
 */
@Composable
internal fun TutorialsTab(
    state: ProjectsUiState,
    onSelectCategory: (TutorialCategory) -> Unit,
    onOpenTutorial: (TutorialGuideItem) -> Unit,
    onOpenHelpCenter: () -> Unit,
    onTryInDemoProject: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

    val featured = DiscoverAndTutorialsCatalog.Tutorials.first { it.isFeatured }
    val lessons = remember(state.selectedTutorialCategory) {
        DiscoverAndTutorialsCatalog.Tutorials.filter { item ->
            !item.isFeatured && (
                state.selectedTutorialCategory == TutorialCategory.ALL ||
                    item.category == state.selectedTutorialCategory
                )
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "tut_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(VakEditTheme.spacing.topBarHeight)
            ) {
                Text(
                    text = "Tutorials",
                    style = typography.heroTitle,
                    color = colors.textPrimary
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(shapes.sm)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, shapes.sm)
                        .clickable(onClick = onOpenHelpCenter)
                ) {
                    Icon(
                        imageVector = Lucide.CircleHelp,
                        contentDescription = "Help Center",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        item(key = "tut_categories") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                TutorialCategory.entries.forEach { cat ->
                    val isSelected = cat == state.selectedTutorialCategory
                    Box(
                        modifier = Modifier
                            .clip(shapes.pill)
                            .background(if (isSelected) colors.accentPurple else colors.surfaceElevated)
                            .border(1.dp, if (isSelected) colors.accentPurple else colors.borderSubtle, shapes.pill)
                            .clickable { onSelectCategory(cat) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = cat.label,
                            style = typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        item(key = "tut_featured") {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.lg)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF231E40), Color(0xFF14141F))
                        )
                    )
                    .border(1.dp, colors.accentPurple, shapes.lg)
                    .clickable { onOpenTutorial(featured) }
                    .padding(16.dp)
            ) {
                Text(
                    text = "FEATURED • ${featured.durationLabel.uppercase()} • ${featured.level.uppercase()}",
                    style = typography.microBadge,
                    color = colors.accentPurple
                )
                Text(
                    text = featured.title,
                    style = typography.dialogTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = featured.summary,
                    style = typography.labelRegular,
                    color = colors.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VakEditPillButton(
                        text = "Try on Demo Project",
                        leadingIcon = Lucide.Play,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        onClick = onTryInDemoProject
                    )
                    VakEditPillButton(
                        text = "Read Guide",
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
                        onClick = { onOpenTutorial(featured) }
                    )
                }
            }
        }

        items(lessons, key = { it.id }) { lesson ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.borderSubtle, shapes.md)
                    .clickable { onOpenTutorial(lesson) }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(shapes.sm)
                            .background(colors.surfaceCard)
                    ) {
                        Text(
                            text = lesson.number,
                            style = typography.bodyMedium,
                            color = colors.accentPurple
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = lesson.title,
                            style = typography.bodyMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${lesson.durationLabel} • ${lesson.level} • ${lesson.steps.size} steps",
                            style = typography.labelRegular,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
internal fun TutorialDetailDialog(
    tutorial: TutorialGuideItem,
    onTryInEditor: () -> Unit,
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
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .clip(shapes.dialog)
                .background(colors.surfaceCard)
                .border(1.dp, colors.borderSubtle, shapes.dialog)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(spacing.xl)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${tutorial.durationLabel} • ${tutorial.level}",
                    style = typography.microBadge,
                    color = colors.accentPurple
                )
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = "Close tutorial",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(onClick = onDismiss)
                )
            }
            Text(
                text = tutorial.title,
                style = typography.dialogTitle,
                color = colors.textPrimary
            )
            Text(
                text = tutorial.summary,
                style = typography.bodyRegular,
                color = colors.textSecondary
            )
            tutorial.steps.forEachIndexed { idx, stepText ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shapes.sm)
                        .background(colors.surfaceElevated)
                        .padding(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colors.accentPurple)
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = typography.microBadge,
                            color = colors.textPrimary
                        )
                    }
                    Text(
                        text = stepText,
                        style = typography.labelRegular,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                VakEditPillButton(
                    text = "Close",
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onDismiss
                )
                VakEditPillButton(
                    text = "Try in Editor",
                    leadingIcon = Lucide.Play,
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    onClick = onTryInEditor
                )
            }
        }
    }
}

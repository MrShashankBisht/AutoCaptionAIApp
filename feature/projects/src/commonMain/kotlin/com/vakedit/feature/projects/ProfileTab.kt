package com.vakedit.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.LayoutTemplate
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.User
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Profile Hub matching Figma `52 · Profile — Account, Cloud & Trash` and User Reference Image 2.
 */
@Composable
internal fun ProfileTab(
    state: ProjectsUiState,
    onOpenAccountDialog: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenHelpCenter: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val session = state.session

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "profile_top_bar") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(VakEditTheme.spacing.topBarHeight)
            ) {
                Text(
                    text = "Profile",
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
                            .clickable(onClick = onOpenAccountDialog)
                    ) {
                        Icon(
                            imageVector = Lucide.Cloud,
                            contentDescription = "Cloud Account",
                            tint = if (session != null) colors.accentPurple else colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(shapes.sm)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.borderSubtle, shapes.sm)
                            .clickable(onClick = onOpenSettings)
                    ) {
                        Icon(
                            imageVector = Lucide.Settings,
                            contentDescription = "App Settings",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // User identity block (matches Screenshot 2: Avatar + Please login/register or User Name)
        item(key = "profile_user_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .clickable(onClick = onOpenAccountDialog)
                    .padding(vertical = 8.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceCard)
                        .border(
                            width = 1.5.dp,
                            color = if (session != null) colors.accentPurple else colors.borderSubtle,
                            shape = CircleShape
                        )
                ) {
                    if (session != null) {
                        val initial = session.user.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"
                        Text(
                            text = initial,
                            style = typography.heroTitle,
                            color = colors.accentPurple
                        )
                    } else {
                        Icon(
                            imageVector = Lucide.User,
                            contentDescription = null,
                            tint = colors.accentPurple,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = session?.user?.displayName ?: "Please login / register",
                        style = typography.heroSubtitle,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (session != null) {
                            "${session.user.email} • Tap to edit profile"
                        } else {
                            "Sign in with Google for Cloud Sync & AI Captions"
                        },
                        style = typography.labelRegular,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Cloud & AI Studio Banner Card (Screenshot 2 Creator card adapted to VakEdit)
        item(key = "profile_cloud_card") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.md)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF1F1E38), Color(0xFF171824))
                        )
                    )
                    .border(1.dp, colors.accentPurple, shapes.md)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                ) {
                    Text(
                        text = if (session != null) "VakEdit Cloud Sync" else "VakEdit Cloud & AI Studio",
                        style = typography.screenTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = when {
                            !state.isOnline && state.pendingSyncCount > 0 ->
                                "Offline • ${state.pendingSyncCount} change(s) queued"
                            session != null && state.pendingSyncCount > 0 ->
                                "${state.pendingSyncCount} local change(s) ready to sync"
                            session != null -> "Online • Local and cloud data are in sync"
                            else -> "Sync drafts, styles & Whisper AI Captions."
                        },
                        style = typography.labelRegular,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                VakEditPillButton(
                    text = if (session != null) {
                        if (state.isSyncing) "Syncing..." else "Sync Now"
                    } else {
                        "Sign In"
                    },
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    enabled = !state.isSyncing,
                    onClick = if (session != null) onSyncNow else onOpenAccountDialog
                )
            }
        }

        // Menu items matching Screenshot 2 + Figma 52
        item(key = "profile_menu_cloud") {
            SettingsMenuRow(
                icon = Lucide.Sparkles,
                title = "AI Captions & Cloud Status",
                trailingValue = if (session != null) "Connected" else "Offline Ready",
                onClick = onOpenAccountDialog
            )
        }

        item(key = "profile_menu_trash") {
            SettingsMenuRow(
                icon = Lucide.Trash2,
                title = "Project Trash",
                trailingValue = state.trashedProjects.size.toString(),
                onClick = onOpenTrash
            )
        }

        item(key = "profile_menu_styles") {
            SettingsMenuRow(
                icon = Lucide.LayoutTemplate,
                title = "Saved Styles & Templates",
                trailingValue = (state.savedStylesCount + state.savedTemplates.size).toString(),
                onClick = onOpenTemplates
            )
        }

        item(key = "profile_menu_help") {
            SettingsMenuRow(
                icon = Lucide.CircleHelp,
                title = "Help Center",
                onClick = onOpenHelpCenter
            )
        }

        item(key = "profile_menu_settings") {
            SettingsMenuRow(
                icon = Lucide.Settings,
                title = "App Settings",
                subtitle = "Welcome guide, privacy policy, delete account & prefs",
                onClick = onOpenSettings
            )
        }
    }
}

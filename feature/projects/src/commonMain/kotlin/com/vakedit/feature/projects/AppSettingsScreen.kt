package com.vakedit.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.CircleHelp
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.component.VakEditConfirmDialog
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.vakeditModalBlurBackdrop
import com.vakedit.core.designsystem.theme.VakEditTheme
import org.koin.compose.viewmodel.koinViewModel

/**
 * Dedicated App Settings screen matching Figma `54 · App Settings (Onboarding, Privacy & Delete)`.
 * Houses On-Demand Welcome Onboarding Replay, Editor Preferences, Privacy Policy, and Delete Account.
 */
@Composable
fun AppSettingsScreen(
    onBack: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenTutorials: () -> Unit,
    onOpenPreviewCatalog: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: ProjectsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val uriHandler = LocalUriHandler.current

    val baseWebUrl = remember(state.apiBaseUrl) {
        state.apiBaseUrl.trim().trimEnd('/').ifEmpty { "https://vakedit.com" }
    }
    val privacyPolicyUrl = "$baseWebUrl/privacy-policy"
    val deleteAccountUrl = "$baseWebUrl/delete-account.html"

    val hasModalOpen = state.showAccountDialog ||
        state.showDeleteAccountConfirm ||
        state.showHelpCenterDialog ||
        state.showPrivacyPolicyDialog ||
        state.updateState.isModalVisible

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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .height(VakEditTheme.spacing.topBarHeight)
                    .padding(horizontal = 16.dp)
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
                    text = "Settings",
                    style = typography.dialogTitle,
                    color = colors.textPrimary
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
            ) {
                item(key = "grp_onboarding") {
                    SettingsSectionHeader("ONBOARDING & HELP")
                }
                item(key = "set_replay_onboarding") {
                    SettingsMenuRow(
                        icon = Lucide.Sparkles,
                        title = "Show Welcome Onboarding",
                        subtitle = "Replay the VakEdit feature guide on demand",
                        trailingValue = "Open",
                        onClick = onOpenOnboarding
                    )
                }
                item(key = "set_tutorials") {
                    SettingsMenuRow(
                        icon = Lucide.CircleHelp,
                        title = "Tutorials & Help Center",
                        subtitle = "Editing guides, shortcuts & FAQ",
                        onClick = onOpenTutorials
                    )
                }

                item(key = "grp_editor") {
                    SettingsSectionHeader("EDITOR & STORAGE", modifier = Modifier.padding(top = 8.dp))
                }
                item(key = "set_aspect") {
                    SettingsMenuRow(
                        icon = Lucide.SlidersHorizontal,
                        title = "Default Aspect Ratio",
                        subtitle = "Tap to cycle 9:16, 16:9, 1:1, 4:5",
                        trailingValue = state.preferences.defaultAspectRatio.label,
                        onClick = viewModel::cycleDefaultAspectRatio
                    )
                }
                item(key = "set_autosave") {
                    SettingsMenuRow(
                        icon = Lucide.History,
                        title = "Auto-Save Snapshots",
                        subtitle = "Periodic crash-recovery snapshots while editing",
                        onClick = { viewModel.setAutoSaveEnabled(!state.preferences.autoSaveEnabled) },
                        trailingContent = {
                            Switch(
                                checked = state.preferences.autoSaveEnabled,
                                onCheckedChange = viewModel::setAutoSaveEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.textPrimary,
                                    checkedTrackColor = colors.accentPurple,
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.surfaceCard
                                )
                            )
                        }
                    )
                }
                item(key = "set_snap") {
                    SettingsMenuRow(
                        icon = Lucide.Layers,
                        title = "Magnetic Timeline Snap",
                        subtitle = "Snap clips and overlays to playhead & markers",
                        onClick = { viewModel.setMagneticSnapDefault(!state.preferences.magneticSnapDefault) },
                        trailingContent = {
                            Switch(
                                checked = state.preferences.magneticSnapDefault,
                                onCheckedChange = viewModel::setMagneticSnapDefault,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.textPrimary,
                                    checkedTrackColor = colors.accentPurple,
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.surfaceCard
                                )
                            )
                        }
                    )
                }
                item(key = "set_trash") {
                    SettingsMenuRow(
                        icon = Lucide.Trash2,
                        title = "Project Trash",
                        subtitle = "Restore deleted drafts or empty trash",
                        trailingValue = "${state.trashedProjects.size}",
                        onClick = onOpenTrash
                    )
                }

                item(key = "grp_account_privacy") {
                    SettingsSectionHeader("ACCOUNT, PRIVACY & LEGAL", modifier = Modifier.padding(top = 8.dp))
                }
                item(key = "set_cloud") {
                    SettingsMenuRow(
                        icon = Lucide.Cloud,
                        title = if (state.session != null) "VakEdit Cloud & Profile" else "Sign in to VakEdit Cloud",
                        subtitle = "Env: ${state.environmentName} • ${state.apiBaseUrl}",
                        trailingValue = if (state.session != null) "Signed In" else "Guest",
                        onClick = viewModel::openAccountDialog
                    )
                }
                item(key = "set_privacy") {
                    SettingsMenuRow(
                        icon = Lucide.ShieldCheck,
                        title = "Privacy Policy",
                        subtitle = privacyPolicyUrl,
                        trailingValue = "View",
                        onClick = viewModel::openPrivacyPolicyDialog
                    )
                }
                item(key = "set_delete_info") {
                    SettingsMenuRow(
                        icon = Lucide.Lock,
                        title = "Delete Account Info",
                        subtitle = deleteAccountUrl,
                        trailingValue = "Open",
                        onClick = { runCatching { uriHandler.openUri(deleteAccountUrl) } }
                    )
                }
                item(key = "set_delete_account") {
                    SettingsMenuRow(
                        icon = Lucide.Trash2,
                        title = "Delete Account",
                        subtitle = if (state.session != null) {
                            "Permanently erase cloud profile, synced projects & AI jobs"
                        } else {
                            "Sign in or open account deletion guide"
                        },
                        trailingValue = if (state.session != null) "Delete" else "Guide",
                        isDestructive = true,
                        onClick = {
                            if (state.session != null) {
                                viewModel.requestDeleteAccount()
                            } else {
                                runCatching { uriHandler.openUri(deleteAccountUrl) }
                            }
                        }
                    )
                }

                item(key = "grp_updates") {
                    SettingsSectionHeader("APP UPDATES", modifier = Modifier.padding(top = 8.dp))
                }
                item(key = "set_check_updates") {
                    SettingsMenuRow(
                        icon = Lucide.RefreshCw,
                        title = "Check for Updates",
                        subtitle = formatUpdateStatusSummary(state.updateState),
                        trailingValue = formatUpdateActionBadge(state.updateState),
                        onClick = {
                            if (state.updateState.activeRelease != null) {
                                viewModel.openUpdateDialog()
                            } else {
                                viewModel.checkForUpdates(manual = true)
                            }
                        }
                    )
                }
                item(key = "set_auto_updates") {
                    SettingsMenuRow(
                        icon = Lucide.Sparkles,
                        title = "Auto-Check Updates",
                        subtitle = "Check for new VakEdit releases automatically on launch",
                        onClick = { viewModel.setAutoCheckUpdates(!state.preferences.autoCheckUpdates) },
                        trailingContent = {
                            Switch(
                                checked = state.preferences.autoCheckUpdates,
                                onCheckedChange = viewModel::setAutoCheckUpdates,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.textPrimary,
                                    checkedTrackColor = colors.accentPurple,
                                    uncheckedThumbColor = colors.textSecondary,
                                    uncheckedTrackColor = colors.surfaceCard
                                )
                            )
                        }
                    )
                }

                if (onOpenPreviewCatalog != null) {
                    item(key = "set_preview_catalog") {
                        SettingsMenuRow(
                            icon = Lucide.Layers,
                            title = "Design Preview Catalog",
                            subtitle = "Debug UI component & canvas showcase",
                            onClick = onOpenPreviewCatalog
                        )
                    }
                }

                item(key = "set_version") {
                    Text(
                        text = "VakEdit Studio • v${state.appVersionName} (${state.environmentName})",
                        style = typography.microBadge,
                        color = colors.textMuted,
                        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
                    )
                }
            }
        }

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
                onDeleteAccount = viewModel::requestDeleteAccount,
                onOpenPreviewCatalog = onOpenPreviewCatalog,
                onDismiss = viewModel::dismissAccountDialog
            )
        }

        if (state.showPrivacyPolicyDialog) {
            PrivacyPolicySummaryDialog(
                privacyUrl = privacyPolicyUrl,
                onOpenInBrowser = { runCatching { uriHandler.openUri(privacyPolicyUrl) } },
                onDismiss = viewModel::dismissPrivacyPolicyDialog
            )
        }

        if (state.showHelpCenterDialog) {
            HelpCenterDialog(
                onOpenOnboarding = {
                    viewModel.dismissHelpCenter()
                    onOpenOnboarding()
                },
                onOpenPrivacyPolicy = {
                    viewModel.dismissHelpCenter()
                    viewModel.openPrivacyPolicyDialog()
                },
                onDismiss = viewModel::dismissHelpCenter
            )
        }

        VakEditConfirmDialog(
            visible = state.showDeleteAccountConfirm,
            title = "Delete cloud account?",
            message = "Permanently delete your VakEdit Cloud profile, linked OAuth records, synced projects, saved text styles, and AI transcription jobs? Your local offline drafts remain on this device.",
            confirmLabel = "Delete account",
            cancelLabel = "Cancel",
            onConfirm = viewModel::confirmDeleteAccount,
            onDismiss = viewModel::dismissDeleteAccount
        )

        AppUpdatePromptDialog(
            state = state.updateState,
            onStartUpdate = viewModel::startOrContinueUpdate,
            onCompleteUpdate = viewModel::completeAppUpdate,
            onOpenPermissionSettings = viewModel::openUpdatePermissionSettings,
            onSkipVersion = { viewModel.dismissUpdateDialog(skipThisVersion = true) },
            onDismissLater = {
                if (state.updateState.status is com.vakedit.core.domain.model.AppUpdateStatus.Failed) {
                    viewModel.clearUpdateError()
                } else {
                    viewModel.dismissUpdateDialog(skipThisVersion = false)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = VakEditTheme.typography.microBadge,
        color = VakEditTheme.colors.textSecondary,
        modifier = modifier.padding(vertical = 2.dp)
    )
}

@Composable
internal fun PrivacyPolicySummaryDialog(
    privacyUrl: String,
    onOpenInBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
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
            .padding(horizontal = 24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(shapes.dialog)
                .background(colors.surfaceCard)
                .border(1.dp, colors.borderSubtle, shapes.dialog)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(20.dp)
        ) {
            Text(
                text = "VakEdit Privacy Policy",
                style = typography.dialogTitle,
                color = colors.textPrimary
            )
            Text(
                text = "Local video editing, 3D LUTs, speed curves, and device-side captions run 100% offline. Cloud sync and server Whisper AI transcription are strictly opt-in when you sign in with Google.",
                style = typography.bodyRegular,
                color = colors.textSecondary
            )
            Text(
                text = "You can delete your cloud account and all synced cloud records anytime from App Settings or via $privacyUrl.",
                style = typography.labelRegular,
                color = colors.textSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth()
            ) {
                VakEditPillButton(
                    text = "Close",
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onDismiss
                )
                VakEditPillButton(
                    text = "Open Full Policy",
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Compact,
                    onClick = onOpenInBrowser
                )
            }
        }
    }
}

@Composable
internal fun HelpCenterDialog(
    onOpenOnboarding: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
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
            .padding(horizontal = 24.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(shapes.dialog)
                .background(colors.surfaceCard)
                .border(1.dp, colors.borderSubtle, shapes.dialog)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(20.dp)
        ) {
            Text(
                text = "VakEdit Help Center",
                style = typography.dialogTitle,
                color = colors.textPrimary
            )
            Text(
                text = "• Organize projects in folders using + New Folder or Move to Folder.\n• Deleted drafts stay in Project Trash until permanently deleted.\n• Offline editing works without sign-in; sign in with Google for Cloud Sync.",
                style = typography.bodyRegular,
                color = colors.textSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                VakEditPillButton(
                    text = "Welcome Guide",
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onOpenOnboarding,
                    modifier = Modifier.weight(1f)
                )
                VakEditPillButton(
                    text = "Privacy",
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onOpenPrivacyPolicy,
                    modifier = Modifier.weight(1f)
                )
            }
            VakEditPillButton(
                text = "Close",
                variant = VakEditPillVariant.Primary,
                size = VakEditPillSize.Compact,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

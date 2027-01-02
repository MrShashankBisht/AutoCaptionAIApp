package com.vakedit.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Trash2
import com.vakedit.core.designsystem.adaptive.LocalVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.VakEditWindowSizeClass
import com.vakedit.core.designsystem.component.BlockingLoaderOverlay
import com.vakedit.core.designsystem.component.VakEditAppIcon
import com.vakedit.core.designsystem.component.VakEditConfirmDialog
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.component.vakeditModalBlurBackdrop
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.port.AutoSyncStatus
import org.koin.compose.viewmodel.koinViewModel

/**
 * Main VakEdit Dashboard Hub matching Figma Stages 12 & 13 (`48`–`54`):
 * 4-tab Bottom Navigation (`Home`, `Search`, `Tutorials`, `Profile`), folder-wise project
 * handling, multi-select, template discovery, tutorials, trash, and settings.
 */
@Composable
fun ProjectsDashboardScreen(
    onOpenProject: (String) -> Unit,
    onCreateNewProject: (folderId: String, templateId: String?) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    onOpenPreviewCatalog: (() -> Unit)? = null,
    initialTab: DashboardTab = DashboardTab.HOME,
    initialOpenAccountDialog: Boolean = false,
    viewModel: ProjectsViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography
    val windowSizeClass = LocalVakEditWindowSizeClass.current
    val uriHandler = LocalUriHandler.current

    val baseWebUrl = remember(state.apiBaseUrl) {
        state.apiBaseUrl.trim().trimEnd('/').ifEmpty { "https://vakedit.com" }
    }
    val privacyPolicyUrl = "$baseWebUrl/privacy-policy"

    LaunchedEffect(initialTab) {
        if (initialTab != DashboardTab.HOME) {
            viewModel.selectTab(initialTab)
        }
    }

    LaunchedEffect(initialOpenAccountDialog) {
        if (initialOpenAccountDialog) {
            viewModel.openAccountDialog()
        }
    }

    val hasModalOpen = state.pendingDeleteProject != null ||
        state.pendingRenameProject != null ||
        state.pendingMoveProjectIds != null ||
        state.showNewFolderDialog ||
        state.pendingRenameFolder != null ||
        state.pendingDeleteFolder != null ||
        state.activeTutorial != null ||
        state.showAccountDialog ||
        state.showDeleteAccountConfirm ||
        state.showHelpCenterDialog ||
        state.showPrivacyPolicyDialog ||
        state.updateState.isModalVisible

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.backgroundPrimary)
    ) {
        val mainShell: @Composable ColumnScope.() -> Unit = {
            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                when (state.activeTab) {
                    DashboardTab.HOME -> {
                        HomeProjectsTab(
                            state = state,
                            onOpenProject = onOpenProject,
                            onCreateNewProject = { folderId -> onCreateNewProject(folderId, null) },
                            onAccountClick = viewModel::openAccountDialog,
                            onSyncClick = viewModel::syncNow,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSelectFilter = viewModel::selectHomeFilter,
                            onDismissBanner = viewModel::dismissHomeBanner,
                            onBannerAction = { viewModel.selectTab(DashboardTab.TUTORIALS) },
                            onSelectFolder = viewModel::selectFolder,
                            onOpenNewFolder = viewModel::openNewFolderDialog,
                            onRenameFolder = viewModel::requestRenameFolder,
                            onDeleteFolder = viewModel::requestDeleteFolder,
                            onToggleMultiSelect = viewModel::toggleMultiSelectMode,
                            onToggleProjectSelect = viewModel::toggleProjectSelection,
                            onMoveSelectedToFolder = {
                                viewModel.requestMoveProjectsToFolder(state.selectedProjectIds.toList())
                            },
                            onTrashSelected = viewModel::trashSelectedProjects,
                            onToggleGridMode = viewModel::toggleGridMode,
                            onMoveSingleToFolder = { project ->
                                viewModel.requestMoveProjectsToFolder(listOf(project.id))
                            },
                            onRenameProject = viewModel::requestRename,
                            onDuplicateProject = viewModel::duplicateProject,
                            onDeleteProject = viewModel::requestDelete
                        )

                        // Floating + FAB on Home tab (matches Screenshot 1 & Figma 48)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 20.dp, bottom = 20.dp)
                                .size(56.dp)
                                .shadow(
                                    elevation = 14.dp,
                                    shape = CircleShape,
                                    ambientColor = colors.accentPurple,
                                    spotColor = colors.accentPurple
                                )
                                .clip(CircleShape)
                                .background(colors.accentPurple)
                                .clickable {
                                    onCreateNewProject(
                                        state.selectedFolderId ?: ProjectFolder.DEFAULT_ID,
                                        null
                                    )
                                }
                        ) {
                            Icon(
                                imageVector = Lucide.Plus,
                                contentDescription = "Create New Project",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    DashboardTab.SEARCH -> {
                        SearchDiscoverTab(
                            state = state,
                            onQueryChange = viewModel::updateDiscoverSearchQuery,
                            onSelectCategory = viewModel::selectDiscoverCategory,
                            onUseTemplate = { templateId ->
                                onCreateNewProject(
                                    state.selectedFolderId ?: ProjectFolder.DEFAULT_ID,
                                    templateId
                                )
                            },
                            onCreateBlankProject = {
                                onCreateNewProject(ProjectFolder.IMPORTED_ID, null)
                            },
                            onOpenProject = onOpenProject,
                            onOpenFolder = { folderId ->
                                viewModel.selectFolder(folderId)
                                viewModel.selectTab(DashboardTab.HOME)
                            },
                            onTryWhisperStudio = {
                                val demo = state.projects.firstOrNull()
                                if (demo != null) onOpenProject(demo.id)
                                else onCreateNewProject(ProjectFolder.DEFAULT_ID, "tpl_podcast_hook")
                            }
                        )
                    }

                    DashboardTab.TUTORIALS -> {
                        TutorialsTab(
                            state = state,
                            onSelectCategory = viewModel::selectTutorialCategory,
                            onOpenTutorial = viewModel::openTutorial,
                            onOpenHelpCenter = viewModel::openHelpCenter,
                            onTryInDemoProject = {
                                val demo = state.projects.firstOrNull()
                                if (demo != null) onOpenProject(demo.id)
                                else onCreateNewProject(ProjectFolder.DEFAULT_ID, null)
                            }
                        )
                    }

                    DashboardTab.PROFILE -> {
                        ProfileTab(
                            state = state,
                            onOpenAccountDialog = viewModel::openAccountDialog,
                            onSyncNow = viewModel::syncNow,
                            onOpenTrash = onOpenTrash,
                            onOpenTemplates = { viewModel.selectTab(DashboardTab.SEARCH) },
                            onOpenHelpCenter = viewModel::openHelpCenter,
                            onOpenSettings = onOpenSettings
                        )
                    }
                }
            }
        }

        if (windowSizeClass == VakEditWindowSizeClass.Compact) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .vakeditModalBlurBackdrop(isModalVisible = hasModalOpen)
                    .statusBarsPadding()
            ) {
                mainShell()
                FlexibleUpdateBanner(
                    state = state.updateState,
                    onAction = {
                        if (state.updateState.status is com.vakedit.core.domain.model.AppUpdateStatus.ReadyToInstall) {
                            viewModel.completeAppUpdate()
                        } else {
                            viewModel.openUpdateDialog()
                        }
                    },
                    onDismiss = { viewModel.dismissUpdateDialog(skipThisVersion = false) }
                )
                VakEditBottomNavBar(
                    activeTab = state.activeTab,
                    onSelectTab = viewModel::selectTab
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .vakeditModalBlurBackdrop(isModalVisible = hasModalOpen)
                    .statusBarsPadding()
            ) {
                VakEditNavigationRail(
                    activeTab = state.activeTab,
                    onSelectTab = viewModel::selectTab,
                    onCreateNewProject = {
                        onCreateNewProject(state.selectedFolderId ?: ProjectFolder.DEFAULT_ID, null)
                    }
                )
                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    mainShell()
                    FlexibleUpdateBanner(
                        state = state.updateState,
                        onAction = {
                            if (state.updateState.status is com.vakedit.core.domain.model.AppUpdateStatus.ReadyToInstall) {
                                viewModel.completeAppUpdate()
                            } else {
                                viewModel.openUpdateDialog()
                            }
                        },
                        onDismiss = { viewModel.dismissUpdateDialog(skipThisVersion = false) }
                    )
                }
            }
        }

        if (!state.showAccountDialog) {
            state.syncStatusMessage?.let { message ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 60.dp, start = spacing.lg, end = spacing.lg)
                        .clip(VakEditTheme.shapes.md)
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.accentPurple, VakEditTheme.shapes.md)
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
                        .padding(top = 60.dp, start = spacing.lg, end = spacing.lg)
                        .clip(VakEditTheme.shapes.md)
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
        }

        // Modals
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

        VakEditConfirmDialog(
            visible = state.showDeleteAccountConfirm,
            title = "Delete cloud account?",
            message = "Permanently delete your VakEdit Cloud profile, linked OAuth records, synced projects, saved text styles, and AI transcription jobs? Your local offline drafts remain on this device.",
            confirmLabel = "Delete account",
            cancelLabel = "Cancel",
            onConfirm = viewModel::confirmDeleteAccount,
            onDismiss = viewModel::dismissDeleteAccount
        )

        state.pendingRenameProject?.let { target ->
            RenameProjectDialog(
                initialTitle = target.title,
                onConfirm = viewModel::confirmRename,
                onDismiss = viewModel::dismissRename
            )
        }

        if (state.showNewFolderDialog) {
            FolderNameModal(
                title = "Create New Folder",
                confirmLabel = "Create",
                onConfirm = viewModel::createFolder,
                onDismiss = viewModel::dismissNewFolderDialog
            )
        }

        state.pendingRenameFolder?.let { folder ->
            FolderNameModal(
                title = "Rename Folder",
                confirmLabel = "Save",
                initialValue = folder.name,
                onConfirm = viewModel::confirmRenameFolder,
                onDismiss = viewModel::dismissRenameFolder
            )
        }

        VakEditConfirmDialog(
            visible = state.pendingDeleteFolder != null,
            title = "Delete folder?",
            message = "Delete \"${state.pendingDeleteFolder?.name.orEmpty()}\"? Projects inside will stay safe and move to Default.",
            confirmLabel = "Delete",
            cancelLabel = "Cancel",
            onConfirm = viewModel::confirmDeleteFolder,
            onDismiss = viewModel::dismissDeleteFolder
        )

        state.pendingMoveProjectIds?.let { ids ->
            MoveToFolderModal(
                projectCount = ids.size,
                folders = state.folders,
                onSelectFolder = viewModel::confirmMoveProjectsToFolder,
                onCreateNewFolder = {
                    viewModel.dismissMoveProjectsDialog()
                    viewModel.openNewFolderDialog()
                },
                onDismiss = viewModel::dismissMoveProjectsDialog
            )
        }

        VakEditConfirmDialog(
            visible = state.pendingDeleteProject != null,
            title = "Move to Project Trash?",
            message = "Move \"${state.pendingDeleteProject?.title.orEmpty()}\" to Trash? You can restore it anytime from Profile > Project Trash.",
            confirmLabel = "Move to Trash",
            cancelLabel = "Cancel",
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::dismissDelete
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

        state.activeTutorial?.let { tutorial ->
            TutorialDetailDialog(
                tutorial = tutorial,
                onTryInEditor = {
                    viewModel.dismissTutorial()
                    val demo = state.projects.firstOrNull()
                    if (demo != null) onOpenProject(demo.id)
                    else onCreateNewProject(ProjectFolder.DEFAULT_ID, null)
                },
                onDismiss = viewModel::dismissTutorial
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

        if (state.showPrivacyPolicyDialog) {
            PrivacyPolicySummaryDialog(
                privacyUrl = privacyPolicyUrl,
                onOpenInBrowser = { runCatching { uriHandler.openUri(privacyPolicyUrl) } },
                onDismiss = viewModel::dismissPrivacyPolicyDialog
            )
        }

        BlockingLoaderOverlay(
            visible = state.isLoading,
            message = "Loading projects..."
        )
    }
}

@Composable
private fun RenameProjectDialog(
    initialTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography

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
                VakEditPillButton(
                    text = "Cancel",
                    variant = VakEditPillVariant.Outline,
                    size = VakEditPillSize.Compact,
                    onClick = onDismiss
                )
                VakEditPillButton(
                    text = "Save",
                    variant = VakEditPillVariant.Dark,
                    size = VakEditPillSize.Compact,
                    enabled = draftTitle.isNotBlank(),
                    onClick = { onConfirm(draftTitle) }
                )
            }
        }
    }
}

@Composable
internal fun AccountAndSyncDialog(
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
    onDeleteAccount: () -> Unit,
    onOpenPreviewCatalog: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val shapes = VakEditTheme.shapes
    val typography = VakEditTheme.typography
    val uriHandler = LocalUriHandler.current
    val baseWebUrl = remember(apiBaseUrl) {
        apiBaseUrl.trim().trimEnd('/').ifEmpty { "https://vakedit.com" }
    }
    val privacyPolicyUrl = "$baseWebUrl/privacy-policy"
    val deleteAccountUrl = "$baseWebUrl/delete-account.html"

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VakEditAppIcon(size = 34.dp, cornerRadius = 8.dp)
                Text(
                    text = if (session == null) "VakEdit Cloud Sign In" else "VakEdit Cloud & Profile",
                    style = typography.dialogTitle,
                    color = colors.textOnLight
                )
            }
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
                    autoSyncStatus == AutoSyncStatus.SYNCING -> "Online • Syncing with VakEdit Cloud..."
                    pendingSyncCount > 0 -> "Online • $pendingSyncCount pending change(s) to sync"
                    else -> "Online • Local and cloud data are in sync"
                },
                style = typography.microBadge,
                color = if (isOnline) colors.accentPurple else colors.statusIndicatorAmber
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(shapes.pill)
                    .clickable { runCatching { uriHandler.openUri(privacyPolicyUrl) } }
                    .padding(vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Lucide.Lock,
                    contentDescription = null,
                    tint = colors.accentPurple,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Privacy Policy • $privacyPolicyUrl",
                    style = typography.microBadge.copy(textDecoration = TextDecoration.Underline),
                    color = colors.accentPurple,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(shapes.pill)
                    .clickable { runCatching { uriHandler.openUri(deleteAccountUrl) } }
                    .padding(vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Lucide.Trash2,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Delete Account Info • $deleteAccountUrl",
                    style = typography.microBadge.copy(textDecoration = TextDecoration.Underline),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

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
                VakEditPillButton(
                    text = if (isBusy) "Opening Google..." else "Continue with Google",
                    variant = VakEditPillVariant.Primary,
                    size = VakEditPillSize.Large,
                    enabled = !isBusy,
                    onClick = onGoogleSignIn,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (onOpenPreviewCatalog != null) {
                        VakEditPillButton(
                            text = "Preview Catalog",
                            leadingIcon = Lucide.Layers,
                            variant = VakEditPillVariant.Outline,
                            size = VakEditPillSize.Compact,
                            onClick = {
                                onDismiss()
                                onOpenPreviewCatalog()
                            }
                        )
                    }
                    VakEditPillButton(
                        text = "Close",
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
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
                    VakEditPillButton(
                        text = "Save Profile",
                        variant = VakEditPillVariant.Dark,
                        size = VakEditPillSize.Compact,
                        enabled = !isBusy && editDisplayName.isNotBlank(),
                        onClick = { onUpdateProfile(editDisplayName, editBio) },
                        modifier = Modifier.weight(1f)
                    )
                    VakEditPillButton(
                        text = if (isBusy) "Syncing..." else "Sync Now",
                        leadingIcon = Lucide.RefreshCw,
                        variant = VakEditPillVariant.Primary,
                        size = VakEditPillSize.Compact,
                        enabled = !isBusy,
                        onClick = onSyncNow,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VakEditPillButton(
                        text = "Sign Out",
                        leadingIcon = Lucide.LogOut,
                        variant = VakEditPillVariant.Outline,
                        size = VakEditPillSize.Compact,
                        enabled = !isBusy,
                        onClick = onLogout
                    )
                    VakEditPillButton(
                        text = "Done",
                        variant = VakEditPillVariant.Dark,
                        size = VakEditPillSize.Compact,
                        onClick = onDismiss
                    )
                }
                VakEditPillButton(
                    text = "Delete Account",
                    leadingIcon = Lucide.Trash2,
                    variant = VakEditPillVariant.Destructive,
                    size = VakEditPillSize.Compact,
                    enabled = !isBusy,
                    onClick = onDeleteAccount,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

package com.vakedit.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vakedit.core.designsystem.adaptive.LocalVakEditCommandBus
import com.vakedit.core.designsystem.adaptive.ProvideVakEditWindowSizeClass
import com.vakedit.core.designsystem.adaptive.VakEditCommandBus
import com.vakedit.core.designsystem.adaptive.VakEditMenuCommand
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.port.AppUpdatePort
import com.vakedit.core.mediaengine.player.VideoOverlaySurface
import com.vakedit.core.mediaengine.player.VideoPlayerSurface
import com.vakedit.feature.editor.EditorScreen
import com.vakedit.feature.projects.AppSettingsScreen
import com.vakedit.feature.projects.AppUpdatePromptDialog
import com.vakedit.feature.projects.DashboardTab
import com.vakedit.feature.projects.MediaPickerScreen
import com.vakedit.feature.projects.OnboardingScreen
import com.vakedit.feature.projects.ProjectTrashScreen
import com.vakedit.feature.projects.ProjectsDashboardScreen
import com.vakedit.feature.projects.SplashScreen
import com.vakedit.previewcatalog.PreviewCatalogScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
data object SplashRoute

@Serializable
data class OnboardingRoute(val fromSettings: Boolean = false)

@Serializable
data class ProjectsDashboardRoute(
    val initialTab: String = "HOME",
    val openAccountDialog: Boolean = false
)

@Serializable
data object AppSettingsRoute

@Serializable
data object ProjectTrashRoute

@Serializable
data class MediaPickerRoute(
    val addToProjectId: String? = null,
    val folderId: String = ProjectFolder.DEFAULT_ID,
    val templateId: String? = null
)

@Serializable
data class EditorRoute(val projectId: String)

@Serializable
data object PreviewCatalogRoute

/**
 * Root VakEdit Compose Multiplatform application wiring type-safe navigation across
 * [SplashScreen], first-launch [OnboardingScreen], the 4-tab [ProjectsDashboardScreen],
 * [AppSettingsScreen], [ProjectTrashScreen], [MediaPickerScreen], [EditorScreen], and
 * debug [PreviewCatalogScreen].
 */
@Composable
fun VakEditApp(
    isDebugBuild: Boolean = false,
    commandBus: VakEditCommandBus? = null,
    modifier: Modifier = Modifier
) {
    val appPreferencesPort: AppPreferencesPort = koinInject()
    val appUpdatePort: AppUpdatePort = koinInject()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(appUpdatePort) {
        if (appPreferencesPort.preferences.value.autoCheckUpdates) {
            appUpdatePort.checkForUpdates(manual = false)
        }
    }

    VakEditTheme {
        ProvideVakEditWindowSizeClass {
            CompositionLocalProvider(LocalVakEditCommandBus provides commandBus) {
                val navController = rememberNavController()
                LaunchedEffect(commandBus, navController) {
                    commandBus?.commands?.collect { cmd ->
                        when (cmd) {
                            VakEditMenuCommand.NEW_PROJECT -> navController.navigate(MediaPickerRoute())
                            VakEditMenuCommand.OPEN_PROJECTS -> navController.navigate(ProjectsDashboardRoute()) {
                                popUpTo<ProjectsDashboardRoute> { inclusive = true }
                            }
                            VakEditMenuCommand.OPEN_PREVIEW_CATALOG -> navController.navigate(PreviewCatalogRoute)
                            else -> Unit
                        }
                    }
                }
                NavHost(
                    navController = navController,
                    startDestination = SplashRoute,
                    modifier = modifier
                        .fillMaxSize()
                        .background(VakEditTheme.colors.backgroundPrimary)
                ) {
                    composable<SplashRoute> {
                        SplashScreen(
                            onFinished = {
                                val hasSeenOnboarding = appPreferencesPort.preferences.value.hasSeenOnboarding
                                if (hasSeenOnboarding) {
                                    navController.navigate(ProjectsDashboardRoute()) {
                                        popUpTo<SplashRoute> { inclusive = true }
                                    }
                                } else {
                                    navController.navigate(OnboardingRoute(fromSettings = false)) {
                                        popUpTo<SplashRoute> { inclusive = true }
                                    }
                                }
                            }
                        )
                    }

                    composable<OnboardingRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<OnboardingRoute>()
                        val updateState by appUpdatePort.updateState.collectAsState()
                        OnboardingScreen(
                            fromSettings = route.fromSettings,
                            onClose = if (route.fromSettings) {
                                { navController.popBackStack() }
                            } else null,
                            onStartCreating = {
                                coroutineScope.launch { appPreferencesPort.markOnboardingSeen() }
                                if (route.fromSettings) {
                                    navController.popBackStack()
                                } else {
                                    navController.navigate(ProjectsDashboardRoute()) {
                                        popUpTo<OnboardingRoute> { inclusive = true }
                                    }
                                }
                            },
                            onSignInToCloud = {
                                coroutineScope.launch { appPreferencesPort.markOnboardingSeen() }
                                navController.navigate(
                                    ProjectsDashboardRoute(
                                        initialTab = DashboardTab.PROFILE.routeKey,
                                        openAccountDialog = true
                                    )
                                ) {
                                    popUpTo<OnboardingRoute> { inclusive = true }
                                }
                            }
                        )
                        if (updateState.isMandatoryUpdate) {
                            AppUpdatePromptDialog(
                                state = updateState,
                                onStartUpdate = { coroutineScope.launch { appUpdatePort.startOrContinueUpdate() } },
                                onCompleteUpdate = { coroutineScope.launch { appUpdatePort.completeUpdate() } },
                                onOpenPermissionSettings = {
                                    coroutineScope.launch { appUpdatePort.openUnknownSourcesPermissionSettings() }
                                },
                                onSkipVersion = {},
                                onDismissLater = {}
                            )
                        }
                    }

                    composable<ProjectsDashboardRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<ProjectsDashboardRoute>()
                        ProjectsDashboardScreen(
                            onOpenProject = { projectId ->
                                navController.navigate(EditorRoute(projectId))
                            },
                            onCreateNewProject = { folderId, templateId ->
                                navController.navigate(
                                    MediaPickerRoute(folderId = folderId, templateId = templateId)
                                )
                            },
                            onOpenSettings = {
                                navController.navigate(AppSettingsRoute)
                            },
                            onOpenTrash = {
                                navController.navigate(ProjectTrashRoute)
                            },
                            onOpenOnboarding = {
                                navController.navigate(OnboardingRoute(fromSettings = true))
                            },
                            onOpenPreviewCatalog = if (isDebugBuild) {
                                { navController.navigate(PreviewCatalogRoute) }
                            } else {
                                null
                            },
                            initialTab = DashboardTab.fromKey(route.initialTab),
                            initialOpenAccountDialog = route.openAccountDialog
                        )
                    }

                    composable<AppSettingsRoute> {
                        AppSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenOnboarding = {
                                navController.navigate(OnboardingRoute(fromSettings = true))
                            },
                            onOpenTrash = {
                                navController.navigate(ProjectTrashRoute)
                            },
                            onOpenTutorials = {
                                navController.navigate(
                                    ProjectsDashboardRoute(initialTab = DashboardTab.TUTORIALS.routeKey)
                                ) {
                                    popUpTo<ProjectsDashboardRoute> { inclusive = true }
                                }
                            },
                            onOpenPreviewCatalog = if (isDebugBuild) {
                                { navController.navigate(PreviewCatalogRoute) }
                            } else {
                                null
                            }
                        )
                    }

                    composable<ProjectTrashRoute> {
                        ProjectTrashScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<MediaPickerRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<MediaPickerRoute>()
                        MediaPickerScreen(
                            onBack = { navController.popBackStack() },
                            onProjectCreated = { projectId ->
                                navController.navigate(EditorRoute(projectId)) {
                                    popUpTo<MediaPickerRoute> { inclusive = true }
                                }
                            },
                            addToProjectId = route.addToProjectId,
                            targetFolderId = route.folderId,
                            templateId = route.templateId,
                            onClipsAdded = {
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set("clips_added", true)
                                navController.popBackStack()
                            }
                        )
                    }

                    composable<EditorRoute> { backStackEntry ->
                        val route = backStackEntry.toRoute<EditorRoute>()
                        val clipsAdded by backStackEntry.savedStateHandle
                            .getStateFlow("clips_added", false)
                            .collectAsState()
                        EditorScreen(
                            projectId = route.projectId,
                            onExit = { navController.popBackStack() },
                            playerSurface = { player, surfaceModifier ->
                                VideoPlayerSurface(player = player, modifier = surfaceModifier)
                            },
                            overlaySurface = { player, overlayId, surfaceModifier ->
                                VideoOverlaySurface(player = player, overlayId = overlayId, modifier = surfaceModifier)
                            },
                            onAddClipFromPicker = {
                                navController.navigate(MediaPickerRoute(addToProjectId = route.projectId))
                            },
                            reloadTrigger = clipsAdded,
                            onReloadHandled = {
                                backStackEntry.savedStateHandle["clips_added"] = false
                            }
                        )
                    }

                    composable<PreviewCatalogRoute> {
                        PreviewCatalogScreen()
                    }
                }
            }
        }
    }
}

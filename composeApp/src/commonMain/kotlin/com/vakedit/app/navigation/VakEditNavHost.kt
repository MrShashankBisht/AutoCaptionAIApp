package com.vakedit.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.vakedit.core.mediaengine.player.VideoOverlaySurface
import com.vakedit.core.mediaengine.player.VideoPlayerSurface
import com.vakedit.feature.editor.EditorScreen
import com.vakedit.feature.projects.MediaPickerScreen
import com.vakedit.feature.projects.OnboardingScreen
import com.vakedit.feature.projects.ProjectsDashboardScreen
import com.vakedit.feature.projects.SplashScreen
import com.vakedit.previewcatalog.PreviewCatalogScreen
import kotlinx.serialization.Serializable

@Serializable
data object SplashRoute

@Serializable
data object OnboardingRoute

@Serializable
data class ProjectsDashboardRoute(val openAccountDialog: Boolean = false)

@Serializable
data class MediaPickerRoute(val addToProjectId: String? = null)

@Serializable
data class EditorRoute(val projectId: String)

@Serializable
data object PreviewCatalogRoute

/**
 * Root VakEdit Compose Multiplatform application wiring type-safe navigation across
 * [ProjectsDashboardScreen], [MediaPickerScreen], [EditorScreen], and debug [PreviewCatalogScreen].
 */
@Composable
fun VakEditApp(
    isDebugBuild: Boolean = false,
    commandBus: VakEditCommandBus? = null,
    modifier: Modifier = Modifier
) {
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
                        navController.navigate(OnboardingRoute) {
                            popUpTo<SplashRoute> { inclusive = true }
                        }
                    }
                )
            }

            composable<OnboardingRoute> {
                OnboardingScreen(
                    onStartCreating = {
                        navController.navigate(ProjectsDashboardRoute()) {
                            popUpTo<OnboardingRoute> { inclusive = true }
                        }
                    },
                    onSignInToCloud = {
                        navController.navigate(ProjectsDashboardRoute(openAccountDialog = true)) {
                            popUpTo<OnboardingRoute> { inclusive = true }
                        }
                    }
                )
            }

            composable<ProjectsDashboardRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<ProjectsDashboardRoute>()
                ProjectsDashboardScreen(
                    onOpenProject = { projectId ->
                        navController.navigate(EditorRoute(projectId))
                    },
                    onCreateNewProject = {
                        navController.navigate(MediaPickerRoute())
                    },
                    onOpenPreviewCatalog = if (isDebugBuild) {
                        { navController.navigate(PreviewCatalogRoute) }
                    } else {
                        null
                    },
                    initialOpenAccountDialog = route.openAccountDialog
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

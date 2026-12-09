package com.weshot.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.mediaengine.player.VideoOverlaySurface
import com.weshot.core.mediaengine.player.VideoPlayerSurface
import com.weshot.feature.editor.EditorScreen
import com.weshot.feature.projects.MediaPickerScreen
import com.weshot.feature.projects.ProjectsDashboardScreen
import com.weshot.previewcatalog.PreviewCatalogScreen
import kotlinx.serialization.Serializable

@Serializable
data object ProjectsDashboardRoute

@Serializable
data object MediaPickerRoute

@Serializable
data class EditorRoute(val projectId: String)

@Serializable
data object PreviewCatalogRoute

/**
 * Root WESHOT Compose Multiplatform application wiring type-safe navigation across
 * [ProjectsDashboardScreen], [MediaPickerScreen], [EditorScreen], and debug [PreviewCatalogScreen].
 */
@Composable
fun WeshotApp(
    isDebugBuild: Boolean = false,
    modifier: Modifier = Modifier
) {
    WeshotTheme {
        val navController = rememberNavController()
        NavHost(
            navController = navController,
            startDestination = ProjectsDashboardRoute,
            modifier = modifier
                .fillMaxSize()
                .background(WeshotTheme.colors.backgroundPrimary)
        ) {
            composable<ProjectsDashboardRoute> {
                ProjectsDashboardScreen(
                    onOpenProject = { projectId ->
                        navController.navigate(EditorRoute(projectId))
                    },
                    onCreateNewProject = {
                        navController.navigate(MediaPickerRoute)
                    },
                    onOpenPreviewCatalog = if (isDebugBuild) {
                        { navController.navigate(PreviewCatalogRoute) }
                    } else {
                        null
                    }
                )
            }

            composable<MediaPickerRoute> {
                MediaPickerScreen(
                    onBack = { navController.popBackStack() },
                    onProjectCreated = { projectId ->
                        navController.navigate(EditorRoute(projectId)) {
                            popUpTo(MediaPickerRoute) { inclusive = true }
                        }
                    }
                )
            }

            composable<EditorRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<EditorRoute>()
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
                        navController.navigate(MediaPickerRoute)
                    }
                )
            }

            composable<PreviewCatalogRoute> {
                PreviewCatalogScreen()
            }
        }
    }
}

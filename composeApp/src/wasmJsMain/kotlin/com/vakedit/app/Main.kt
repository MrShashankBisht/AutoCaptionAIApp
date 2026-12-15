package com.vakedit.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeViewport
import com.vakedit.app.web.DownloadQrModal
import com.vakedit.app.web.MobileNavSheet
import com.vakedit.app.web.WebCareersScreen
import com.vakedit.app.web.WebColors
import com.vakedit.app.web.WebFeaturesScreen
import com.vakedit.app.web.WebFeedbackConnectScreen
import com.vakedit.app.web.WebFontsStyleScreen
import com.vakedit.app.web.WebFooter
import com.vakedit.app.web.WebHomeScreen
import com.vakedit.app.web.WebNavbar
import com.vakedit.app.web.WebRoute
import com.vakedit.app.web.WebVisionAboutScreen
import com.vakedit.app.web.rememberWebTypography
import com.vakedit.core.designsystem.theme.VakEditTheme
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.events.Event

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    registerOfflineServiceWorkerJs()
    val rootElement = document.body ?: return

    ComposeViewport(rootElement) {
        VakEditTheme {
            VakEditMarketingWebsite()
        }
    }
}

@Composable
fun VakEditMarketingWebsite() {
    var currentRoute by remember { mutableStateOf(WebRoute.fromHash(window.location.hash)) }
    var showDownloadModal by remember { mutableStateOf(false) }
    var showMobileSheet by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    DisposableEffect(Unit) {
        val listener: (Event) -> Unit = {
            currentRoute = WebRoute.fromHash(window.location.hash)
        }
        window.addEventListener("hashchange", listener)
        onDispose {
            window.removeEventListener("hashchange", listener)
        }
    }

    LaunchedEffect(currentRoute) {
        scrollState.scrollTo(0)
    }

    val navigate: (WebRoute) -> Unit = { route ->
        if (window.location.hash != route.hash) {
            window.location.hash = route.hash
        }
        currentRoute = route
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(WebColors.BgPrimary)
    ) {
        val isMobile = maxWidth < 860.dp
        val typo = rememberWebTypography(isMobile = isMobile)

        Column(modifier = Modifier.fillMaxSize()) {
            WebNavbar(
                currentRoute = currentRoute,
                isMobile = isMobile,
                typo = typo,
                onNavigate = navigate,
                onOpenDownload = { showDownloadModal = true },
                onOpenMobileMenu = { showMobileSheet = true }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
            ) {
                when (currentRoute) {
                    WebRoute.HOME -> WebHomeScreen(
                        isMobile = isMobile,
                        typo = typo,
                        onNavigate = navigate,
                        onOpenDownload = { showDownloadModal = true }
                    )
                    WebRoute.FEATURES -> WebFeaturesScreen(
                        isMobile = isMobile,
                        typo = typo,
                        onOpenDownload = { showDownloadModal = true }
                    )
                    WebRoute.FONTS -> WebFontsStyleScreen(
                        isMobile = isMobile,
                        typo = typo
                    )
                    WebRoute.ABOUT -> WebVisionAboutScreen(
                        isMobile = isMobile,
                        typo = typo
                    )
                    WebRoute.CAREERS -> WebCareersScreen(
                        isMobile = isMobile,
                        typo = typo
                    )
                    WebRoute.FEEDBACK -> WebFeedbackConnectScreen(
                        isMobile = isMobile,
                        typo = typo
                    )
                }

                WebFooter(
                    isMobile = isMobile,
                    typo = typo,
                    onNavigate = navigate,
                    onOpenDownload = { showDownloadModal = true }
                )
            }
        }

        if (showDownloadModal) {
            DownloadQrModal(
                typo = typo,
                onDismiss = { showDownloadModal = false }
            )
        }

        if (showMobileSheet && isMobile) {
            Box(modifier = Modifier.fillMaxSize()) {
                MobileNavSheet(
                    currentRoute = currentRoute,
                    typo = typo,
                    onNavigate = navigate,
                    onDismiss = { showMobileSheet = false }
                )
            }
        }
    }
}

private fun registerOfflineServiceWorkerJs(): Unit = js(
    """
    (() => {
        if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
            window.addEventListener('load', () => {
                navigator.serviceWorker.register('sw.js').catch(() => {});
            });
        }
    })()
    """
)

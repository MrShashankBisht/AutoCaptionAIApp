package com.vakedit.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    var hasSwUpdateReady by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        listenForServiceWorkerUpdateJs {
            hasSwUpdateReady = true
        }
    }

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

        if (hasSwUpdateReady) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(WebColors.SurfaceElevated)
                    .border(1.dp, WebColors.AccentPurple, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "A new VakEdit Web update is ready.",
                    style = typo.bodySmall.copy(color = WebColors.TextPrimary)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(WebColors.AccentPurple)
                        .clickable { applyWebServiceWorkerReloadJs() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Reload",
                        style = typo.bodySmall.copy(color = WebColors.TextPrimary)
                    )
                }
            }
        }
    }
}

private fun registerOfflineServiceWorkerJs(): Unit = js(
    """
    (() => {
        if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
            window.addEventListener('load', () => {
                navigator.serviceWorker.register('sw.js').then((reg) => {
                    reg.update().catch(() => {});
                }).catch(() => {});
            });
        }
    })()
    """
)

private fun listenForServiceWorkerUpdateJs(onReady: () -> Unit): Unit = js(
    """
    (() => {
        if (typeof navigator === 'undefined' || !('serviceWorker' in navigator)) return;
        navigator.serviceWorker.getRegistration().then((reg) => {
            if (!reg) return;
            if (reg.waiting) { onReady(); return; }
            reg.addEventListener('updatefound', () => {
                const nw = reg.installing;
                if (!nw) return;
                nw.addEventListener('statechange', () => {
                    if (nw.state === 'installed' && navigator.serviceWorker.controller) {
                        onReady();
                    }
                });
            });
        }).catch(() => {});
    })()
    """
)

private fun applyWebServiceWorkerReloadJs(): Unit = js(
    """
    (() => {
        if (typeof navigator !== 'undefined' && 'serviceWorker' in navigator) {
            navigator.serviceWorker.getRegistration().then((reg) => {
                if (reg && reg.waiting) {
                    reg.waiting.postMessage({ type: 'SKIP_WAITING' });
                }
            }).finally(() => window.location.reload());
        } else {
            window.location.reload();
        }
    })()
    """
)

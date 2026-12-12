package com.weshot.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.weshot.app.di.initWeshotKoin
import com.weshot.app.navigation.WeshotApp
import com.weshot.core.designsystem.adaptive.WeshotCommandBus
import com.weshot.core.designsystem.adaptive.WeshotMenuCommand
import com.weshot.core.mediaengine.picker.WebMediaRegistry
import kotlinx.browser.document
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlin.js.JsAny
import kotlin.js.JsArray

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initWeshotKoin()
    registerOfflineServiceWorkerJs()

    val rootElement = document.body ?: return
    val commandBus = WeshotCommandBus()

    installBrowserDropListenerJs { files ->
        MainScope().launch {
            val imported = WebMediaRegistry.ingestJsFiles(files)
            if (imported.isNotEmpty()) {
                commandBus.emit(WeshotMenuCommand.NEW_PROJECT)
            }
        }
    }

    ComposeViewport(rootElement) {
        val bus = remember { commandBus }
        LaunchedEffect(Unit) {
            WebMediaRegistry.hydrateFromOpfs()
        }
        WeshotApp(
            isDebugBuild = true,
            commandBus = bus
        )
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

private fun installBrowserDropListenerJs(onFiles: (JsArray<JsAny>) -> Unit): Unit = js(
    """
    (() => {
        window.addEventListener('dragover', (e) => {
            e.preventDefault();
            if (e.dataTransfer) e.dataTransfer.dropEffect = 'copy';
        });
        window.addEventListener('drop', (e) => {
            e.preventDefault();
            const files = e.dataTransfer && e.dataTransfer.files ? Array.from(e.dataTransfer.files) : [];
            if (files.length > 0) onFiles(files);
        });
    })()
    """
)

package com.vakedit.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.vakedit.app.di.initVakEditKoin
import com.vakedit.app.navigation.VakEditApp
import com.vakedit.core.designsystem.adaptive.VakEditCommandBus
import com.vakedit.core.designsystem.adaptive.VakEditMenuCommand
import com.vakedit.core.mediaengine.picker.WebMediaRegistry
import kotlinx.browser.document
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlin.js.JsAny
import kotlin.js.JsArray

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initVakEditKoin()
    registerOfflineServiceWorkerJs()

    val rootElement = document.body ?: return
    val commandBus = VakEditCommandBus()

    installBrowserDropListenerJs { files ->
        MainScope().launch {
            val imported = WebMediaRegistry.ingestJsFiles(files)
            if (imported.isNotEmpty()) {
                commandBus.emit(VakEditMenuCommand.NEW_PROJECT)
            }
        }
    }

    ComposeViewport(rootElement) {
        val bus = remember { commandBus }
        LaunchedEffect(Unit) {
            WebMediaRegistry.hydrateFromOpfs()
        }
        VakEditApp(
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

package com.vakedit.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.vakedit.app.di.initVakEditKoin
import com.vakedit.app.navigation.VakEditApp
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.designsystem.adaptive.VakEditCommandBus
import com.vakedit.core.designsystem.adaptive.VakEditMenuCommand
import com.vakedit.core.mediaengine.picker.DesktopMediaRegistry
import java.awt.FileDialog
import java.awt.Frame
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.dnd.DropTargetListener
import java.io.File
import kotlin.concurrent.thread
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image as SkiaImage

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initVakEditKoin(environmentConfig = resolveDesktopEnvironmentConfig())
    val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
    if (isMac) {
        System.setProperty("apple.awt.application.name", "VakEdit")
        System.setProperty("apple.laf.useScreenMenuBar", "true")
    }

    application {
        val windowState = rememberWindowState(width = 1360.dp, height = 860.dp)
        val commandBus = remember { VakEditCommandBus() }
        val appIcon = remember { loadWindowIcon() }

        Window(
            onCloseRequest = ::exitApplication,
            title = "VakEdit — Offline Video Studio",
            state = windowState,
            icon = appIcon
        ) {
            LaunchedEffect(window) {
                installDesktopFileDropTarget(window) { droppedFiles ->
                    DesktopMediaRegistry.registerFiles(droppedFiles)
                    commandBus.emit(VakEditMenuCommand.NEW_PROJECT)
                }
            }

            MenuBar {
                Menu("File", mnemonic = 'F') {
                    Item(
                        text = "New Project from Media...",
                        shortcut = KeyShortcut(Key.N, meta = isMac, ctrl = !isMac),
                        onClick = { commandBus.emit(VakEditMenuCommand.NEW_PROJECT) }
                    )
                    Item(
                        text = "Import Local Media Files...",
                        shortcut = KeyShortcut(Key.I, meta = isMac, ctrl = !isMac),
                        onClick = {
                            thread(isDaemon = true) {
                                val files = openDesktopMediaImportDialog()
                                if (files.isNotEmpty()) {
                                    DesktopMediaRegistry.registerFiles(files)
                                    commandBus.emit(VakEditMenuCommand.NEW_PROJECT)
                                }
                            }
                        }
                    )
                    Item(
                        text = "Projects Dashboard",
                        onClick = { commandBus.emit(VakEditMenuCommand.OPEN_PROJECTS) }
                    )
                    Separator()
                    Item(
                        text = "Export Video...",
                        shortcut = KeyShortcut(Key.E, meta = isMac, ctrl = !isMac),
                        onClick = { commandBus.emit(VakEditMenuCommand.EXPORT) }
                    )
                    Separator()
                    Item(
                        text = "Quit VakEdit",
                        shortcut = KeyShortcut(Key.Q, meta = isMac, ctrl = !isMac),
                        onClick = ::exitApplication
                    )
                }

                Menu("Edit", mnemonic = 'E') {
                    Item(
                        text = "Undo",
                        shortcut = KeyShortcut(Key.Z, meta = isMac, ctrl = !isMac),
                        onClick = { commandBus.emit(VakEditMenuCommand.UNDO) }
                    )
                    Item(
                        text = "Redo",
                        shortcut = KeyShortcut(Key.Z, meta = isMac, ctrl = !isMac, shift = true),
                        onClick = { commandBus.emit(VakEditMenuCommand.REDO) }
                    )
                    Separator()
                    Item(
                        text = "Play / Pause",
                        onClick = { commandBus.emit(VakEditMenuCommand.TOGGLE_PLAY_PAUSE) }
                    )
                    Item(
                        text = "Split at Playhead",
                        shortcut = KeyShortcut(Key.S),
                        onClick = { commandBus.emit(VakEditMenuCommand.SPLIT_AT_PLAYHEAD) }
                    )
                    Item(
                        text = "Delete Selected",
                        onClick = { commandBus.emit(VakEditMenuCommand.DELETE_SELECTED) }
                    )
                }

                Menu("View", mnemonic = 'V') {
                    Item(
                        text = "Toggle Safe Area Guides",
                        onClick = { commandBus.emit(VakEditMenuCommand.TOGGLE_SAFE_AREA) }
                    )
                    Item(
                        text = "Toggle Fullscreen Preview",
                        onClick = { commandBus.emit(VakEditMenuCommand.TOGGLE_FULLSCREEN) }
                    )
                    Separator()
                    Item(
                        text = "Design System Preview Catalog",
                        onClick = { commandBus.emit(VakEditMenuCommand.OPEN_PREVIEW_CATALOG) }
                    )
                }
            }

            VakEditApp(
                isDebugBuild = true,
                commandBus = commandBus
            )
        }
    }
}

private fun resolveDesktopEnvironmentConfig(): AppEnvironmentConfig {
    val explicitUrl = System.getProperty("vakedit.apiBaseUrl")
        ?: System.getenv("VAKEDIT_API_BASE_URL")
    val rawEnv = (System.getProperty("vakedit.env")
        ?: System.getenv("VAKEDIT_ENV")
        ?: "production").trim().lowercase()
    return when (rawEnv) {
        "dev", "development" -> AppEnvironmentConfig(
            apiBaseUrl = explicitUrl?.takeIf { it.isNotBlank() } ?: "https://dev.vakedit.com",
            envName = "development",
            appVersionName = VakEditBuildVersion.NAME,
            appVersionCode = VakEditBuildVersion.CODE,
            platformTarget = "desktop"
        )
        "staging" -> AppEnvironmentConfig(
            apiBaseUrl = explicitUrl?.takeIf { it.isNotBlank() } ?: "https://staging.vakedit.com",
            envName = "staging",
            appVersionName = VakEditBuildVersion.NAME,
            appVersionCode = VakEditBuildVersion.CODE,
            platformTarget = "desktop"
        )
        else -> AppEnvironmentConfig(
            apiBaseUrl = explicitUrl?.takeIf { it.isNotBlank() } ?: "https://vakedit.com",
            envName = "production",
            appVersionName = VakEditBuildVersion.NAME,
            appVersionCode = VakEditBuildVersion.CODE,
            platformTarget = "desktop"
        )
    }
}

private fun loadWindowIcon(): androidx.compose.ui.graphics.painter.Painter? {
    val stream = Thread.currentThread().contextClassLoader
        ?.getResourceAsStream("icons/vakedit.png") ?: return null
    return runCatching {
        val bytes = stream.use { it.readBytes() }
        val imageBitmap = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
        androidx.compose.ui.graphics.painter.BitmapPainter(imageBitmap)
    }.getOrNull()
}

private fun openDesktopMediaImportDialog(): List<File> {
    val dialog = FileDialog(null as Frame?, "Import Offline Video, Image, or Audio", FileDialog.LOAD).apply {
        isMultipleMode = true
        isVisible = true
    }
    return dialog.files?.filter { it.isFile }.orEmpty()
}

private fun installDesktopFileDropTarget(
    component: java.awt.Component,
    onFilesDropped: (List<File>) -> Unit
) {
    DropTarget(
        component,
        DnDConstants.ACTION_COPY,
        object : DropTargetListener {
            override fun dragEnter(dtde: DropTargetDragEvent) {
                if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                }
            }

            override fun dragOver(dtde: DropTargetDragEvent) {
                if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                }
            }

            override fun dropActionChanged(dtde: DropTargetDragEvent) = Unit
            override fun dragExit(dte: DropTargetEvent) = Unit

            @Suppress("UNCHECKED_CAST")
            override fun drop(dtde: DropTargetDropEvent) {
                if (!dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.rejectDrop()
                    return
                }
                dtde.acceptDrop(DnDConstants.ACTION_COPY)
                val files = runCatching {
                    dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                }.getOrNull().orEmpty()
                if (files.isNotEmpty()) {
                    onFilesDropped(files)
                }
                dtde.dropComplete(true)
            }
        },
        true
    )
}

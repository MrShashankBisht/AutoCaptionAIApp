package com.vakedit.core.mediaengine.picker

import com.vakedit.core.domain.port.LocalMediaImporterPort
import com.vakedit.core.domain.port.LocalMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

class DesktopLocalMediaImporter(
    private val mediaPicker: DesktopMediaPicker
) : LocalMediaImporterPort {
    override suspend fun importLocalMedia(): List<LocalMediaItem> {
        val pickedFiles = withContext(Dispatchers.IO) {
            val dialog = FileDialog(null as Frame?, "Import Offline Video, Image, or Audio", FileDialog.LOAD).apply {
                isMultipleMode = true
                isVisible = true
            }
            dialog.files?.filter { it.isFile }.orEmpty()
        }
        if (pickedFiles.isEmpty()) return emptyList()
        DesktopMediaRegistry.registerFiles(pickedFiles)
        return mediaPicker.observeMedia().first()
    }
}

package com.vakedit.core.mediaengine.picker

import com.vakedit.core.domain.port.LocalMediaImporterPort
import com.vakedit.core.domain.port.LocalMediaItem

class WebLocalMediaImporter : LocalMediaImporterPort {
    override suspend fun importLocalMedia(): List<LocalMediaItem> =
        WebMediaRegistry.pickAndRegisterLocalFiles()
}

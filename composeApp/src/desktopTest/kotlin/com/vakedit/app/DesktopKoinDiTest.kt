package com.vakedit.app

import com.vakedit.app.di.initVakEditKoin
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.port.AppUpdatePort
import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.AutoCaptionPort
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.LocalMediaReaderPort
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.repository.ProjectFolderRepository
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import org.koin.mp.KoinPlatform
import kotlin.test.Test
import kotlin.test.assertNotNull

class DesktopKoinDiTest {

    @Test
    fun koinModules_resolveAllDesktopPortsAndRepository() {
        initVakEditKoin()
        val koin = KoinPlatform.getKoin()
        assertNotNull(koin.get<AppEnvironmentConfig>())
        assertNotNull(koin.get<AppPreferencesPort>())
        assertNotNull(koin.get<AppUpdatePort>())
        assertNotNull(koin.get<ProjectRepository>())
        assertNotNull(koin.get<ProjectFolderRepository>())
        assertNotNull(koin.get<TextStyleRepository>())
        assertNotNull(koin.get<CloudAuthPort>())
        assertNotNull(koin.get<CloudSyncPort>())
        assertNotNull(koin.get<AutoCaptionPort>())
        assertNotNull(koin.get<LocalMediaReaderPort>())
        assertNotNull(koin.get<FrameExtractorPort>())
        assertNotNull(koin.get<MediaPickerPort>())
        assertNotNull(koin.get<AudioExtractorPort>())
        val player = koin.get<VideoPlayerPort>()
        assertNotNull(player)
        player.release()
        assertNotNull(koin.get<VideoExporterPort>())
    }
}

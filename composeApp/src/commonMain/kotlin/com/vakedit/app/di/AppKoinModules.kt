package com.vakedit.app.di

import com.vakedit.core.database.di.databaseModule
import com.vakedit.core.designsystem.resources.VakEditBundledResources
import com.vakedit.core.domain.engine.ApplyEngineTimelineUseCase
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.domain.usecase.ReorderClipsUseCase
import com.vakedit.core.domain.usecase.SplitVideoClipUseCase
import com.vakedit.core.domain.usecase.TrimVideoClipUseCase
import com.vakedit.core.domain.usecase.UpdateTextLayerUseCase
import com.vakedit.core.domain.usecase.UpdateVideoOverlayUseCase
import com.vakedit.core.mediaengine.asset.BundledAssetDelegate
import com.vakedit.core.mediaengine.di.mediaEngineModule
import com.vakedit.core.network.di.networkModule
import com.vakedit.feature.editor.EditorViewModel
import com.vakedit.feature.projects.MediaPickerViewModel
import com.vakedit.feature.projects.ProjectsViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

val domainModule: Module = module {
    single { EvaluateSpeedCurveUseCase() }
    single { SplitVideoClipUseCase(evaluateSpeedCurve = get()) }
    single { TrimVideoClipUseCase(evaluateSpeedCurve = get()) }
    single { UpdateTextLayerUseCase() }
    single { ReorderClipsUseCase(evaluateSpeedCurve = get()) }
    single { EvaluateKeyframesUseCase() }
    single { UpdateVideoOverlayUseCase() }
    single { ApplyEngineTimelineUseCase(evaluateKeyframes = get(), evaluateSpeedCurve = get()) }
}

val bundledAssetsModule: Module = module {
    single<BundledAssetDelegate> {
        object : BundledAssetDelegate {
            override suspend fun readBytes(assetPath: String): ByteArray? =
                runCatching { VakEditBundledResources.readBytes(assetPath) }.getOrNull()

            override suspend fun resolveUri(assetPath: String): String? =
                runCatching { VakEditBundledResources.getUri(assetPath) }.getOrNull()
        }
    }
}

val projectsModule: Module = module {
    viewModel {
        ProjectsViewModel(
            projectRepository = get(),
            frameExtractor = get(),
            evaluateSpeedCurve = get(),
            cloudAuthPort = getOrNull(),
            cloudSyncPort = getOrNull(),
            googleSignInPort = getOrNull(),
            environmentConfig = getOrNull() ?: AppEnvironmentConfig(),
            projectFolderRepository = getOrNull(),
            appPreferencesPort = getOrNull(),
            appUpdatePort = getOrNull(),
            snapshotRepository = getOrNull(),
            textStyleRepository = getOrNull()
        )
    }
    viewModel {
        MediaPickerViewModel(
            mediaPicker = get(),
            frameExtractor = get(),
            projectRepository = get(),
            localMediaImporter = getOrNull(),
            evaluateSpeedCurve = get(),
            cloudSyncPort = getOrNull(),
            appPreferencesPort = getOrNull(),
            snapshotRepository = getOrNull()
        )
    }
}

val editorModule: Module = module {
    viewModel { (projectId: String) ->
        EditorViewModel(
            projectId = projectId,
            projectRepository = get(),
            videoPlayer = get(),
            videoExporter = get(),
            frameExtractor = get(),
            mediaPicker = get(),
            audioExtractor = get(),
            localMediaImporter = getOrNull(),
            splitVideoClip = get(),
            trimVideoClip = get(),
            evaluateSpeedCurve = get(),
            updateTextLayer = get(),
            reorderClips = get(),
            evaluateKeyframes = get(),
            updateVideoOverlay = get(),
            applyEngineTimeline = get(),
            textStyleRepository = getOrNull(),
            autoCaptionPort = getOrNull(),
            localMediaReader = getOrNull(),
            cloudAuthPort = getOrNull(),
            cloudSyncPort = getOrNull(),
            offlineCaptionPort = getOrNull(),
            beatDetectorPort = getOrNull(),
            silenceDetectorPort = getOrNull(),
            voiceoverRecorderPort = getOrNull(),
            textToSpeechPort = getOrNull(),
            proxyGeneratorPort = getOrNull(),
            freezeFramePort = getOrNull(),
            reverseVideoPort = getOrNull(),
            snapshotRepository = getOrNull()
        )
    }
}

val vakeditModules: List<Module> = listOf(
    domainModule,
    bundledAssetsModule,
    databaseModule,
    networkModule,
    mediaEngineModule,
    projectsModule,
    editorModule
)

private var koinInitialized = false

fun initVakEditKoin(
    environmentConfig: AppEnvironmentConfig = AppEnvironmentConfig(),
    appDeclaration: KoinAppDeclaration = {}
) {
    if (koinInitialized) return
    koinInitialized = true
    val envModule = module {
        single { environmentConfig }
    }
    startKoin {
        appDeclaration()
        modules(listOf(envModule) + vakeditModules)
    }
}

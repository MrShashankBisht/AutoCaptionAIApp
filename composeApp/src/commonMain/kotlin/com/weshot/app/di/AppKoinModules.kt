package com.weshot.app.di

import com.weshot.core.database.di.databaseModule
import com.weshot.core.designsystem.resources.WeshotBundledResources
import com.weshot.core.domain.engine.ApplyEngineTimelineUseCase
import com.weshot.core.domain.model.AppEnvironmentConfig
import com.weshot.core.domain.usecase.EvaluateKeyframesUseCase
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.domain.usecase.ReorderClipsUseCase
import com.weshot.core.domain.usecase.SplitVideoClipUseCase
import com.weshot.core.domain.usecase.TrimVideoClipUseCase
import com.weshot.core.domain.usecase.UpdateTextLayerUseCase
import com.weshot.core.domain.usecase.UpdateVideoOverlayUseCase
import com.weshot.core.mediaengine.asset.BundledAssetDelegate
import com.weshot.core.mediaengine.di.mediaEngineModule
import com.weshot.core.network.di.networkModule
import com.weshot.feature.editor.EditorViewModel
import com.weshot.feature.projects.MediaPickerViewModel
import com.weshot.feature.projects.ProjectsViewModel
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
                runCatching { WeshotBundledResources.readBytes(assetPath) }.getOrNull()

            override suspend fun resolveUri(assetPath: String): String? =
                runCatching { WeshotBundledResources.getUri(assetPath) }.getOrNull()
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
            environmentConfig = getOrNull() ?: AppEnvironmentConfig()
        )
    }
    viewModel {
        MediaPickerViewModel(
            mediaPicker = get(),
            frameExtractor = get(),
            projectRepository = get(),
            localMediaImporter = getOrNull(),
            evaluateSpeedCurve = get(),
            cloudSyncPort = getOrNull()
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
            cloudSyncPort = getOrNull()
        )
    }
}

val weshotModules: List<Module> = listOf(
    domainModule,
    bundledAssetsModule,
    databaseModule,
    networkModule,
    mediaEngineModule,
    projectsModule,
    editorModule
)

private var koinInitialized = false

fun initWeshotKoin(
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
        modules(listOf(envModule) + weshotModules)
    }
}

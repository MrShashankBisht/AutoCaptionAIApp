package com.weshot.app.di

import com.weshot.core.database.di.databaseModule
import com.weshot.core.designsystem.resources.WeshotBundledResources
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.domain.usecase.ReorderClipsUseCase
import com.weshot.core.domain.usecase.SplitVideoClipUseCase
import com.weshot.core.domain.usecase.TrimVideoClipUseCase
import com.weshot.core.domain.usecase.UpdateTextLayerUseCase
import com.weshot.core.mediaengine.asset.BundledAssetDelegate
import com.weshot.core.mediaengine.di.mediaEngineModule
import com.weshot.feature.editor.EditorViewModel
import com.weshot.feature.projects.MediaPickerViewModel
import com.weshot.feature.projects.ProjectsViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

val domainModule: Module = module {
    single { EvaluateSpeedCurveUseCase() }
    single { SplitVideoClipUseCase(evaluateSpeedCurve = get()) }
    single { TrimVideoClipUseCase(evaluateSpeedCurve = get()) }
    single { UpdateTextLayerUseCase() }
    single { ReorderClipsUseCase(evaluateSpeedCurve = get()) }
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
    viewModelOf(::ProjectsViewModel)
    viewModelOf(::MediaPickerViewModel)
}

val editorModule: Module = module {
    viewModel { (projectId: String) ->
        EditorViewModel(
            projectId = projectId,
            projectRepository = get(),
            videoPlayer = get(),
            videoExporter = get(),
            frameExtractor = get(),
            splitVideoClip = get(),
            trimVideoClip = get(),
            evaluateSpeedCurve = get(),
            updateTextLayer = get(),
            reorderClips = get()
        )
    }
}

val weshotModules: List<Module> = listOf(
    domainModule,
    bundledAssetsModule,
    databaseModule,
    mediaEngineModule,
    projectsModule,
    editorModule
)

private var koinInitialized = false

fun initWeshotKoin(appDeclaration: KoinAppDeclaration = {}) {
    if (koinInitialized) return
    koinInitialized = true
    startKoin {
        appDeclaration()
        modules(weshotModules)
    }
}

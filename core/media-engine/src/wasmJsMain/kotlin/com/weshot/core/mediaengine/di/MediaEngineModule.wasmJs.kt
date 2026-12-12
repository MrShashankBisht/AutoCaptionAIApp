package com.weshot.core.mediaengine.di

import com.weshot.core.domain.port.AudioExtractorPort
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.LocalMediaImporterPort
import com.weshot.core.domain.port.MediaPickerPort
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.usecase.EvaluateKeyframesUseCase
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.mediaengine.asset.BundledAssetDelegate
import com.weshot.core.mediaengine.asset.OfflineAssetResolver
import com.weshot.core.mediaengine.audio.WebAudioExtractor
import com.weshot.core.mediaengine.export.WebVideoExporter
import com.weshot.core.mediaengine.frame.WebFrameExtractor
import com.weshot.core.mediaengine.lut.WebGl2LutRenderer
import com.weshot.core.mediaengine.picker.WebLocalMediaImporter
import com.weshot.core.mediaengine.picker.WebMediaPicker
import com.weshot.core.mediaengine.player.WebVideoPlayer
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformMediaEngineModule: Module = module {
    single {
        OfflineAssetResolver(
            delegate = getOrNull<BundledAssetDelegate>()
        )
    }
    single {
        WebGl2LutRenderer(
            assetResolver = get(),
            cubeLutParser = get()
        )
    }
    single<FrameExtractorPort> {
        WebFrameExtractor(assetResolver = get())
    }
    single<MediaPickerPort> {
        WebMediaPicker()
    }
    single<LocalMediaImporterPort> {
        WebLocalMediaImporter()
    }
    single<AudioExtractorPort> {
        WebAudioExtractor(assetResolver = get())
    }
    factory<VideoPlayerPort> {
        WebVideoPlayer(
            assetResolver = get(),
            lutRenderer = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
    factory<VideoExporterPort> {
        WebVideoExporter(
            assetResolver = get(),
            lutRenderer = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase(),
            evaluateKeyframes = getOrNull<EvaluateKeyframesUseCase>() ?: EvaluateKeyframesUseCase()
        )
    }
}

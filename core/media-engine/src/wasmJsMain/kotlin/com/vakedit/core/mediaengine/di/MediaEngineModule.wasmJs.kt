package com.vakedit.core.mediaengine.di

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.LocalMediaImporterPort
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.BundledAssetDelegate
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.audio.WebAudioExtractor
import com.vakedit.core.mediaengine.export.WebVideoExporter
import com.vakedit.core.mediaengine.frame.WebFrameExtractor
import com.vakedit.core.mediaengine.lut.WebGl2LutRenderer
import com.vakedit.core.mediaengine.picker.WebLocalMediaImporter
import com.vakedit.core.mediaengine.picker.WebMediaPicker
import com.vakedit.core.mediaengine.player.WebVideoPlayer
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

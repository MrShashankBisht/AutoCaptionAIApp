package com.vakedit.core.mediaengine.di

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.BeatDetectorPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.FreezeFramePort
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.OfflineCaptionPort
import com.vakedit.core.domain.port.ProxyGeneratorPort
import com.vakedit.core.domain.port.ReverseVideoPort
import com.vakedit.core.domain.port.SilenceDetectorPort
import com.vakedit.core.domain.port.TextToSpeechPort
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.port.VoiceoverRecorderPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.BundledAssetDelegate
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.audio.AndroidAudioExtractor
import com.vakedit.core.mediaengine.audio.AndroidBeatAndSilenceDetector
import com.vakedit.core.mediaengine.audio.AndroidOfflineCaptionEngine
import com.vakedit.core.mediaengine.audio.AndroidPcmDecoder
import com.vakedit.core.mediaengine.audio.AndroidVoiceoverAndTtsEngine
import com.vakedit.core.mediaengine.export.AndroidProxyAndClipTools
import com.vakedit.core.mediaengine.export.AndroidVideoExporter
import com.vakedit.core.mediaengine.frame.AndroidFrameExtractor
import com.vakedit.core.mediaengine.lut.AndroidLutEffectFactory
import com.vakedit.core.mediaengine.picker.AndroidMediaPicker
import com.vakedit.core.mediaengine.player.AndroidVideoPlayer
import com.vakedit.core.mediaengine.player.AndroidAdvancedVideoPlayer
import com.vakedit.core.mediaengine.preview.AndroidPreviewEngine
import com.vakedit.core.mediaengine.preview.AndroidPreviewAudioMixer
import com.vakedit.core.mediaengine.preview.PreviewAudioMixer
import com.vakedit.core.mediaengine.preview.AndroidPreviewOutputRegistry
import com.vakedit.core.mediaengine.preview.AndroidPreviewFeatureFlags
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformMediaEngineModule: Module = module {
    single { AndroidPreviewOutputRegistry() }
    single { AndroidPreviewFeatureFlags(useAdvancedPreview = false) }
    factory<PreviewAudioMixer> { AndroidPreviewAudioMixer(pcmDecoder = get()) }
    factory<com.vakedit.core.mediaengine.preview.PreviewEngine> {
        AndroidPreviewEngine(
            context = get(),
            assetResolver = get(),
            outputRegistry = get(),
            audioMixer = get()
        )
    }

    factory<AndroidAdvancedVideoPlayer> {
        AndroidAdvancedVideoPlayer(previewEngine = get())
    }

    single {
        OfflineAssetResolver(
            context = get(),
            delegate = getOrNull<BundledAssetDelegate>()
        )
    }
    single {
        AndroidLutEffectFactory(
            assetResolver = get(),
            cubeLutParser = get()
        )
    }
    single<FrameExtractorPort> {
        AndroidFrameExtractor(
            context = get(),
            assetResolver = get()
        )
    }
    single<MediaPickerPort> {
        AndroidMediaPicker(context = get())
    }
    single<AudioExtractorPort> {
        AndroidAudioExtractor(
            context = get(),
            assetResolver = get()
        )
    }
    single {
        AndroidPcmDecoder(
            context = get(),
            assetResolver = get()
        )
    }
    single<OfflineCaptionPort> {
        AndroidOfflineCaptionEngine(
            context = get(),
            pcmDecoder = get()
        )
    }
    single { AndroidBeatAndSilenceDetector(pcmDecoder = get()) }
    single<BeatDetectorPort> { get<AndroidBeatAndSilenceDetector>() }
    single<SilenceDetectorPort> { get<AndroidBeatAndSilenceDetector>() }
    single { AndroidVoiceoverAndTtsEngine(context = get()) }
    single<VoiceoverRecorderPort> { get<AndroidVoiceoverAndTtsEngine>() }
    single<TextToSpeechPort> { get<AndroidVoiceoverAndTtsEngine>() }
    single { AndroidProxyAndClipTools(context = get(), assetResolver = get()) }
    single<ProxyGeneratorPort> { get<AndroidProxyAndClipTools>() }
    single<FreezeFramePort> { get<AndroidProxyAndClipTools>() }
    single<ReverseVideoPort> { get<AndroidProxyAndClipTools>() }
    factory<VideoPlayerPort> {
        if (get<AndroidPreviewFeatureFlags>().useAdvancedPreview) {
            get<AndroidAdvancedVideoPlayer>()
        } else {
            AndroidVideoPlayer(
                context = get(),
                assetResolver = get(),
                lutEffectFactory = get(),
                evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
            )
        }
    }
    factory<VideoExporterPort> {
        AndroidVideoExporter(
            context = get(),
            assetResolver = get(),
            lutEffectFactory = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
}

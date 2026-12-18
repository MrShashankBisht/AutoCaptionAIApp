package com.vakedit.core.mediaengine.audio

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.ExtractedAudioResult
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.await
import kotlin.js.JsAny
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toDouble
import kotlin.math.roundToLong

/**
 * Offline Web (`wasmJsMain`) audio extractor decoding the audio stream locally via Web Audio API
 * (`AudioContext.decodeAudioData`), encoding a stereo PCM `.wav` Blob, and persisting it into
 * OPFS (`opfs://extracted_<id>.wav`) so the extracted audio survives page reloads.
 */
class WebAudioExtractor(
    private val assetResolver: OfflineAssetResolver
) : AudioExtractorPort {

    override suspend fun extractAudioFromVideo(
        sourceUri: String,
        outputId: String,
        title: String
    ): Result<ExtractedAudioResult> = runCatching {
        val bytes = assetResolver.readAssetBytes(sourceUri)
        val resolvedUrl = assetResolver.resolveLocalFileUri(sourceUri)
            ?: error("Unable to resolve video URI: $sourceUri")
        val safeId = outputId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
        val opfsKey = "extracted_$safeId.wav"

        val result = decodeAndStoreWavJs(resolvedUrl, opfsKey).await<JsAny?>()
            ?: error("This video has no decodable audio track.")

        val durationMs = getExtractedDurationMsJs(result).toDouble().roundToLong().coerceAtLeast(200L)
        val storedUri = getExtractedUriJs(result).toString()

        ExtractedAudioResult(
            audioUri = storedUri,
            durationMs = durationMs,
            title = title
        )
    }
}

private fun decodeAndStoreWavJs(url: String, opfsKey: String): Promise<JsAny?> = js(
    """
    (async () => {
        try {
            const resp = await fetch(url);
            const buf = await resp.arrayBuffer();
            const AudioCtx = window.AudioContext || window.webkitAudioContext;
            if (!AudioCtx) return null;
            const ctx = new AudioCtx();
            const decoded = await ctx.decodeAudioData(buf);
            await ctx.close();

            const numChannels = Math.min(2, decoded.numberOfChannels || 1);
            const sampleRate = decoded.sampleRate || 44100;
            const length = decoded.length;
            const wavBuffer = new ArrayBuffer(44 + length * numChannels * 2);
            const view = new DataView(wavBuffer);
            const writeStr = (offset, str) => {
                for (let i = 0; i < str.length; i++) view.setUint8(offset + i, str.charCodeAt(i));
            };
            writeStr(0, 'RIFF');
            view.setUint32(4, 36 + length * numChannels * 2, true);
            writeStr(8, 'WAVE');
            writeStr(12, 'fmt ');
            view.setUint32(16, 16, true);
            view.setUint16(20, 1, true);
            view.setUint16(22, numChannels, true);
            view.setUint32(24, sampleRate, true);
            view.setUint32(28, sampleRate * numChannels * 2, true);
            view.setUint16(32, numChannels * 2, true);
            view.setUint16(34, 16, true);
            writeStr(36, 'data');
            view.setUint32(40, length * numChannels * 2, true);

            const channels = [];
            for (let c = 0; c < numChannels; c++) channels.push(decoded.getChannelData(c));
            let offset = 44;
            for (let i = 0; i < length; i++) {
                for (let c = 0; c < numChannels; c++) {
                    const s = Math.max(-1, Math.min(1, channels[c][i]));
                    view.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7FFF, true);
                    offset += 2;
                }
            }
            const wavBlob = new Blob([wavBuffer], { type: 'audio/wav' });
            let uri = URL.createObjectURL(wavBlob);
            try {
                if (navigator && navigator.storage && navigator.storage.getDirectory) {
                    const root = await navigator.storage.getDirectory();
                    const dir = await root.getDirectoryHandle('vakedit_media', { create: true });
                    const fh = await dir.getFileHandle(opfsKey, { create: true });
                    const w = await fh.createWritable();
                    await w.write(wavBlob);
                    await w.close();
                    uri = 'opfs://' + opfsKey;
                }
            } catch (_e) {}
            return { uri, durationMs: Math.round(decoded.duration * 1000) };
        } catch (_e) {
            return null;
        }
    })()
    """
)

private fun getExtractedDurationMsJs(obj: JsAny): JsNumber = js("obj.durationMs || 1000")
private fun getExtractedUriJs(obj: JsAny): JsString = js("obj.uri")

package com.vakedit.core.mediaengine.preview

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.Executors

/** Creates MediaCodec decoder sessions that render into EGL-owned external texture targets. */
class AndroidMediaCodecVideoDecoderFactory(
    private val context: Context,
    private val assetResolver: OfflineAssetResolver,
    private val renderer: AndroidEglPreviewRenderer
) : VideoDecoderFactory {

    override suspend fun create(
        configuration: VideoDecoderConfiguration
    ): VideoDecoderSession {
        require(configuration.sourceUri.isNotBlank()) { "Video source URI must not be blank" }
        require(configuration.trimStartUs >= 0L) { "Trim start must not be negative" }
        require(configuration.trimEndUs > configuration.trimStartUs) {
            "Trim end must be greater than trim start"
        }

        val extractor = withContext(Dispatchers.IO) {
            MediaExtractor().also { mediaExtractor ->
                try {
                    val resolved = assetResolver.resolveLocalFileUri(configuration.sourceUri)
                        ?: configuration.sourceUri
                    setDataSource(mediaExtractor, resolved)
                } catch (error: Throwable) {
                    mediaExtractor.release()
                    throw error
                }
            }
        }

        try {
            val selected = withContext(Dispatchers.IO) {
                var selectedTrack = -1
                var selectedFormat: MediaFormat? = null
                for (index in 0 until extractor.trackCount) {
                    val candidate = extractor.getTrackFormat(index)
                    if (candidate.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                        selectedTrack = index
                        selectedFormat = candidate
                        break
                    }
                }
                check(selectedTrack >= 0 && selectedFormat != null) {
                    "No video track found in '${configuration.sourceUri}'"
                }
                extractor.selectTrack(selectedTrack)
                selectedTrack to checkNotNull(selectedFormat)
            }
            val format = selected.second
            val width = format.getInteger(MediaFormat.KEY_WIDTH).coerceAtLeast(1)
            val height = format.getInteger(MediaFormat.KEY_HEIGHT).coerceAtLeast(1)
            val target = renderer.createDecoderTarget(width, height)
            return AndroidMediaCodecVideoDecoderSession(
                extractor = extractor,
                format = format,
                target = target,
                trimStartUs = configuration.trimStartUs,
                trimEndUs = configuration.trimEndUs,
                width = width,
                height = height,
                renderer = renderer
            )
        } catch (error: Throwable) {
            extractor.release()
            throw error
        }
    }

    private fun setDataSource(extractor: MediaExtractor, uriString: String) {
        when {
            uriString.startsWith("file://") -> {
                val path = Uri.parse(uriString).path.orEmpty()
                if (File(path).isFile) {
                    extractor.setDataSource(path)
                } else {
                    extractor.setDataSource(context, Uri.parse(uriString), null)
                }
            }
            uriString.startsWith("/") -> extractor.setDataSource(uriString)
            else -> extractor.setDataSource(context, Uri.parse(uriString), null)
        }
    }
}

private class AndroidMediaCodecVideoDecoderSession(
    private val extractor: MediaExtractor,
    private val format: MediaFormat,
    private val target: AndroidDecodedFrameTarget,
    private val trimStartUs: Long,
    private val trimEndUs: Long,
    private val width: Int,
    private val height: Int,
    private val renderer: AndroidEglPreviewRenderer
) : VideoDecoderSession {

    private val codecDispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "VakEdit-Video-Decoder").apply { isDaemon = true }
        }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + codecDispatcher)
    private val _latestFrame = MutableStateFlow<DecodedVideoFrame?>(null)
    override val latestFrame: StateFlow<DecodedVideoFrame?> = _latestFrame.asStateFlow()

    private var codec: MediaCodec? = null
    private var decodeJob: Job? = null
    @Volatile
    private var prepared = false
    @Volatile
    private var released = false
    private var generation = 0L
    private val speedLock = Any()
    private var playbackSpeed = 1f
    private var speedAnchorPresentationTimeUs: Long? = null
    private var speedAnchorTimeNs = 0L
    private var lastScheduledPresentationTimeUs: Long? = null
    private var lastScheduledTimeNs = 0L

    override suspend fun prepare() = withContext(codecDispatcher) {
        check(!released) { "Decoder session has been released" }
        if (prepared) return@withContext

        val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME)) {
            "Video track is missing its MIME type"
        }
        val decoder = MediaCodec.createDecoderByType(mime)
        try {
            decoder.configure(format, target.surface, null, 0)
            decoder.start()
            codec = decoder
            extractor.seekTo(trimStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            prepared = true
        } catch (error: Throwable) {
            runCatching { decoder.stop() }
            decoder.release()
            throw error
        }
    }

    override suspend fun seekTo(positionUs: Long) {
        check(!released) { "Decoder session has been released" }
        decodeJob?.cancelAndJoin()
        decodeJob = null
        withContext(codecDispatcher) {
            check(prepared) { "Prepare the decoder before seeking" }
            val targetPositionUs = (trimStartUs + positionUs)
                .coerceIn(trimStartUs, trimEndUs)
            checkNotNull(codec).flush()
            extractor.seekTo(targetPositionUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            synchronized(speedLock) {
                speedAnchorPresentationTimeUs = null
                speedAnchorTimeNs = 0L
                lastScheduledPresentationTimeUs = null
                lastScheduledTimeNs = 0L
            }
            generation += 1L
            _latestFrame.value = null
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        require(speed > 0f && speed.isFinite()) { "Playback speed must be a positive finite value" }
        val nextSpeed = speed.coerceIn(0.125f, 8f)
        synchronized(speedLock) {
            if (kotlin.math.abs(playbackSpeed - nextSpeed) < 0.001f) return
            val lastPts = lastScheduledPresentationTimeUs
            if (lastPts != null) {
                speedAnchorPresentationTimeUs = lastPts
                speedAnchorTimeNs = maxOf(lastScheduledTimeNs, System.nanoTime())
            } else {
                speedAnchorPresentationTimeUs = null
                speedAnchorTimeNs = 0L
            }
            playbackSpeed = nextSpeed
        }
    }

    override fun start() {
        if (released || !prepared || decodeJob?.isActive == true) return
        synchronized(speedLock) {
            speedAnchorPresentationTimeUs = null
            speedAnchorTimeNs = 0L
            lastScheduledPresentationTimeUs = null
            lastScheduledTimeNs = 0L
        }
        decodeJob = scope.launch { decodeLoop() }
    }

    override fun stop() {
        decodeJob?.cancel()
        decodeJob = null
    }

    private suspend fun decodeLoop() {
        val decoder = codec ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var inputEnded = false
        var outputEnded = false

        while (currentCoroutineContext().isActive && !outputEnded) {
            if (!inputEnded) {
                val inputIndex = decoder.dequeueInputBuffer(INPUT_TIMEOUT_US)
                if (inputIndex >= 0) {
                    val inputBuffer = decoder.getInputBuffer(inputIndex)
                        ?: error("Decoder returned an empty input buffer")
                    inputBuffer.clear()
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleSize < 0 || sampleTimeUs < 0L || sampleTimeUs >= trimEndUs) {
                        decoder.queueInputBuffer(
                            inputIndex,
                            0,
                            0,
                            trimEndUs,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                        inputEnded = true
                    } else {
                        decoder.queueInputBuffer(
                            inputIndex,
                            0,
                            sampleSize,
                            sampleTimeUs,
                            extractor.sampleFlags
                        )
                        extractor.advance()
                    }
                }
            }

            val outputIndex = decoder.dequeueOutputBuffer(bufferInfo, INPUT_TIMEOUT_US)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                outputIndex >= 0 -> {
                    val isEndOfStream =
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val shouldRender = bufferInfo.size > 0 &&
                        bufferInfo.presentationTimeUs >= trimStartUs &&
                        bufferInfo.presentationTimeUs < trimEndUs

                    if (shouldRender) {
                        val presentationTimeNs = synchronized(speedLock) {
                            if (speedAnchorPresentationTimeUs == null) {
                                speedAnchorPresentationTimeUs = bufferInfo.presentationTimeUs
                                speedAnchorTimeNs = System.nanoTime()
                            }
                            val anchorPts = checkNotNull(speedAnchorPresentationTimeUs)
                            val relativeUs =
                                (bufferInfo.presentationTimeUs - anchorPts).coerceAtLeast(0L)
                            val scheduledNs = speedAnchorTimeNs +
                                (relativeUs * 1_000.0 / playbackSpeed).toLong()
                            lastScheduledPresentationTimeUs = bufferInfo.presentationTimeUs
                            lastScheduledTimeNs = scheduledNs
                            scheduledNs
                        }
                        decoder.releaseOutputBuffer(outputIndex, presentationTimeNs)
                        _latestFrame.value = DecodedVideoFrame(
                            token = target.token,
                            presentationTimeUs = bufferInfo.presentationTimeUs,
                            width = width,
                            height = height,
                            generation = generation
                        )
                    } else {
                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                    outputEnded = isEndOfStream
                }
            }
        }
    }

    override suspend fun release() {
        if (released) return
        decodeJob?.cancelAndJoin()
        decodeJob = null
        withContext(codecDispatcher) {
            if (released) return@withContext
            codec?.let { decoder ->
                runCatching { decoder.stop() }
                decoder.release()
            }
            codec = null
            extractor.release()
            prepared = false
            released = true
        }
        renderer.destroyDecoderTarget(target.token)
        scope.cancel()
        codecDispatcher.close()
    }

    private companion object {
        const val INPUT_TIMEOUT_US = 10_000L
    }
}

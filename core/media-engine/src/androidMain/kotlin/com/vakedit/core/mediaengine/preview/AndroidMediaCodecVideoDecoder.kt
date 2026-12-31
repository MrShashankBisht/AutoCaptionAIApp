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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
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
        if (configuration.isStillImage) {
            return AndroidStillImagePreviewDecoderSession.create(
                context = context,
                sourceUri = configuration.sourceUri,
                renderer = renderer
            )
        }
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
            val rawWidth = format.getInteger(MediaFormat.KEY_WIDTH).coerceAtLeast(1)
            val rawHeight = format.getInteger(MediaFormat.KEY_HEIGHT).coerceAtLeast(1)
            val rotationDeg = if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                format.getInteger(MediaFormat.KEY_ROTATION)
            } else {
                0
            }
            val (width, height) = if (rotationDeg % 180 != 0) {
                rawHeight to rawWidth
            } else {
                rawWidth to rawHeight
            }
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
    private var targetSeekPositionUs = trimStartUs
    private var lastDecodedPtsUs = Long.MIN_VALUE
    private var lastRenderedWallNs = 0L
    @Volatile
    private var pauseAfterFirstFrame = false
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
            val isSmallForwardSeek = lastDecodedPtsUs != Long.MIN_VALUE &&
                targetPositionUs >= lastDecodedPtsUs &&
                (targetPositionUs - lastDecodedPtsUs) <= SMALL_FORWARD_SEEK_THRESHOLD_US
            if (!isSmallForwardSeek) {
                checkNotNull(codec).flush()
                extractor.seekTo(targetPositionUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                lastDecodedPtsUs = Long.MIN_VALUE
            }
            targetSeekPositionUs = targetPositionUs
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

    override suspend fun primeFrame(timeoutMs: Long) {
        if (released || !prepared) return
        pauseAfterFirstFrame = true
        try {
            start()
            withTimeoutOrNull(timeoutMs) {
                latestFrame.filterNotNull().first()
            }
            stop()
        } finally {
            pauseAfterFirstFrame = false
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
                    val pts = bufferInfo.presentationTimeUs
                    val isWithinClip = bufferInfo.size > 0 &&
                        pts >= trimStartUs &&
                        pts < trimEndUs
                    val reachedTarget = pts >= targetSeekPositionUs ||
                        (isEndOfStream && _latestFrame.value == null)

                    if (isWithinClip && reachedTarget) {
                        lastDecodedPtsUs = pts
                        if (pauseAfterFirstFrame) {
                            val seqBefore = target.frameSequence.value
                            decoder.releaseOutputBuffer(outputIndex, true)
                            withTimeoutOrNull(SURFACE_FRAME_TIMEOUT_MS) {
                                target.frameSequence.first { it > seqBefore }
                            }
                            _latestFrame.value = DecodedVideoFrame(
                                token = target.token,
                                presentationTimeUs = pts,
                                width = width,
                                height = height,
                                generation = generation
                            )
                            outputEnded = true
                        } else {
                            synchronized(speedLock) {
                                if (speedAnchorPresentationTimeUs == null) {
                                    speedAnchorPresentationTimeUs = pts
                                    speedAnchorTimeNs = System.nanoTime()
                                }
                            }
                            var shouldRenderFrame = true
                            while (currentCoroutineContext().isActive) {
                                val scheduledNs = synchronized(speedLock) {
                                    val anchorPts = checkNotNull(speedAnchorPresentationTimeUs)
                                    val relativeUs = (pts - anchorPts).coerceAtLeast(0L)
                                    val computedNs = speedAnchorTimeNs +
                                        (relativeUs * 1_000.0 / playbackSpeed).toLong()
                                    lastScheduledPresentationTimeUs = pts
                                    lastScheduledTimeNs = computedNs
                                    computedNs
                                }
                                val remainingNs = scheduledNs - System.nanoTime()
                                if (remainingNs <= FRAME_PACING_TOLERANCE_NS) {
                                    if (remainingNs < -MAX_FRAME_LAG_NS &&
                                        !isEndOfStream &&
                                        (System.nanoTime() - lastRenderedWallNs) < MAX_DROP_INTERVAL_NS
                                    ) {
                                        shouldRenderFrame = false
                                    }
                                    break
                                }
                                val sleepMs = (remainingNs / 1_000_000L).coerceIn(1L, MAX_PACING_SLEEP_MS)
                                delay(sleepMs)
                            }
                            if (!currentCoroutineContext().isActive) {
                                decoder.releaseOutputBuffer(outputIndex, false)
                                break
                            }
                            if (shouldRenderFrame) {
                                lastRenderedWallNs = System.nanoTime()
                                // SurfaceTexture does not block on releaseOutputBuffer timestamps,
                                // so decodeLoop paces frame release against the wall clock above.
                                decoder.releaseOutputBuffer(outputIndex, true)
                                _latestFrame.value = DecodedVideoFrame(
                                    token = target.token,
                                    presentationTimeUs = pts,
                                    width = width,
                                    height = height,
                                    generation = generation
                                )
                            } else {
                                decoder.releaseOutputBuffer(outputIndex, false)
                            }
                        }
                    } else {
                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                    if (!outputEnded) {
                        outputEnded = isEndOfStream
                    }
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
        const val SMALL_FORWARD_SEEK_THRESHOLD_US = 400_000L
        const val SURFACE_FRAME_TIMEOUT_MS = 200L
        const val FRAME_PACING_TOLERANCE_NS = 2_000_000L
        const val MAX_FRAME_LAG_NS = 100_000_000L
        const val MAX_DROP_INTERVAL_NS = 40_000_000L
        const val MAX_PACING_SLEEP_MS = 16L
    }
}


/**
 * Presents a still image through the same EGL external-texture path used by video decoders.
 * A freeze-frame remains a timed timeline clip, but it does not allocate a MediaCodec instance.
 */
private class AndroidStillImagePreviewDecoderSession private constructor(
    private val target: AndroidDecodedFrameTarget,
    private val bitmap: android.graphics.Bitmap,
    private val renderer: AndroidEglPreviewRenderer
) : VideoDecoderSession {

    private val _latestFrame = MutableStateFlow<DecodedVideoFrame?>(null)
    override val latestFrame: StateFlow<DecodedVideoFrame?> = _latestFrame.asStateFlow()
    private var released = false
    private var prepared = false

    override suspend fun prepare() {
        check(!released) { "Still-image decoder session has been released" }
        if (prepared) return
        val canvas = target.surface.lockCanvas(null)
        try {
            canvas.drawColor(android.graphics.Color.BLACK)
            val destination = android.graphics.Rect(0, 0, target.widthPx, target.heightPx)
            canvas.drawBitmap(bitmap, null, destination, android.graphics.Paint(
                android.graphics.Paint.FILTER_BITMAP_FLAG
            ))
        } finally {
            target.surface.unlockCanvasAndPost(canvas)
        }
        prepared = true
        _latestFrame.value = DecodedVideoFrame(
            token = target.token,
            presentationTimeUs = 0L,
            width = target.widthPx,
            height = target.heightPx,
            generation = 0L
        )
    }

    override suspend fun seekTo(positionUs: Long) {
        check(!released) { "Still-image decoder session has been released" }
        check(prepared) { "Prepare the still-image decoder before seeking" }
        // A still image has one visual frame for the full timeline duration.
    }

    override fun setPlaybackSpeed(speed: Float) {
        require(speed > 0f && speed.isFinite()) { "Playback speed must be a positive finite value" }
    }

    override fun start() = Unit

    override fun stop() = Unit

    override suspend fun release() {
        if (released) return
        released = true
        _latestFrame.value = null
        if (!bitmap.isRecycled) bitmap.recycle()
        renderer.destroyDecoderTarget(target.token)
    }

    companion object {
        suspend fun create(
            context: Context,
            sourceUri: String,
            renderer: AndroidEglPreviewRenderer
        ): AndroidStillImagePreviewDecoderSession {
            val bitmap = withContext(Dispatchers.IO) {
                decodeStillImage(context, sourceUri)
            }
            try {
                val target = renderer.createDecoderTarget(bitmap.width, bitmap.height)
                return AndroidStillImagePreviewDecoderSession(target, bitmap, renderer)
            } catch (error: Throwable) {
                bitmap.recycle()
                throw error
            }
        }

        private fun decodeStillImage(context: Context, sourceUri: String): android.graphics.Bitmap {
            val parsed = Uri.parse(sourceUri)
            val localPath = when {
                sourceUri.startsWith("file://") -> parsed.path
                sourceUri.startsWith("/") -> sourceUri
                else -> null
            }
            val options = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            if (localPath != null) {
                android.graphics.BitmapFactory.decodeFile(localPath, options)
            } else {
                context.contentResolver.openInputStream(parsed).use { stream ->
                    requireNotNull(stream) { "Unable to open freeze-frame image '$sourceUri'" }
                    android.graphics.BitmapFactory.decodeStream(stream, null, options)
                }
            }
            require(options.outWidth > 0 && options.outHeight > 0) {
                "Freeze-frame source is not a supported image: '$sourceUri'"
            }
            var sampleSize = 1
            while (
                options.outWidth / sampleSize > MAX_IMAGE_DIMENSION ||
                options.outHeight / sampleSize > MAX_IMAGE_DIMENSION
            ) {
                sampleSize *= 2
            }
            val decodeOptions = android.graphics.BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            }
            val decoded = if (localPath != null) {
                android.graphics.BitmapFactory.decodeFile(localPath, decodeOptions)
            } else {
                context.contentResolver.openInputStream(parsed).use { stream ->
                    requireNotNull(stream) { "Unable to reopen freeze-frame image '$sourceUri'" }
                    android.graphics.BitmapFactory.decodeStream(stream, null, decodeOptions)
                }
            }
            return requireNotNull(decoded) { "Unable to decode freeze-frame image '$sourceUri'" }
        }

        private const val MAX_IMAGE_DIMENSION = 4096
    }
}

package com.vakedit.core.mediaengine.preview

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES11Ext
import android.graphics.SurfaceTexture
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.vakedit.core.domain.model.ProColorGrade
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.BlendMode
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.VideoEffectInstance
import com.vakedit.core.domain.model.VideoEffectType
import com.vakedit.core.domain.model.ChromaKeyConfig
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import com.vakedit.core.mediaengine.export.AndroidTextOverlayRenderer
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.AndroidMaskGlsl
import com.vakedit.core.mediaengine.lut.AndroidTransitionGlsl
import com.vakedit.core.mediaengine.lut.CubeLutData
import com.vakedit.core.mediaengine.lut.CubeLutParser
import com.vakedit.core.mediaengine.timeline.ActiveVideoClip
import com.vakedit.core.mediaengine.timeline.TimelineFramePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Registry that connects a platform-neutral output id to its Android Surface.
 * The UI owns the Surface lifecycle; the EGL renderer only borrows it.
 */
class AndroidPreviewOutputRegistry {
    private val surfaces = ConcurrentHashMap<String, Surface>()

    fun register(outputId: String, surface: Surface) {
        require(outputId.isNotBlank()) { "Output id must not be blank" }
        require(surface.isValid) { "Cannot register an invalid output Surface" }
        surfaces[outputId] = surface
    }

    fun unregister(outputId: String) {
        surfaces.remove(outputId)
    }

    internal fun find(outputId: String): Surface? = surfaces[outputId]
}

/**
 * First Android EGL renderer milestone.
 *
 * This class owns EGL display/context/window-surface resources on one dedicated thread.
 * It currently presents a stable clear frame; decoded texture composition is a later milestone.
 */
class AndroidEglPreviewRenderer(
    private val outputRegistry: AndroidPreviewOutputRegistry,
    private val context: Context? = null,
    private val assetResolver: OfflineAssetResolver? = null,
    private val cubeLutParser: CubeLutParser = CubeLutParser()
) : GpuPreviewRenderer {

    private val glDispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "VakEdit-Preview-GL").apply { isDaemon = true }
        }.asCoroutineDispatcher()
    private val frameCallbackThread = HandlerThread("VakEdit-SurfaceTexture-Callback").apply { start() }
    private val frameCallbackHandler = Handler(frameCallbackThread.looper)

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private val windowSurfaces = mutableMapOf<String, EGLSurface>()
    private val outputSizes = mutableMapOf<String, Pair<Int, Int>>()
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private val decoderTargets = mutableMapOf<Long, AndroidDecodedFrameTarget>()
    private val nextDecoderToken = AtomicLong(1L)
    private var textureProgram = 0
    private var textProgram = 0
    private var transitionProgram = 0
    private var transitionFboA = 0
    private var transitionTexA = 0
    private var transitionFboB = 0
    private var transitionTexB = 0
    private var transitionFboWidth = 0
    private var transitionFboHeight = 0
    private val textOverlayRenderer = context?.let { AndroidTextOverlayRenderer(it) }
    private val evaluateKeyframes = EvaluateKeyframesUseCase()
    private val evaluateMaskUseCase = EvaluateMaskUseCase()
    private val overlayBitmaps = mutableMapOf<BitmapOverlayKey, Bitmap>()
    private val overlayTextures = mutableMapOf<BitmapOverlayKey, BitmapTexture>()
    private val parsedLuts = mutableMapOf<LutFilter, CubeLutData>()
    private val uploadedLuts = mutableMapOf<LutFilter, LutTexture>()
    private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(16 * Float.SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(floatArrayOf(
                -1f, -1f, 0f, 0f,
                 1f, -1f, 1f, 0f,
                -1f,  1f, 0f, 1f,
                 1f,  1f, 1f, 1f
            ))
            position(0)
        }
    private val textVertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(16 * Float.SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private var initialized = false
    @Volatile
    private var released = false

    override suspend fun initialize() = withContext(glDispatcher) {
        check(!released) { "Renderer has already been released" }
        if (initialized) return@withContext

        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) {
            "Unable to get the default EGL display: ${eglError()}"
        }

        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) {
            "Unable to initialize EGL: ${eglError()}"
        }

        val configs = arrayOfNulls<EGLConfig>(1)
        val configCount = IntArray(1)
        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        check(
            EGL14.eglChooseConfig(
                display, attributes, 0, configs, 0, configs.size, configCount, 0
            ) && configCount[0] > 0
        ) { "No compatible EGL window configuration found: ${eglError()}" }
        config = checkNotNull(configs[0]) { "EGL returned an empty configuration" }

        eglContext = EGL14.eglCreateContext(
            display,
            config,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0
        )
        check(eglContext != EGL14.EGL_NO_CONTEXT) {
            "Unable to create an OpenGL ES context: ${eglError()}"
        }
        pbufferSurface = EGL14.eglCreatePbufferSurface(
            display,
            checkNotNull(config),
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
            0
        )
        check(pbufferSurface != EGL14.EGL_NO_SURFACE) {
            "Unable to create EGL pbuffer surface: ${eglError()}"
        }
        makeCurrent(pbufferSurface)
        textureProgram = createExternalTextureProgram()
        textProgram = createTextTextureProgram()
        transitionProgram = createTransitionCompositeProgram()
        initialized = true
    }

    /**
     * Creates a decoder-facing SurfaceTexture backed by an external OES texture.
     * The returned Surface can be passed to MediaCodec.configure().
     */
    suspend fun createDecoderTarget(
        widthPx: Int,
        heightPx: Int
    ): AndroidDecodedFrameTarget = withContext(glDispatcher) {
        ensureInitialized()
        require(widthPx > 0 && heightPx > 0) { "Decoder dimensions must be positive" }
        makeCurrent(pbufferSurface)

        val textureIds = IntArray(1)
        GLES20.glGenTextures(1, textureIds, 0)
        val textureId = textureIds[0]
        check(textureId != 0) { "Unable to allocate an external OES texture" }
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE
        )

        val surfaceTexture = SurfaceTexture(textureId).apply {
            setDefaultBufferSize(widthPx, heightPx)
        }
        val target = AndroidDecodedFrameTarget(
            token = nextDecoderToken.getAndIncrement(),
            widthPx = widthPx,
            heightPx = heightPx,
            textureId = textureId,
            surfaceTexture = surfaceTexture
        )
        surfaceTexture.setOnFrameAvailableListener(
            { target.markFrameAvailable() },
            frameCallbackHandler
        )
        decoderTargets[target.token] = target
        target
    }

    suspend fun destroyDecoderTarget(token: Long) {
        if (released) return
        withContext(glDispatcher) {
        val target = decoderTargets.remove(token) ?: return@withContext
        makeCurrent(pbufferSurface)
        GLES20.glDeleteTextures(1, intArrayOf(target.textureId), 0)
        target.release()
        }
    }

    override suspend fun attachOutput(output: PreviewOutputHandle) = withContext(glDispatcher) {
        ensureInitialized()
        if (output.id in windowSurfaces) {
            detachOutputInternal(output.id)
        }
        val androidSurface = outputRegistry.find(output.id)
        if (androidSurface == null || !androidSurface.isValid) {
            return@withContext
        }

        val eglSurface = EGL14.eglCreateWindowSurface(
            display,
            checkNotNull(config),
            androidSurface,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            return@withContext
        }
        windowSurfaces[output.id] = eglSurface
        outputSizes[output.id] = output.widthPx to output.heightPx
        makeCurrent(eglSurface)
        GLES20.glViewport(0, 0, output.widthPx, output.heightPx)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (!EGL14.eglSwapBuffers(display, eglSurface)) {
            detachOutputInternal(output.id)
            return@withContext
        }
    }

    override suspend fun detachOutput(outputId: String) = withContext(glDispatcher) {
        detachOutputInternal(outputId)
    }

    private fun detachOutputInternal(outputId: String) {
        val eglSurface = windowSurfaces.remove(outputId) ?: return
        outputSizes.remove(outputId)
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, eglContext
            )
            EGL14.eglDestroySurface(display, eglSurface)
        }
    }

    override suspend fun render(
        plan: TimelineFramePlan,
        decodedFrames: Map<String, DecodedVideoFrame>
    ) {
        val activeLuts = mutableMapOf<LutFilter, CubeLutData>()
        plan.primaryVideo?.clip?.let { clip ->
            loadLut(clip.lutFilter)?.let { activeLuts[clip.lutFilter] = it }
        }
        plan.transitionIncomingVideo?.clip?.let { clip ->
            loadLut(clip.lutFilter)?.let { activeLuts[clip.lutFilter] = it }
        }
        plan.videoOverlays.forEach { active ->
            loadLut(active.overlay.lutFilter)?.let {
                activeLuts[active.overlay.lutFilter] = it
            }
        }

        val (canvasWidth, activeBitmaps, activeBitmapKeys) = withContext(Dispatchers.Default) {
            val canvasWidth = outputSizes.values.firstOrNull()?.first ?: DEFAULT_TEXT_CANVAS_WIDTH
            val activeText = plan.textLayers.mapNotNull { active ->
                val renderer = textOverlayRenderer ?: return@mapNotNull null
                val layer = active.layer
                val activeWordIndex = if (layer.captionAnimation == CaptionAnimationStyle.NONE) {
                    -1
                } else {
                    layer.words.indexOfFirst { plan.positionMs in it.startMs..it.endMs }
                }
                val key = BitmapOverlayKey(
                    kind = "text",
                    layerId = layer.id,
                    contentHash = layer.hashCode(),
                    activeWordIndex = activeWordIndex,
                    canvasWidthPx = canvasWidth
                )
                val bitmap = overlayBitmaps.getOrPut(key) {
                    renderer.rasterizeTextLayer(layer, canvasWidth, activeWordIndex)
                }
                val transform = evaluateKeyframes.evaluate(
                    layer.keyframes,
                    active.timeOffsetMs,
                    layer.baseTransform()
                )
                BitmapRenderRequest(key, bitmap, transform)
            }

            val activeStickers = plan.stickerLayers.mapNotNull { active ->
                val layer = active.layer
                val key = BitmapOverlayKey(
                    kind = "sticker",
                    layerId = layer.id,
                    contentHash = layer.hashCode(),
                    activeWordIndex = -1,
                    canvasWidthPx = canvasWidth
                )
                var bitmap = overlayBitmaps[key]
                if (bitmap == null) {
                    val bytes = assetResolver?.readAssetBytes(layer.assetId)
                        ?: return@mapNotNull null
                    bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: return@mapNotNull null
                    overlayBitmaps[key] = bitmap
                }
                val baseTransform = EvaluatedTransform(
                    offsetXNorm = layer.offsetXNorm,
                    offsetYNorm = layer.offsetYNorm,
                    scale = layer.scale,
                    rotationDeg = layer.rotationDeg,
                    opacity = layer.opacity
                )
                val transform = evaluateKeyframes.evaluate(
                    layer.keyframes,
                    active.timeOffsetMs,
                    baseTransform
                )
                BitmapRenderRequest(key, bitmap, transform)
            }

            val activeBitmaps = activeText + activeStickers
            val activeBitmapKeys = activeBitmaps.mapTo(mutableSetOf()) { it.key }
            val staleBitmapKeys = overlayBitmaps.keys.filterNot { it in activeBitmapKeys }
            staleBitmapKeys.forEach { key -> overlayBitmaps.remove(key)?.recycle() }
            Triple(canvasWidth, activeBitmaps, activeBitmapKeys)
        }

        withContext(glDispatcher) {
        ensureInitialized()
        // Update SurfaceTexture instances only while the shared EGL context is current.
        makeCurrent(pbufferSurface)
        decodedFrames.values.forEach { frame ->
            decoderTargets[frame.token]?.let { target ->
                if (target.frameAvailable.compareAndSet(true, false)) {
                    target.surfaceTexture.updateTexImage()
                }
            }
        }

        windowSurfaces.forEach { (outputId, eglSurface) ->
            makeCurrent(eglSurface)
            outputSizes[outputId]?.let { (width, height) -> GLES20.glViewport(0, 0, width, height) }
            val outputSize = outputSizes[outputId]
            val outputWidth = outputSize?.first ?: canvasWidth
            val outputHeight = outputSize?.second ?: (outputWidth * 16 / 9)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glEnable(GLES20.GL_BLEND)
            setBlendMode(BlendMode.NORMAL)

            val transition = plan.activeTransition
            val primaryActive = plan.primaryVideo
            val incomingActive = plan.transitionIncomingVideo
            val primaryTarget = primaryActive?.let { decodedFrames[it.clip.id]?.token }?.let { decoderTargets[it] }
            val incomingTarget = incomingActive?.let { decodedFrames[it.clip.id]?.token }?.let { decoderTargets[it] }

            if (transition != null &&
                transition.type != TransitionType.NONE &&
                plan.easedTransitionProgress > 0.0005f &&
                primaryActive != null &&
                primaryTarget != null &&
                transitionProgram != 0
            ) {
                val hasIncomingFrame = incomingActive != null && incomingTarget != null
                ensureTransitionFbos(outputWidth, outputHeight)

                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, transitionFboA)
                GLES20.glViewport(0, 0, outputWidth, outputHeight)
                GLES20.glClearColor(0f, 0f, 0f, 0f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                setBlendMode(BlendMode.NORMAL)
                drawActiveClip(
                    active = primaryActive,
                    target = primaryTarget,
                    activeLuts = activeLuts,
                    outputWidth = outputWidth,
                    outputHeight = outputHeight,
                    cropMode = plan.cropMode
                )

                if (hasIncomingFrame) {
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, transitionFboB)
                    GLES20.glViewport(0, 0, outputWidth, outputHeight)
                    GLES20.glClearColor(0f, 0f, 0f, 0f)
                    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                    setBlendMode(BlendMode.NORMAL)
                    drawActiveClip(
                        active = incomingActive!!,
                        target = incomingTarget!!,
                        activeLuts = activeLuts,
                        outputWidth = outputWidth,
                        outputHeight = outputHeight,
                        cropMode = plan.cropMode
                    )
                }

                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                GLES20.glViewport(0, 0, outputWidth, outputHeight)
                GLES20.glClearColor(0f, 0f, 0f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                setBlendMode(BlendMode.NORMAL)
                drawTransitionComposite(
                    outgoingTex = transitionTexA,
                    incomingTex = transitionTexB,
                    hasIncoming = hasIncomingFrame,
                    transId = transition.type.shaderId,
                    progress = plan.easedTransitionProgress,
                    outputWidth = outputWidth,
                    outputHeight = outputHeight,
                    timeSec = plan.positionMs / 1_000f
                )
            } else if (primaryActive != null && primaryTarget != null) {
                setBlendMode(primaryActive.clip.blendMode)
                drawActiveClip(
                    active = primaryActive,
                    target = primaryTarget,
                    activeLuts = activeLuts,
                    outputWidth = outputWidth,
                    outputHeight = outputHeight,
                    cropMode = plan.cropMode
                )
            }

            plan.videoOverlays.forEach { active ->
                setBlendMode(active.overlay.blendMode)
                decodedFrames[active.overlay.id]?.let { frame ->
                    decoderTargets[frame.token]?.let { target ->
                        val transform = evaluateKeyframes.evaluate(
                            active.overlay.keyframes,
                            active.timelineOffsetMs,
                            active.overlay.baseTransform()
                        )
                        drawExternalTexture(
                            target = target,
                            offsetXNorm = transform.offsetXNorm,
                            offsetYNorm = transform.offsetYNorm,
                            scale = transform.scale,
                            rotationDeg = transform.rotationDeg,
                            opacity = transform.opacity * overlayFadeAlpha(active),
                            colorGrade = active.overlay.colorGrade,
                            lutFilter = active.overlay.lutFilter,
                            lutData = activeLuts[active.overlay.lutFilter],
                            lutIntensity = active.overlay.lutIntensity,
                            mask = active.overlay.mask,
                            outputWidth = outputWidth,
                            outputHeight = outputHeight,
                            cropMode = plan.cropMode,
                            effects = active.overlay.effects,
                            chromaKey = active.overlay.chromaKey,
                            cornerRadiusNorm = active.overlay.cornerRadiusNorm,
                            effectTimeMs = active.timelineOffsetMs
                        )
                    }
                }
            }
            val staleTextureKeys = overlayTextures.keys.filterNot { it in activeBitmapKeys }
            staleTextureKeys.forEach { key ->
                overlayTextures.remove(key)?.let { texture ->
                    GLES20.glDeleteTextures(1, intArrayOf(texture.textureId), 0)
                }
            }
            setBlendMode(BlendMode.NORMAL)
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            activeBitmaps.forEach { request ->
                drawBitmapOverlay(request, outputWidth, outputHeight)
            }
            setBlendMode(BlendMode.NORMAL)
            GLES20.glDisable(GLES20.GL_BLEND)
            check(EGL14.eglSwapBuffers(display, eglSurface)) {
                "Unable to present an EGL frame: ${eglError()}"
            }
        }
        }
    }

    override suspend fun release() {
        if (released) return
        withContext(glDispatcher) {
            if (released) return@withContext
            windowSurfaces.values.forEach { surface ->
                EGL14.eglMakeCurrent(
                    display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, eglContext
                )
                EGL14.eglDestroySurface(display, surface)
            }
            windowSurfaces.clear()
            outputSizes.clear()
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
                makeCurrent(pbufferSurface)
            }
            decoderTargets.values.forEach { target ->
                GLES20.glDeleteTextures(1, intArrayOf(target.textureId), 0)
                target.release()
            }
            decoderTargets.clear()
            uploadedLuts.values.forEach { lut ->
                GLES20.glDeleteTextures(1, intArrayOf(lut.textureId), 0)
            }
            uploadedLuts.clear()
            parsedLuts.clear()
            overlayTextures.values.forEach { texture ->
                GLES20.glDeleteTextures(1, intArrayOf(texture.textureId), 0)
            }
            overlayTextures.clear()
            overlayBitmaps.values.forEach { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }
            overlayBitmaps.clear()
            deleteTransitionFbos()
            if (transitionProgram != 0) {
                GLES20.glDeleteProgram(transitionProgram)
                transitionProgram = 0
            }
            if (textProgram != 0) {
                GLES20.glDeleteProgram(textProgram)
                textProgram = 0
            }
            if (textureProgram != 0) {
                GLES20.glDeleteProgram(textureProgram)
                textureProgram = 0
            }
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(display, pbufferSurface)
                pbufferSurface = EGL14.EGL_NO_SURFACE
            }

            if (display != EGL14.EGL_NO_DISPLAY) {
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, eglContext)
                }
                EGL14.eglTerminate(display)
            }
            display = EGL14.EGL_NO_DISPLAY
            eglContext = EGL14.EGL_NO_CONTEXT
            config = null
            initialized = false
            released = true
        }
        frameCallbackThread.quitSafely()
        glDispatcher.close()
    }


    private fun overlayFadeAlpha(active: com.vakedit.core.mediaengine.timeline.ActiveVideoOverlay): Float {
        val overlay = active.overlay
        val fadeIn = if (overlay.fadeInMs > 0L) {
            (active.timelineOffsetMs.toFloat() / overlay.fadeInMs.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        val remainingMs = active.effectiveDurationMs - active.timelineOffsetMs
        val fadeOut = if (overlay.fadeOutMs > 0L) {
            (remainingMs.toFloat() / overlay.fadeOutMs.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        return minOf(fadeIn, fadeOut)
    }

    private fun evaluateMask(mask: LayerMask, timeMs: Long): LayerMask =
        evaluateMaskUseCase.evaluate(mask, timeMs)

    private fun resolveEffectSettings(effects: List<VideoEffectInstance>): EffectSettings {
        fun intensity(type: VideoEffectType): Float =
            effects.filter { it.type == type }.maxOfOrNull { it.intensity }?.coerceIn(0f, 1f) ?: 0f
        val speed = effects.maxOfOrNull { it.speed }?.coerceIn(0.1f, 8f) ?: 1f
        return EffectSettings(
            cameraShake = intensity(VideoEffectType.CAMERA_SHAKE),
            zoomShake = intensity(VideoEffectType.ZOOM_SHAKE),
            handheld = intensity(VideoEffectType.HANDHELD),
            filmGrain = intensity(VideoEffectType.FILM_GRAIN),
            vhs = intensity(VideoEffectType.VHS_RETRO),
            lightLeaks = intensity(VideoEffectType.LIGHT_LEAKS),
            chromaticAberration = intensity(VideoEffectType.CHROMATIC_ABERRATION),
            blur = intensity(VideoEffectType.BLUR),
            bokeh = intensity(VideoEffectType.BOKEH),
            glow = intensity(VideoEffectType.GLOW),
            edgeFlash = intensity(VideoEffectType.EDGE_FLASH),
            glitch = intensity(VideoEffectType.GLITCH),
            speed = speed
        )
    }

    private data class EffectSettings(
        val cameraShake: Float,
        val zoomShake: Float,
        val handheld: Float,
        val filmGrain: Float,
        val vhs: Float,
        val lightLeaks: Float,
        val chromaticAberration: Float,
        val blur: Float,
        val bokeh: Float,
        val glow: Float,
        val edgeFlash: Float,
        val glitch: Float,
        val speed: Float
    )

    private fun setBlendMode(blendMode: BlendMode) {
        when (blendMode) {
            BlendMode.MULTIPLY -> {
                GLES20.glBlendEquation(GLES20.GL_FUNC_ADD)
                GLES20.glBlendFunc(GLES20.GL_DST_COLOR, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            }
            BlendMode.SCREEN -> {
                GLES20.glBlendEquation(GLES20.GL_FUNC_ADD)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_COLOR)
            }
            else -> {
                GLES20.glBlendEquation(GLES20.GL_FUNC_ADD)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            }
        }
    }

    private fun drawExternalTexture(
        target: AndroidDecodedFrameTarget,
        offsetXNorm: Float,
        offsetYNorm: Float,
        scale: Float,
        rotationDeg: Float,
        opacity: Float,
        colorGrade: ProColorGrade,
        lutFilter: LutFilter,
        lutData: CubeLutData?,
        lutIntensity: Float,
        mask: LayerMask,
        outputWidth: Int,
        outputHeight: Int,
        cropMode: CropMode,
        effects: List<VideoEffectInstance>,
        effectTimeMs: Long,
        chromaKey: ChromaKeyConfig,
        cornerRadiusNorm: Float
    ) {
        GLES20.glUseProgram(textureProgram)
        vertexBuffer.position(0)
        val positionLocation = GLES20.glGetAttribLocation(textureProgram, "aPosition")
        val texCoordLocation = GLES20.glGetAttribLocation(textureProgram, "aTexCoord")
        val matrixLocation = GLES20.glGetUniformLocation(textureProgram, "uTexMatrix")
        val transformLocation = GLES20.glGetUniformLocation(textureProgram, "uTransform")
        val opacityLocation = GLES20.glGetUniformLocation(textureProgram, "uOpacity")
        val exposureLocation = GLES20.glGetUniformLocation(textureProgram, "uExposure")
        val contrastLocation = GLES20.glGetUniformLocation(textureProgram, "uContrast")
        val saturationLocation = GLES20.glGetUniformLocation(textureProgram, "uSaturation")
        val temperatureLocation = GLES20.glGetUniformLocation(textureProgram, "uTemperature")
        val tintLocation = GLES20.glGetUniformLocation(textureProgram, "uTint")
        val highlightsLocation = GLES20.glGetUniformLocation(textureProgram, "uHighlights")
        val shadowsLocation = GLES20.glGetUniformLocation(textureProgram, "uShadows")
        val vibranceLocation = GLES20.glGetUniformLocation(textureProgram, "uVibrance")
        val vignetteLocation = GLES20.glGetUniformLocation(textureProgram, "uVignette")
        val sharpenLocation = GLES20.glGetUniformLocation(textureProgram, "uSharpen")
        val textureSizeLocation = GLES20.glGetUniformLocation(textureProgram, "uTextureSize")
        val liftLocation = GLES20.glGetUniformLocation(textureProgram, "uLift")
        val gammaLocation = GLES20.glGetUniformLocation(textureProgram, "uGamma")
        val gainLocation = GLES20.glGetUniformLocation(textureProgram, "uGain")
        val filmGrainLocation = GLES20.glGetUniformLocation(textureProgram, "uFilmGrain")
        val vhsLocation = GLES20.glGetUniformLocation(textureProgram, "uVhs")
        val lightLeaksLocation = GLES20.glGetUniformLocation(textureProgram, "uLightLeaks")
        val chromaticLocation = GLES20.glGetUniformLocation(textureProgram, "uChromaticAberration")
        val blurLocation = GLES20.glGetUniformLocation(textureProgram, "uBlur")
        val glowLocation = GLES20.glGetUniformLocation(textureProgram, "uGlow")
        val edgeFlashLocation = GLES20.glGetUniformLocation(textureProgram, "uEdgeFlash")
        val glitchLocation = GLES20.glGetUniformLocation(textureProgram, "uGlitch")
        val bokehLocation = GLES20.glGetUniformLocation(textureProgram, "uBokeh")
        val effectTimeLocation = GLES20.glGetUniformLocation(textureProgram, "uEffectTime")
        val effectSpeedLocation = GLES20.glGetUniformLocation(textureProgram, "uEffectSpeed")
        val chromaEnabledLocation = GLES20.glGetUniformLocation(textureProgram, "uChromaEnabled")
        val keyColorLocation = GLES20.glGetUniformLocation(textureProgram, "uKeyColor")
        val chromaSimilarityLocation = GLES20.glGetUniformLocation(textureProgram, "uChromaSimilarity")
        val edgeRefinementLocation = GLES20.glGetUniformLocation(textureProgram, "uEdgeRefinement")
        val spillSuppressionLocation = GLES20.glGetUniformLocation(textureProgram, "uSpillSuppression")
        val cornerRadiusLocation = GLES20.glGetUniformLocation(textureProgram, "uCornerRadius")
        val samplerLocation = GLES20.glGetUniformLocation(textureProgram, "uTexture")
        val lutSamplerLocation = GLES20.glGetUniformLocation(textureProgram, "uLut")
        val lutSizeLocation = GLES20.glGetUniformLocation(textureProgram, "uLutSize")
        val lutIntensityLocation = GLES20.glGetUniformLocation(textureProgram, "uLutIntensity")
        val useLutLocation = GLES20.glGetUniformLocation(textureProgram, "uUseLut")
        val maskShapeLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskShape")
        val maskFeatherLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskFeather")
        val maskScaleLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskScale")
        val maskScaleXyLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskScaleXY")
        val maskPositionLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskPos")
        val maskRotationLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskRot")
        val maskCornerRadiusLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskCornerRadius")
        val aspectScaleLocation = GLES20.glGetUniformLocation(textureProgram, "uAspectScale")
        val maskInvertLocation = GLES20.glGetUniformLocation(textureProgram, "uMaskInvert")
        val customCountLocation = GLES20.glGetUniformLocation(textureProgram, "uCustomCount")
        val customPackLocations = IntArray(8) { idx ->
            GLES20.glGetUniformLocation(textureProgram, "uCustomPack$idx")
        }

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(positionLocation)
        GLES20.glVertexAttribPointer(positionLocation, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
        vertexBuffer.position(2)
        GLES20.glEnableVertexAttribArray(texCoordLocation)
        GLES20.glVertexAttribPointer(texCoordLocation, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

        val textureMatrix = FloatArray(16)
        target.surfaceTexture.getTransformMatrix(textureMatrix)
        val sourceAspect = target.widthPx.toFloat() / target.heightPx.coerceAtLeast(1).toFloat()
        val outputAspect = outputWidth.toFloat() / outputHeight.coerceAtLeast(1).toFloat()
        var textureScaleX = 1f
        var textureScaleY = 1f
        var textureOffsetX = 0f
        var textureOffsetY = 0f
        var geometryScaleX = 1f
        var geometryScaleY = 1f
        if (sourceAspect > outputAspect) {
            val ratio = outputAspect / sourceAspect
            if (cropMode == CropMode.CROP) {
                textureScaleX = ratio
                textureOffsetX = (1f - ratio) * 0.5f
            } else {
                geometryScaleX = ratio
            }
        } else if (sourceAspect < outputAspect) {
            val ratio = sourceAspect / outputAspect
            if (cropMode == CropMode.CROP) {
                textureScaleY = ratio
                textureOffsetY = (1f - ratio) * 0.5f
            } else {
                geometryScaleY = ratio
            }
        }
        val cropMatrix = floatArrayOf(
            textureScaleX, 0f, 0f, 0f,
            0f, textureScaleY, 0f, 0f,
            0f, 0f, 1f, 0f,
            textureOffsetX, textureOffsetY, 0f, 1f
        )
        val combinedTextureMatrix = multiplyMatrices(textureMatrix, cropMatrix)
        GLES20.glUniformMatrix4fv(matrixLocation, 1, false, combinedTextureMatrix, 0)
        val effectSettings = resolveEffectSettings(effects)
        val effectTimeSeconds = effectTimeMs / 1_000f
        val shakeX = kotlin.math.sin(effectTimeSeconds * 7f * effectSettings.speed) *
            effectSettings.cameraShake * 0.015f
        val shakeY = kotlin.math.cos(effectTimeSeconds * 9f * effectSettings.speed) *
            (effectSettings.cameraShake + effectSettings.handheld) * 0.012f
        val shakeRotation = kotlin.math.sin(effectTimeSeconds * 5f * effectSettings.speed) *
            effectSettings.handheld * 1.2f
        val zoomPulse = 1f + kotlin.math.sin(effectTimeSeconds * 8f * effectSettings.speed) *
            effectSettings.zoomShake * 0.035f
        val transform = createTransformMatrix(
            offsetXNorm + shakeX,
            offsetYNorm + shakeY,
            scale * geometryScaleX * zoomPulse,
            scale * geometryScaleY * zoomPulse,
            rotationDeg + shakeRotation
        )
        GLES20.glUniformMatrix4fv(transformLocation, 1, false, transform, 0)
        GLES20.glUniform1f(opacityLocation, opacity.coerceIn(0f, 1f))
        GLES20.glUniform1f(exposureLocation, colorGrade.exposure.coerceIn(-1f, 1f))
        GLES20.glUniform1f(contrastLocation, colorGrade.contrast.coerceIn(0.5f, 1.5f))
        GLES20.glUniform1f(saturationLocation, colorGrade.saturation.coerceIn(0f, 2f))
        GLES20.glUniform1f(temperatureLocation, colorGrade.temperature.coerceIn(-1f, 1f))
        GLES20.glUniform1f(tintLocation, colorGrade.tint.coerceIn(-1f, 1f))
        GLES20.glUniform1f(highlightsLocation, colorGrade.highlights.coerceIn(-1f, 1f))
        GLES20.glUniform1f(shadowsLocation, colorGrade.shadows.coerceIn(-1f, 1f))
        GLES20.glUniform1f(vibranceLocation, colorGrade.vibrance.coerceIn(-1f, 1f))
        GLES20.glUniform1f(vignetteLocation, colorGrade.vignette.coerceIn(0f, 1f))
        GLES20.glUniform1f(sharpenLocation, colorGrade.sharpen.coerceIn(0f, 1f))
        GLES20.glUniform2f(textureSizeLocation, target.widthPx.toFloat(), target.heightPx.toFloat())
        GLES20.glUniform3f(
            liftLocation,
            colorGrade.colorWheels.liftR,
            colorGrade.colorWheels.liftG,
            colorGrade.colorWheels.liftB
        )
        GLES20.glUniform3f(
            gammaLocation,
            colorGrade.colorWheels.gammaR,
            colorGrade.colorWheels.gammaG,
            colorGrade.colorWheels.gammaB
        )
        GLES20.glUniform3f(
            gainLocation,
            colorGrade.colorWheels.gainR,
            colorGrade.colorWheels.gainG,
            colorGrade.colorWheels.gainB
        )
        GLES20.glUniform1f(filmGrainLocation, effectSettings.filmGrain)
        GLES20.glUniform1f(vhsLocation, effectSettings.vhs)
        GLES20.glUniform1f(lightLeaksLocation, effectSettings.lightLeaks)
        GLES20.glUniform1f(chromaticLocation, effectSettings.chromaticAberration)
        GLES20.glUniform1f(blurLocation, effectSettings.blur)
        GLES20.glUniform1f(glowLocation, effectSettings.glow)
        GLES20.glUniform1f(edgeFlashLocation, effectSettings.edgeFlash)
        GLES20.glUniform1f(glitchLocation, effectSettings.glitch)
        GLES20.glUniform1f(bokehLocation, effectSettings.bokeh)
        GLES20.glUniform1f(effectTimeLocation, effectTimeSeconds)
        GLES20.glUniform1f(effectSpeedLocation, effectSettings.speed)
        val keyColor = chromaKey.keyColorArgb.toInt()
        GLES20.glUniform1f(chromaEnabledLocation, if (chromaKey.enabled) 1f else 0f)
        GLES20.glUniform3f(
            keyColorLocation,
            ((keyColor shr 16) and 0xFF) / 255f,
            ((keyColor shr 8) and 0xFF) / 255f,
            (keyColor and 0xFF) / 255f
        )
        GLES20.glUniform1f(chromaSimilarityLocation, chromaKey.similarity.coerceIn(0f, 1f))
        GLES20.glUniform1f(edgeRefinementLocation, chromaKey.edgeRefinement.coerceIn(0.001f, 1f))
        GLES20.glUniform1f(spillSuppressionLocation, chromaKey.spillSuppression.coerceIn(0f, 1f))
        GLES20.glUniform1f(cornerRadiusLocation, cornerRadiusNorm.coerceIn(0f, 0.5f))
        val evaluatedMask = evaluateMask(mask, effectTimeMs)
        GLES20.glUniform1i(maskShapeLocation, evaluatedMask.shape.shaderId)
        GLES20.glUniform1f(maskFeatherLocation, evaluatedMask.feather.coerceIn(0.002f, 0.5f))
        GLES20.glUniform1f(maskScaleLocation, evaluatedMask.scale.coerceIn(0.1f, 3.0f))
        GLES20.glUniform2f(
            maskScaleXyLocation,
            evaluatedMask.scaleX.coerceIn(0.1f, 3.0f),
            evaluatedMask.scaleY.coerceIn(0.1f, 3.0f)
        )
        GLES20.glUniform2f(
            maskPositionLocation,
            evaluatedMask.positionXNorm.coerceIn(0f, 1f),
            evaluatedMask.positionYNorm.coerceIn(0f, 1f)
        )
        val maskRad = Math.toRadians(evaluatedMask.rotationDeg.toDouble())
        GLES20.glUniform2f(maskRotationLocation, kotlin.math.cos(maskRad).toFloat(), kotlin.math.sin(maskRad).toFloat())
        GLES20.glUniform1f(maskCornerRadiusLocation, evaluatedMask.cornerRadius.coerceIn(0f, 0.5f))
        val quadAspect = AndroidMaskGlsl.aspectScaleFor(
            (outputWidth * geometryScaleX).toInt().coerceAtLeast(1),
            (outputHeight * geometryScaleY).toInt().coerceAtLeast(1)
        )
        GLES20.glUniform2f(aspectScaleLocation, quadAspect[0], quadAspect[1])
        GLES20.glUniform1i(maskInvertLocation, if (evaluatedMask.invert) 1 else 0)
        val customPts = evaluatedMask.customPoints.take(LayerMask.MAX_CUSTOM_POINTS)
        GLES20.glUniform1i(customCountLocation, customPts.size)
        val packedCustom = AndroidMaskGlsl.packCustomPoints(customPts)
        for (i in 0 until 8) {
            val loc = customPackLocations[i]
            if (loc >= 0) {
                val p = packedCustom[i]
                GLES20.glUniform4f(loc, p[0], p[1], p[2], p[3])
            }
        }
        val shouldApplyLut = lutFilter != LutFilter.NONE && lutData != null && lutIntensity > 0.001f
        if (shouldApplyLut) {
            val lutTexture = getOrCreateLutTexture(lutFilter, checkNotNull(lutData))
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexture.textureId)
            GLES20.glUniform1i(lutSamplerLocation, 1)
            GLES20.glUniform1f(lutSizeLocation, lutTexture.size.toFloat())
            GLES20.glUniform1f(lutIntensityLocation, lutIntensity.coerceIn(0f, 1f))
            GLES20.glUniform1f(useLutLocation, 1f)
        } else {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            GLES20.glUniform1i(lutSamplerLocation, 1)
            GLES20.glUniform1f(useLutLocation, 0f)
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, target.textureId)
        GLES20.glUniform1i(samplerLocation, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(positionLocation)
        GLES20.glDisableVertexAttribArray(texCoordLocation)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private fun getOrCreateLutTexture(filter: LutFilter, data: CubeLutData): LutTexture {
        val uploadData = if (data.size > MAX_LUT_SIZE) downsampleLut(data, MAX_LUT_SIZE) else data
        uploadedLuts[filter]?.takeIf { it.sourceSize == data.size }?.let { return it }
        uploadedLuts.remove(filter)?.let { old ->
            GLES20.glDeleteTextures(1, intArrayOf(old.textureId), 0)
        }

        val textureIds = IntArray(1)
        GLES20.glGenTextures(1, textureIds, 0)
        val textureId = textureIds[0]
        check(textureId != 0) { "Unable to allocate a GPU LUT texture for ${filter.name}" }
        val width = uploadData.size * uploadData.size
        val pixels = ByteBuffer.allocateDirect(width * uploadData.size * 4)
            .order(ByteOrder.nativeOrder())
        var sourceOffset = 0
        repeat(uploadData.size * uploadData.size * uploadData.size) {
            pixels.put((uploadData.rgbData[sourceOffset++].coerceIn(0f, 1f) * 255f).toInt().toByte())
            pixels.put((uploadData.rgbData[sourceOffset++].coerceIn(0f, 1f) * 255f).toInt().toByte())
            pixels.put((uploadData.rgbData[sourceOffset++].coerceIn(0f, 1f) * 255f).toInt().toByte())
            pixels.put(0xFF.toByte())
        }
        pixels.position(0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            uploadData.size,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            pixels
        )
        check(GLES20.glGetError() == GLES20.GL_NO_ERROR) {
            "Unable to upload GPU LUT texture for ${filter.name}"
        }
        return LutTexture(uploadData.size, data.size, textureId).also { uploadedLuts[filter] = it }
    }

    private suspend fun loadLut(filter: LutFilter): CubeLutData? {
        if (filter == LutFilter.NONE) return null
        parsedLuts[filter]?.let { return it }
        val bytes = filter.cubeAssetPath?.let { path -> assetResolver?.readAssetBytes(path) }
        val parsed = bytes?.decodeToString()
            ?.let { cubeLutParser.parse(it, filter.displayName).getOrNull() }
            ?: cubeLutParser.createFallbackPreset(filter)
        parsedLuts[filter] = parsed
        return parsed
    }

    private data class LutTexture(val size: Int, val sourceSize: Int, val textureId: Int)

    private fun downsampleLut(source: CubeLutData, targetSize: Int): CubeLutData {
        val output = FloatArray(targetSize * targetSize * targetSize * 3)
        var offset = 0
        val denominator = (targetSize - 1).toFloat().coerceAtLeast(1f)
        for (blue in 0 until targetSize) {
            val b = blue / denominator * (source.size - 1)
            for (green in 0 until targetSize) {
                val g = green / denominator * (source.size - 1)
                for (red in 0 until targetSize) {
                    val r = red / denominator * (source.size - 1)
                    val lowR = r.toInt()
                    val lowG = g.toInt()
                    val lowB = b.toInt()
                    val highR = (lowR + 1).coerceAtMost(source.size - 1)
                    val highG = (lowG + 1).coerceAtMost(source.size - 1)
                    val highB = (lowB + 1).coerceAtMost(source.size - 1)
                    val rf = r - lowR
                    val gf = g - lowG
                    val bf = b - lowB
                    val c000 = source.sampleLattice(lowR, lowG, lowB)
                    val c100 = source.sampleLattice(highR, lowG, lowB)
                    val c010 = source.sampleLattice(lowR, highG, lowB)
                    val c110 = source.sampleLattice(highR, highG, lowB)
                    val c001 = source.sampleLattice(lowR, lowG, highB)
                    val c101 = source.sampleLattice(highR, lowG, highB)
                    val c011 = source.sampleLattice(lowR, highG, highB)
                    val c111 = source.sampleLattice(highR, highG, highB)
                    for (channel in 0..2) {
                        val lower0 = interpolateChannel(c000, c100, channel, rf)
                        val lower1 = interpolateChannel(c010, c110, channel, rf)
                        val upper0 = interpolateChannel(c001, c101, channel, rf)
                        val upper1 = interpolateChannel(c011, c111, channel, rf)
                        val lower = lower0 + (lower1 - lower0) * gf
                        val upper = upper0 + (upper1 - upper0) * gf
                        output[offset++] = lower + (upper - lower) * bf
                    }
                }
            }
        }
        return CubeLutData(source.title, targetSize, output)
    }

    private fun interpolateChannel(
        left: Triple<Float, Float, Float>,
        right: Triple<Float, Float, Float>,
        channel: Int,
        fraction: Float
    ): Float {
        val a = when (channel) { 0 -> left.first; 1 -> left.second; else -> left.third }
        val b = when (channel) { 0 -> right.first; 1 -> right.second; else -> right.third }
        return a + (b - a) * fraction
    }

    private fun drawBitmapOverlay(
        request: BitmapRenderRequest,
        outputWidth: Int,
        outputHeight: Int
    ) {
        if (textProgram == 0 || request.bitmap.isRecycled) return
        val texture = getOrCreateBitmapTexture(request.key, request.bitmap)
        val halfWidth = request.bitmap.width.toFloat() / outputWidth.coerceAtLeast(1)
        val halfHeight = request.bitmap.height.toFloat() / outputHeight.coerceAtLeast(1)
        textVertexBuffer.position(0)
        textVertexBuffer.put(
            floatArrayOf(
                -halfWidth, -halfHeight, 0f, 1f,
                 halfWidth, -halfHeight, 1f, 1f,
                -halfWidth,  halfHeight, 0f, 0f,
                 halfWidth,  halfHeight, 1f, 0f
            )
        )
        textVertexBuffer.position(0)

        GLES20.glUseProgram(textProgram)
        val positionLocation = GLES20.glGetAttribLocation(textProgram, "aPosition")
        val texCoordLocation = GLES20.glGetAttribLocation(textProgram, "aTexCoord")
        val transformLocation = GLES20.glGetUniformLocation(textProgram, "uTransform")
        val opacityLocation = GLES20.glGetUniformLocation(textProgram, "uOpacity")
        val samplerLocation = GLES20.glGetUniformLocation(textProgram, "uTexture")

        GLES20.glEnableVertexAttribArray(positionLocation)
        GLES20.glVertexAttribPointer(positionLocation, 2, GLES20.GL_FLOAT, false, 16, textVertexBuffer)
        textVertexBuffer.position(2)
        GLES20.glEnableVertexAttribArray(texCoordLocation)
        GLES20.glVertexAttribPointer(texCoordLocation, 2, GLES20.GL_FLOAT, false, 16, textVertexBuffer)

        val transform = createTransformMatrix(
            request.transform.offsetXNorm,
            request.transform.offsetYNorm,
            request.transform.scale,
            request.transform.rotationDeg
        )
        GLES20.glUniformMatrix4fv(transformLocation, 1, false, transform, 0)
        GLES20.glUniform1f(opacityLocation, request.transform.opacity.coerceIn(0f, 1f))
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture.textureId)
        GLES20.glUniform1i(samplerLocation, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(positionLocation)
        GLES20.glDisableVertexAttribArray(texCoordLocation)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun getOrCreateBitmapTexture(
        key: BitmapOverlayKey,
        bitmap: Bitmap
    ): BitmapTexture {
        overlayTextures[key]?.let { return it }
        val textureIds = IntArray(1)
        GLES20.glGenTextures(1, textureIds, 0)
        val textureId = textureIds[0]
        check(textureId != 0) { "Unable to allocate a text overlay texture" }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        check(GLES20.glGetError() == GLES20.GL_NO_ERROR) {
            "Unable to upload a text overlay bitmap"
        }
        return BitmapTexture(textureId).also {
            overlayTextures[key] = it
        }
    }

    private fun createTextTextureProgram(): Int {
        val vertexShader = compileShader(
            GLES20.GL_VERTEX_SHADER,
            """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTransform;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = uTransform * aPosition;
                vTexCoord = aTexCoord;
            }
            """.trimIndent()
        )
        val fragmentShader = compileShader(
            GLES20.GL_FRAGMENT_SHADER,
            """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform float uOpacity;
            varying vec2 vTexCoord;
            void main() {
                vec4 color = texture2D(uTexture, vTexCoord);
                gl_FragColor = vec4(color.rgb * uOpacity, color.a * uOpacity);
            }
            """.trimIndent()
        )
        val program = GLES20.glCreateProgram()
        check(program != 0) { "Unable to create the text overlay shader program" }
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        check(linkStatus[0] == GLES20.GL_TRUE) {
            val message = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            "Unable to link the text overlay shader: $message"
        }
        return program
    }

    private data class BitmapOverlayKey(
        val kind: String,
        val layerId: String,
        val contentHash: Int,
        val activeWordIndex: Int,
        val canvasWidthPx: Int
    )

    private data class BitmapRenderRequest(
        val key: BitmapOverlayKey,
        val bitmap: Bitmap,
        val transform: EvaluatedTransform
    )

    private data class BitmapTexture(val textureId: Int)

    private fun createTransformMatrix(
        offsetXNorm: Float,
        offsetYNorm: Float,
        scale: Float,
        rotationDeg: Float
    ): FloatArray = createTransformMatrix(
        offsetXNorm,
        offsetYNorm,
        scale,
        scale,
        rotationDeg
    )

    private fun createTransformMatrix(
        offsetXNorm: Float,
        offsetYNorm: Float,
        scaleX: Float,
        scaleY: Float,
        rotationDeg: Float
    ): FloatArray {
        val radians = Math.toRadians(rotationDeg.toDouble())
        val cosine = kotlin.math.cos(radians).toFloat()
        val sine = kotlin.math.sin(radians).toFloat()
        val translateX = (offsetXNorm - 0.5f) * 2f
        val translateY = (0.5f - offsetYNorm) * 2f
        return floatArrayOf(
            cosine * scaleX, sine * scaleX, 0f, 0f,
            -sine * scaleY, cosine * scaleY, 0f, 0f,
            0f, 0f, 1f, 0f,
            translateX, translateY, 0f, 1f
        )
    }

    private fun multiplyMatrices(left: FloatArray, right: FloatArray): FloatArray {
        val result = FloatArray(16)
        for (column in 0..3) {
            for (row in 0..3) {
                var value = 0f
                for (index in 0..3) {
                    value += left[index * 4 + row] * right[column * 4 + index]
                }
                result[column * 4 + row] = value
            }
        }
        return result
    }

    private fun createExternalTextureProgram(): Int {
        val vertexShader = compileShader(
            GLES20.GL_VERTEX_SHADER,
            """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            uniform mat4 uTransform;
            varying vec2 vTexCoord;
            varying vec2 vScreenUv;
            void main() {
                gl_Position = uTransform * aPosition;
                vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
                vScreenUv = vec2(aPosition.x * 0.5 + 0.5, 0.5 - aPosition.y * 0.5);
            }
            """.trimIndent()
        )
        val fragmentShader = compileShader(
            GLES20.GL_FRAGMENT_SHADER,
            """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uTexture;
            uniform float uOpacity;
            uniform float uExposure;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uVibrance;
            uniform float uVignette;
            uniform float uSharpen;
            uniform vec2 uTextureSize;
            uniform vec3 uLift;
            uniform vec3 uGamma;
            uniform vec3 uGain;
            uniform float uFilmGrain;
            uniform float uVhs;
            uniform float uLightLeaks;
            uniform float uChromaticAberration;
            uniform float uBlur;
            uniform float uGlow;
            uniform float uEdgeFlash;
            uniform float uGlitch;
            uniform float uBokeh;
            uniform float uEffectTime;
            uniform float uEffectSpeed;
            uniform float uChromaEnabled;
            uniform vec3 uKeyColor;
            uniform float uChromaSimilarity;
            uniform float uEdgeRefinement;
            uniform float uSpillSuppression;
            uniform float uCornerRadius;
            uniform sampler2D uLut;
            uniform float uLutSize;
            uniform float uLutIntensity;
            uniform float uUseLut;
            ${AndroidMaskGlsl.UNIFORMS_GLSL}
            varying vec2 vTexCoord;
            varying vec2 vScreenUv;
            vec3 sampleLutAt(float r, float g, float b) {
                vec2 uv = vec2(
                    (g * uLutSize + r + 0.5) / (uLutSize * uLutSize),
                    (b + 0.5) / uLutSize
                );
                return texture2D(uLut, uv).rgb;
            }
            vec3 applyLut(vec3 color) {
                vec3 position = clamp(color, 0.0, 1.0) * (uLutSize - 1.0);
                vec3 low = floor(position);
                vec3 high = min(low + 1.0, uLutSize - 1.0);
                vec3 fraction = fract(position);
                vec3 c000 = sampleLutAt(low.r, low.g, low.b);
                vec3 c100 = sampleLutAt(high.r, low.g, low.b);
                vec3 c010 = sampleLutAt(low.r, high.g, low.b);
                vec3 c110 = sampleLutAt(high.r, high.g, low.b);
                vec3 c001 = sampleLutAt(low.r, low.g, high.b);
                vec3 c101 = sampleLutAt(high.r, low.g, high.b);
                vec3 c011 = sampleLutAt(low.r, high.g, high.b);
                vec3 c111 = sampleLutAt(high.r, high.g, high.b);
                vec3 lower = mix(mix(c000, c100, fraction.r), mix(c010, c110, fraction.r), fraction.g);
                vec3 upper = mix(mix(c001, c101, fraction.r), mix(c011, c111, fraction.r), fraction.g);
                return mix(lower, upper, fraction.b);
            }
            ${AndroidMaskGlsl.EVAL_MASK_GLSL}
            void main() {
                vec2 sampleUv = vTexCoord;
                if (uGlitch > 0.001) {
                    float glitchBand = step(0.96, fract(vTexCoord.y * 27.0 + uEffectTime * uEffectSpeed * 3.0));
                    sampleUv.x += (glitchBand * 2.0 - 1.0) * uGlitch * 0.035;
                }
                vec4 source = texture2D(uTexture, sampleUv);
                vec3 color = source.rgb * exp2(uExposure);
                if (uChromaticAberration > 0.001) {
                    vec2 chromaticOffset = (sampleUv - 0.5) * uChromaticAberration * 0.018;
                    color.r = texture2D(uTexture, sampleUv + chromaticOffset).r;
                    color.b = texture2D(uTexture, sampleUv - chromaticOffset).b;
                }
                vec3 neighborAverage = color;
                if (uBlur > 0.001 || uSharpen > 0.001) {
                    vec2 pixel = (1.0 / max(uTextureSize, vec2(1.0))) * (1.0 + uBlur * 3.0);
                    neighborAverage = (
                        texture2D(uTexture, sampleUv + vec2(pixel.x, 0.0)).rgb +
                        texture2D(uTexture, sampleUv - vec2(pixel.x, 0.0)).rgb +
                        texture2D(uTexture, sampleUv + vec2(0.0, pixel.y)).rgb +
                        texture2D(uTexture, sampleUv - vec2(0.0, pixel.y)).rgb
                    ) * 0.25;
                }
                color = mix(color, neighborAverage, uBlur);
                color += (color - neighborAverage) * uSharpen;
                color = (color - 0.5) * uContrast + 0.5;
                float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
                float chroma = max(max(color.r, color.g), color.b) - min(min(color.r, color.g), color.b);
                float vibranceScale = 1.0 + uVibrance * (1.0 - chroma);
                color = mix(vec3(luma), color, uSaturation * vibranceScale);
                color = max(color + uLift, 0.0);
                color = pow(color, 1.0 / max(vec3(0.1), vec3(1.0) + uGamma));
                color *= max(vec3(0.0), vec3(1.0) + uGain);
                color.r += uTemperature * 0.05;
                color.b -= uTemperature * 0.05;
                color.g += uTint * 0.04;
                float shadowWeight = pow(1.0 - clamp(luma, 0.0, 1.0), 2.0);
                float highlightWeight = pow(clamp(luma, 0.0, 1.0), 2.0);
                color += vec3(uShadows * shadowWeight * 0.2);
                color += vec3(uHighlights * highlightWeight * 0.2);
                float vignetteDistance = distance(vTexCoord, vec2(0.5));
                float vignetteFactor = 1.0 - uVignette * smoothstep(0.25, 0.75, vignetteDistance);
                color *= vignetteFactor;
                if (uGlow > 0.001) {
                    vec3 bright = max(color - vec3(0.65), 0.0);
                    color += bright * uGlow * 1.5;
                }
                if (uFilmGrain > 0.001) {
                    float noise = fract(sin(dot(vTexCoord * (uEffectTime + 1.0), vec2(12.9898, 78.233))) * 43758.5453);
                    color += (noise - 0.5) * uFilmGrain * 0.12;
                }
                if (uVhs > 0.001) {
                    float scanline = 0.5 + 0.5 * sin(vTexCoord.y * uTextureSize.y * 3.14159);
                    color *= 1.0 - scanline * uVhs * 0.08;
                    color.r += uVhs * 0.015;
                }
                if (uLightLeaks > 0.001) {
                    float leak = smoothstep(0.55, 1.0, vTexCoord.x) * (1.0 - vTexCoord.y);
                    color += vec3(1.0, 0.42, 0.12) * leak * uLightLeaks * 0.22;
                }
                if (uEdgeFlash > 0.001) {
                    float edge = max(max(1.0 - vTexCoord.x, vTexCoord.x), max(1.0 - vTexCoord.y, vTexCoord.y));
                    color += vec3(uEdgeFlash * smoothstep(0.75, 1.0, edge) * 0.25);
                }
                if (uBokeh > 0.001) {
                    vec2 cell = fract(vTexCoord * vec2(14.0, 22.0)) - 0.5;
                    float circle = 1.0 - smoothstep(0.12, 0.2, length(cell));
                    color += vec3(circle * uBokeh * 0.12);
                }
                float chromaAlpha = 1.0;
                if (uChromaEnabled > 0.5) {
                    float keyDistance = distance(color, uKeyColor);
                    chromaAlpha = smoothstep(
                        uChromaSimilarity,
                        uChromaSimilarity + uEdgeRefinement,
                        keyDistance
                    );
                    float spill = (1.0 - chromaAlpha) * uSpillSuppression;
                    float neutralGreen = max(color.r, color.b);
                    color.g = mix(color.g, min(color.g, neutralGreen), spill);
                }
                if (uUseLut > 0.5) {
                    color = mix(color, applyLut(color), uLutIntensity);
                }
                float maskAlpha = evalMask(vScreenUv);
                float cornerAlpha = 1.0;
                if (uCornerRadius > 0.001) {
                    vec2 roundedPoint = abs(vTexCoord - 0.5) - vec2(0.5 - uCornerRadius);
                    float roundedDistance = length(max(roundedPoint, 0.0)) + min(max(roundedPoint.x, roundedPoint.y), 0.0) - uCornerRadius;
                    cornerAlpha = 1.0 - smoothstep(-0.002, 0.002, roundedDistance);
                }
                gl_FragColor = vec4(clamp(color, 0.0, 1.0), source.a * uOpacity * maskAlpha * chromaAlpha * cornerAlpha);
            }
            """.trimIndent()
        )
        val program = GLES20.glCreateProgram()
        check(program != 0) { "Unable to create the external texture shader program" }
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        check(linkStatus[0] == GLES20.GL_TRUE) {
            val message = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            "Unable to link the external texture shader: $message"
        }
        return program
    }

    private fun drawActiveClip(
        active: ActiveVideoClip,
        target: AndroidDecodedFrameTarget,
        activeLuts: Map<LutFilter, CubeLutData>,
        outputWidth: Int,
        outputHeight: Int,
        cropMode: CropMode
    ) {
        val transform = evaluateKeyframes.evaluate(
            active.clip.keyframes,
            active.timelineOffsetMs,
            active.clip.baseTransform()
        )
        drawExternalTexture(
            target = target,
            offsetXNorm = transform.offsetXNorm,
            offsetYNorm = transform.offsetYNorm,
            scale = transform.scale,
            rotationDeg = transform.rotationDeg,
            opacity = transform.opacity,
            colorGrade = active.clip.colorGrade,
            lutFilter = active.clip.lutFilter,
            lutData = activeLuts[active.clip.lutFilter],
            lutIntensity = active.clip.lutIntensity,
            mask = active.clip.mask,
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            cropMode = cropMode,
            effects = active.clip.effects,
            chromaKey = active.clip.chromaKey,
            cornerRadiusNorm = 0f,
            effectTimeMs = active.timelineOffsetMs
        )
    }

    private fun ensureTransitionFbos(width: Int, height: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        if (transitionFboA != 0 && transitionFboB != 0 &&
            transitionFboWidth == w && transitionFboHeight == h
        ) {
            return
        }
        deleteTransitionFbos()
        val fbos = IntArray(2)
        val textures = IntArray(2)
        GLES20.glGenFramebuffers(2, fbos, 0)
        GLES20.glGenTextures(2, textures, 0)
        for (i in 0 until 2) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[i])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_RGBA,
                w,
                h,
                0,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                null
            )
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[i])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER,
                GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D,
                textures[i],
                0
            )
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        transitionFboA = fbos[0]
        transitionTexA = textures[0]
        transitionFboB = fbos[1]
        transitionTexB = textures[1]
        transitionFboWidth = w
        transitionFboHeight = h
    }

    private fun deleteTransitionFbos() {
        val fbos = intArrayOf(transitionFboA, transitionFboB).filter { it != 0 }.toIntArray()
        if (fbos.isNotEmpty()) {
            GLES20.glDeleteFramebuffers(fbos.size, fbos, 0)
        }
        val textures = intArrayOf(transitionTexA, transitionTexB).filter { it != 0 }.toIntArray()
        if (textures.isNotEmpty()) {
            GLES20.glDeleteTextures(textures.size, textures, 0)
        }
        transitionFboA = 0
        transitionTexA = 0
        transitionFboB = 0
        transitionTexB = 0
        transitionFboWidth = 0
        transitionFboHeight = 0
    }

    private fun drawTransitionComposite(
        outgoingTex: Int,
        incomingTex: Int,
        hasIncoming: Boolean,
        transId: Int,
        progress: Float,
        outputWidth: Int,
        outputHeight: Int,
        timeSec: Float
    ) {
        if (transitionProgram == 0) return
        GLES20.glUseProgram(transitionProgram)
        val positionLoc = GLES20.glGetAttribLocation(transitionProgram, "aPosition")
        val texCoordLoc = GLES20.glGetAttribLocation(transitionProgram, "aTexCoord")
        val outTexLoc = GLES20.glGetUniformLocation(transitionProgram, "uOutgoingTex")
        val inTexLoc = GLES20.glGetUniformLocation(transitionProgram, "uIncomingTex")
        val transIdLoc = GLES20.glGetUniformLocation(transitionProgram, "uTransId")
        val progressLoc = GLES20.glGetUniformLocation(transitionProgram, "uProgress")
        val hasInLoc = GLES20.glGetUniformLocation(transitionProgram, "uHasIncoming")
        val flipInLoc = GLES20.glGetUniformLocation(transitionProgram, "uFlipIncomingY")
        val resolutionLoc = GLES20.glGetUniformLocation(transitionProgram, "uResolution")
        val timeLoc = GLES20.glGetUniformLocation(transitionProgram, "uTime")

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(positionLoc)
        GLES20.glVertexAttribPointer(positionLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
        vertexBuffer.position(2)
        GLES20.glEnableVertexAttribArray(texCoordLoc)
        GLES20.glVertexAttribPointer(texCoordLoc, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outgoingTex)
        GLES20.glUniform1i(outTexLoc, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (hasIncoming) incomingTex else outgoingTex)
        GLES20.glUniform1i(inTexLoc, 1)

        GLES20.glUniform1i(transIdLoc, transId)
        GLES20.glUniform1f(progressLoc, progress.coerceIn(0f, 1f))
        GLES20.glUniform1i(hasInLoc, if (hasIncoming) 1 else 0)
        GLES20.glUniform1i(flipInLoc, 0)
        GLES20.glUniform2f(resolutionLoc, outputWidth.toFloat(), outputHeight.toFloat())
        GLES20.glUniform1f(timeLoc, timeSec)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionLoc)
        GLES20.glDisableVertexAttribArray(texCoordLoc)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    private fun createTransitionCompositeProgram(): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, AndroidTransitionGlsl.COMPOSITE_VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, AndroidTransitionGlsl.COMPOSITE_FRAGMENT_SHADER)
        val program = GLES20.glCreateProgram()
        check(program != 0) { "Unable to create the transition composite shader program" }
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        check(linkStatus[0] == GLES20.GL_TRUE) {
            val message = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            "Unable to link the transition composite shader: $message"
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        check(shader != 0) { "Unable to allocate OpenGL shader" }
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)
        if (compileStatus[0] != GLES20.GL_TRUE) {
            val message = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            error("Unable to compile OpenGL shader: $message")
        }
        return shader
    }

    private companion object {
        const val DEFAULT_TEXT_CANVAS_WIDTH = 1080
        const val MAX_LUT_SIZE = 32
    }

    private fun ensureInitialized() {
        check(initialized && !released) { "Initialize the EGL renderer before using it" }
    }

    private fun makeCurrent(surface: EGLSurface) {
        check(EGL14.eglMakeCurrent(display, surface, surface, eglContext)) {
            "Unable to make EGL surface current: ${eglError()}"
        }
    }

    private fun eglError(): String = "EGL error 0x${EGL14.eglGetError().toString(16)}"
}

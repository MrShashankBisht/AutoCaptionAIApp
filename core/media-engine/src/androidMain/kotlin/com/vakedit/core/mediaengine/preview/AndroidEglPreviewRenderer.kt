package com.vakedit.core.mediaengine.preview

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES11Ext
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.Surface
import com.vakedit.core.mediaengine.timeline.TimelineFramePlan
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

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
    private val outputRegistry: AndroidPreviewOutputRegistry
) : GpuPreviewRenderer {

    private val glDispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "VakEdit-Preview-GL").apply { isDaemon = true }
        }.asCoroutineDispatcher()

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private val windowSurfaces = mutableMapOf<String, EGLSurface>()
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private val decoderTargets = mutableMapOf<Long, AndroidDecodedFrameTarget>()
    private val nextDecoderToken = AtomicLong(1L)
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

        context = EGL14.eglCreateContext(
            display,
            config,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0
        )
        check(context != EGL14.EGL_NO_CONTEXT) {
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
            { target.frameAvailable.set(true) },
            Handler(Looper.getMainLooper())
        )
        decoderTargets[target.token] = target
        target
    }

    suspend fun destroyDecoderTarget(token: Long) = withContext(glDispatcher) {
        val target = decoderTargets.remove(token) ?: return@withContext
        makeCurrent(pbufferSurface)
        GLES20.glDeleteTextures(1, intArrayOf(target.textureId), 0)
        target.release()
    }

    override suspend fun attachOutput(output: PreviewOutputHandle) = withContext(glDispatcher) {
        ensureInitialized()
        check(output.id !in windowSurfaces) { "Output '${output.id}' is already attached" }
        val androidSurface = outputRegistry.find(output.id)
            ?: error("No Android Surface registered for output '${output.id}'")
        check(androidSurface.isValid) { "Output Surface '${output.id}' is no longer valid" }

        val eglSurface = EGL14.eglCreateWindowSurface(
            display,
            checkNotNull(config),
            androidSurface,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
        check(eglSurface != EGL14.EGL_NO_SURFACE) {
            "Unable to create EGL window surface for '${output.id}': ${eglError()}"
        }
        windowSurfaces[output.id] = eglSurface
        makeCurrent(eglSurface)
        GLES20.glViewport(0, 0, output.widthPx, output.heightPx)
        GLES20.glClearColor(0.035f, 0.035f, 0.045f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        check(EGL14.eglSwapBuffers(display, eglSurface)) {
            "Unable to present the initial EGL frame: ${eglError()}"
        }
    }

    override suspend fun detachOutput(outputId: String) = withContext(glDispatcher) {
        val eglSurface = windowSurfaces.remove(outputId) ?: return@withContext
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context
            )
            EGL14.eglDestroySurface(display, eglSurface)
        }
    }

    override suspend fun render(
        plan: TimelineFramePlan,
        decodedFrames: Map<String, DecodedVideoFrame>
    ) = withContext(glDispatcher) {
        ensureInitialized()
        // Consume newly decoded frames on the GL thread. Drawing is added in the compositor stage.
        decodedFrames.values.forEach { frame ->
            decoderTargets[frame.token]?.let { target ->
                if (target.frameAvailable.compareAndSet(true, false)) {
                    makeCurrent(pbufferSurface)
                    target.surfaceTexture.updateTexImage()
                }
            }
        }
        windowSurfaces.values.forEach { eglSurface ->
            makeCurrent(eglSurface)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            check(EGL14.eglSwapBuffers(display, eglSurface)) {
                "Unable to present an EGL frame: ${eglError()}"
            }
        }
    }

    override suspend fun release() {
        if (released) return
        withContext(glDispatcher) {
            if (released) return@withContext
            windowSurfaces.values.forEach { surface ->
                EGL14.eglMakeCurrent(
                    display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context
                )
                EGL14.eglDestroySurface(display, surface)
            }
            windowSurfaces.clear()
            decoderTargets.values.forEach { target ->
                GLES20.glDeleteTextures(1, intArrayOf(target.textureId), 0)
                target.release()
            }
            decoderTargets.clear()
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(display, pbufferSurface)
                pbufferSurface = EGL14.EGL_NO_SURFACE
            }

            if (display != EGL14.EGL_NO_DISPLAY) {
                if (context != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, context)
                }
                EGL14.eglTerminate(display)
            }
            display = EGL14.EGL_NO_DISPLAY
            context = EGL14.EGL_NO_CONTEXT
            config = null
            initialized = false
            released = true
        }
        glDispatcher.close()
    }

    private fun ensureInitialized() {
        check(initialized && !released) { "Initialize the EGL renderer before using it" }
    }

    private fun makeCurrent(surface: EGLSurface) {
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) {
            "Unable to make EGL surface current: ${eglError()}"
        }
    }

    private fun eglError(): String = "EGL error 0x${EGL14.eglGetError().toString(16)}"
}

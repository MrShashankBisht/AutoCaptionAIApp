package com.vakedit.core.mediaengine.preview

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.view.Surface
import com.vakedit.core.mediaengine.timeline.TimelineFramePlan
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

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
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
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
        initialized = true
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
        // Keep rendering serialized on the GL thread while decoder and shader stages are added.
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

package com.vakedit.core.mediaengine.lut

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.asset.byteArrayToUint8
import com.vakedit.core.mediaengine.asset.uint8ToByteArray
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.js.JsAny
import kotlin.js.JsBoolean
import kotlin.js.JsNumber
import kotlin.js.toInt
import kotlin.math.roundToInt

/**
 * Offscreen **WebGL2** 3D-texture LUT shader pipeline for real-time `.cube` color grading
 * and aspect-ratio Crop/Fit rendering in the browser (`wasmJsMain`).
 *
 * Uses `sampler3D` (`texImage3D` with `GL_RGB8`) when WebGL2 is active, with automatic
 * 2D `<canvas>` fallback in environments without WebGL2.
 */
class WebGl2LutRenderer(
    private val assetResolver: OfflineAssetResolver,
    private val cubeLutParser: CubeLutParser = CubeLutParser()
) {
    private val lutCache = mutableMapOf<LutFilter, CubeLutData>()
    private val uploadedLutKeys = mutableSetOf<String>()
    private var rendererHandle: JsAny? = null

    suspend fun ensureLutLoaded(filter: LutFilter): CubeLutData? {
        if (filter == LutFilter.NONE) return null
        lutCache[filter]?.let { return it }
        val parsed = filter.cubeAssetPath?.let { path ->
            assetResolver.readAssetBytes(path)?.decodeToString()?.let { text ->
                cubeLutParser.parse(text, fallbackTitle = filter.displayName).getOrNull()
            }
        } ?: cubeLutParser.createFallbackPreset(filter)
        lutCache[filter] = parsed
        return parsed
    }

    /**
     * Renders [videoElement] through the WebGL2 `.cube` 3D LUT shader onto an offscreen canvas
     * sized `targetW x targetH`, returning a Compose [ImageBitmap] (or `null` if frame not ready).
     */
    suspend fun renderVideoToBitmap(
        videoElement: JsAny,
        filter: LutFilter,
        intensity: Float,
        cropModeIsCrop: Boolean,
        targetW: Int,
        targetH: Int
    ): ImageBitmap? {
        val lut = ensureLutLoaded(filter)
        val handle = rendererHandle ?: createWebGl2RendererJs().also { rendererHandle = it }
        if (lut != null && filter.id !in uploadedLutKeys) {
            val rgbBytes = ByteArray(lut.size * lut.size * lut.size * 3) { i ->
                (lut.rgbData[i].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
            }
            uploadLut3dJs(handle, filter.id, lut.size, byteArrayToUint8(rgbBytes))
            uploadedLutKeys.add(filter.id)
        }

        val ok = renderFrameToCanvasJs(
            handle = handle,
            video = videoElement,
            lutKey = if (lut != null) filter.id else "",
            intensity = if (lut != null) intensity.coerceIn(0f, 1f) else 0f,
            cropMode = cropModeIsCrop,
            width = targetW,
            height = targetH
        ).toBoolean()
        if (!ok) return null

        val rgbaUint8 = readCanvasRgbaJs(handle, targetW, targetH) ?: return null
        return rgbaBytesToImageBitmap(rgbaUint8, targetW, targetH)
    }

    fun canvasToImageBitmap(canvas: JsAny, targetW: Int, targetH: Int): ImageBitmap? {
        val rgbaUint8 = readDomCanvasRgbaJs(canvas, targetW, targetH) ?: return null
        return rgbaBytesToImageBitmap(rgbaUint8, targetW, targetH)
    }

    private fun rgbaBytesToImageBitmap(rgbaUint8: JsAny, targetW: Int, targetH: Int): ImageBitmap? {
        val rgbaBytes = uint8ToByteArray(rgbaUint8)
        if (rgbaBytes.size < targetW * targetH * 4) return null

        val info = ImageInfo(targetW, targetH, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
        val img = Image.makeRaster(info, rgbaBytes, targetW * 4)
        return try {
            img.toComposeImageBitmap()
        } finally {
            img.close()
        }
    }

    /**
     * Exposes the underlying offscreen `<canvas>` DOM element after rendering a frame so
     * [WebVideoExporter] can feed it directly to `VideoFrame(canvas, { timestamp })` with zero pixel copy.
     */
    suspend fun renderVideoToCanvas(
        videoElement: JsAny,
        filter: LutFilter,
        intensity: Float,
        cropModeIsCrop: Boolean,
        targetW: Int,
        targetH: Int
    ): JsAny? {
        val lut = ensureLutLoaded(filter)
        val handle = rendererHandle ?: createWebGl2RendererJs().also { rendererHandle = it }
        if (lut != null && filter.id !in uploadedLutKeys) {
            val rgbBytes = ByteArray(lut.size * lut.size * lut.size * 3) { i ->
                (lut.rgbData[i].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
            }
            uploadLut3dJs(handle, filter.id, lut.size, byteArrayToUint8(rgbBytes))
            uploadedLutKeys.add(filter.id)
        }
        val ok = renderFrameToCanvasJs(
            handle = handle,
            video = videoElement,
            lutKey = if (lut != null) filter.id else "",
            intensity = if (lut != null) intensity.coerceIn(0f, 1f) else 0f,
            cropMode = cropModeIsCrop,
            width = targetW,
            height = targetH
        ).toBoolean()
        return if (ok) getRendererCanvasJs(handle) else null
    }

    fun release() {
        rendererHandle?.let { releaseRendererJs(it) }
        rendererHandle = null
        uploadedLutKeys.clear()
    }
}

private fun createWebGl2RendererJs(): JsAny = js(
    """
    (() => {
        const canvas = document.createElement('canvas');
        const gl = canvas.getContext('webgl2', { preserveDrawingBuffer: true, premultipliedAlpha: false });
        if (!gl) {
            return { canvas, gl: null, ctx2d: canvas.getContext('2d'), luts: {} };
        }
        const vsSrc = `#version 300 es
            in vec2 a_pos;
            in vec2 a_uv;
            out vec2 v_uv;
            void main() {
                gl_Position = vec4(a_pos, 0.0, 1.0);
                v_uv = a_uv;
            }`;
        const fsSrc = `#version 300 es
            precision highp float;
            precision highp sampler3D;
            uniform sampler2D u_video;
            uniform sampler3D u_lut;
            uniform float u_intensity;
            uniform float u_hasLut;
            uniform float u_lutSize;
            in vec2 v_uv;
            out vec4 outColor;
            void main() {
                vec4 src = texture(u_video, v_uv);
                if (u_hasLut > 0.5 && u_intensity > 0.001) {
                    float scale = (u_lutSize - 1.0) / u_lutSize;
                    float offset = 0.5 / u_lutSize;
                    vec3 graded = texture(u_lut, src.rgb * scale + offset).rgb;
                    outColor = vec4(mix(src.rgb, graded, u_intensity), src.a);
                } else {
                    outColor = src;
                }
            }`;
        function compile(type, src) {
            const s = gl.createShader(type);
            gl.shaderSource(s, src);
            gl.compileShader(s);
            return s;
        }
        const prog = gl.createProgram();
        gl.attachShader(prog, compile(gl.VERTEX_SHADER, vsSrc));
        gl.attachShader(prog, compile(gl.FRAGMENT_SHADER, fsSrc));
        gl.linkProgram(prog);
        gl.useProgram(prog);

        const posBuf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, posBuf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([
            -1, -1,  1, -1,  -1, 1,
            -1,  1,  1, -1,   1, 1
        ]), gl.STATIC_DRAW);
        const posLoc = gl.getAttribLocation(prog, 'a_pos');
        gl.enableVertexAttribArray(posLoc);
        gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);

        const uvBuf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, uvBuf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([
            0, 1,  1, 1,  0, 0,
            0, 0,  1, 1,  1, 0
        ]), gl.STATIC_DRAW);
        const uvLoc = gl.getAttribLocation(prog, 'a_uv');
        gl.enableVertexAttribArray(uvLoc);
        gl.vertexAttribPointer(uvLoc, 2, gl.FLOAT, false, 0, 0);

        const videoTex = gl.createTexture();
        gl.bindTexture(gl.TEXTURE_2D, videoTex);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);

        // Fallback 2x2x2 identity 3D texture
        const idTex = gl.createTexture();
        gl.bindTexture(gl.TEXTURE_3D, idTex);
        gl.texImage3D(gl.TEXTURE_3D, 0, gl.RGB8, 2, 2, 2, 0, gl.RGB, gl.UNSIGNED_BYTE, new Uint8Array([
            0,0,0, 255,0,0, 0,255,0, 255,255,0,
            0,0,255, 255,0,255, 0,255,255, 255,255,255
        ]));
        gl.texParameteri(gl.TEXTURE_3D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_3D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);

        return {
            canvas, gl, prog, posBuf, uvBuf, videoTex, idTex,
            luts: {},
            uVideo: gl.getUniformLocation(prog, 'u_video'),
            uLut: gl.getUniformLocation(prog, 'u_lut'),
            uIntensity: gl.getUniformLocation(prog, 'u_intensity'),
            uHasLut: gl.getUniformLocation(prog, 'u_hasLut'),
            uLutSize: gl.getUniformLocation(prog, 'u_lutSize'),
            pixelBuf: null
        };
    })()
    """
)

private fun uploadLut3dJs(handle: JsAny, key: String, size: Int, rgbUint8: JsAny): Unit = js(
    """
    (() => {
        const gl = handle.gl;
        if (!gl) return;
        const tex = gl.createTexture();
        gl.bindTexture(gl.TEXTURE_3D, tex);
        gl.texParameteri(gl.TEXTURE_3D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_3D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_3D, gl.TEXTURE_WRAP_R, gl.CLAMP_TO_EDGE);
        gl.texParameteri(gl.TEXTURE_3D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
        gl.texParameteri(gl.TEXTURE_3D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
        gl.texImage3D(gl.TEXTURE_3D, 0, gl.RGB8, size, size, size, 0, gl.RGB, gl.UNSIGNED_BYTE, rgbUint8);
        handle.luts[key] = { tex, size };
    })()
    """
)

private fun renderFrameToCanvasJs(
    handle: JsAny,
    video: JsAny,
    lutKey: String,
    intensity: Float,
    cropMode: Boolean,
    width: Int,
    height: Int
): JsBoolean = js(
    """
    (() => {
        if (!video || video.readyState < 2 || !video.videoWidth || !video.videoHeight) return false;
        const canvas = handle.canvas;
        if (canvas.width !== width) canvas.width = width;
        if (canvas.height !== height) canvas.height = height;

        const vw = video.videoWidth;
        const vh = video.videoHeight;
        const srcRatio = vw / vh;
        const dstRatio = width / height;
        let xScale = 1.0, yScale = 1.0;
        if (cropMode) {
            if (srcRatio > dstRatio) xScale = dstRatio / srcRatio;
            else yScale = srcRatio / dstRatio;
        } else {
            if (srcRatio > dstRatio) yScale = dstRatio / srcRatio;
            else xScale = srcRatio / dstRatio;
        }

        const gl = handle.gl;
        if (!gl) {
            const ctx = handle.ctx2d;
            if (!ctx) return false;
            ctx.fillStyle = '#000';
            ctx.fillRect(0, 0, width, height);
            const drawW = cropMode ? Math.max(width, height * srcRatio) : Math.min(width, height * srcRatio);
            const drawH = drawW / srcRatio;
            ctx.drawImage(video, (width - drawW) / 2, (height - drawH) / 2, drawW, drawH);
            return true;
        }

        gl.viewport(0, 0, width, height);
        gl.clearColor(0, 0, 0, 1);
        gl.clear(gl.COLOR_BUFFER_BIT);
        gl.useProgram(handle.prog);

        // Update vertex positions for Crop/Fit framing
        const px = cropMode ? 1.0 : xScale;
        const py = cropMode ? 1.0 : yScale;
        const ux = cropMode ? (1.0 - xScale) * 0.5 : 0.0;
        const uy = cropMode ? (1.0 - yScale) * 0.5 : 0.0;
        const u1 = 1.0 - ux;
        const v1 = 1.0 - uy;

        gl.bindBuffer(gl.ARRAY_BUFFER, handle.posBuf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([
            -px, -py,  px, -py,  -px, py,
            -px,  py,  px, -py,   px, py
        ]), gl.DYNAMIC_DRAW);

        // Note: WebGL readPixels is bottom-up, so flip V vertically for top-down ImageBitmap
        gl.bindBuffer(gl.ARRAY_BUFFER, handle.uvBuf);
        gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([
            ux, uy,  u1, uy,  ux, v1,
            ux, v1,  u1, uy,  u1, v1
        ]), gl.DYNAMIC_DRAW);

        gl.activeTexture(gl.TEXTURE0);
        gl.bindTexture(gl.TEXTURE_2D, handle.videoTex);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, video);
        gl.uniform1i(handle.uVideo, 0);

        const lutEntry = lutKey ? handle.luts[lutKey] : null;
        gl.activeTexture(gl.TEXTURE1);
        gl.bindTexture(gl.TEXTURE_3D, lutEntry ? lutEntry.tex : handle.idTex);
        gl.uniform1i(handle.uLut, 1);
        gl.uniform1f(handle.uHasLut, lutEntry ? 1.0 : 0.0);
        gl.uniform1f(handle.uLutSize, lutEntry ? lutEntry.size : 2.0);
        gl.uniform1f(handle.uIntensity, intensity);

        gl.drawArrays(gl.TRIANGLES, 0, 6);
        return true;
    })()
    """
)

private fun readCanvasRgbaJs(handle: JsAny, width: Int, height: Int): JsAny? = js(
    """
    (() => {
        const gl = handle.gl;
        if (gl) {
            const needed = width * height * 4;
            if (!handle.pixelBuf || handle.pixelBuf.length !== needed) {
                handle.pixelBuf = new Uint8Array(needed);
            }
            gl.readPixels(0, 0, width, height, gl.RGBA, gl.UNSIGNED_BYTE, handle.pixelBuf);
            return handle.pixelBuf;
        }
        const ctx = handle.ctx2d;
        if (!ctx) return null;
        return new Uint8Array(ctx.getImageData(0, 0, width, height).data.buffer);
    })()
    """
)

private fun readDomCanvasRgbaJs(canvas: JsAny, width: Int, height: Int): JsAny? = js(
    """
    (() => {
        const ctx = canvas.getContext('2d');
        if (!ctx) return null;
        return new Uint8Array(ctx.getImageData(0, 0, width, height).data.buffer);
    })()
    """
)

private fun getRendererCanvasJs(handle: JsAny): JsAny = js("handle.canvas")

private fun releaseRendererJs(handle: JsAny): Unit = js(
    """
    (() => {
        const gl = handle.gl;
        if (!gl) return;
        Object.values(handle.luts || {}).forEach(e => gl.deleteTexture(e.tex));
        if (handle.videoTex) gl.deleteTexture(handle.videoTex);
        if (handle.idTex) gl.deleteTexture(handle.idTex);
        if (handle.posBuf) gl.deleteBuffer(handle.posBuf);
        if (handle.uvBuf) gl.deleteBuffer(handle.uvBuf);
        if (handle.prog) gl.deleteProgram(handle.prog);
    })()
    """
)

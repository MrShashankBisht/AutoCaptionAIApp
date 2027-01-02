package com.vakedit.core.mediaengine.lut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.opengl.GLES20
import android.opengl.GLUtils
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.TransitionType

/**
 * Pre-computed transition window for Media3 [Transformer] global composition effects,
 * carrying a framed bitmap of the incoming clip's start frame so true A -> B transitions
 * execute in GL across sequential [EditedMediaItem] cuts.
 */
internal data class ExportTransitionCut(
    val windowStartUs: Long,
    val cutUs: Long,
    val windowEndUs: Long,
    val transition: ClipTransition,
    val incomingStartBitmap: Bitmap?
)

/**
 * Global composition [GlEffect] executing [AndroidTransitionGlsl] across adjacent clip cuts in
 * Media3 Transformer export.
 */
@OptIn(UnstableApi::class)
internal class AndroidExportTransitionGlEffect(
    private val cuts: List<ExportTransitionCut>
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        ExportTransitionShaderProgram(useHdr = useHdr, cuts = cuts)

    companion object {
        fun frameBitmapToExportCanvas(
            source: Bitmap,
            targetWidth: Int,
            targetHeight: Int,
            cropMode: CropMode
        ): Bitmap {
            val outW = targetWidth.coerceAtLeast(2)
            val outH = targetHeight.coerceAtLeast(2)
            val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)
            canvas.drawColor(Color.BLACK)

            val srcW = source.width.toFloat().coerceAtLeast(1f)
            val srcH = source.height.toFloat().coerceAtLeast(1f)
            val scale = if (cropMode == CropMode.CROP) {
                maxOf(outW / srcW, outH / srcH)
            } else {
                minOf(outW / srcW, outH / srcH)
            }
            val drawnW = srcW * scale
            val drawnH = srcH * scale
            val left = (outW - drawnW) * 0.5f
            val top = (outH - drawnH) * 0.5f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(source, null, RectF(left, top, left + drawnW, top + drawnH), paint)
            return result
        }
    }
}

@OptIn(UnstableApi::class)
private class ExportTransitionShaderProgram(
    useHdr: Boolean,
    private val cuts: List<ExportTransitionCut>
) : BaseGlShaderProgram(useHdr, 1) {

    private var glProgram: GlProgram? = null
    private var inputWidth = 1
    private var inputHeight = 1
    private var captureFbo = 0
    private var captureTex = 0
    private var hasCapturedOutgoing = false
    private val incomingTextures = mutableMapOf<Int, Int>()

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        return Size(this.inputWidth, this.inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: GlProgram(
            AndroidTransitionGlsl.MEDIA3_VERTEX_SHADER,
            AndroidTransitionGlsl.COMPOSITE_FRAGMENT_SHADER
        ).also {
            it.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram = it
        }

        val cutIndex = cuts.indexOfFirst { presentationTimeUs in it.windowStartUs..it.windowEndUs }
        val nearPreCutWindow = if (cutIndex < 0) {
            cuts.indexOfFirst { cut ->
                presentationTimeUs < cut.cutUs &&
                    (cut.cutUs - presentationTimeUs) <= PRE_CUT_CAPTURE_MARGIN_US
            }
        } else {
            -1
        }
        val cutForCapture = if (cutIndex >= 0) cuts[cutIndex] else nearPreCutWindow.takeIf { it >= 0 }?.let { cuts[it] }

        // Save Media3's currently bound destination FBO before copying outgoing frames.
        val prevFbo = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, prevFbo, 0)

        try {
            if (cutForCapture != null && presentationTimeUs < cutForCapture.cutUs) {
                captureOutgoingFrame(program, inputTexId, prevFbo[0])
            }

            if (cutIndex >= 0 && cuts[cutIndex].transition.type != TransitionType.NONE) {
                val activeCut = cuts[cutIndex]
                val spanUs = (activeCut.windowEndUs - activeCut.windowStartUs).coerceAtLeast(1L)
                val rawProgress = ((presentationTimeUs - activeCut.windowStartUs).toFloat() / spanUs.toFloat())
                    .coerceIn(0f, 1f)
                val easedProgress = activeCut.transition.easedProgress(rawProgress)

                val isPreCut = presentationTimeUs < activeCut.cutUs
                if (isPreCut) {
                    val uploadedIncoming = getOrUploadIncomingTexture(cutIndex, activeCut.incomingStartBitmap)
                    val hasIn = uploadedIncoming != 0
                    drawCompositePass(
                        program = program,
                        outgoingTex = inputTexId,
                        incomingTex = if (hasIn) uploadedIncoming else inputTexId,
                        transId = activeCut.transition.type.shaderId,
                        progress = easedProgress,
                        hasIncoming = hasIn,
                        flipIncomingY = hasIn,
                        timeSec = presentationTimeUs / 1_000_000f
                    )
                } else {
                    val outgoingTex = if (hasCapturedOutgoing && captureTex != 0) captureTex else inputTexId
                    drawCompositePass(
                        program = program,
                        outgoingTex = outgoingTex,
                        incomingTex = inputTexId,
                        transId = activeCut.transition.type.shaderId,
                        progress = easedProgress,
                        hasIncoming = true,
                        flipIncomingY = false,
                        timeSec = presentationTimeUs / 1_000_000f
                    )
                }
            } else {
                drawCompositePass(
                    program = program,
                    outgoingTex = inputTexId,
                    incomingTex = inputTexId,
                    transId = 0,
                    progress = 0f,
                    hasIncoming = false,
                    flipIncomingY = false,
                    timeSec = presentationTimeUs / 1_000_000f
                )
            }
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun captureOutgoingFrame(program: GlProgram, inputTexId: Int, restoreFbo: Int) {
        ensureCaptureFbo(inputWidth, inputHeight)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, captureFbo)
        GLES20.glViewport(0, 0, inputWidth, inputHeight)
        drawCompositePass(
            program = program,
            outgoingTex = inputTexId,
            incomingTex = inputTexId,
            transId = 0,
            progress = 0f,
            hasIncoming = false,
            flipIncomingY = false,
            timeSec = 0f
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, restoreFbo)
        GLES20.glViewport(0, 0, inputWidth, inputHeight)
        hasCapturedOutgoing = true
    }

    private fun drawCompositePass(
        program: GlProgram,
        outgoingTex: Int,
        incomingTex: Int,
        transId: Int,
        progress: Float,
        hasIncoming: Boolean,
        flipIncomingY: Boolean,
        timeSec: Float
    ) {
        program.use()
        program.setSamplerTexIdUniform("uOutgoingTex", outgoingTex, 0)
        program.setSamplerTexIdUniform("uIncomingTex", incomingTex, 1)
        program.setIntUniform("uTransId", transId)
        program.setFloatUniform("uProgress", progress.coerceIn(0f, 1f))
        program.setIntUniform("uHasIncoming", if (hasIncoming) 1 else 0)
        program.setIntUniform("uFlipIncomingY", if (flipIncomingY) 1 else 0)
        program.setFloatsUniform("uResolution", floatArrayOf(inputWidth.toFloat(), inputHeight.toFloat()))
        program.setFloatUniform("uTime", timeSec)
        program.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun getOrUploadIncomingTexture(cutIndex: Int, bitmap: Bitmap?): Int {
        incomingTextures[cutIndex]?.let { return it }
        if (bitmap == null || bitmap.isRecycled) return 0
        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        if (texId == 0) return 0
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        incomingTextures[cutIndex] = texId
        return texId
    }

    private fun ensureCaptureFbo(width: Int, height: Int) {
        if (captureFbo != 0 && captureTex != 0) return
        val fbos = IntArray(1)
        val textures = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        GLES20.glGenTextures(1, textures, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            height,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            textures[0],
            0
        )
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        captureFbo = fbos[0]
        captureTex = textures[0]
    }

    override fun release() {
        super.release()
        runCatching { glProgram?.delete() }
        glProgram = null
        if (captureFbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(captureFbo), 0)
            captureFbo = 0
        }
        if (captureTex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(captureTex), 0)
            captureTex = 0
        }
        if (incomingTextures.isNotEmpty()) {
            val ids = incomingTextures.values.toIntArray()
            GLES20.glDeleteTextures(ids.size, ids, 0)
            incomingTextures.clear()
        }
        cuts.forEach { cut ->
            val bmp = cut.incomingStartBitmap
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }
    }

    private companion object {
        const val PRE_CUT_CAPTURE_MARGIN_US = 300_000L
    }
}

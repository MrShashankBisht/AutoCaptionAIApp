package com.vakedit.core.mediaengine.lut

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.vakedit.core.domain.model.ChromaKeyConfig
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.model.ProColorGrade
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoEffectInstance
import com.vakedit.core.domain.model.VideoEffectType
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import kotlin.math.cos
import kotlin.math.sin

/**
 * Unified Media3 [GlEffect] executing Pro Color Grading (Exposure, Contrast, Highlights/Shadows,
 * Temp/Tint, Saturation, Vibrance, Vignette, Lift/Gamma/Gain Color Wheels), Video Effects Library,
 * SDF Masks (Circle, Rectangle, Linear, Mirror, Star), Chroma Key, and Clip Transitions
 * identically in both real-time ExoPlayer preview and Media3 Transformer export.
 */
@OptIn(UnstableApi::class)
class AndroidProVideoGlEffect(
    private val colorGrade: ProColorGrade = ProColorGrade(),
    private val effects: List<VideoEffectInstance> = emptyList(),
    private val mask: LayerMask = LayerMask(),
    private val chromaKey: ChromaKeyConfig = ChromaKeyConfig(),
    private val transitionOut: ClipTransition = ClipTransition(),
    private val clipDurationUs: Long = 0L,
    private val opacity: Float = 1.0f,
    private val beforeAfterSplitX: Float = 1.0f
) : GlEffect {

    fun isNoOp(): Boolean =
        colorGrade.isIdentity() &&
            effects.isEmpty() &&
            mask.shape == MaskShape.NONE &&
            !chromaKey.enabled &&
            transitionOut.type == TransitionType.NONE &&
            opacity >= 0.999f &&
            beforeAfterSplitX >= 0.999f

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ProVideoShaderProgram(
            useHdr = useHdr,
            colorGrade = colorGrade,
            effects = effects,
            mask = mask,
            chromaKey = chromaKey,
            transitionOut = transitionOut,
            clipDurationUs = clipDurationUs,
            opacity = opacity,
            beforeAfterSplitX = beforeAfterSplitX
        )
    }
}

@OptIn(UnstableApi::class)
private class ProVideoShaderProgram(
    useHdr: Boolean,
    private val colorGrade: ProColorGrade,
    private val effects: List<VideoEffectInstance>,
    private val mask: LayerMask,
    private val chromaKey: ChromaKeyConfig,
    private val transitionOut: ClipTransition,
    private val clipDurationUs: Long,
    private val opacity: Float,
    private val beforeAfterSplitX: Float
) : BaseGlShaderProgram(useHdr, 1) {

    private var glProgram: GlProgram? = null
    private var inputWidth: Int = 1
    private var inputHeight: Int = 1
    private val evaluateMask = EvaluateMaskUseCase()

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).also {
            it.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram = it
        }

        val timeSec = (presentationTimeUs / 1_000_000.0).toFloat()

        // Transition progress at end of clip
        var transProgress = 0f
        if (transitionOut.type != TransitionType.NONE && clipDurationUs > 0L) {
            val transUs = (transitionOut.durationMs * 1_000L).coerceIn(100_000L, clipDurationUs)
            val startTransUs = (clipDurationUs - transUs).coerceAtLeast(0L)
            if (presentationTimeUs >= startTransUs) {
                val rawProgress = ((presentationTimeUs - startTransUs).toFloat() / transUs.toFloat()).coerceIn(0f, 1f)
                transProgress = transitionOut.easedProgress(rawProgress)
            }
        }

        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatUniform("uTime", timeSec)
            program.setFloatUniform("uOpacity", opacity)
            program.setFloatUniform("uSplitX", beforeAfterSplitX)

            // Color grading uniforms
            program.setFloatUniform("uExposure", colorGrade.exposure)
            program.setFloatUniform("uContrast", colorGrade.contrast)
            program.setFloatUniform("uHighlights", colorGrade.highlights)
            program.setFloatUniform("uShadows", colorGrade.shadows)
            program.setFloatUniform("uTemperature", colorGrade.temperature)
            program.setFloatUniform("uTint", colorGrade.tint)
            program.setFloatUniform("uSaturation", colorGrade.saturation)
            program.setFloatUniform("uVibrance", colorGrade.vibrance)
            program.setFloatUniform("uVignette", colorGrade.vignette)

            val w = colorGrade.colorWheels
            program.setFloatsUniform("uLift", floatArrayOf(w.liftR + w.liftLuma, w.liftG + w.liftLuma, w.liftB + w.liftLuma))
            program.setFloatsUniform("uGamma", floatArrayOf(w.gammaR + w.gammaLuma, w.gammaG + w.gammaLuma, w.gammaB + w.gammaLuma))
            program.setFloatsUniform("uGain", floatArrayOf(w.gainR + w.gainLuma, w.gainG + w.gainLuma, w.gainB + w.gainLuma))

            // Video FX intensities
            fun fxIntensity(type: VideoEffectType): Float =
                effects.firstOrNull { it.type == type }?.intensity ?: 0f

            val shakeAmt = maxOf(fxIntensity(VideoEffectType.CAMERA_SHAKE), fxIntensity(VideoEffectType.HANDHELD) * 0.6f)
            program.setFloatUniform("uShake", shakeAmt)
            program.setFloatUniform("uZoomShake", fxIntensity(VideoEffectType.ZOOM_SHAKE))
            program.setFloatUniform("uGrain", fxIntensity(VideoEffectType.FILM_GRAIN))
            program.setFloatUniform("uVhs", fxIntensity(VideoEffectType.VHS_RETRO))
            program.setFloatUniform("uLightLeak", fxIntensity(VideoEffectType.LIGHT_LEAKS))
            program.setFloatUniform("uChromatic", fxIntensity(VideoEffectType.CHROMATIC_ABERRATION))
            program.setFloatUniform("uBlur", maxOf(fxIntensity(VideoEffectType.BLUR), fxIntensity(VideoEffectType.BOKEH)))
            program.setFloatUniform("uGlow", maxOf(fxIntensity(VideoEffectType.GLOW), fxIntensity(VideoEffectType.EDGE_FLASH)))
            program.setFloatUniform("uGlitch", fxIntensity(VideoEffectType.GLITCH))

            // Mask uniforms (evaluated at current clip-relative time for MaskKeyframe animation)
            val evalMask = evaluateMask.evaluate(mask, (presentationTimeUs / 1_000L).coerceAtLeast(0L))
            program.setIntUniform("uMaskShape", evalMask.shape.shaderId)
            program.setFloatUniform("uMaskFeather", evalMask.feather.coerceIn(0.002f, 0.5f))
            program.setFloatUniform("uMaskScale", evalMask.scale.coerceIn(0.1f, 3.0f))
            program.setFloatsUniform(
                "uMaskScaleXY",
                floatArrayOf(evalMask.scaleX.coerceIn(0.1f, 3.0f), evalMask.scaleY.coerceIn(0.1f, 3.0f))
            )
            val rad = Math.toRadians(evalMask.rotationDeg.toDouble())
            program.setFloatsUniform("uMaskRot", floatArrayOf(cos(rad).toFloat(), sin(rad).toFloat()))
            program.setFloatsUniform("uMaskPos", floatArrayOf(evalMask.positionXNorm, evalMask.positionYNorm))
            program.setFloatUniform("uMaskCornerRadius", evalMask.cornerRadius.coerceIn(0f, 0.5f))
            program.setFloatsUniform("uAspectScale", AndroidMaskGlsl.aspectScaleFor(inputWidth, inputHeight))
            program.setIntUniform("uMaskInvert", if (evalMask.invert) 1 else 0)
            val customCount = evalMask.customPoints.size.coerceAtMost(LayerMask.MAX_CUSTOM_POINTS)
            program.setIntUniform("uCustomCount", customCount)
            val packed = AndroidMaskGlsl.packCustomPoints(evalMask.customPoints)
            for (i in 0 until 8) {
                program.setFloatsUniform("uCustomPack$i", packed[i])
            }

            // Chroma key uniforms
            program.setIntUniform("uChromaEnabled", if (chromaKey.enabled) 1 else 0)
            val kr = ((chromaKey.keyColorArgb shr 16) and 0xFF) / 255f
            val kg = ((chromaKey.keyColorArgb shr 8) and 0xFF) / 255f
            val kb = (chromaKey.keyColorArgb and 0xFF) / 255f
            program.setFloatsUniform("uChromaColor", floatArrayOf(kr, kg, kb))
            program.setFloatUniform("uChromaSim", chromaKey.similarity)
            program.setFloatUniform("uChromaEdge", chromaKey.edgeRefinement)
            program.setFloatUniform("uChromaSpill", chromaKey.spillSuppression)

            // Transition uniforms (always dispatch by stable shaderId 0..36)
            program.setIntUniform("uTransType", transitionOut.type.shaderId)
            program.setFloatUniform("uTransProgress", transProgress)

            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram?.delete() }
        glProgram = null
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            varying vec2 vMaskUv;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
                vMaskUv = vec2(aFramePosition.x * 0.5 + 0.5, 0.5 - aFramePosition.y * 0.5);
            }
        """

        private val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            varying vec2 vTexSamplingCoord;
            varying vec2 vMaskUv;

            uniform float uTime;
            uniform float uOpacity;
            uniform float uSplitX;

            uniform float uExposure;
            uniform float uContrast;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uSaturation;
            uniform float uVibrance;
            uniform float uVignette;
            uniform vec3 uLift;
            uniform vec3 uGamma;
            uniform vec3 uGain;

            uniform float uShake;
            uniform float uZoomShake;
            uniform float uGrain;
            uniform float uVhs;
            uniform float uLightLeak;
            uniform float uChromatic;
            uniform float uBlur;
            uniform float uGlow;
            uniform float uGlitch;

            ${AndroidMaskGlsl.UNIFORMS_GLSL}

            uniform int uChromaEnabled;
            uniform vec3 uChromaColor;
            uniform float uChromaSim;
            uniform float uChromaEdge;
            uniform float uChromaSpill;

            uniform int uTransType;
            uniform float uTransProgress;

            float rand(vec2 co) {
                return fract(sin(dot(co.xy, vec2(12.9898, 78.233))) * 43758.5453);
            }

            ${AndroidMaskGlsl.EVAL_MASK_GLSL}

            void main() {
                vec2 uv = vTexSamplingCoord;
                vec4 orig = texture2D(uTexSampler, uv);

                // Before/After split check
                if (uv.x > uSplitX) {
                    gl_FragColor = orig;
                    return;
                }

                // Shake & Zoom FX
                if (uShake > 0.001) {
                    uv.x += sin(uTime * 37.0) * 0.015 * uShake;
                    uv.y += cos(uTime * 43.0) * 0.015 * uShake;
                }
                if (uZoomShake > 0.001) {
                    float z = 1.0 + sin(uTime * 18.0) * 0.06 * uZoomShake;
                    uv = (uv - 0.5) / z + 0.5;
                }

                // Transition UV warps by stable shaderId (1..36)
                if (uTransProgress > 0.001) {
                    if (uTransType == 3) {
                        float z = 1.0 + uTransProgress * 0.9;
                        uv = (uv - 0.5) / z + 0.5;
                    } else if (uTransType == 4) {
                        float z = mix(1.0, 0.5, uTransProgress);
                        uv = (uv - 0.5) / z + 0.5;
                    } else if (uTransType == 7 || uTransType == 8 || uTransType == 27) {
                        uv.x += uTransProgress * (uTransType == 27 ? 0.85 : 0.75);
                    } else if (uTransType == 11) {
                        float ang = uTransProgress * 1.65;
                        vec2 d = uv - 0.5;
                        uv = vec2(d.x * cos(ang) - d.y * sin(ang), d.x * sin(ang) + d.y * cos(ang)) + 0.5;
                    } else if (uTransType == 25) {
                        uv.x += (rand(vec2(floor(uv.y * 24.0), uTime)) - 0.5) * 0.12 * uTransProgress;
                    } else if (uTransType == 28 || uTransType == 29) {
                        uv.x += sin(uTransProgress * 36.0) * 0.025 * sin(uTransProgress * 3.14159);
                    } else if (uTransType == 33) {
                        vec2 d = uv - 0.5;
                        float r = length(d);
                        uv += (r > 0.001 ? d / r : vec2(0.0)) * sin(r * 32.0 - uTransProgress * 16.0) * 0.025 * uTransProgress;
                    } else if (uTransType == 34) {
                        vec2 d = uv - 0.5;
                        float a = uTransProgress * 4.0 * smoothstep(0.75, 0.0, length(d));
                        uv = vec2(d.x * cos(a) - d.y * sin(a), d.x * sin(a) + d.y * cos(a)) + 0.5;
                    }
                }

                // Glitch FX
                if (uGlitch > 0.001) {
                    float band = step(0.85 - uGlitch * 0.3, rand(vec2(floor(uv.y * 20.0), floor(uTime * 15.0))));
                    uv.x += band * (rand(vec2(uTime, uv.y)) - 0.5) * 0.08 * uGlitch;
                }

                vec2 clampedUv = clamp(uv, 0.0, 1.0);
                vec4 tex = texture2D(uTexSampler, clampedUv);
                vec3 col = tex.rgb;

                // Chromatic Aberration / VHS
                float ca = uChromatic * 0.012 + uVhs * 0.008;
                if (ca > 0.0005) {
                    col.r = texture2D(uTexSampler, clamp(clampedUv + vec2(ca, 0.0), 0.0, 1.0)).r;
                    col.b = texture2D(uTexSampler, clamp(clampedUv - vec2(ca, 0.0), 0.0, 1.0)).b;
                }

                // Simple 4-tap Blur / Transition Blur
                float blurAmt = uBlur * 0.008 + ((uTransType == 9) ? uTransProgress * 0.012 : 0.0);
                if (blurAmt > 0.0005) {
                    vec3 b = texture2D(uTexSampler, clamp(clampedUv + vec2(blurAmt, 0.0), 0.0, 1.0)).rgb;
                    b += texture2D(uTexSampler, clamp(clampedUv - vec2(blurAmt, 0.0), 0.0, 1.0)).rgb;
                    b += texture2D(uTexSampler, clamp(clampedUv + vec2(0.0, blurAmt), 0.0, 1.0)).rgb;
                    b += texture2D(uTexSampler, clamp(clampedUv - vec2(0.0, blurAmt), 0.0, 1.0)).rgb;
                    col = mix(col, b * 0.25, 0.75);
                }

                // Pro Color Grading
                col *= pow(2.0, uExposure);
                col = (col - 0.5) * uContrast + 0.5;
                float luma = dot(col, vec3(0.299, 0.587, 0.114));
                col += uShadows * (1.0 - smoothstep(0.0, 0.5, luma)) * 0.35;
                col += uHighlights * smoothstep(0.5, 1.0, luma) * 0.35;
                col.r += uTemperature * 0.14;
                col.b -= uTemperature * 0.14;
                col.g += uTint * 0.12;

                // Lift / Gamma / Gain wheels
                col = col + uLift * (1.0 - col) * 0.4;
                col = pow(max(col, 0.0001), 1.0 / max(1.0 + uGamma * 0.6, 0.2));
                col = col * (1.0 + uGain * 0.5);

                // Saturation & Vibrance
                float lumaAfter = dot(col, vec3(0.299, 0.587, 0.114));
                float maxC = max(col.r, max(col.g, col.b));
                float minC = min(col.r, min(col.g, col.b));
                float satAmount = uSaturation + uVibrance * (1.0 - (maxC - minC)) * 0.5;
                col = mix(vec3(lumaAfter), col, max(satAmount, 0.0));

                // Glow / Light Leak / VHS / Grain / Vignette
                if (uGlow > 0.001) {
                    col += max(col - 0.65, 0.0) * uGlow * 0.8;
                }
                if (uLightLeak > 0.001) {
                    float leak = smoothstep(0.9, 0.1, length(clampedUv - vec2(0.15, 0.85)));
                    col += vec3(1.0, 0.45, 0.15) * leak * uLightLeak * 0.55;
                }
                if (uVhs > 0.001) {
                    float scan = sin(clampedUv.y * 420.0) * 0.06 * uVhs;
                    col -= scan;
                }
                if (uGrain > 0.001) {
                    float g = (rand(clampedUv * (1.0 + fract(uTime))) - 0.5) * 0.18 * uGrain;
                    col += g;
                }
                if (uVignette > 0.001) {
                    float dist = length(clampedUv - 0.5);
                    col *= 1.0 - smoothstep(0.35, 0.85, dist) * uVignette * 0.85;
                }

                // Chroma key
                float alpha = tex.a * uOpacity;
                if (uChromaEnabled == 1) {
                    float keyDist = distance(col, uChromaColor);
                    float keyMask = smoothstep(uChromaSim, uChromaSim + max(uChromaEdge, 0.02), keyDist);
                    alpha *= keyMask;
                    if (uChromaSpill > 0.001) {
                        float avgRb = (col.r + col.b) * 0.5;
                        if (col.g > avgRb) {
                            col.g = mix(col.g, avgRb, uChromaSpill * 0.65);
                        }
                    }
                }

                // SDF Mask
                if (uMaskShape > 0) {
                    float maskAlpha = evalMask(vMaskUv);
                    col *= maskAlpha;
                    alpha *= maskAlpha;
                }

                // Transition reveal / dip at end of clip
                if (uTransProgress > 0.001) {
                    if (uTransType == 2 || uTransType == 30 || uTransType == 31) {
                        vec3 flashCol = (uTransType == 2) ? vec3(1.0) : vec3(1.0, 0.62, 0.25);
                        col = mix(col, flashCol, uTransProgress);
                    } else if (uTransType == 9) {
                        col *= step(uTransProgress, clampedUv.x);
                    } else if (uTransType == 13) {
                        float r = length(clampedUv - 0.5);
                        col *= 1.0 - smoothstep((1.0 - uTransProgress) * 0.72 - 0.03, (1.0 - uTransProgress) * 0.72 + 0.03, r);
                    } else if (uTransType == 16 || uTransType == 17) {
                        float slat = fract(((uTransType == 16) ? clampedUv.y : clampedUv.x) * 8.0);
                        col *= step(uTransProgress, slat);
                    } else {
                        col *= (1.0 - uTransProgress);
                    }
                }

                gl_FragColor = vec4(clamp(col, 0.0, 1.0), clamp(alpha, 0.0, 1.0));
            }
        """
    }
}

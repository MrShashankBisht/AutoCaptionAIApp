package com.vakedit.core.mediaengine.lut

import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.TransitionType
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGAffineTransformConcat
import platform.CoreGraphics.CGAffineTransformMakeRotation
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGAffineTransformMakeTranslation
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIFilter
import platform.CoreImage.CIImage
import platform.CoreImage.filterWithName
import platform.Foundation.NSNumber
import platform.Foundation.numberWithDouble
import platform.Foundation.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/**
 * Shared CoreImage A -> B transition compositor supporting all 36 [TransitionType]
 * `shaderId`s (`Base` 1..12, `Matte` 13..24, `Effect` 25..36) for iOS live preview and export.
 */
@OptIn(ExperimentalForeignApi::class)
internal object IosTransitionCompositor {

    fun composite(
        outgoing: CIImage,
        incoming: CIImage?,
        transition: ClipTransition,
        easedProgress: Float
    ): CIImage {
        val p = easedProgress.coerceIn(0f, 1f).toDouble()
        val id = transition.type.shaderId
        if (id <= 0 || p <= 0.0005) return outgoing
        if (p >= 0.9995 && incoming != null) return incoming

        val extent = outgoing.extent
        val w = extent.useContents { size.width }.coerceAtLeast(1.0)
        val h = extent.useContents { size.height }.coerceAtLeast(1.0)
        val rect = CGRectMake(0.0, 0.0, w, h)
        val targetIn = incoming ?: CIImage.blackImage().imageByCroppingToRect(rect)
        val midSpike = sin(p * PI).coerceIn(0.0, 1.0)

        return when (id) {
            1 -> { // Black
                val black = CIImage.blackImage().imageByCroppingToRect(rect)
                if (incoming == null) {
                    dissolve(outgoing, black, p)
                } else if (p < 0.5) {
                    dissolve(outgoing, black, p * 2.0)
                } else {
                    dissolve(black, targetIn, (p - 0.5) * 2.0)
                }
            }
            2 -> { // White Flash
                val base = if (p < 0.5 || incoming == null) outgoing else targetIn
                val white = CIImage.whiteImage().imageByCroppingToRect(rect)
                dissolve(base, white, midSpike.pow(0.75))
            }
            3 -> { // Zoom 1
                val outZoomed = scaleCentered(outgoing, 1.0 + p * 0.9, w, h).imageByCroppingToRect(rect)
                val inZoomed = scaleCentered(targetIn, 0.62 + p * 0.38, w, h).imageByCroppingToRect(rect)
                dissolve(outZoomed, inZoomed, smoothstep(0.18, 0.82, p))
            }
            4 -> { // Zoom 2
                val outZoomed = scaleCentered(outgoing, (1.0 - p * 0.55).coerceAtLeast(0.2), w, h).imageByCroppingToRect(rect)
                val inZoomed = scaleCentered(targetIn, 1.85 - p * 0.85, w, h).imageByCroppingToRect(rect)
                dissolve(outZoomed, inZoomed, smoothstep(0.2, 0.8, p))
            }
            5, 6 -> dissolve(outgoing, targetIn, p)
            7 -> { // Slide Left
                val shiftA = outgoing.imageByApplyingTransform(CGAffineTransformMakeTranslation(-w * p * 0.25, 0.0))
                    .imageByCroppingToRect(rect)
                val shiftB = targetIn.imageByApplyingTransform(CGAffineTransformMakeTranslation(w * (1.0 - p), 0.0))
                    .imageByCroppingToRect(CGRectMake(w * (1.0 - p), 0.0, w * p, h))
                shiftB.imageByCompositingOverImage(shiftA)
            }
            8 -> { // Push
                val shiftA = outgoing.imageByApplyingTransform(CGAffineTransformMakeTranslation(w * p, 0.0))
                    .imageByCroppingToRect(rect)
                val shiftB = targetIn.imageByApplyingTransform(CGAffineTransformMakeTranslation(-w * (1.0 - p), 0.0))
                    .imageByCroppingToRect(rect)
                shiftB.imageByCompositingOverImage(shiftA).imageByCroppingToRect(rect)
            }
            9 -> { // Wipe
                val revealed = targetIn.imageByCroppingToRect(CGRectMake(0.0, 0.0, w * p, h))
                revealed.imageByCompositingOverImage(outgoing).imageByCroppingToRect(rect)
            }
            10 -> { // Blur
                val radius = midSpike * 18.0
                val blurA = gaussianBlur(outgoing, radius).imageByCroppingToRect(rect)
                val blurB = gaussianBlur(targetIn, radius).imageByCroppingToRect(rect)
                dissolve(blurA, blurB, smoothstep(0.15, 0.85, p))
            }
            11 -> { // Rotate 1
                val outRot = rotateScaleCentered(outgoing, 1.0 + p * 0.45, p * 1.65, w, h).imageByCroppingToRect(rect)
                val inRot = rotateScaleCentered(targetIn, 1.45 - p * 0.45, (p - 1.0) * 1.65, w, h).imageByCroppingToRect(rect)
                dissolve(outRot, inRot, smoothstep(0.22, 0.78, p))
            }
            12 -> { // Blink
                val openFraction = abs(p - 0.5) * 2.0
                val openH = h * openFraction
                val y = (h - openH) * 0.5
                val black = CIImage.blackImage().imageByCroppingToRect(rect)
                val strip = (if (p < 0.5 || incoming == null) outgoing else targetIn)
                    .imageByCroppingToRect(CGRectMake(0.0, y, w, openH))
                strip.imageByCompositingOverImage(black).imageByCroppingToRect(rect)
            }
            in 13..24 -> { // Matte category: CoreImage geometric crop & reveal / radial iris fallback
                when (id) {
                    15, 19 -> { // Box Split / Barn Door
                        val rw = w * p
                        val rh = if (id == 15) h * p else h
                        val reveal = targetIn.imageByCroppingToRect(CGRectMake((w - rw) * 0.5, (h - rh) * 0.5, rw, rh))
                        reveal.imageByCompositingOverImage(outgoing).imageByCroppingToRect(rect)
                    }
                    16 -> { // Blinds H
                        var acc = outgoing
                        val slatH = h / 8.0
                        for (i in 0 until 8) {
                            val strip = targetIn.imageByCroppingToRect(CGRectMake(0.0, i * slatH, w, slatH * p))
                            acc = strip.imageByCompositingOverImage(acc)
                        }
                        acc.imageByCroppingToRect(rect)
                    }
                    17 -> { // Blinds V
                        var acc = outgoing
                        val slatW = w / 8.0
                        for (i in 0 until 8) {
                            val strip = targetIn.imageByCroppingToRect(CGRectMake(i * slatW, 0.0, slatW * p, h))
                            acc = strip.imageByCompositingOverImage(acc)
                        }
                        acc.imageByCompositingOverImage(outgoing).imageByCroppingToRect(rect)
                    }
                    23 -> { // Paint Brush strips
                        var acc = outgoing
                        val sh = h / 7.0
                        for (i in 0 until 7) {
                            val sw = w * p
                            val x = if (i % 2 == 0) 0.0 else (w - sw)
                            val strip = targetIn.imageByCroppingToRect(CGRectMake(x, i * sh, sw, sh))
                            acc = strip.imageByCompositingOverImage(acc)
                        }
                        acc.imageByCroppingToRect(rect)
                    }
                    else -> { // Iris / Diamond / Clock / Grid / Ink / Starburst scaled center reveal + dissolve
                        val inZoom = scaleCentered(targetIn, (0.45 + p * 0.55).coerceIn(0.2, 1.0), w, h)
                            .imageByCroppingToRect(rect)
                        dissolve(outgoing, inZoom, p)
                    }
                }
            }
            27 -> { // Whip Pan
                val blurA = gaussianBlur(outgoing, midSpike * 14.0)
                    .imageByApplyingTransform(CGAffineTransformMakeTranslation(-w * p * 0.75, 0.0))
                    .imageByCroppingToRect(rect)
                val blurB = gaussianBlur(targetIn, midSpike * 14.0)
                    .imageByApplyingTransform(CGAffineTransformMakeTranslation(w * (1.0 - p) * 0.75, 0.0))
                    .imageByCroppingToRect(rect)
                dissolve(blurA, blurB, smoothstep(0.25, 0.75, p))
            }
            30, 31 -> { // Light Leak / Film Burn
                val warm = CIImage.whiteImage().imageByCroppingToRect(rect)
                val base = dissolve(outgoing, targetIn, smoothstep(0.2, 0.8, p))
                dissolve(base, warm, midSpike * 0.45)
            }
            32 -> { // Pixelate
                val scale = 1.0 + midSpike * 36.0
                val pixA = pixelate(outgoing, scale).imageByCroppingToRect(rect)
                val pixB = pixelate(targetIn, scale).imageByCroppingToRect(rect)
                dissolve(pixA, pixB, smoothstep(0.3, 0.7, p))
            }
            else -> { // Glitch, RGB Split, Shake, Ripple, Swirl, Zoom Blur, Prism
                val dx = if (id == 25 || id == 28 || id == 29) sin(p * 40.0) * w * 0.025 * midSpike else 0.0
                val rot = if (id == 34 || id == 36) sin(p * PI) * 0.35 else 0.0
                val zoom = if (id == 28 || id == 35 || id == 33) 1.0 + midSpike * 0.22 else 1.0
                val warpA = rotateScaleCentered(outgoing, zoom, rot, w, h)
                    .imageByApplyingTransform(CGAffineTransformMakeTranslation(dx, 0.0))
                    .imageByCroppingToRect(rect)
                val warpB = rotateScaleCentered(targetIn, zoom, -rot * 0.5, w, h)
                    .imageByApplyingTransform(CGAffineTransformMakeTranslation(-dx, 0.0))
                    .imageByCroppingToRect(rect)
                dissolve(warpA, warpB, smoothstep(0.25, 0.75, p))
            }
        }
    }

    private fun dissolve(a: CIImage, b: CIImage, t: Double): CIImage {
        val filter = CIFilter.filterWithName("CIDissolveTransition") ?: return if (t >= 0.5) b else a
        filter.setValue(a, forKey = "inputImage")
        filter.setValue(b, forKey = "inputTargetImage")
        filter.setValue(NSNumber.numberWithDouble(t.coerceIn(0.0, 1.0)), forKey = "inputTime")
        return filter.outputImage ?: if (t >= 0.5) b else a
    }

    private fun gaussianBlur(img: CIImage, radius: Double): CIImage {
        if (radius <= 0.1) return img
        val filter = CIFilter.filterWithName("CIGaussianBlur") ?: return img
        filter.setValue(img, forKey = "inputImage")
        filter.setValue(NSNumber.numberWithDouble(radius), forKey = "inputRadius")
        return filter.outputImage ?: img
    }

    private fun pixelate(img: CIImage, scale: Double): CIImage {
        if (scale <= 1.2) return img
        val filter = CIFilter.filterWithName("CIPixellate") ?: return img
        filter.setValue(img, forKey = "inputImage")
        filter.setValue(NSNumber.numberWithDouble(scale), forKey = "inputScale")
        return filter.outputImage ?: img
    }

    private fun scaleCentered(img: CIImage, scale: Double, w: Double, h: Double): CIImage =
        rotateScaleCentered(img, scale, 0.0, w, h)

    private fun rotateScaleCentered(img: CIImage, scale: Double, angleRad: Double, w: Double, h: Double): CIImage {
        val toOrigin = CGAffineTransformMakeTranslation(-w * 0.5, -h * 0.5)
        val scaled = CGAffineTransformMakeScale(scale, scale)
        val rotated = CGAffineTransformMakeRotation(angleRad)
        val back = CGAffineTransformMakeTranslation(w * 0.5, h * 0.5)
        val rs = CGAffineTransformConcat(scaled, rotated)
        val trs = CGAffineTransformConcat(toOrigin, rs)
        val full = CGAffineTransformConcat(trs, back)
        return img.imageByApplyingTransform(full)
    }

    private fun smoothstep(edge0: Double, edge1: Double, x: Double): Double {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.0001)).coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }
}

package com.vakedit.core.mediaengine.lut

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.asset.toNSData
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGAffineTransformMakeScale
import platform.CoreGraphics.CGAffineTransformMakeTranslation
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreImage.CIFilter
import platform.CoreImage.CIImage
import platform.CoreImage.filterWithName
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.Foundation.numberWithInt
import platform.Foundation.setValue
import platform.posix.memcpy

/**
 * Converts parsed `.cube` 3D LUTs into CoreImage `CIColorCubeWithColorSpace` [CIFilter]s
 * and applies aspect-ratio crop/fit framing transforms on [CIImage]s.
 */
@OptIn(ExperimentalForeignApi::class)
class IosCubeLutBuilder(
    private val assetResolver: OfflineAssetResolver,
    private val cubeLutParser: CubeLutParser = CubeLutParser()
) {
    private val parsedCache = mutableMapOf<LutFilter, CubeLutData>()

    suspend fun createColorCubeFilter(filter: LutFilter, intensity: Float): CIFilter? {
        if (filter == LutFilter.NONE || intensity <= 0.001f) return null
        val baseLut = loadLut(filter)
        val adjusted = baseLut.withIntensity(intensity)
        val cubeData = buildRgbaFloat32Data(adjusted)

        val ciFilter = CIFilter.filterWithName("CIColorCubeWithColorSpace")
            ?: CIFilter.filterWithName("CIColorCube")
            ?: return null

        ciFilter.setValue(NSNumber.numberWithInt(adjusted.size), forKey = "inputCubeDimension")
        ciFilter.setValue(cubeData, forKey = "inputCubeData")

        if (ciFilter.name == "CIColorCubeWithColorSpace") {
            val colorSpace = CGColorSpaceCreateDeviceRGB()
            val bridged = CFBridgingRelease(colorSpace)
            ciFilter.setValue(bridged, forKey = "inputColorSpace")
            // Note: CFBridgingRelease transfers ownership, no extra CGColorSpaceRelease needed
        }
        return ciFilter
    }

    fun applyAspectRatioTransform(
        sourceImage: CIImage,
        aspectRatio: AspectRatio,
        cropMode: CropMode
    ): CIImage {
        val targetRatio = aspectRatio.ratioValue ?: return sourceImage
        val extent = sourceImage.extent
        val srcW = extent.useContents { size.width }
        val srcH = extent.useContents { size.height }
        if (srcW <= 0.0 || srcH <= 0.0) return sourceImage

        val srcRatio = srcW / srcH
        return when (cropMode) {
            CropMode.CROP -> {
                val (cropW, cropH) = if (srcRatio > targetRatio) {
                    (srcH * targetRatio) to srcH
                } else {
                    srcW to (srcW / targetRatio)
                }
                val originX = extent.useContents { origin.x } + (srcW - cropW) / 2.0
                val originY = extent.useContents { origin.y } + (srcH - cropH) / 2.0
                sourceImage
                    .imageByCroppingToRect(CGRectMake(originX, originY, cropW, cropH))
                    .imageByApplyingTransform(CGAffineTransformMakeTranslation(-originX, -originY))
            }
            CropMode.FIT -> {
                val (canvasW, canvasH) = if (srcRatio > targetRatio) {
                    srcW to (srcW / targetRatio)
                } else {
                    (srcH * targetRatio) to srcH
                }
                val offsetX = (canvasW - srcW) / 2.0 - extent.useContents { origin.x }
                val offsetY = (canvasH - srcH) / 2.0 - extent.useContents { origin.y }
                val translated = sourceImage.imageByApplyingTransform(
                    CGAffineTransformMakeTranslation(offsetX, offsetY)
                )
                val blackBackground = CIImage.blackImage()
                    .imageByCroppingToRect(CGRectMake(0.0, 0.0, canvasW, canvasH))
                translated.imageByCompositingOverImage(blackBackground)
                    .imageByApplyingTransform(CGAffineTransformMakeScale(1.0, 1.0))
            }
        }
    }

    private suspend fun loadLut(filter: LutFilter): CubeLutData {
        parsedCache[filter]?.let { return it }
        val bytes = filter.cubeAssetPath?.let { assetResolver.readAssetBytes(it) }
        val parsed = bytes?.decodeToString()?.let { cubeLutParser.parse(it, filter.displayName).getOrNull() }
            ?: cubeLutParser.createFallbackPreset(filter)
        parsedCache[filter] = parsed
        return parsed
    }

    private fun buildRgbaFloat32Data(lut: CubeLutData): NSData {
        val count = lut.size * lut.size * lut.size
        val rgba = FloatArray(count * 4)
        var srcIdx = 0
        var dstIdx = 0
        for (i in 0 until count) {
            rgba[dstIdx] = lut.rgbData[srcIdx]
            rgba[dstIdx + 1] = lut.rgbData[srcIdx + 1]
            rgba[dstIdx + 2] = lut.rgbData[srcIdx + 2]
            rgba[dstIdx + 3] = 1.0f
            srcIdx += 3
            dstIdx += 4
        }
        val byteCount = rgba.size * 4
        val bytes = ByteArray(byteCount)
        bytes.usePinned { dstPinned ->
            rgba.usePinned { srcPinned ->
                memcpy(dstPinned.addressOf(0), srcPinned.addressOf(0), byteCount.toULong())
            }
        }
        return bytes.toNSData()
    }
}

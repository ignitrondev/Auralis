package com.ignitrondev.auralis.feature.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ForegroundDecontaminator {

    fun createDecontaminatedCutout(
        photo: Bitmap,
        alphaMatte: FloatArray,
        matteWidth: Int,
        matteHeight: Int,
    ): Bitmap {
        val photoW = photo.width
        val photoH = photo.height
        val matteSize = matteWidth * matteHeight
        if (photoW <= 0 || photoH <= 0 || matteWidth <= 0 || matteHeight <= 0 || alphaMatte.size < matteSize) {
            return Bitmap.createBitmap(max(1, photoW), max(1, photoH), Bitmap.Config.ARGB_8888)
        }

        val scaledPhoto = if (photoW == matteWidth && photoH == matteHeight) {
            photo
        } else {
            Bitmap.createScaledBitmap(photo, matteWidth, matteHeight, true)
        }
        val mattePixels = IntArray(matteSize)
        scaledPhoto.getPixels(mattePixels, 0, matteWidth, 0, 0, matteWidth, matteHeight)

        val estR = FloatArray(matteSize)
        val estG = FloatArray(matteSize)
        val estB = FloatArray(matteSize)
        estimateForegroundColors(
            pixels = mattePixels,
            alpha = alphaMatte,
            width = matteWidth,
            height = matteHeight,
            outR = estR,
            outG = estG,
            outB = estB,
        )

        val photoPixels = IntArray(photoW * photoH)
        photo.getPixels(photoPixels, 0, photoW, 0, 0, photoW, photoH)
        val outPixels = IntArray(photoW * photoH)

        val scaleX = if (photoW > 1) (matteWidth - 1).toFloat() / (photoW - 1).toFloat() else 0f
        val scaleY = if (photoH > 1) (matteHeight - 1).toFloat() / (photoH - 1).toFloat() else 0f

        for (y in 0 until photoH) {
            val fy = y * scaleY
            val y0 = fy.toInt().coerceIn(0, matteHeight - 1)
            val y1 = min(y0 + 1, matteHeight - 1)
            val wy = fy - y0
            val row0 = y0 * matteWidth
            val row1 = y1 * matteWidth
            val photoRow = y * photoW

            for (x in 0 until photoW) {
                val fx = x * scaleX
                val x0 = fx.toInt().coerceIn(0, matteWidth - 1)
                val x1 = min(x0 + 1, matteWidth - 1)
                val wx = fx - x0

                val a = bilinear(
                    alphaMatte[row0 + x0],
                    alphaMatte[row0 + x1],
                    alphaMatte[row1 + x0],
                    alphaMatte[row1 + x1],
                    wx,
                    wy,
                ).coerceIn(0f, 1f)

                val alphaInt = (a * 255f).roundToInt().coerceIn(0, 255)
                if (alphaInt == 0) {
                    outPixels[photoRow + x] = 0
                    continue
                }

                val src = photoPixels[photoRow + x]
                if (a >= 0.96f) {
                    outPixels[photoRow + x] = (alphaInt shl 24) or (src and 0x00FFFFFF)
                    continue
                }

                val fgR = bilinear(estR[row0 + x0], estR[row0 + x1], estR[row1 + x0], estR[row1 + x1], wx, wy)
                val fgG = bilinear(estG[row0 + x0], estG[row0 + x1], estG[row1 + x0], estG[row1 + x1], wx, wy)
                val fgB = bilinear(estB[row0 + x0], estB[row0 + x1], estB[row1 + x0], estB[row1 + x1], wx, wy)

                val srcR = ((src ushr 16) and 0xFF).toFloat()
                val srcG = ((src ushr 8) and 0xFF).toFloat()
                val srcB = (src and 0xFF).toFloat()

                val blend = smoothstep(0.62f, 0.96f, a)
                val finalR = (fgR + (srcR - fgR) * blend).roundToInt().coerceIn(0, 255)
                val finalG = (fgG + (srcG - fgG) * blend).roundToInt().coerceIn(0, 255)
                val finalB = (fgB + (srcB - fgB) * blend).roundToInt().coerceIn(0, 255)

                outPixels[photoRow + x] = Color.argb(alphaInt, finalR, finalG, finalB)
            }
        }

        val cutout = Bitmap.createBitmap(photoW, photoH, Bitmap.Config.ARGB_8888)
        cutout.setPixels(outPixels, 0, photoW, 0, 0, photoW, photoH)
        return cutout
    }

    internal fun estimateForegroundColors(
        pixels: IntArray,
        alpha: FloatArray,
        width: Int,
        height: Int,
        outR: FloatArray,
        outG: FloatArray,
        outB: FloatArray,
    ) {
        val count = width * height
        var rSum = FloatArray(count)
        var gSum = FloatArray(count)
        var bSum = FloatArray(count)
        var wSum = FloatArray(count)

        for (i in 0 until count) {
            val a = alpha[i].coerceIn(0f, 1f)
            val pixel = pixels[i]
            val r = ((pixel ushr 16) and 0xFF).toFloat()
            val g = ((pixel ushr 8) and 0xFF).toFloat()
            val b = (pixel and 0xFF).toFloat()
            val w = when {
                a >= 0.92f -> 1f
                a > 0.02f -> a * a * a
                else -> 0f
            }
            rSum[i] = r * w
            gSum[i] = g * w
            bSum[i] = b * w
            wSum[i] = w
        }

        var tmpR = FloatArray(count)
        var tmpG = FloatArray(count)
        var tmpB = FloatArray(count)
        var tmpW = FloatArray(count)

        repeat(4) {
            blurHorizontal(rSum, gSum, bSum, wSum, tmpR, tmpG, tmpB, tmpW, width, height, radius = 2)
            blurVertical(tmpR, tmpG, tmpB, tmpW, rSum, gSum, bSum, wSum, width, height, radius = 2)
            for (i in 0 until count) {
                if (alpha[i] >= 0.92f) {
                    val pixel = pixels[i]
                    rSum[i] = ((pixel ushr 16) and 0xFF).toFloat()
                    gSum[i] = ((pixel ushr 8) and 0xFF).toFloat()
                    bSum[i] = (pixel and 0xFF).toFloat()
                    wSum[i] = 1f
                }
            }
        }

        for (i in 0 until count) {
            val w = wSum[i]
            if (w > 1e-4f) {
                outR[i] = (rSum[i] / w).coerceIn(0f, 255f)
                outG[i] = (gSum[i] / w).coerceIn(0f, 255f)
                outB[i] = (bSum[i] / w).coerceIn(0f, 255f)
            } else {
                val pixel = pixels[i]
                outR[i] = ((pixel ushr 16) and 0xFF).toFloat()
                outG[i] = ((pixel ushr 8) and 0xFF).toFloat()
                outB[i] = (pixel and 0xFF).toFloat()
            }
        }
    }

    private fun blurHorizontal(
        srcR: FloatArray,
        srcG: FloatArray,
        srcB: FloatArray,
        srcW: FloatArray,
        dstR: FloatArray,
        dstG: FloatArray,
        dstB: FloatArray,
        dstW: FloatArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                var sr = 0f
                var sg = 0f
                var sb = 0f
                var sw = 0f
                val xStart = max(0, x - radius)
                val xEnd = min(width - 1, x + radius)
                for (nx in xStart..xEnd) {
                    val idx = row + nx
                    sr += srcR[idx]
                    sg += srcG[idx]
                    sb += srcB[idx]
                    sw += srcW[idx]
                }
                val dstIdx = row + x
                dstR[dstIdx] = sr
                dstG[dstIdx] = sg
                dstB[dstIdx] = sb
                dstW[dstIdx] = sw
            }
        }
    }

    private fun blurVertical(
        srcR: FloatArray,
        srcG: FloatArray,
        srcB: FloatArray,
        srcW: FloatArray,
        dstR: FloatArray,
        dstG: FloatArray,
        dstB: FloatArray,
        dstW: FloatArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        for (y in 0 until height) {
            val yStart = max(0, y - radius)
            val yEnd = min(height - 1, y + radius)
            val dstRow = y * width
            for (x in 0 until width) {
                var sr = 0f
                var sg = 0f
                var sb = 0f
                var sw = 0f
                for (ny in yStart..yEnd) {
                    val idx = ny * width + x
                    sr += srcR[idx]
                    sg += srcG[idx]
                    sb += srcB[idx]
                    sw += srcW[idx]
                }
                val dstIdx = dstRow + x
                dstR[dstIdx] = sr
                dstG[dstIdx] = sg
                dstB[dstIdx] = sb
                dstW[dstIdx] = sw
            }
        }
    }

    private fun bilinear(v00: Float, v10: Float, v01: Float, v11: Float, wx: Float, wy: Float): Float {
        val top = v00 + (v10 - v00) * wx
        val bottom = v01 + (v11 - v01) * wx
        return top + (bottom - top) * wy
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

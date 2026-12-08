package com.ignitrondev.auralis.feature.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModNetMattingTest {

    @Test
    fun computeLetterboxPreservesAspectRatioForPortraitLandscapeAndSquare() {
        val portrait = ModNetMattingEngine.computeLetterbox(1080, 2400, 512)
        assertEquals(512, portrait.contentHeight)
        assertEquals(230, portrait.contentWidth)
        assertEquals(141, portrait.padLeft)
        assertEquals(0, portrait.padTop)

        val landscape = ModNetMattingEngine.computeLetterbox(1920, 1080, 512)
        assertEquals(512, landscape.contentWidth)
        assertEquals(288, landscape.contentHeight)
        assertEquals(0, landscape.padLeft)
        assertEquals(112, landscape.padTop)

        val square = ModNetMattingEngine.computeLetterbox(1000, 1000, 512)
        assertEquals(512, square.contentWidth)
        assertEquals(512, square.contentHeight)
        assertEquals(0, square.padLeft)
        assertEquals(0, square.padTop)
    }

    @Test
    fun unletterboxAlphaExtractsExactActiveRegion() {
        val targetSize = 8
        val letterbox = ModNetLetterbox(contentWidth = 4, contentHeight = 6, padLeft = 2, padTop = 1)
        val raw = FloatArray(targetSize * targetSize) { 0f }
        for (y in 0 until letterbox.contentHeight) {
            for (x in 0 until letterbox.contentWidth) {
                raw[(letterbox.padTop + y) * targetSize + (letterbox.padLeft + x)] = 0.75f
            }
        }
        val unpadded = ModNetMattingEngine.unletterboxAlpha(raw, letterbox, targetSize)
        assertEquals(24, unpadded.size)
        assertTrue(unpadded.all { it == 0.75f })
    }

    @Test
    fun refineSoftAlphaPreservesHairDetailAndCleansNoise() {
        assertEquals(0f, ModNetMattingEngine.refineSoftAlpha(0.01f), 0.0001f)
        assertEquals(0.18f, ModNetMattingEngine.refineSoftAlpha(0.18f), 0.0001f)
        assertEquals(0.55f, ModNetMattingEngine.refineSoftAlpha(0.55f), 0.0001f)
        assertEquals(1f, ModNetMattingEngine.refineSoftAlpha(0.99f), 0.0001f)
    }

    @Test
    fun foregroundDecontaminationRemovesWhiteHaloOnBoundaryPixels() {
        val w = 7
        val h = 7
        val pixels = IntArray(w * h)
        val alpha = FloatArray(w * h)
        val darkHair = (0xFF shl 24) or (30 shl 16) or (20 shl 8) or 15
        val whiteWall = (0xFF shl 24) or (255 shl 16) or (255 shl 8) or 255
        val haloEdge = (0xFF shl 24) or (180 shl 16) or (175 shl 8) or 170

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                when {
                    x <= 2 -> {
                        pixels[idx] = darkHair
                        alpha[idx] = 1.0f
                    }
                    x == 3 -> {
                        pixels[idx] = haloEdge
                        alpha[idx] = 0.35f
                    }
                    else -> {
                        pixels[idx] = whiteWall
                        alpha[idx] = 0.0f
                    }
                }
            }
        }

        val outR = FloatArray(w * h)
        val outG = FloatArray(w * h)
        val outB = FloatArray(w * h)
        ForegroundDecontaminator.estimateForegroundColors(pixels, alpha, w, h, outR, outG, outB)

        val boundaryIdx = 3 * w + 3
        assertTrue(outR[boundaryIdx] < 60f)
        assertTrue(outG[boundaryIdx] < 50f)
        assertTrue(outB[boundaryIdx] < 45f)
    }
}

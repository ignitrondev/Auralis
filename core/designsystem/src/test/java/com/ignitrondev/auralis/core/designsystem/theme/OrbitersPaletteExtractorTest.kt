package com.ignitrondev.auralis.core.designsystem.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitersPaletteExtractorTest {

    @Test
    fun emptyPixelsReturnNeutralFallbackScheme() {
        val scheme = OrbitersPaletteExtractor.extractFromPixels(IntArray(0))
        assertEquals(NeutralOrbitersColorScheme, scheme)
    }

    @Test
    fun colorfulArtworkExtractsDarkBackgroundAndWhiteReadableText() {
        val warmCrimson = (0xFF shl 24) or (220 shl 16) or (48 shl 8) or 64
        val coolTeal = (0xFF shl 24) or (36 shl 16) or (196 shl 8) or 210
        val pixels = IntArray(400) { idx -> if (idx < 280) warmCrimson else coolTeal }

        val scheme = OrbitersPaletteExtractor.extractFromPixels(pixels)

        assertTrue(scheme.background.red < 0.12f)
        assertTrue(scheme.background.green < 0.12f)
        assertTrue(scheme.background.blue < 0.12f)
        assertTrue(scheme.dominant.red > scheme.dominant.blue)
        assertTrue(scheme.vibrant.red > 0.4f)
        assertEquals(1f, scheme.primaryText.red, 0.001f)
        assertEquals(1f, scheme.primaryText.green, 0.001f)
        assertEquals(1f, scheme.primaryText.blue, 0.001f)
    }

    @Test
    fun weakLowContrastArtworkFallsBackToNeutralPalette() {
        val mutedGray = (0xFF shl 24) or (92 shl 16) or (94 shl 8) or 96
        val pixels = IntArray(400) { mutedGray }
        val scheme = OrbitersPaletteExtractor.extractFromPixels(pixels)
        assertEquals(NeutralOrbitersColorScheme, scheme)
    }
}

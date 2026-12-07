package com.ignitrondev.auralis.feature.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitLayoutEngineTest {

    @Test
    fun computePlacementsReturnsEmptyWhenCountIsZero() {
        val placements = OrbitLayoutEngine.computePlacements(
            count = 0,
            phaseRadians = 0f,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        assertTrue(placements.isEmpty())
    }

    @Test
    fun computePlacementsSortsBackToFrontAndSplitsOcclusion() {
        val placements = OrbitLayoutEngine.computePlacements(
            count = 6,
            phaseRadians = 0.2f,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        assertEquals(6, placements.size)
        for (i in 1 until placements.size) {
            assertTrue(placements[i - 1].depth <= placements[i].depth)
        }
        assertTrue(placements.any { it.isBehindSubject })
        assertTrue(placements.any { !it.isBehindSubject })
        assertTrue(placements.first().scale < placements.last().scale)
    }

    @Test
    fun formatUltrawideLabelReflectsSupportedMinimumZoom() {
        assertEquals("0.5×", OrbitLayoutEngine.formatUltrawideLabel(0.5f))
        assertEquals("0.6×", OrbitLayoutEngine.formatUltrawideLabel(0.6f))
        assertNull(OrbitLayoutEngine.formatUltrawideLabel(1.0f))
        assertNull(OrbitLayoutEngine.formatUltrawideLabel(0.96f))
    }

    @Test
    fun smoothBoundsInterpolatesTowardLatestDetection() {
        val previous = OrbitSubjectBounds(centerX = 0.4f, centerY = 0.5f, width = 0.4f, height = 0.6f)
        val current = OrbitSubjectBounds(centerX = 0.6f, centerY = 0.7f, width = 0.6f, height = 0.8f)
        val smoothed = OrbitLayoutEngine.smoothBounds(previous, current, factor = 0.5f)
        assertEquals(0.5f, smoothed!!.centerX, 0.001f)
        assertEquals(0.6f, smoothed.centerY, 0.001f)
        assertEquals(0.5f, smoothed.width, 0.001f)
        assertEquals(0.7f, smoothed.height, 0.001f)
    }
}

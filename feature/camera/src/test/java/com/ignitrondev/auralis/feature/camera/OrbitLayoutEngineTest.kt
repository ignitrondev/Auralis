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
            count = 5,
            phaseRadians = 0.2f,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        assertEquals(5, placements.size)
        for (i in 1 until placements.size) {
            assertTrue(placements[i - 1].depth <= placements[i].depth)
        }
        assertTrue(placements.any { it.isBehindSubject })
        assertTrue(placements.any { !it.isBehindSubject })
        assertTrue(placements.first().scale < placements.last().scale)
        assertTrue(placements.first().occlusionWeight > placements.last().occlusionWeight)
    }

    @Test
    fun computeOcclusionWeightTransitionsSmoothlyAroundZeroDepth() {
        assertEquals(1f, OrbitLayoutEngine.computeOcclusionWeight(-0.5f), 0.0001f)
        assertEquals(1f, OrbitLayoutEngine.computeOcclusionWeight(-OrbitLayoutEngine.DEPTH_TRANSITION_HALF_WIDTH), 0.0001f)
        assertEquals(0.5f, OrbitLayoutEngine.computeOcclusionWeight(0f), 0.0001f)
        assertEquals(0f, OrbitLayoutEngine.computeOcclusionWeight(OrbitLayoutEngine.DEPTH_TRANSITION_HALF_WIDTH), 0.0001f)
        assertEquals(0f, OrbitLayoutEngine.computeOcclusionWeight(0.8f), 0.0001f)
        val midBehind = OrbitLayoutEngine.computeOcclusionWeight(-0.05f)
        val midFront = OrbitLayoutEngine.computeOcclusionWeight(0.05f)
        assertTrue(midBehind in 0.5f..1f)
        assertTrue(midFront in 0f..0.5f)
    }

    @Test
    fun mapBoundsToViewportPreservesCenterAndScalesUnderCenterCrop() {
        val centered = OrbitSubjectBounds(centerX = 0.5f, centerY = 0.5f, width = 0.5f, height = 0.5f)
        val identity = OrbitLayoutEngine.mapBoundsToViewport(centered, 1080, 1440, 1080f, 1440f)!!
        assertEquals(0.5f, identity.centerX, 0.001f)
        assertEquals(0.5f, identity.centerY, 0.001f)
        assertEquals(0.5f, identity.width, 0.001f)
        assertEquals(0.5f, identity.height, 0.001f)

        val cropped = OrbitLayoutEngine.mapBoundsToViewport(centered, 1200, 1600, 1080f, 2400f)!!
        assertEquals(0.5f, cropped.centerX, 0.001f)
        assertEquals(0.5f, cropped.centerY, 0.001f)
        assertTrue(cropped.width > centered.width)
        assertEquals(0.5f, cropped.height, 0.001f)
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

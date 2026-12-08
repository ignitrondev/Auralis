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

    @Test
    fun computeRingGeometryTracksOffCenterAndMultiPersonSubjects() {
        val leftSubject = OrbitSubjectBounds(centerX = 0.25f, centerY = 0.45f, width = 0.30f, height = 0.50f)
        val rightSubject = OrbitSubjectBounds(centerX = 0.78f, centerY = 0.65f, width = 0.30f, height = 0.50f)
        val leftRing = OrbitLayoutEngine.computeRingGeometry(1080f, 2400f, leftSubject)
        val rightRing = OrbitLayoutEngine.computeRingGeometry(1080f, 2400f, rightSubject)

        assertTrue(leftRing.centerX < 1080f * 0.35f)
        assertTrue(rightRing.centerX > 1080f * 0.65f)
        assertTrue(leftRing.centerY < rightRing.centerY)

        val singlePerson = OrbitSubjectBounds(centerX = 0.5f, centerY = 0.55f, width = 0.32f, height = 0.60f)
        val multiPerson = OrbitSubjectBounds(centerX = 0.5f, centerY = 0.55f, width = 0.72f, height = 0.60f)
        val singleRing = OrbitLayoutEngine.computeRingGeometry(2400f, 1080f, singlePerson)
        val multiRing = OrbitLayoutEngine.computeRingGeometry(2400f, 1080f, multiPerson)

        assertTrue(multiRing.radiusX > singleRing.radiusX)
    }

    @Test
    fun centerCropTransformAlignsPortraitLandscapeAndSquareImages() {
        val landscapeInPortrait = OrbitLayoutEngine.centerCropTransform(1920, 1080, 1080f, 2400f)
        assertEquals(2400f / 1080f, landscapeInPortrait.scale, 0.001f)
        assertEquals(0f, landscapeInPortrait.dy, 0.001f)
        assertTrue(landscapeInPortrait.dx < 0f)

        val portraitInLandscape = OrbitLayoutEngine.centerCropTransform(1080, 1920, 2400f, 1080f)
        assertEquals(2400f / 1080f, portraitInLandscape.scale, 0.001f)
        assertEquals(0f, portraitInLandscape.dx, 0.001f)
        assertTrue(portraitInLandscape.dy < 0f)

        val squareInPortrait = OrbitLayoutEngine.centerCropTransform(1000, 1000, 1080f, 2400f)
        assertEquals(2.4f, squareInPortrait.scale, 0.001f)
        assertEquals(-660f, squareInPortrait.dx, 0.001f)
        assertEquals(0f, squareInPortrait.dy, 0.001f)
    }

    @Test
    fun computeBaseCardWidthScalesWithViewportAndSubjectBounds() {
        val previewWidth = OrbitLayoutEngine.computeBaseCardWidth(1080f, 2400f, null)
        val exportWidth = OrbitLayoutEngine.computeBaseCardWidth(3000f, 4000f, null)
        assertEquals(previewWidth / 1080f, exportWidth / 3000f, 0.005f)
        assertTrue(previewWidth in 280f..360f)

        val smallSubject = OrbitSubjectBounds(centerX = 0.5f, centerY = 0.55f, width = 0.25f, height = 0.45f)
        val wideSubject = OrbitSubjectBounds(centerX = 0.5f, centerY = 0.55f, width = 0.78f, height = 0.70f)
        val smallCard = OrbitLayoutEngine.computeBaseCardWidth(1080f, 2400f, smallSubject)
        val wideCard = OrbitLayoutEngine.computeBaseCardWidth(1080f, 2400f, wideSubject)
        assertTrue(wideCard > smallCard)
    }

    @Test
    fun perspectiveProjectionEnlargesForegroundAndShrinksBackgroundWithoutClipping() {
        val placements = OrbitLayoutEngine.computePlacements(
            count = 5,
            phaseRadians = 0.35f,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        val farthest = placements.first()
        val nearest = placements.last()
        assertTrue(nearest.scale / farthest.scale > 1.35f)
        assertTrue(placements.all { it.centerX > 0f && it.centerX < 1080f })
    }

    @Test
    fun studioSettingsAdjustCardSizeOffsetsRadiusTiltAndPerspective() {
        val defaultRing = OrbitLayoutEngine.computeRingGeometry(1080f, 2400f)
        val customSettings = OrbitStudioSettings(
            cardSizeScale = 1.35f,
            orbitRadiusScale = 1.25f,
            offsetX = 0.15f,
            offsetY = -0.10f,
            tilt3dScale = 1.5f,
            perspectiveDepth = 1.4f,
            cardSpacing = 0.75f,
        )
        val customRing = OrbitLayoutEngine.computeRingGeometry(1080f, 2400f, settings = customSettings)

        assertTrue(customRing.baseCardWidth > defaultRing.baseCardWidth)
        assertTrue(customRing.centerX > defaultRing.centerX)
        assertTrue(customRing.centerY < defaultRing.centerY)
        assertTrue(customRing.radiusX > defaultRing.radiusX)
        assertTrue(customRing.radiusY > defaultRing.radiusY)

        val flatSettings = OrbitStudioSettings(tilt3dScale = 0f, perspectiveDepth = 0f)
        val flatPlacements = OrbitLayoutEngine.computePlacements(5, 0.25f, 1080f, 2400f, settings = flatSettings)
        assertTrue(flatPlacements.all { it.rotationYDeg == 0f && it.rotationZDeg == 0f })
        assertEquals(flatPlacements.first().scale, flatPlacements.last().scale, 0.001f)

        val clamped = OrbitStudioSettings(
            cardSizeScale = 9f,
            cardCount = 99,
            offsetX = -9f,
            backgroundBlur = 5f,
        ).clamped()
        assertEquals(OrbitStudioSettings.MAX_CARD_SIZE_SCALE, clamped.cardSizeScale, 0.0001f)
        assertEquals(OrbitStudioSettings.MAX_CARD_COUNT, clamped.cardCount)
        assertEquals(OrbitStudioSettings.MIN_OFFSET_X, clamped.offsetX, 0.0001f)
        assertEquals(OrbitStudioSettings.MAX_BACKGROUND_BLUR, clamped.backgroundBlur, 0.0001f)
    }

    @Test
    fun photoFramingPansWithinCropOverflowWithoutExposingEdges() {
        val initial = OrbitPhotoFraming()
        val pannedRight = OrbitLayoutEngine.applyPanDelta(
            framing = initial,
            dragX = 5000f,
            dragY = 5000f,
            sourceWidth = 1920,
            sourceHeight = 1080,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        assertEquals(1f, pannedRight.panFractionX, 0.0001f)
        assertEquals(0f, pannedRight.panFractionY, 0.0001f)

        val transform = OrbitLayoutEngine.centerCropTransform(1920, 1080, 1080f, 2400f, pannedRight)
        assertEquals(0f, transform.dx, 0.01f)
        assertEquals(0f, transform.dy, 0.01f)

        val pannedLeft = pannedRight.copy(panFractionX = -1f)
        val leftTransform = OrbitLayoutEngine.centerCropTransform(1920, 1080, 1080f, 2400f, pannedLeft)
        assertEquals(1080f - 1920f * leftTransform.scale, leftTransform.dx, 0.05f)
    }

    @Test
    fun visualPresetsApplyLookWhilePreservingUserTogglesAndColorTheme() {
        val base = OrbitStudioSettings(
            cardCount = 7,
            offsetX = 0.12f,
            watermarkEnabled = false,
            colorTheme = OrbitColorTheme.NeonMint,
        )
        val editorial = OrbitVisualPreset.Editorial.applyTo(base)
        assertEquals(7, editorial.cardCount)
        assertEquals(0.12f, editorial.offsetX, 0.0001f)
        assertEquals(false, editorial.watermarkEnabled)
        assertEquals(OrbitColorTheme.NeonMint, editorial.colorTheme)
        assertEquals(false, editorial.orbitalRingEnabled)
        assertEquals(OrbitVisualPreset.Editorial, editorial.activePreset)

        val poster = OrbitVisualPreset.AlbumPoster.applyTo(editorial)
        assertEquals(OrbitBackgroundMode.Artwork, poster.backgroundMode)
        assertTrue(poster.cardSizeScale > 1.1f)
        assertEquals(true, poster.orbitalRingEnabled)
    }
}

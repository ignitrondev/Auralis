package com.ignitrondev.auralis.feature.camera

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class OrbitSubjectBounds(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
)

data class OrbitCardSpec(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUri: String?,
)

data class OrbitCardPlacement(
    val index: Int,
    val centerX: Float,
    val centerY: Float,
    val scale: Float,
    val rotationYDeg: Float,
    val rotationZDeg: Float,
    val angleRadians: Float,
    val alpha: Float,
    val depth: Float,
    val isBehindSubject: Boolean,
    val occlusionWeight: Float,
)

object OrbitLayoutEngine {

    const val ULTRA_WIDE_THRESHOLD = 0.95f
    const val DEFAULT_ORBIT_SPEED_RAD_PER_SEC = 0.42f
    const val DEPTH_TRANSITION_HALF_WIDTH = 0.10f

    fun computePlacements(
        count: Int,
        phaseRadians: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        subjectBounds: OrbitSubjectBounds? = null,
    ): List<OrbitCardPlacement> {
        if (count <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) return emptyList()

        val bounds = subjectBounds ?: OrbitSubjectBounds(
            centerX = 0.5f,
            centerY = 0.62f,
            width = 0.54f,
            height = 0.54f,
        )

        val ringCenterX = (bounds.centerX * viewportWidth)
            .coerceIn(viewportWidth * 0.36f, viewportWidth * 0.64f)
        val ringCenterY = ((bounds.centerY + bounds.height * 0.14f) * viewportHeight)
            .coerceIn(viewportHeight * 0.56f, viewportHeight * 0.72f)

        val minRadiusX = viewportWidth * 0.34f
        val maxRadiusX = viewportWidth * 0.44f
        val radiusX = (bounds.width * viewportWidth * 0.72f).coerceIn(minRadiusX, maxRadiusX)

        val radiusY = (viewportHeight * 0.085f).coerceIn(viewportHeight * 0.065f, viewportHeight * 0.115f)
        val shoulderLift = viewportHeight * 0.025f
        val step = (2.0 * PI / count).toFloat()

        return List(count) { index ->
            val angle = phaseRadians + index * step
            val cosA = cos(angle.toDouble()).toFloat()
            val sinA = sin(angle.toDouble()).toFloat()
            val depth = sinA
            val normalizedDepth = (depth + 1f) * 0.5f

            val x = ringCenterX + cosA * radiusX
            val y = ringCenterY + sinA * radiusY - (1f - normalizedDepth) * shoulderLift
            val scale = lerp(0.76f, 1.08f, normalizedDepth)
            val rotationY = -cosA * 26f
            val rotationZ = cosA * 6.5f
            val alpha = lerp(0.88f, 1.0f, normalizedDepth)
            val occlusionWeight = computeOcclusionWeight(depth)

            OrbitCardPlacement(
                index = index,
                centerX = x,
                centerY = y,
                scale = scale,
                rotationYDeg = rotationY,
                rotationZDeg = rotationZ,
                angleRadians = angle,
                alpha = alpha,
                depth = depth,
                isBehindSubject = depth < 0f,
                occlusionWeight = occlusionWeight,
            )
        }.sortedBy { it.depth }
    }

    fun computeOcclusionWeight(depth: Float): Float {
        val half = DEPTH_TRANSITION_HALF_WIDTH
        if (depth <= -half) return 1f
        if (depth >= half) return 0f
        val t = (depth + half) / (2f * half)
        val smooth = t * t * (3f - 2f * t)
        return (1f - smooth).coerceIn(0f, 1f)
    }

    fun mapBoundsToViewport(
        bounds: OrbitSubjectBounds?,
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
    ): OrbitSubjectBounds? {
        if (bounds == null) return null
        if (sourceWidth <= 0 || sourceHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
            return bounds
        }
        val srcW = sourceWidth.toFloat()
        val srcH = sourceHeight.toFloat()
        val scale = max(viewportWidth / srcW, viewportHeight / srcH)
        val dx = (viewportWidth - srcW * scale) * 0.5f
        val dy = (viewportHeight - srcH * scale) * 0.5f

        val mappedCenterX = ((bounds.centerX * srcW * scale) + dx) / viewportWidth
        val mappedCenterY = ((bounds.centerY * srcH * scale) + dy) / viewportHeight
        val mappedWidth = (bounds.width * srcW * scale) / viewportWidth
        val mappedHeight = (bounds.height * srcH * scale) / viewportHeight

        return OrbitSubjectBounds(
            centerX = mappedCenterX.coerceIn(0f, 1f),
            centerY = mappedCenterY.coerceIn(0f, 1f),
            width = mappedWidth.coerceIn(0.1f, 1f),
            height = mappedHeight.coerceIn(0.1f, 1f),
        )
    }

    fun formatUltrawideLabel(minZoomRatio: Float): String? {
        if (minZoomRatio >= ULTRA_WIDE_THRESHOLD || minZoomRatio <= 0f) return null
        val rounded = (minZoomRatio * 10f).roundToInt() / 10f
        return String.format(Locale.US, "%.1f×", rounded)
    }

    fun smoothBounds(
        previous: OrbitSubjectBounds?,
        current: OrbitSubjectBounds?,
        factor: Float = 0.2f,
    ): OrbitSubjectBounds? {
        if (current == null) return previous
        if (previous == null) return current
        val t = factor.coerceIn(0.05f, 1f)
        return OrbitSubjectBounds(
            centerX = lerp(previous.centerX, current.centerX, t),
            centerY = lerp(previous.centerY, current.centerY, t),
            width = lerp(previous.width, current.width, t),
            height = lerp(previous.height, current.height, t),
        )
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * min(1f, max(0f, fraction))
}

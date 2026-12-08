package com.ignitrondev.auralis.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.core.designsystem.theme.LocalOrbitersAppearance
import com.ignitrondev.auralis.core.designsystem.theme.LocalOrbitersColorScheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
fun OrbitersAtmosphere(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val scheme = LocalOrbitersColorScheme.current
    val appearance = LocalOrbitersAppearance.current
    val motion = AuralisTheme.motion
    val animate = appearance.backgroundAnimation && !appearance.reducedMotion && !motion.reducedMotion

    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "atmosphere")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "atmospherePhase",
        )
        value
    } else {
        0.7f
    }

    val clampedIntensity = intensity.coerceIn(0f, 1.4f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val radius = max(w, h) * 0.78f

        drawRect(color = scheme.background)

        val orb1Center = Offset(
            x = w * (0.22f + 0.10f * cos(phase.toDouble()).toFloat()),
            y = h * (0.18f + 0.06f * sin(phase.toDouble()).toFloat()),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    scheme.dominant.copy(alpha = 0.60f * clampedIntensity),
                    Color.Transparent,
                ),
                center = orb1Center,
                radius = radius,
            ),
        )

        val orb2Center = Offset(
            x = w * (0.82f + 0.08f * sin((phase * 0.8f).toDouble()).toFloat()),
            y = h * (0.36f + 0.08f * cos((phase * 0.8f).toDouble()).toFloat()),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    scheme.vibrant.copy(alpha = 0.34f * clampedIntensity),
                    Color.Transparent,
                ),
                center = orb2Center,
                radius = radius * 0.88f,
            ),
        )

        val orb3Center = Offset(
            x = w * (0.45f + 0.12f * cos((phase * 0.6f + 1.4f).toDouble()).toFloat()),
            y = h * (0.82f + 0.06f * sin((phase * 0.6f + 1.4f).toDouble()).toFloat()),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    scheme.secondary.copy(alpha = 0.42f * clampedIntensity),
                    Color.Transparent,
                ),
                center = orb3Center,
                radius = radius * 0.94f,
            ),
        )

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.14f),
                    Color.Black.copy(alpha = 0.32f),
                    Color.Black.copy(alpha = 0.56f),
                ),
            ),
        )
    }
}

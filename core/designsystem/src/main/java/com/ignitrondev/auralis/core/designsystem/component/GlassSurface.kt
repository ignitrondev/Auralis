package com.ignitrondev.auralis.core.designsystem.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ignitrondev.auralis.core.designsystem.theme.AuralisColors
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersColorScheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow

private val LocalInsideGlass = staticCompositionLocalOf { false }

enum class GlassStyle {
    Standard,
    Floating,
    Clear,
    Thin,
    Thick,
    Frosted,
    Adaptive,
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = AuralisTheme.shapes.large,
    style: GlassStyle = GlassStyle.Standard,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val appearance = AuralisTheme.appearance
    val backdrop = LocalGlassBackdrop.current
    val nested = LocalInsideGlass.current
    val useFloatingBorder = style == GlassStyle.Floating || style == GlassStyle.Clear || style == GlassStyle.Thick || style == GlassStyle.Adaptive

    val material = when {
        nested -> Modifier
            .clip(shape)
            .background(colors.selection)
        appearance.reducedTransparency -> Modifier
            .clip(shape)
            .background(colors.surfaceSolid)
        backdrop != null -> {
            val intensity = appearance.glassIntensity.coerceIn(0.4f, 1.3f)
            val tint = remember(colors, adaptive, style, intensity) {
                glassTint(colors, adaptive, style, intensity)
            }
            val shadow = remember(colors) { Shadow(color = colors.shadow) }
            val highlight = remember(colors, adaptive, style) {
                glassHighlight(colors, adaptive, style)
            }
            val blurRadius = glassBlurRadius(style) * intensity
            val lensHeight = glassLensHeight(style) * intensity
            val lensAmount = glassLensAmount(style) * intensity
            Modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        blur(blurRadius.toPx())
                        lens(
                            refractionHeight = lensHeight.toPx(),
                            refractionAmount = lensAmount.toPx(),
                        )
                    },
                    highlight = { highlight },
                    shadow = { shadow },
                    onDrawSurface = { drawRect(tint) },
                )
                .clip(shape)
        }
        else -> {
            val fallbackTint = remember(colors, adaptive, style) {
                if (style == GlassStyle.Adaptive || style == GlassStyle.Thick || style == GlassStyle.Thin) {
                    adaptive.glassTint.copy(alpha = 0.22f).compositeOver(colors.surfaceGlassFallback)
                } else {
                    colors.surfaceGlassFallback
                }
            }
            Modifier
                .clip(shape)
                .background(fallbackTint)
        }
    }

    val borderColor = when {
        useFloatingBorder && backdrop != null && !nested && !appearance.reducedTransparency ->
            if (style == GlassStyle.Adaptive || style == GlassStyle.Thick) {
                adaptive.glassHighlight.copy(alpha = 0.36f)
            } else {
                colors.borderGlassFloating
            }
        else -> colors.borderSubtle
    }

    Box(
        modifier = modifier
            .then(material)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = shape,
            ),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colors.contentPrimary,
            LocalInsideGlass provides true,
        ) {
            content()
        }
    }
}

private fun glassBlurRadius(style: GlassStyle): Dp = when (style) {
    GlassStyle.Floating, GlassStyle.Clear -> FloatingBlurRadius
    GlassStyle.Thin -> ThinBlurRadius
    GlassStyle.Thick -> ThickBlurRadius
    GlassStyle.Adaptive -> AdaptiveBlurRadius
    GlassStyle.Frosted -> FrostedBlurRadius
    GlassStyle.Standard -> GlassBlurRadius
}

private fun glassLensHeight(style: GlassStyle): Dp = when (style) {
    GlassStyle.Clear -> 12.dp
    GlassStyle.Thin -> 10.dp
    GlassStyle.Thick, GlassStyle.Adaptive -> 18.dp
    GlassStyle.Frosted -> 14.dp
    GlassStyle.Floating, GlassStyle.Standard -> GlassLensHeight
}

private fun glassLensAmount(style: GlassStyle): Dp = when (style) {
    GlassStyle.Clear -> 24.dp
    GlassStyle.Thin -> 18.dp
    GlassStyle.Thick, GlassStyle.Adaptive -> 36.dp
    GlassStyle.Frosted -> 24.dp
    GlassStyle.Floating, GlassStyle.Standard -> GlassLensAmount
}

private fun glassTint(
    colors: AuralisColors,
    adaptive: OrbitersColorScheme,
    style: GlassStyle,
    intensity: Float,
): Color {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return colors.surfaceGlassFallback
    }
    return when (style) {
        GlassStyle.Clear -> colors.surfaceGlassFloating.copy(alpha = (0.16f * intensity).coerceIn(0.08f, 0.32f))
            .compositeOver(colors.scrimGlassFloating.copy(alpha = 0.22f))
        GlassStyle.Thin -> adaptive.glassTint.copy(alpha = (0.12f * intensity).coerceIn(0.06f, 0.24f))
            .compositeOver(colors.scrimGlassFloating.copy(alpha = 0.26f))
        GlassStyle.Thick -> adaptive.glassTint.copy(alpha = (0.18f * intensity).coerceIn(0.08f, 0.30f))
            .compositeOver(colors.surfaceGlassFloating.compositeOver(colors.scrimGlassFloating))
        GlassStyle.Adaptive -> adaptive.glassTint.copy(alpha = (0.24f * intensity).coerceIn(0.10f, 0.36f))
            .compositeOver(colors.scrim.copy(alpha = 0.40f))
        GlassStyle.Frosted -> colors.surfaceGlass.compositeOver(colors.scrim.copy(alpha = 0.64f))
        GlassStyle.Floating -> colors.surfaceGlassFloating.compositeOver(colors.scrimGlassFloating)
        GlassStyle.Standard -> colors.surfaceGlass.compositeOver(colors.scrim)
    }
}

private fun glassHighlight(
    colors: AuralisColors,
    adaptive: OrbitersColorScheme,
    style: GlassStyle,
): Highlight = when (style) {
    GlassStyle.Floating, GlassStyle.Clear -> edgeLightHighlight(colors.edgeLight)
    GlassStyle.Thick, GlassStyle.Adaptive -> edgeLightHighlight(adaptive.glassHighlight)
    GlassStyle.Thin -> Highlight(
        width = 1.dp,
        alpha = 0.45f,
        style = HighlightStyle.Default(
            color = adaptive.glassHighlight.copy(alpha = 1f),
            angle = EdgeLightAngle,
            falloff = EdgeLightFalloff,
        ),
    )
    GlassStyle.Frosted, GlassStyle.Standard -> FlatRim
}

private fun edgeLightHighlight(edgeColor: Color) = Highlight(
    width = 1.5.dp,
    alpha = edgeColor.alpha,
    style = HighlightStyle.Default(color = edgeColor.copy(alpha = 1f), angle = EdgeLightAngle, falloff = EdgeLightFalloff),
)

private val FlatRim = Highlight(style = HighlightStyle.Plain())

private val GlassBlurRadius = 12.dp
private val FloatingBlurRadius = 1.dp
private val ThinBlurRadius = 4.dp
private val ThickBlurRadius = 2.dp
private val AdaptiveBlurRadius = 6.dp
private val FrostedBlurRadius = 16.dp
private const val EdgeLightAngle = 45f
private const val EdgeLightFalloff = 1f
private val GlassLensHeight = 16.dp
private val GlassLensAmount = 32.dp

@Composable
internal fun GlassIndicator(
    alpha: () -> Float,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = AuralisTheme.shapes.capsule,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val appearance = AuralisTheme.appearance
    val backdrop = LocalGlassBackdrop.current
    if (backdrop == null || appearance.reducedTransparency) {
        Box(
            modifier
                .graphicsLayer { this.alpha = alpha() }
                .clip(shape)
                .background(adaptive.glassTint.copy(alpha = 0.28f).compositeOver(colors.selection)),
        )
        return
    }
    val indicatorHighlight = remember(adaptive) { edgeLightHighlight(adaptive.glassHighlight) }
    val indicatorTint = remember(colors, adaptive) {
        adaptive.glassTint.copy(alpha = 0.24f).compositeOver(colors.selection)
    }
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    blur(IndicatorBlurRadius.toPx())
                    lens(
                        refractionHeight = IndicatorLensHeight.toPx(),
                        refractionAmount = IndicatorLensAmount.toPx(),
                    )
                },
                highlight = { indicatorHighlight },
                shadow = null,
                layerBlock = { this.alpha = alpha() },
                onDrawSurface = { drawRect(indicatorTint) },
            ),
    )
}

private val IndicatorBlurRadius = 3.dp
private val IndicatorLensHeight = 10.dp
private val IndicatorLensAmount = 20.dp

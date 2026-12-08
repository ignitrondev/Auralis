package com.ignitrondev.auralis.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ignitrondev.auralis.core.designsystem.motion.pressScale
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme

@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val spacing = AuralisTheme.spacing
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            adaptive.vibrant.copy(alpha = 0.40f).compositeOver(adaptive.dominant.copy(alpha = 0.32f))
        } else {
            adaptive.dominant.copy(alpha = 0.22f).compositeOver(adaptive.background.copy(alpha = 0.42f))
        },
        animationSpec = AuralisTheme.motion.fade(),
        label = "chipBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) adaptive.glassHighlight.copy(alpha = 0.78f) else adaptive.glassHighlight.copy(alpha = 0.26f),
        animationSpec = AuralisTheme.motion.fade(),
        label = "chipBorder",
    )

    Box(
        modifier = modifier
            .pressScale(interactionSource)
            .clip(AuralisTheme.shapes.capsule)
            .background(bgColor)
            .border(1.dp, borderColor, AuralisTheme.shapes.capsule)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = spacing.lg, vertical = spacing.sm + spacing.xxs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AuralisTheme.typography.label.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) colors.contentPrimary else colors.contentSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun <T> GlassSegmentedControl(
    options: List<T>,
    selected: T,
    labelOf: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val spacing = AuralisTheme.spacing

    GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = AuralisTheme.shapes.capsule,
        style = GlassStyle.Thin,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val interactionSource = remember { MutableInteractionSource() }
                val fillColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        adaptive.vibrant.copy(alpha = 0.40f).compositeOver(adaptive.dominant.copy(alpha = 0.28f))
                    } else {
                        Color.Transparent
                    },
                    animationSpec = AuralisTheme.motion.fade(),
                    label = "segmentFill",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .pressScale(interactionSource)
                        .clip(AuralisTheme.shapes.capsule)
                        .background(fillColor)
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    1.dp,
                                    adaptive.glassHighlight.copy(alpha = 0.5f),
                                    AuralisTheme.shapes.capsule,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(option) },
                        )
                        .padding(vertical = spacing.sm, horizontal = spacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelOf(option),
                        style = AuralisTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) colors.contentPrimary else colors.contentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            adaptive.vibrant.copy(alpha = 0.68f)
        } else {
            adaptive.dominant.copy(alpha = 0.26f).compositeOver(adaptive.background.copy(alpha = 0.45f))
        },
        animationSpec = AuralisTheme.motion.fade(),
        label = "switchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = AuralisTheme.motion.fade(),
        label = "switchThumb",
    )

    Box(
        modifier = modifier
            .width(48.dp)
            .height(28.dp)
            .clip(AuralisTheme.shapes.capsule)
            .background(trackColor)
            .border(
                1.dp,
                if (checked) adaptive.glassHighlight.copy(alpha = 0.72f) else adaptive.glassHighlight.copy(alpha = 0.28f),
                AuralisTheme.shapes.capsule,
            )
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (enabled) Color.White else colors.contentDisabled),
        )
    }
}

/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ignitrondev.auralis.core.designsystem.component.Artwork
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.motion.pressScale
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.domain.model.CatalogItem
import com.ignitrondev.auralis.domain.model.CatalogSection
import com.ignitrondev.auralis.domain.model.MusicArtist
import com.ignitrondev.auralis.domain.model.MusicTrack

private val CardWidth = 148.dp
private val RowArtworkSize = 52.dp

/** Section heading with screen-gutter padding. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AuralisTheme.typography.sectionTitle,
        color = AuralisTheme.colors.contentPrimary,
        modifier = modifier
            .padding(horizontal = AuralisTheme.spacing.screenGutter)
            .semantics { heading() },
    )
}

@Composable
fun CatalogCard(
    item: CatalogItem,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
) {
    val isArtist = item is MusicArtist
    val spacing = AuralisTheme.spacing
    val adaptive = AuralisTheme.adaptive
    val interactionSource = remember { MutableInteractionSource() }
    GlassSurface(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(CardWidth + spacing.md))
            .then(if (onClick != null) Modifier.pressScale(interactionSource) else Modifier),
        shape = AuralisTheme.shapes.extraLarge,
        style = GlassStyle.Thin,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = adaptive.glassHighlight),
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(spacing.sm),
            horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Artwork(
                uri = item.artworkUri,
                contentDescription = null,
                shape = if (isArtist) CircleShape else AuralisTheme.shapes.large,
                modifier = if (fillWidth) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.fillMaxWidth().aspectRatio(1f),
            )
            Text(
                text = item.title,
                style = AuralisTheme.typography.itemTitle,
                color = AuralisTheme.colors.contentPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.subtitle(),
                style = AuralisTheme.typography.itemSubtitle,
                color = AuralisTheme.colors.contentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A section heading that opens the full list: the whole row is the touch target, with a
 * "See all" label so it reads as a control (spec section 15: no controls that look inert).
 */
@Composable
fun SectionHeader(title: String, onSeeAll: () -> Unit, modifier: Modifier = Modifier) {
    val seeAll = stringResource(R.string.core_ui_see_all)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = seeAll, role = Role.Button, onClick = onSeeAll)
            .padding(horizontal = AuralisTheme.spacing.screenGutter, vertical = AuralisTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = AuralisTheme.typography.sectionTitle,
            color = AuralisTheme.colors.contentPrimary,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Text(text = seeAll, style = AuralisTheme.typography.label, color = AuralisTheme.colors.contentSecondary)
        Icon(
            imageVector = AuralisIcons.Forward,
            contentDescription = null,
            tint = AuralisTheme.colors.contentSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** A titled horizontal row of cards. */
@Composable
fun SectionCarousel(
    section: CatalogSection,
    actions: CatalogActions,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
) {
    val tracks = section.items.filterIsInstance<MusicTrack>()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.md)) {
        section.title?.let { title ->
            if (onSeeAll == null) SectionTitle(title) else SectionHeader(title = title, onSeeAll = onSeeAll)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = AuralisTheme.spacing.screenGutter),
            horizontalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.lg),
        ) {
            items(section.items, key = { it::class.simpleName + it.id }) { item ->
                CatalogCard(item = item, onClick = actions.onClick(item, tracks))
            }
        }
    }
}

/**
 * One row in a list: artwork (or a track number), title, subtitle and an optional trailing text.
 *
 * @param leadingNumber Shown instead of artwork, for album track lists.
 * @param leadingIcon Shown on a neutral tile instead of artwork, for entries with no artwork of
 * their own (for example "Liked music").
 */
@Composable
fun CatalogRow(
    item: CatalogItem,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String = item.subtitle(),
    leadingNumber: Int? = null,
    leadingIcon: ImageVector? = null,
    trailing: String? = null,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = spacing.screenGutter, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        if (leadingIcon != null) {
            val adaptive = AuralisTheme.adaptive
            Box(
                modifier = Modifier
                    .size(RowArtworkSize)
                    .background(adaptive.dominant.copy(alpha = 0.30f), AuralisTheme.shapes.medium)
                    .border(1.dp, adaptive.glassHighlight.copy(alpha = 0.42f), AuralisTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = leadingIcon, contentDescription = null, tint = adaptive.glassHighlight)
            }
        } else if (leadingNumber != null) {
            Text(
                text = leadingNumber.toString(),
                style = AuralisTheme.typography.timestamp,
                color = colors.contentTertiary,
                modifier = Modifier.widthIn(min = 24.dp),
            )
        } else {
            Artwork(
                uri = item.artworkUri,
                contentDescription = null,
                shape = if (item is MusicArtist) CircleShape else AuralisTheme.shapes.small,
                modifier = Modifier.size(RowArtworkSize),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = AuralisTheme.typography.itemTitle,
                color = colors.contentPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = AuralisTheme.typography.itemSubtitle,
                color = colors.contentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Text(text = trailing, style = AuralisTheme.typography.timestamp, color = colors.contentTertiary)
        }
    }
}

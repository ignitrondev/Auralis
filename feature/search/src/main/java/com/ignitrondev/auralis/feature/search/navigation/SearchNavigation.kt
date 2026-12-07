/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.feature.search.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.ignitrondev.auralis.core.ui.CatalogActions
import com.ignitrondev.auralis.feature.search.SearchDestination
import kotlinx.serialization.Serializable

@Serializable
data object SearchRoute

fun NavController.navigateToSearch(navOptions: NavOptions? = null) = navigate(SearchRoute, navOptions)

fun NavGraphBuilder.searchScreen(
    actions: CatalogActions,
    onClose: () -> Unit,
    pillModifier: @Composable AnimatedVisibilityScope.() -> Modifier,
    iconModifier: @Composable AnimatedVisibilityScope.() -> Modifier,
) {
    composable<SearchRoute> {
        SearchDestination(
            actions = actions,
            onClose = onClose,
            pillModifier = pillModifier(),
            iconModifier = iconModifier(),
        )
    }
}

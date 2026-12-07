/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.navOptions
import androidx.navigation.compose.NavHost
import com.ignitrondev.auralis.core.ui.CatalogActions
import com.ignitrondev.auralis.domain.model.MusicTrack
import com.ignitrondev.auralis.domain.player.PlayerController
import com.ignitrondev.auralis.feature.browse.navigation.browseScreens
import com.ignitrondev.auralis.feature.browse.navigation.navigateToAlbum
import com.ignitrondev.auralis.feature.browse.navigation.navigateToArtist
import com.ignitrondev.auralis.feature.browse.navigation.navigateToPlaylist
import com.ignitrondev.auralis.feature.camera.navigation.OrbitCameraRoute
import com.ignitrondev.auralis.feature.camera.navigation.navigateToOrbitCamera
import com.ignitrondev.auralis.feature.camera.navigation.orbitCameraScreen
import com.ignitrondev.auralis.feature.home.navigation.HomeRoute
import com.ignitrondev.auralis.feature.home.navigation.homeScreen
import com.ignitrondev.auralis.feature.library.navigation.navigateToLibraryCollection
import com.ignitrondev.auralis.feature.library.navigation.libraryScreen
import com.ignitrondev.auralis.feature.search.navigation.SearchRoute
import com.ignitrondev.auralis.feature.search.navigation.searchScreen
import com.ignitrondev.auralis.feature.settings.navigation.navigateToSettings
import com.ignitrondev.auralis.feature.settings.navigation.navigateToSignIn
import com.ignitrondev.auralis.feature.settings.navigation.navigateToWhatsNew
import com.ignitrondev.auralis.feature.settings.navigation.settingsScreen

@Composable
fun AuralisNavHost(
    navController: NavHostController,
    player: PlayerController,
    searchPillModifier: @Composable AnimatedVisibilityScope.() -> Modifier,
    searchIconModifier: @Composable AnimatedVisibilityScope.() -> Modifier,
    modifier: Modifier = Modifier,
) {
    // Feature modules never depend on each other: the app tells them where items lead.
    val actions = remember(navController, player) {
        CatalogActions(
            openAlbum = navController::navigateToAlbum,
            openArtist = navController::navigateToArtist,
            openPlaylist = navController::navigateToPlaylist,
            playTrack = { track, queue -> player.play(queueStartingAt(track, queue)) },
        )
    }
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
        // Short fades between pages. Now Playing is not a page: the app shell lays it over the
        // NavHost, grown out of the mini player.
        enterTransition = { fadeIn(tween(PAGE_FADE_MS)) },
        exitTransition = { fadeOut(tween(PAGE_FADE_MS)) },
        popEnterTransition = { fadeIn(tween(PAGE_FADE_MS)) },
        popExitTransition = { fadeOut(tween(PAGE_FADE_MS)) },
    ) {
        homeScreen(
            actions,
            onOpenSettings = {
                navController.navigateToSettings(
                    navOptions {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    },
                )
            },
            onOpenCamera = {
                navController.navigateToOrbitCamera(navOptions { launchSingleTop = true })
            },
        )
        orbitCameraScreen(
            onClose = {
                if (navController.currentDestination?.hasRoute<OrbitCameraRoute>() == true) {
                    navController.popBackStack()
                }
            },
            onSignIn = navController::navigateToSignIn,
        )
        searchScreen(
            actions = actions,
            onClose = {
                if (navController.currentDestination?.hasRoute<SearchRoute>() == true) navController.popBackStack()
            },
            pillModifier = searchPillModifier,
            iconModifier = searchIconModifier,
        )
        libraryScreen(
            actions,
            onSignIn = navController::navigateToSignIn,
            onOpenCollection = navController::navigateToLibraryCollection,
            onBack = { navController.popBackStack() },
        )
        settingsScreen(
            onSignIn = navController::navigateToSignIn,
            onSignInDone = { navController.popBackStack() },
            onOpenWhatsNew = navController::navigateToWhatsNew,
            onBack = { navController.popBackStack() },
        )
        browseScreens(actions, onBack = { navController.popBackStack() })
    }
}

/**
 * A tapped track plays with the list it was in as the queue. A track that is not in that list
 * (the search top result is shown apart from the songs) goes first, so the tapped track is
 * always the one that plays.
 */
internal fun queueStartingAt(track: MusicTrack, queue: List<MusicTrack>): Pair<List<MusicTrack>, Int> {
    val index = queue.indexOfFirst { it.id == track.id && it.sourceId == track.sourceId }
    return if (index >= 0) queue to index else (listOf(track) + queue) to 0
}

private fun PlayerController.play(start: Pair<List<MusicTrack>, Int>) = play(start.first, start.second)

private const val PAGE_FADE_MS = 200

package com.ignitrondev.auralis.feature.camera.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.ignitrondev.auralis.feature.camera.OrbitCameraDestination
import kotlinx.serialization.Serializable

@Serializable
data object OrbitCameraRoute

fun NavController.navigateToOrbitCamera(navOptions: NavOptions? = null) =
    navigate(OrbitCameraRoute, navOptions)

fun NavGraphBuilder.orbitCameraScreen(
    onClose: () -> Unit,
    onSignIn: () -> Unit,
) {
    composable<OrbitCameraRoute> {
        OrbitCameraDestination(
            onClose = onClose,
            onSignIn = onSignIn,
        )
    }
}

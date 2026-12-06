package com.velo.feature.liveride.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.liveride.LiveRideRoute
import kotlinx.serialization.Serializable

@Serializable
data object LiveRideDestination

fun NavController.navigateToLiveRide(navOptions: NavOptions? = null) = navigate(LiveRideDestination, navOptions)

fun NavGraphBuilder.liveRideScreen(onDone: () -> Unit, onOpenRideSetup: () -> Unit) {
    composable<LiveRideDestination> { LiveRideRoute(onDone = onDone, onOpenRideSetup = onOpenRideSetup) }
}

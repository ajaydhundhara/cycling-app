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

/** @param onViewRide opens the details of the ride just finished (UUID string). */
fun NavGraphBuilder.liveRideScreen(onDone: () -> Unit, onOpenRideSetup: () -> Unit, onViewRide: (String) -> Unit) {
    composable<LiveRideDestination> { LiveRideRoute(onDone = onDone, onOpenRideSetup = onOpenRideSetup, onViewRide = onViewRide) }
}

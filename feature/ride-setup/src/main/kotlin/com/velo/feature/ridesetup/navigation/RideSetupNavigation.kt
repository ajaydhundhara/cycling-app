package com.velo.feature.ridesetup.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.ridesetup.RideSetupRoute
import kotlinx.serialization.Serializable

@Serializable
data object RideSetupDestination

fun NavController.navigateToRideSetup(navOptions: NavOptions? = null) = navigate(RideSetupDestination, navOptions)

fun NavGraphBuilder.rideSetupScreen(onRideStarted: () -> Unit, onOpenLiveRide: () -> Unit, onOpenSensors: () -> Unit) {
    composable<RideSetupDestination> {
        RideSetupRoute(onRideStarted = onRideStarted, onOpenLiveRide = onOpenLiveRide, onOpenSensors = onOpenSensors)
    }
}

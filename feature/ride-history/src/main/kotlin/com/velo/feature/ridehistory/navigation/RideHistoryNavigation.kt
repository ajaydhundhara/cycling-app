package com.velo.feature.ridehistory.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.ridehistory.RideHistoryRoute
import kotlinx.serialization.Serializable

@Serializable
data object RideHistoryDestination

fun NavController.navigateToRideHistory(navOptions: NavOptions? = null) = navigate(RideHistoryDestination, navOptions)

/** @param onOpenRide called with the ride id (UUID string). */
fun NavGraphBuilder.rideHistoryScreen(onOpenRide: (String) -> Unit) {
    composable<RideHistoryDestination> { RideHistoryRoute(onOpenRide = onOpenRide) }
}

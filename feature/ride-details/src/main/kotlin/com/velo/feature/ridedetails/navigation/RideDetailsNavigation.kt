package com.velo.feature.ridedetails.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.ridedetails.RideDetailsRoute
import kotlinx.serialization.Serializable

/** [rideId] is a ride UUID; the name must match `RideDetailsViewModel.ARG_RIDE_ID`. */
@Serializable
data class RideDetailsDestination(val rideId: String)

fun NavController.navigateToRideDetails(rideId: String, navOptions: NavOptions? = null) =
    navigate(RideDetailsDestination(rideId), navOptions)

/**
 * @param onBack leaves the screen; also called after the ride was deleted.
 * @param onExportRide opens Export for this ride (UUID string).
 */
fun NavGraphBuilder.rideDetailsScreen(onBack: () -> Unit, onExportRide: (String) -> Unit) {
    composable<RideDetailsDestination> { RideDetailsRoute(onBack = onBack, onExportRide = onExportRide) }
}

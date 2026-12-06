package com.velo.feature.ridehistory.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.ridehistory.RideHistoryScreen
import kotlinx.serialization.Serializable

@Serializable
data object RideHistoryDestination

fun NavController.navigateToRideHistory(navOptions: NavOptions? = null) = navigate(RideHistoryDestination, navOptions)

fun NavGraphBuilder.rideHistoryScreen() {
    composable<RideHistoryDestination> { RideHistoryScreen() }
}

package com.velo.feature.home.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.home.HomeRoute
import kotlinx.serialization.Serializable

@Serializable
data object HomeDestination

fun NavController.navigateToHome(navOptions: NavOptions? = null) = navigate(HomeDestination, navOptions)

/**
 * @param onOpenRide called with a ride id; wired to Ride Details in Milestone 5.
 */
fun NavGraphBuilder.homeScreen(
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
    onOpenRide: (String) -> Unit,
) {
    composable<HomeDestination> {
        HomeRoute(onStartRide = onStartRide, onEditGoals = onEditGoals, onOpenRide = onOpenRide)
    }
}

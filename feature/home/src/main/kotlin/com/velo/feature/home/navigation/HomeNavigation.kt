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

fun NavGraphBuilder.homeScreen(
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
) {
    composable<HomeDestination> {
        HomeRoute(onStartRide = onStartRide, onEditGoals = onEditGoals)
    }
}

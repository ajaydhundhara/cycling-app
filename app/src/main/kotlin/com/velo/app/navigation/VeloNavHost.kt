package com.velo.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.velo.feature.home.navigation.HomeDestination
import com.velo.feature.home.navigation.homeScreen
import com.velo.feature.progress.navigation.progressScreen
import com.velo.feature.ridehistory.navigation.rideHistoryScreen
import com.velo.feature.ridesetup.navigation.rideSetupScreen
import com.velo.feature.settings.navigation.navigateToSettings
import com.velo.feature.settings.navigation.profileScreen
import com.velo.feature.settings.navigation.settingsScreen

@Composable
fun VeloNavHost(
    navController: NavHostController,
    onNavigateToTopLevel: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeDestination,
        modifier = modifier,
    ) {
        homeScreen(
            onStartRide = { onNavigateToTopLevel(TopLevelDestination.RIDE) },
            onEditGoals = { navController.navigateToSettings() },
            // Ride Details arrives in Milestone 5; rides cannot exist before then.
            onOpenRide = { onNavigateToTopLevel(TopLevelDestination.HISTORY) },
        )
        rideSetupScreen()
        rideHistoryScreen()
        progressScreen()
        profileScreen(onOpenSettings = { navController.navigateToSettings() })
        settingsScreen(onBack = { navController.popBackStack() })
    }
}

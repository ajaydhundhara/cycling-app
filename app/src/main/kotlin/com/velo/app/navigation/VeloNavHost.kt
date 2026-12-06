package com.velo.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.navOptions
import com.velo.feature.home.navigation.HomeDestination
import com.velo.feature.home.navigation.homeScreen
import com.velo.feature.liveride.navigation.liveRideScreen
import com.velo.feature.liveride.navigation.navigateToLiveRide
import com.velo.feature.progress.navigation.progressScreen
import com.velo.feature.ridehistory.navigation.rideHistoryScreen
import com.velo.feature.ridesetup.navigation.rideSetupScreen
import com.velo.feature.sensormanagement.navigation.navigateToSensorManagement
import com.velo.feature.sensormanagement.navigation.sensorManagementScreen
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
        rideSetupScreen(
            onRideStarted = { navController.navigateToLiveRide(navOptions { launchSingleTop = true }) },
            onOpenLiveRide = { navController.navigateToLiveRide(navOptions { launchSingleTop = true }) },
            onOpenSensors = { navController.navigateToSensorManagement() },
        )
        liveRideScreen(
            onDone = { onNavigateToTopLevel(TopLevelDestination.HOME) },
            onOpenRideSetup = { onNavigateToTopLevel(TopLevelDestination.RIDE) },
        )
        rideHistoryScreen()
        progressScreen()
        profileScreen(
            onOpenSettings = { navController.navigateToSettings() },
            onOpenSensors = { navController.navigateToSensorManagement() },
        )
        settingsScreen(
            onBack = { navController.popBackStack() },
            onOpenSensors = { navController.navigateToSensorManagement() },
        )
        sensorManagementScreen(onBack = { navController.popBackStack() })
    }
}

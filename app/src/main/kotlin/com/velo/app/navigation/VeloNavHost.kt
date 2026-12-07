package com.velo.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.navOptions
import com.velo.feature.export.navigation.exportScreen
import com.velo.feature.export.navigation.navigateToExport
import com.velo.feature.home.navigation.HomeDestination
import com.velo.feature.home.navigation.homeScreen
import com.velo.feature.liveride.navigation.liveRideScreen
import com.velo.feature.liveride.navigation.navigateToLiveRide
import com.velo.feature.progress.navigation.progressScreen
import com.velo.feature.ridedetails.navigation.navigateToRideDetails
import com.velo.feature.ridedetails.navigation.rideDetailsScreen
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
            onOpenRide = { navController.navigateToRideDetails(it) },
        )
        rideSetupScreen(
            onRideStarted = { navController.navigateToLiveRide(navOptions { launchSingleTop = true }) },
            onOpenLiveRide = { navController.navigateToLiveRide(navOptions { launchSingleTop = true }) },
            onOpenSensors = { navController.navigateToSensorManagement() },
        )
        liveRideScreen(
            onDone = { onNavigateToTopLevel(TopLevelDestination.HOME) },
            onOpenRideSetup = { onNavigateToTopLevel(TopLevelDestination.RIDE) },
            // The finished ride opens on top of History, so Back lands on the ride list.
            onViewRide = { id ->
                onNavigateToTopLevel(TopLevelDestination.HISTORY)
                navController.navigateToRideDetails(id)
            },
        )
        rideHistoryScreen(onOpenRide = { navController.navigateToRideDetails(it) })
        rideDetailsScreen(
            onBack = { navController.popBackStack() },
            onExportRide = { navController.navigateToExport(rideId = it) },
        )
        progressScreen()
        profileScreen(
            onOpenSettings = { navController.navigateToSettings() },
            onOpenSensors = { navController.navigateToSensorManagement() },
            onOpenExport = { navController.navigateToExport() },
        )
        settingsScreen(
            onBack = { navController.popBackStack() },
            onOpenSensors = { navController.navigateToSensorManagement() },
            onOpenExport = { navController.navigateToExport() },
        )
        sensorManagementScreen(onBack = { navController.popBackStack() })
        exportScreen(onBack = { navController.popBackStack() })
    }
}

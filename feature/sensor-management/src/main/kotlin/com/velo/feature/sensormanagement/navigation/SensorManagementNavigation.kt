package com.velo.feature.sensormanagement.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.sensormanagement.SensorManagementRoute
import kotlinx.serialization.Serializable

@Serializable
data object SensorManagementDestination

fun NavController.navigateToSensorManagement(navOptions: NavOptions? = null) = navigate(SensorManagementDestination, navOptions)

fun NavGraphBuilder.sensorManagementScreen(onBack: () -> Unit) {
    composable<SensorManagementDestination> { SensorManagementRoute(onBack = onBack) }
}

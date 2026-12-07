package com.velo.feature.export.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.export.ExportRoute
import kotlinx.serialization.Serializable

/** [rideId]: a ride UUID to preselect, or null to start with all rides. The name must match `ExportViewModel.ARG_RIDE_ID`. */
@Serializable
data class ExportDestination(val rideId: String? = null)

fun NavController.navigateToExport(rideId: String? = null, navOptions: NavOptions? = null) =
    navigate(ExportDestination(rideId), navOptions)

fun NavGraphBuilder.exportScreen(onBack: () -> Unit) {
    composable<ExportDestination> { ExportRoute(onBack = onBack) }
}

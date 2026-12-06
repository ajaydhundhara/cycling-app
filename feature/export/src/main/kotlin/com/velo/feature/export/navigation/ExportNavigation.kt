package com.velo.feature.export.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.export.ExportRoute
import kotlinx.serialization.Serializable

@Serializable
data object ExportDestination

fun NavController.navigateToExport(navOptions: NavOptions? = null) = navigate(ExportDestination, navOptions)

fun NavGraphBuilder.exportScreen(onBack: () -> Unit) {
    composable<ExportDestination> { ExportRoute(onBack = onBack) }
}

package com.velo.feature.progress.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.progress.ProgressScreen
import kotlinx.serialization.Serializable

@Serializable
data object ProgressDestination

fun NavController.navigateToProgress(navOptions: NavOptions? = null) = navigate(ProgressDestination, navOptions)

fun NavGraphBuilder.progressScreen() {
    composable<ProgressDestination> { ProgressScreen() }
}

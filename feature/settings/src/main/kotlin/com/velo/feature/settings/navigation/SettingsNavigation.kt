package com.velo.feature.settings.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.compose.composable
import com.velo.feature.settings.ProfileRoute
import com.velo.feature.settings.SettingsRoute
import kotlinx.serialization.Serializable

@Serializable
data object ProfileDestination

@Serializable
data object SettingsDestination

fun NavController.navigateToProfile(navOptions: NavOptions? = null) = navigate(ProfileDestination, navOptions)
fun NavController.navigateToSettings(navOptions: NavOptions? = null) = navigate(SettingsDestination, navOptions)

fun NavGraphBuilder.profileScreen(onOpenSettings: () -> Unit, onOpenSensors: () -> Unit, onOpenExport: () -> Unit) {
    composable<ProfileDestination> { ProfileRoute(onOpenSettings = onOpenSettings, onOpenSensors = onOpenSensors, onOpenExport = onOpenExport) }
}

fun NavGraphBuilder.settingsScreen(onBack: () -> Unit, onOpenSensors: () -> Unit, onOpenExport: () -> Unit) {
    composable<SettingsDestination> { SettingsRoute(onBack = onBack, onOpenSensors = onOpenSensors, onOpenExport = onOpenExport) }
}

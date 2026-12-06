package com.velo.app.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.graphics.vector.ImageVector
import com.velo.app.R
import com.velo.feature.home.navigation.HomeDestination
import com.velo.feature.progress.navigation.ProgressDestination
import com.velo.feature.ridehistory.navigation.RideHistoryDestination
import com.velo.feature.ridesetup.navigation.RideSetupDestination
import com.velo.feature.settings.navigation.ProfileDestination
import kotlin.reflect.KClass

/** The five bottom-navigation destinations. */
enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @StringRes val label: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(HomeDestination, HomeDestination::class, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    RIDE(RideSetupDestination, RideSetupDestination::class, R.string.nav_ride, Icons.AutoMirrored.Filled.DirectionsBike, Icons.AutoMirrored.Outlined.DirectionsBike),
    HISTORY(RideHistoryDestination, RideHistoryDestination::class, R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
    PROGRESS(ProgressDestination, ProgressDestination::class, R.string.nav_progress, Icons.Filled.Insights, Icons.Outlined.Insights),
    PROFILE(ProfileDestination, ProfileDestination::class, R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person),
}

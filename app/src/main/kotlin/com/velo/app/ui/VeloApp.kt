package com.velo.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.velo.core.common.MetricFormatter
import com.velo.core.model.LiveRideState
import com.velo.core.model.TrackingStatus
import com.velo.core.model.UnitSystem
import com.velo.feature.liveride.navigation.LiveRideDestination
import com.velo.feature.liveride.navigation.navigateToLiveRide
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navOptions
import com.velo.app.R
import com.velo.app.navigation.TopLevelDestination
import com.velo.app.navigation.VeloNavHost
import com.velo.core.designsystem.theme.VeloTheme
import kotlin.reflect.KClass

@Composable
fun VeloApp(
    navController: NavHostController = rememberNavController(),
    activeRide: LiveRideState = LiveRideState.Idle,
    openLiveRide: Boolean = false,
    onLiveRideOpened: () -> Unit = {},
    unitSystem: UnitSystem = UnitSystem.METRIC,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val onLiveRide = currentDestination?.hasRoute(LiveRideDestination::class) == true
    // The graph is flat, so a detail screen (Ride details, Settings, Sensors, Export) belongs to the
    // tab it was opened from. Switching tabs pops to the start destination (Home), so the stack
    // holds Home plus at most one other tab: that tab owns the detail screen, otherwise Home does.
    val selectedTab = remember(backStackEntry) {
        currentDestination?.topLevel() ?: TopLevelDestination.entries
            .sortedBy { it == TopLevelDestination.HOME }
            .firstOrNull { navController.hasOnBackStack(it) }
    }
    val openLive = { navController.navigateToLiveRide(navOptions { launchSingleTop = true }) }

    LaunchedEffect(openLiveRide, backStackEntry != null) {
        if (openLiveRide && backStackEntry != null) {
            openLive()
            onLiveRideOpened()
        }
    }

    val navigateToTopLevel: (TopLevelDestination) -> Unit = { destination ->
        navController.navigate(
            destination.route,
            navOptions {
                // Single back stack per tab: pop to start, save/restore tab state.
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            // The live dashboard is a focused full screen; everywhere else a running ride stays one tap away.
            if (!onLiveRide) Column {
            if (activeRide.status != TrackingStatus.IDLE) ActiveRideBar(activeRide, unitSystem, onClick = openLive)
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = destination == selectedTab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTopLevel(destination) },
                        icon = {
                            Icon(
                                if (selected) destination.selectedIcon else destination.unselectedIcon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(stringResource(destination.label)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = VeloTheme.colors.textSecondary,
                            unselectedTextColor = VeloTheme.colors.textSecondary,
                            selectedTextColor = VeloTheme.colors.textPrimary,
                        ),
                    )
                }
            }
            }
        },
    ) { padding ->
        VeloNavHost(
            navController = navController,
            onNavigateToTopLevel = navigateToTopLevel,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        )
    }
}

@Composable
private fun ActiveRideBar(ride: LiveRideState, unitSystem: UnitSystem, onClick: () -> Unit) {
    val recording = ride.status == TrackingStatus.ACTIVE
    val distance = MetricFormatter.distance(ride.distanceMeters, unitSystem)
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = VeloTheme.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.md),
        ) {
            Icon(Icons.AutoMirrored.Outlined.DirectionsBike, contentDescription = null)
            Text(
                stringResource(if (recording) R.string.active_ride_recording else R.string.active_ride_paused),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${distance.value} ${distance.unit} · ${MetricFormatter.duration(ride.elapsedDurationMillis)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(R.string.active_ride_open), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun NavHostController.hasOnBackStack(destination: TopLevelDestination): Boolean =
    runCatching {
        @Suppress("UNCHECKED_CAST")
        getBackStackEntry(destination.routeClass as KClass<Any>)
    }.isSuccess

private fun NavDestination.topLevel(): TopLevelDestination? =
    TopLevelDestination.entries.firstOrNull { destination -> hierarchy.any { it.hasRoute(destination.routeClass) } }

package com.velo.feature.ridehistory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.theme.VeloTheme

/**
 * Milestone 1 skeleton. Ride list, filters (7 days / 30 days / custom) and
 * detail navigation are implemented in Milestone 5 on top of Room data.
 */
@Composable
internal fun RideHistoryScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = VeloTheme.spacing.screenHorizontal, vertical = VeloTheme.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.lg),
    ) {
        Text(
            stringResource(R.string.history_title),
            style = MaterialTheme.typography.headlineLarge,
            color = VeloTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        EmptyState(
            icon = Icons.Outlined.History,
            title = stringResource(R.string.history_empty_title),
            message = stringResource(R.string.history_empty_message),
        )
    }
}

package com.velo.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.theme.VeloTheme

internal enum class ProgressPeriod(val label: Int) {
    DAILY(R.string.progress_daily),
    WEEKLY(R.string.progress_weekly),
    MONTHLY(R.string.progress_monthly),
}

/**
 * Milestone 1 skeleton. Analytics are computed from persisted rides in Milestone 6;
 * the period selector is UI-only until then.
 */
@Composable
internal fun ProgressScreen(modifier: Modifier = Modifier) {
    var period by rememberSaveable { mutableStateOf(ProgressPeriod.WEEKLY) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = VeloTheme.spacing.screenHorizontal, vertical = VeloTheme.spacing.xl),
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.lg),
    ) {
        Text(
            stringResource(R.string.progress_title),
            style = MaterialTheme.typography.headlineLarge,
            color = VeloTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ProgressPeriod.entries.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = item == period,
                    onClick = { period = item },
                    shape = SegmentedButtonDefaults.itemShape(index, ProgressPeriod.entries.size),
                ) { Text(stringResource(item.label)) }
            }
        }
        EmptyState(
            icon = Icons.Outlined.Insights,
            title = stringResource(R.string.progress_empty_title),
            message = stringResource(R.string.progress_empty_message),
        )
    }
}

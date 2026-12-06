package com.velo.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.velo.core.designsystem.theme.VeloTheme

/** A number with a smaller unit suffix, aligned on the text baseline. */
@Composable
fun MetricValue(
    value: String,
    unit: String?,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = VeloTheme.metricTypography.medium,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            style = valueStyle,
            color = VeloTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier.alignByBaseline(),
        )
        if (!unit.isNullOrEmpty()) {
            Spacer(Modifier.width(VeloTheme.spacing.xs))
            Text(
                text = unit,
                style = VeloTheme.metricTypography.unit,
                color = VeloTheme.colors.textSecondary,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

/** Label above a [MetricValue]. Read by screen readers as a single phrase. */
@Composable
fun MetricTile(
    label: String,
    value: String,
    unit: String?,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = VeloTheme.metricTypography.medium,
) {
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = "$label: $value ${unit.orEmpty()}".trim() },
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.xs),
    ) {
        Text(
            text = label.uppercase(),
            style = VeloTheme.metricTypography.label,
            color = VeloTheme.colors.textSecondary,
            maxLines = 1,
        )
        MetricValue(value = value, unit = unit, valueStyle = valueStyle)
    }
}

@Preview
@Composable
private fun MetricTilePreview() {
    VeloTheme(darkTheme = true) {
        MetricTile(label = "Distance", value = "24.60", unit = "km")
    }
}

package com.velo.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.velo.core.designsystem.theme.VeloTheme

/** One bar: a short axis label, its value, and whether it is highlighted (e.g. today). */
@Immutable
data class BarEntry(val label: String, val value: Double, val highlighted: Boolean = false)

/**
 * Minimal bar chart for small dashboard summaries (e.g. distance per weekday).
 * Values must be ≥ 0; bars scale to the largest value. Full analytic charts use
 * a chart library (DECISIONS O-4); this stays dependency-free for the dashboard.
 */
@Composable
fun SimpleBarChart(
    entries: List<BarEntry>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 120.dp,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val trackColor = VeloTheme.colors.surfaceHigh
    val max = entries.maxOfOrNull { it.value }?.takeIf { it > 0 } ?: 1.0
    Column(
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm),
    ) {
        Canvas(Modifier.fillMaxWidth().height(chartHeight)) {
            if (entries.isEmpty()) return@Canvas
            val slot = size.width / entries.size
            val barWidth = slot * 0.5f
            val radius = CornerRadius(barWidth / 2, barWidth / 2)
            entries.forEachIndexed { i, entry ->
                val left = i * slot + (slot - barWidth) / 2
                drawRoundRect(trackColor, Offset(left, 0f), Size(barWidth, size.height), radius)
                val h = (entry.value.coerceAtLeast(0.0) / max).toFloat() * size.height
                if (h > 0f) {
                    drawRoundRect(
                        color = if (entry.highlighted) barColor else mutedColor,
                        topLeft = Offset(left, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            entries.forEach { entry ->
                Text(
                    entry.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.highlighted) VeloTheme.colors.textPrimary else VeloTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Preview
@Composable
private fun SimpleBarChartPreview() {
    VeloTheme(darkTheme = true) {
        SimpleBarChart(
            entries = listOf("M" to 12.0, "T" to 0.0, "W" to 24.5, "T" to 8.0, "F" to 31.0, "S" to 0.0, "S" to 0.0)
                .mapIndexed { i, (l, v) -> BarEntry(l, v, highlighted = i == 4) },
            contentDescription = "Preview chart",
        )
    }
}

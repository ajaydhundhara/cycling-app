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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.velo.core.designsystem.theme.VeloTheme

/** One bar: a short axis label, its value, and whether it is highlighted (e.g. today). */
@Immutable
data class BarEntry(val label: String, val value: Double, val highlighted: Boolean = false)

/**
 * Dependency-free bar chart (DECISIONS D-033). Values must be ≥ 0; bars scale to the largest
 * value or [referenceValue], whichever is higher. [referenceValue] (e.g. a goal) is drawn as a
 * dashed line. [topLabel] states the scale (the value at the top of the chart). The chart is one
 * accessibility node: [contentDescription] must state the values in words.
 */
@Composable
fun SimpleBarChart(
    entries: List<BarEntry>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 120.dp,
    referenceValue: Double? = null,
    topLabel: String? = null,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val trackColor = VeloTheme.colors.surfaceHigh
    val referenceColor = VeloTheme.colors.warning
    val reference = referenceValue?.takeIf { it > 0 && it.isFinite() }
    val max = maxOf(entries.maxOfOrNull { it.value } ?: 0.0, reference ?: 0.0).takeIf { it > 0 } ?: 1.0
    Column(
        modifier = modifier.clearAndSetSemantics { this.contentDescription = contentDescription },
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm),
    ) {
        topLabel?.let { ChartScaleLabel(it) }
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
            reference?.let {
                val y = size.height - (it / max).toFloat() * size.height
                drawLine(
                    color = referenceColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
            }
        }
        ChartLabels(entries.map { it.label to it.highlighted })
    }
}

/** One point of a [SimpleLineChart]; a null value is a gap (no data), never drawn as zero. */
@Immutable
data class LineEntry(val label: String, val value: Double?, val highlighted: Boolean = false)

/**
 * Dependency-free line chart for averages over time. Consecutive values are joined; a null value
 * breaks the line so a period without rides is not shown as a speed of zero. The y axis runs from
 * 0 to the largest value; [topLabel] states it.
 */
@Composable
fun SimpleLineChart(
    entries: List<LineEntry>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 120.dp,
    topLabel: String? = null,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = VeloTheme.colors.surfaceHigh
    val max = entries.mapNotNull { it.value }.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column(
        modifier = modifier.clearAndSetSemantics { this.contentDescription = contentDescription },
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm),
    ) {
        topLabel?.let { ChartScaleLabel(it) }
        Canvas(Modifier.fillMaxWidth().height(chartHeight)) {
            if (entries.isEmpty()) return@Canvas
            val slot = size.width / entries.size
            val stroke = 3.dp.toPx()
            val inset = 6.dp.toPx()
            val usable = size.height - 2 * inset
            drawLine(gridColor, Offset(0f, size.height - inset), Offset(size.width, size.height - inset), 1.dp.toPx())
            drawLine(gridColor, Offset(0f, inset), Offset(size.width, inset), 1.dp.toPx())
            fun point(i: Int, v: Double) = Offset(i * slot + slot / 2, inset + usable - (v / max).toFloat() * usable)
            var previous: Offset? = null
            entries.forEachIndexed { i, entry ->
                val v = entry.value?.takeIf { it.isFinite() && it >= 0 }
                if (v == null) {
                    previous = null
                    return@forEachIndexed
                }
                val p = point(i, v)
                previous?.let { drawLine(lineColor, it, p, stroke, cap = StrokeCap.Round) }
                drawCircle(lineColor, radius = if (entry.highlighted) 6.dp.toPx() else 4.dp.toPx(), center = p)
                previous = p
            }
        }
        ChartLabels(entries.map { it.label to it.highlighted })
    }
}

@Composable
private fun ChartScaleLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = VeloTheme.colors.textSecondary)
}

@Composable
private fun ChartLabels(labels: List<Pair<String, Boolean>>) {
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { (label, highlighted) ->
            Text(
                label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) VeloTheme.colors.textPrimary else VeloTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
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

@Preview
@Composable
private fun SimpleLineChartPreview() {
    VeloTheme(darkTheme = true) {
        SimpleLineChart(
            entries = listOf(24.1, null, 26.3, 25.0, null, 27.8, 26.9).mapIndexed { i, v -> LineEntry("${i + 1}", v, highlighted = i == 6) },
            contentDescription = "Preview chart",
            topLabel = "27.8 km/h",
        )
    }
}

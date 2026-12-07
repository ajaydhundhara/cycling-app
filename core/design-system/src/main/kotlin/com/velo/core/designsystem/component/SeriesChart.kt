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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.velo.core.designsystem.theme.VeloTheme

/**
 * Dependency-free chart of one measurement over time (D-033), for many evenly spaced values.
 *
 * Consecutive values are joined; a null value is a gap (no data, e.g. a pause) and breaks the line,
 * a lone value between gaps is a dot. The y axis runs from [yMin] to [yMax]; [topLabel] and
 * [bottomLabel] state them, [startLabel] and [endLabel] the time axis. The chart is one
 * accessibility node: [contentDescription] must summarise it in words.
 */
@Composable
fun TimeSeriesChart(
    values: List<Double?>,
    yMin: Double,
    yMax: Double,
    contentDescription: String,
    topLabel: String,
    bottomLabel: String,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 140.dp,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = VeloTheme.colors.surfaceHigh
    val range = (yMax - yMin).takeIf { it > 0 && it.isFinite() } ?: 1.0
    Column(
        modifier = modifier.clearAndSetSemantics { this.contentDescription = contentDescription },
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.xs),
    ) {
        AxisLabel(topLabel)
        Canvas(Modifier.fillMaxWidth().height(chartHeight)) {
            val inset = 4.dp.toPx()
            val usable = size.height - 2 * inset
            drawLine(gridColor, Offset(0f, inset), Offset(size.width, inset), 1.dp.toPx())
            drawLine(gridColor, Offset(0f, size.height - inset), Offset(size.width, size.height - inset), 1.dp.toPx())
            if (values.isEmpty()) return@Canvas
            val step = if (values.size > 1) size.width / (values.size - 1) else 0f
            fun point(i: Int, v: Double): Offset {
                val y = ((v - yMin) / range).coerceIn(0.0, 1.0).toFloat()
                return Offset(if (values.size > 1) i * step else size.width / 2, inset + usable - y * usable)
            }
            val path = Path()
            var runLength = 0
            values.forEachIndexed { i, raw ->
                val v = raw?.takeIf { it.isFinite() }
                if (v == null) {
                    runLength = 0
                    return@forEachIndexed
                }
                val p = point(i, v)
                if (runLength == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                val next = values.getOrNull(i + 1)?.takeIf { it.isFinite() }
                if (runLength == 0 && next == null) drawCircle(lineColor, radius = 2.5.dp.toPx(), center = p)
                runLength++
            }
            drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AxisLabel("$startLabel · $bottomLabel")
            AxisLabel(endLabel)
        }
    }
}

@Composable
private fun AxisLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = VeloTheme.colors.textSecondary, maxLines = 1)
}

@Preview
@Composable
private fun TimeSeriesChartPreview() {
    VeloTheme(darkTheme = true) {
        TimeSeriesChart(
            values = List(60) { i -> if (i in 20..25) null else 20.0 + 6 * kotlin.math.sin(i / 6.0) },
            yMin = 0.0,
            yMax = 26.0,
            contentDescription = "Preview chart",
            topLabel = "26 km/h",
            bottomLabel = "0",
            startLabel = "0:00",
            endLabel = "1:00:00",
        )
    }
}

package com.velo.feature.ridedetails

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.domain.calculation.route.RouteShape
import kotlin.math.max
import kotlin.math.min

/**
 * Draws a [RouteShape] to scale, centred, without a map (no provider is chosen yet, DECISIONS O-1).
 * North is up. Each segment is its own line; the start is a filled dot, the end a ringed dot.
 */
@Composable
internal fun RouteCanvas(
    shape: RouteShape,
    contentDescription: String,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val startColor = VeloTheme.colors.positive
    val endColor = VeloTheme.colors.textPrimary
    val background = VeloTheme.colors.surfaceHigh
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(background, MaterialTheme.shapes.large)
            .clearAndSetSemantics { this.contentDescription = contentDescription },
    ) {
        val padding = 20.dp.toPx()
        val availableWidth = size.width - 2 * padding
        val availableHeight = size.height - 2 * padding
        // Never scale a tiny route (or a single point) up to fill the card: at least 50 m across.
        val routeWidth = max(shape.widthMeters, 1.0)
        val routeHeight = max(shape.heightMeters, 1.0)
        val scale = min(min(availableWidth / routeWidth, availableHeight / routeHeight), min(availableWidth, availableHeight) / 50.0).toFloat()
        val offsetX = padding + (availableWidth - shape.widthMeters.toFloat() * scale) / 2
        val offsetY = padding + (availableHeight - shape.heightMeters.toFloat() * scale) / 2
        fun map(x: Float, y: Float) = Offset(offsetX + x * scale, offsetY + (shape.heightMeters.toFloat() - y) * scale)

        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        shape.segments.forEach { segment ->
            if (segment.size == 1) {
                drawCircle(lineColor, radius = 2.dp.toPx(), center = map(segment[0].x, segment[0].y))
                return@forEach
            }
            val path = Path()
            segment.forEachIndexed { i, p ->
                val o = map(p.x, p.y)
                if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
            }
            drawPath(path, lineColor, style = stroke)
        }
        val end = map(shape.end.x, shape.end.y)
        drawCircle(endColor, radius = 7.dp.toPx(), center = end)
        drawCircle(background, radius = 4.dp.toPx(), center = end)
        drawCircle(startColor, radius = 6.dp.toPx(), center = map(shape.start.x, shape.start.y))
    }
}

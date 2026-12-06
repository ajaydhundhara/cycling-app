package com.velo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.velo.core.designsystem.theme.VeloTheme

/** Section title with optional trailing action slot. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = VeloTheme.colors.textPrimary)
        trailing?.invoke()
    }
}

/** Friendly empty state used when no persisted data exists yet. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String?,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(VeloTheme.spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.md),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        }
        if (!title.isNullOrEmpty()) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = VeloTheme.colors.textPrimary, textAlign = TextAlign.Center)
        }
        Text(message, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/**
 * Goal progress bar. [progress] is the raw ratio (may exceed 1 when the goal is
 * surpassed); the bar is clamped but the label reports the true percentage.
 */
@Composable
fun GoalProgress(
    label: String,
    progress: Float,
    detail: String,
    modifier: Modifier = Modifier,
) {
    val percent = (progress.coerceAtLeast(0f) * 100).toInt()
    Column(
        modifier = modifier.semantics { contentDescription = "$label: $percent percent. $detail" },
        verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = VeloTheme.colors.textPrimary)
            Text("$percent%", style = VeloTheme.metricTypography.unit, color = MaterialTheme.colorScheme.primary)
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = VeloTheme.colors.surfaceHigh,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Text(detail, style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
    }
}

enum class StatusLevel { OK, WARNING, UNAVAILABLE }

/** Compact status pill (e.g. GPS / sensor state) with a colour dot plus text, never colour alone. */
@Composable
fun StatusPill(
    text: String,
    level: StatusLevel,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val dot = when (level) {
        StatusLevel.OK -> VeloTheme.colors.positive
        StatusLevel.WARNING -> VeloTheme.colors.warning
        StatusLevel.UNAVAILABLE -> VeloTheme.colors.textSecondary
    }
    Row(
        modifier = modifier
            .background(VeloTheme.colors.surfaceHigh, CircleShape)
            .padding(horizontal = VeloTheme.spacing.md, vertical = VeloTheme.spacing.xs + VeloTheme.spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = dot, modifier = Modifier.size(16.dp))
        } else {
            Box(Modifier.size(8.dp).background(dot, CircleShape))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = VeloTheme.colors.textPrimary)
    }
}

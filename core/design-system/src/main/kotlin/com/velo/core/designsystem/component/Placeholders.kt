package com.velo.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.velo.core.designsystem.theme.VeloTheme

/**
 * Stand-in for a map. The map provider decision is deferred (see DECISIONS.md);
 * route recording never depends on this view.
 */
@Composable
fun MapPlaceholder(
    message: String,
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(VeloTheme.colors.surfaceHigh, MaterialTheme.shapes.large)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm),
        ) {
            Icon(Icons.Outlined.Map, contentDescription = null, tint = VeloTheme.colors.textSecondary, modifier = Modifier.size(28.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = VeloTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

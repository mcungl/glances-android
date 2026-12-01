package dev.emsi.glances.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.emsi.glances.fleet.Metric

@Composable
internal fun UsageBar(metric: Metric, track: Color = MaterialTheme.colorScheme.surfaceContainerHighest, height: Int = 6) {
    val target = ((metric.percent ?: 0.0) / 100).toFloat().coerceIn(0f, 1f)
    val fraction by animateFloatAsState(target, label = "usage")
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(CircleShape)
            .background(track),
    ) {
        if (metric.percent != null) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                    .clip(CircleShape)
                    .background(toneColor(metric.tone)),
            )
        }
    }
}

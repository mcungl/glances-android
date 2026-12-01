package dev.emsi.glances.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.summary
import dev.emsi.glances.model.Format
import dev.emsi.glances.model.Snapshot
import dev.emsi.glances.ui.components.statusColor

@Composable
internal fun StatusPanel(summary: ServerSummary, s: Snapshot?, now: Long) {
    val down = summary.isUp == false
    val container = if (down) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val onContainer = if (down) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    val secondary = if (down) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(color = container, contentColor = onContainer, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(statusColor(summary), CircleShape))
                Spacer(Modifier.width(12.dp))
                Text(
                    when {
                        down -> summary.reason
                        summary.isUp == null -> "Not checked yet"
                        summary.isStale -> "Up, but data is stale"
                        else -> "Up"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(6.dp))
            val lines = buildList {
                if (down) {
                    summary.error?.let { add(it) }
                    if (summary.hasMetrics) add("Last seen up ${Format.age(summary.lastSeenUpMillis, now)}. The numbers below are from then.")
                } else if (summary.isStale) {
                    add("No fresh data since ${Format.age(summary.lastSeenUpMillis, now)}. The numbers below are from then.")
                } else {
                    s?.uptimeSeconds?.let { add("Running for ${Format.uptime(it)} since the last boot") }
                }
                add(if (summary.checkedAtMillis == null) "Never checked" else "Checked ${Format.age(summary.checkedAtMillis, now)}")
            }
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = secondary, modifier = Modifier.padding(start = 26.dp, top = 2.dp)) }
        }
    }
}

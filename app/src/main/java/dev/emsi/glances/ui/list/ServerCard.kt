@file:OptIn(ExperimentalLayoutApi::class)

package dev.emsi.glances.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.emsi.glances.fleet.FleetEntry
import dev.emsi.glances.fleet.Metric
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.Tone
import dev.emsi.glances.fleet.summary
import dev.emsi.glances.model.Format
import dev.emsi.glances.model.Snapshot
import dev.emsi.glances.ui.LocalStatusColors
import dev.emsi.glances.ui.components.UsageBar
import dev.emsi.glances.ui.components.statusColor
import dev.emsi.glances.ui.components.toneColor
import dev.emsi.glances.ui.tabular
import kotlin.math.roundToInt

@Composable
internal fun ServerCard(entry: FleetEntry, summary: ServerSummary, now: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val down = summary.isUp == false
    val good = entry.lastGood
    val containerColor = if (down) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val contentColor = if (down) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    summary.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                StatusLabel(summary, good, now)
            }
            if (down) {
                Spacer(Modifier.height(4.dp))
                Text(
                    listOfNotNull(summary.error, summary.lastSeenUpMillis?.let { "last seen up ${Format.age(it, now)}" }).joinToString(" · ")
                        .ifEmpty { "No answer from the server" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (summary.hasMetrics) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    MetricGauge("CPU", summary.cpu, down, Modifier.weight(1f))
                    MetricGauge("Memory", summary.memory, down, Modifier.weight(1f))
                    MetricGauge("Disk", summary.disk, down, Modifier.weight(1f))
                }
                val facts = cardFacts(summary, good)
                if (facts.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FactLine(facts, muted = summary.isMuted, onError = down)
                }
            } else if (!down) {
                Spacer(Modifier.height(6.dp))
                Text("Waiting for the first reading", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatusLabel(summary: ServerSummary, good: Snapshot?, now: Long) {
    val (text, color) = when {
        summary.isUp == false -> summary.reason to MaterialTheme.colorScheme.error
        summary.isUp == null -> "Not checked" to MaterialTheme.colorScheme.onSurfaceVariant
        summary.isStale -> "Stale · ${Format.age(summary.lastSeenUpMillis, now)}" to LocalStatusColors.current.warning
        else -> (good?.uptimeSeconds?.let { "Up ${Format.uptime(it)}" } ?: "Up") to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(statusColor(summary), CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge.tabular(),
            color = if (summary.isUp == false) MaterialTheme.colorScheme.onErrorContainer else color,
            fontWeight = if (summary.isUp == false) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

private data class Fact(val text: String, val alert: Boolean = false)

private fun cardFacts(summary: ServerSummary, good: Snapshot?): List<Fact> = buildList {
    val total = summary.containersTotal
    val running = summary.containersRunning
    if (total != null && running != null && total > 0) {
        add(Fact("$running/$total containers", alert = running < total))
    }
    good?.load?.let { load ->
        add(Fact(load.cpuCores?.let { "load %.2f / %d".format(load.min5, it) } ?: "load %.2f".format(load.min5)))
    }
    good?.hottest?.let { add(Fact("${it.celsius.roundToInt()} °C")) }
}

@Composable
private fun FactLine(facts: List<Fact>, muted: Boolean, onError: Boolean) {
    val base = if (onError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        facts.forEach { fact ->
            Text(
                fact.text,
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = if (fact.alert && !muted) LocalStatusColors.current.warning else base,
                fontWeight = if (fact.alert && !muted) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun MetricGauge(label: String, metric: Metric, onError: Boolean, modifier: Modifier = Modifier) {
    val labelColor = if (onError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = labelColor)
        Text(
            Format.percent(metric.percent),
            style = MaterialTheme.typography.headlineSmall.tabular(),
            fontWeight = FontWeight.Medium,
            color = when (metric.tone) {
                Tone.WARNING, Tone.CRITICAL -> toneColor(metric.tone)
                Tone.MUTED -> if (onError) labelColor else toneColor(Tone.MUTED)
                else -> if (onError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            },
        )
        Spacer(Modifier.height(6.dp))
        UsageBar(metric, track = if (onError) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHighest)
    }
}

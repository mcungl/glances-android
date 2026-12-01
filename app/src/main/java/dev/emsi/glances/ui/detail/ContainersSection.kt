@file:OptIn(ExperimentalLayoutApi::class)

package dev.emsi.glances.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.emsi.glances.model.Container
import dev.emsi.glances.ui.LocalStatusColors
import dev.emsi.glances.ui.tabular

@Composable
internal fun ContainersSection(containers: List<Container>, muted: Boolean) {
    val running = containers.filter { it.isRunning }.sortedBy { it.name.lowercase() }
    val stopped = containers.filterNot { it.isRunning }.sortedBy { it.name.lowercase() }
    SectionTitle("Containers") {
        Text(
            if (containers.isEmpty()) "None" else "${running.size} of ${containers.size} running",
            style = MaterialTheme.typography.labelLarge.tabular(),
            color = if (stopped.isNotEmpty() && !muted) LocalStatusColors.current.warning else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    stopped.forEach { c ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp).semantics(mergeDescendants = true) {},
        ) {
            Box(Modifier.size(8.dp).background(if (muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error, CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(c.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(c.state.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyLarge, color = if (muted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error)
        }
    }
    if (running.isNotEmpty()) {
        if (stopped.isNotEmpty()) Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            running.forEach { c ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Box(Modifier.size(6.dp).background(if (muted) MaterialTheme.colorScheme.outline else LocalStatusColors.current.ok, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(c.name, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

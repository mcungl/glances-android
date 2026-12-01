package dev.emsi.glances.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.verdictOf
import dev.emsi.glances.ui.components.levelColor
import dev.emsi.glances.model.Format

@Composable
internal fun FleetHeader(summaries: List<ServerSummary>, now: Long, refreshing: Boolean, onOpen: (String) -> Unit) {
    val verdict = verdictOf(summaries, now)
    val oldestCheck = summaries.mapNotNull { it.checkedAtMillis }.minOrNull()
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(levelColor(verdict.level), CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(
                verdict.headline,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            when {
                refreshing -> "Checking now…"
                oldestCheck == null -> "Not checked yet"
                else -> "Checked ${Format.age(oldestCheck, now)}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, top = 2.dp),
        )
        if (verdict.issues.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            verdict.issues.take(4).forEach { issue ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpen(issue.serverId) }
                        .padding(horizontal = 4.dp),
                ) {
                    Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(8.dp).background(levelColor(issue.level), CircleShape))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(issue.text, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (verdict.issues.size > 4) {
                Text(
                    "and ${verdict.issues.size - 4} more",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 32.dp, top = 2.dp),
                )
            }
        }
    }
}

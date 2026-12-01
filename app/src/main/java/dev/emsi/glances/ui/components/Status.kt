package dev.emsi.glances.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.emsi.glances.fleet.IssueLevel
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.Tone
import dev.emsi.glances.ui.LocalStatusColors
import kotlinx.coroutines.delay

@Composable
internal fun toneColor(tone: Tone): Color = when (tone) {
    Tone.OK -> LocalStatusColors.current.ok
    Tone.WARNING -> LocalStatusColors.current.warning
    Tone.CRITICAL -> MaterialTheme.colorScheme.error
    Tone.MUTED -> MaterialTheme.colorScheme.outline
    Tone.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
internal fun statusColor(summary: ServerSummary): Color = when {
    summary.isUp == false -> MaterialTheme.colorScheme.error
    summary.isUp == null -> MaterialTheme.colorScheme.outline
    summary.isStale -> LocalStatusColors.current.warning
    else -> LocalStatusColors.current.ok
}

@Composable
internal fun rememberNow(): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(30_000); now = System.currentTimeMillis() }
    }
    return now
}

@Composable
internal fun levelColor(level: IssueLevel?): Color = when (level) {
    IssueLevel.CRITICAL -> MaterialTheme.colorScheme.error
    IssueLevel.WARNING -> LocalStatusColors.current.warning
    IssueLevel.INFO -> MaterialTheme.colorScheme.outline
    null -> LocalStatusColors.current.ok
}

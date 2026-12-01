@file:OptIn(ExperimentalMaterial3Api::class)

package dev.emsi.glances.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.emsi.glances.R
import dev.emsi.glances.model.Format
import dev.emsi.glances.fleet.FleetEntry
import dev.emsi.glances.fleet.SaveResult
import dev.emsi.glances.model.AddressResult
import dev.emsi.glances.model.Reachability
import dev.emsi.glances.fleet.Metric
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.Tone
import dev.emsi.glances.fleet.summary
import dev.emsi.glances.fleet.toneOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun toneColor(tone: Tone): Color = when (tone) {
    Tone.OK -> Color(0xFF2E7D32)
    Tone.WARNING -> Color(0xFFB26A00)
    Tone.CRITICAL -> MaterialTheme.colorScheme.error
    Tone.MUTED -> MaterialTheme.colorScheme.outline
    Tone.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun statusColor(summary: ServerSummary): Color = when (summary.isUp) {
    true -> Color(0xFF2E7D32)
    false -> MaterialTheme.colorScheme.error
    null -> MaterialTheme.colorScheme.outline
}

@Composable
private fun rememberNow(): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) { delay(30_000); now = System.currentTimeMillis() }
    }
    return now
}

@Composable
fun ServerListScreen(
    servers: List<FleetEntry>?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val now = rememberNow()
    Scaffold(
        topBar = { TopAppBar(title = { Text("Servers") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(painterResource(R.drawable.ic_add), contentDescription = "Add server") }
        },
    ) { padding ->
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                servers == null -> Unit
                servers.isEmpty() -> EmptyState(onAdd)
                else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                    items(servers, key = { it.server.id }) { item -> ServerCardItem(item, now) { onOpen(item.server.id) } }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp)) {
        Text("No servers yet", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Run Glances as an API on your server (glances -w --disable-webui) and make it reachable from this phone " +
                "over Tailscale or your home network. Never expose it to the internet.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAdd) { Text("Add a server") }
    }
}

@Composable
private fun ServerCardItem(item: FleetEntry, now: Long, onClick: () -> Unit) {
    val summary = item.summary(now)
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(statusColor(summary), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(summary.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(Format.age(summary.lastSeenUpMillis ?: summary.checkedAtMillis, now), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))
            if (summary.isUp != true) {
                Text(
                    summary.reason + (summary.error?.let { ": $it" } ?: ""),
                    color = statusColor(summary),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (summary.hasMetrics) {
                if (summary.isUp != true) {
                    Text(
                        "Last seen up ${Format.age(summary.lastSeenUpMillis, now)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    MetricBar("CPU", summary.cpu, Modifier.weight(1f))
                    MetricBar("Mem", summary.memory, Modifier.weight(1f))
                    MetricBar("Disk", summary.disk, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MetricBar(label: String, metric: Metric, modifier: Modifier = Modifier) {
    val percent = metric.percent
    Column(modifier) {
        Row {
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(Format.percent(percent), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = toneColor(metric.tone))
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(progress = { ((percent ?: 0.0) / 100).toFloat().coerceIn(0f, 1f) }, color = toneColor(metric.tone), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun ServerDetailScreen(
    item: FleetEntry,
    refreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    val s = item.lastGood
    val now = rememberNow()
    val summary = item.summary(now)
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item.server.name) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back") } },
                actions = { TextButton(onClick = onEdit) { Text("Edit") } },
            )
        },
    ) { padding ->
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Section("Status") {
                    Line("State", summary.reason, statusColor(summary))
                    summary.error?.let { Line("Error", it) }
                    Line("Checked", Format.age(summary.checkedAtMillis, now))
                    if (summary.isUp == false && summary.hasMetrics) Line("Last seen up", Format.age(summary.lastSeenUpMillis, now))
                    Line("Uptime", Format.uptime(s?.uptimeSeconds))
                    Line("Glances", s?.glancesVersion ?: s?.apiVersion?.let { "API v$it" } ?: "–")
                    Line("URL", item.server.address.toString())
                }
                if (s != null) {
                    if (summary.isMuted) {
                        Text(
                            "Showing data from ${Format.age(s.fetchedAtMillis, now)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Section("System") {
                        Line("CPU", Format.percent(summary.cpu.percent), toneColor(summary.cpu.tone))
                        Line("Memory", Format.percent(summary.memory.percent), toneColor(summary.memory.tone))
                        s.load?.let { Line("Load", "%.2f  %.2f  %.2f".format(it.min1, it.min5, it.min15) + (it.cpuCores?.let { c -> "  ($c cores)" } ?: "")) }
                        s.hottest?.let { Line("Temperature", "${it.celsius.toInt()} °C") }
                    }
                    if (s.disks.isNotEmpty()) Section("Disks") {
                        s.disks.forEach { d ->
                            MetricBar(d.mountPoint, Metric(d.usedPercent, toneOf(d.usedPercent, summary.isMuted)))
                            Text("${Format.bytes(d.usedBytes)} of ${Format.bytes(d.totalBytes)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    if (s.network.isNotEmpty()) Section("Network") {
                        s.network.forEach { n -> Line(n.name, "↓ ${Format.rate(n.rxBytesPerSec)}   ↑ ${Format.rate(n.txBytesPerSec)}") }
                    }
                    s.containers?.let { containers ->
                        Section("Containers (${s.runningContainers}/${containers.size} running)") {
                            containers.sortedBy { it.name }.forEach { c ->
                                Line(c.name, c.state, if (c.isRunning) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onMove(-1) }) { Text("Move up") }
                    OutlinedButton(onClick = { onMove(1) }) { Text("Move down") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${item.server.name}?") },
            text = { Text("It will be removed from the app and from your widgets.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        content()
        Spacer(Modifier.height(4.dp))
        HorizontalDivider()
    }
}

@Composable
private fun Line(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}

@Composable
fun EditServerScreen(
    initial: ServerDraft,
    onBack: () -> Unit,
    onSave: suspend (draft: ServerDraft, saveIfUnreachable: Boolean) -> SaveResult,
    onSaved: () -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var failedDraft by remember { mutableStateOf<ServerDraft?>(null) }
    var canSaveAnyway by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val addressError = (draft.address as? AddressResult.Invalid)?.message?.takeIf { draft.url.isNotBlank() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial.id == null) "Add server" else "Edit server") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(draft.name, { draft = draft.copy(name = it) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                draft.url, { draft = draft.copy(url = it) },
                label = { Text("URL") },
                placeholder = { Text("https://box1.your-tailnet.ts.net") },
                supportingText = { Text(addressError ?: "Glances web server address, e.g. http://100.64.0.1:61208") },
                isError = addressError != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(draft.username, { draft = draft.copy(username = it) }, label = { Text("Username (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                draft.password, { draft = draft.copy(password = it) },
                label = { Text("Password (optional)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            if (draft.isPlainHttp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Allow plain HTTP", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Traffic, including the password, is not encrypted by the app. Only allow this over Tailscale " +
                                "or a network you trust. A tailscale serve HTTPS address is safer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = draft.allowPlainHttp, onCheckedChange = { draft = draft.copy(allowPlainHttp = it) })
                }
            }
            fun save(saveIfUnreachable: Boolean) {
                val attempt = draft
                scope.launch {
                    busy = true
                    val result = onSave(attempt, saveIfUnreachable)
                    busy = false
                    val failed = result as? SaveResult.Failed
                    error = failed?.message
                    failedDraft = if (failed != null) attempt else null
                    // A blocked plain-HTTP address is fixed with the switch, not by saving it anyway.
                    canSaveAnyway = failed != null && failed.reachability != Reachability.INSECURE_BLOCKED
                    if (failed == null) onSaved()
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (error != null && failedDraft == draft && canSaveAnyway) {
                TextButton(enabled = !busy, onClick = { save(saveIfUnreachable = true) }) { Text("Save anyway") }
            }
            Button(
                enabled = draft.canSave && !busy,
                onClick = { save(saveIfUnreachable = false) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Test connection and save")
            }
        }
    }
}

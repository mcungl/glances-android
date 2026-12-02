@file:OptIn(ExperimentalMaterial3Api::class)

package dev.emsi.glances.ui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.emsi.glances.R
import dev.emsi.glances.fleet.FleetEntry
import dev.emsi.glances.fleet.Metric
import dev.emsi.glances.fleet.summary
import dev.emsi.glances.fleet.toneOf
import dev.emsi.glances.model.Format
import dev.emsi.glances.model.MetricKind
import dev.emsi.glances.ui.components.rememberNow
import kotlin.math.roundToInt

@Composable
fun ServerDetailScreen(
    item: FleetEntry,
    refreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val s = item.lastGood
    val now = rememberNow()
    val summary = item.summary(now)
    var confirmDelete by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item.server.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back") } },
                actions = {
                    IconButton(onClick = onEdit) { Icon(painterResource(R.drawable.ic_edit), contentDescription = "Edit server") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Delete server") },
                                leadingIcon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
                                onClick = { menuOpen = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            ) {
                StatusPanel(summary, s, now)
                if (s != null) {
                    SectionTitle("Resources")
                    ResourceRow(
                        "CPU", summary.cpu,
                        detail = s.load?.let { l ->
                            "Load %.2f · %.2f · %.2f".format(l.min1, l.min5, l.min15) + (l.cpuCores?.let { c -> " on $c cores" } ?: "")
                        },
                    )
                    ResourceRow("Memory", summary.memory)
                    s.hottest?.let { t ->
                        ValueRow("Temperature", "${t.celsius.roundToInt()} °C", detail = t.label.takeIf { it.isNotBlank() && s.temperatures.size > 1 }?.let { "Hottest sensor: $it" })
                    }

                    if (s.disks.isNotEmpty()) {
                        SectionTitle("Disks")
                        s.disks.sortedByDescending { it.usedPercent }.forEach { d ->
                            val free = if (d.totalBytes != null && d.usedBytes != null) d.totalBytes - d.usedBytes else null
                            ResourceRow(
                                d.mountPoint,
                                Metric(d.usedPercent, toneOf(MetricKind.DISK, d.usedPercent, summary.isMuted)),
                                detail = buildString {
                                    append("${Format.bytes(d.usedBytes)} of ${Format.bytes(d.totalBytes)}")
                                    free?.let { append(" · ${Format.bytes(it)} free") }
                                },
                            )
                        }
                    }

                    s.containers?.let { containers -> ContainersSection(containers, summary.isMuted) }

                    if (s.network.isNotEmpty()) {
                        SectionTitle("Network")
                        s.network.forEach { n -> NetworkRow(n.name, n.rxBytesPerSec, n.txBytesPerSec) }
                    }
                }

                SectionTitle("Connection")
                ValueRow("Address", item.server.address.toString())
                val version = listOfNotNull(s?.glancesVersion, s?.apiVersion?.let { "API v$it" }).joinToString(" · ")
                if (version.isNotEmpty()) ValueRow("Glances", version)
                if (item.server.username != null) ValueRow("Signed in as", item.server.username)
                if (item.server.address.isPlainHttp) {
                    ValueRow("Encryption", if (item.server.allowPlainHttp) "None, plain HTTP allowed" else "Plain HTTP blocked")
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${item.server.name}?") },
            text = { Text("It will be removed from the app and from your widgets.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

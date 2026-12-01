@file:OptIn(ExperimentalMaterial3Api::class)

package dev.emsi.glances.ui.list

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import dev.emsi.glances.R
import dev.emsi.glances.fleet.FleetEntry
import dev.emsi.glances.ui.components.rememberNow

@Composable
fun ServerListScreen(
    servers: List<FleetEntry>?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onMove: (id: String, delta: Int) -> Unit,
) {
    val now = rememberNow()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Servers") },
                actions = {
                    if (!servers.isNullOrEmpty()) {
                        IconButton(onClick = onRefresh, enabled = !refreshing) {
                            Icon(painterResource(R.drawable.ic_refresh), contentDescription = "Refresh all")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (!servers.isNullOrEmpty()) {
                FloatingActionButton(onClick = onAdd) { Icon(painterResource(R.drawable.ic_add), contentDescription = "Add server") }
            }
        },
    ) { padding ->
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                servers == null -> Unit
                servers.isEmpty() -> EmptyState(onAdd)
                else -> FleetList(servers, now, refreshing, onOpen, onMove)
            }
        }
    }
}

package dev.emsi.glances.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.emsi.glances.ui.detail.ServerDetailScreen
import dev.emsi.glances.ui.edit.EditServerScreen
import dev.emsi.glances.ui.list.ServerListScreen

class MainActivity : ComponentActivity() {
    private var serverToOpen by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) serverToOpen = intent.serverId()
        setContent {
            GlancesTheme { GlancesAppUi(openServer = serverToOpen, onServerOpened = { serverToOpen = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        serverToOpen = intent.serverId()
    }

    companion object {
        private const val EXTRA_SERVER_ID = "server_id"

        fun openServer(context: Context, serverId: String): Intent =
            Intent(context, MainActivity::class.java)
                .setData(Uri.parse("glances://server/$serverId"))
                .putExtra(EXTRA_SERVER_ID, serverId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        private fun Intent.serverId(): String? = getStringExtra(EXTRA_SERVER_ID)
    }
}

private sealed interface Screen {
    data object List : Screen
    data class Detail(val id: String) : Screen
    data class Edit(val id: String?) : Screen
}

@Composable
private fun GlancesAppUi(openServer: String?, onServerOpened: () -> Unit, vm: MainViewModel = viewModel()) {
    val servers by vm.entries.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.List) }

    LaunchedEffect(openServer) {
        if (openServer != null) {
            screen = Screen.Detail(openServer)
            onServerOpened()
        }
    }

    BackHandler(enabled = screen != Screen.List) {
        screen = when (val s = screen) {
            is Screen.Edit -> s.id?.let { Screen.Detail(it) } ?: Screen.List
            else -> Screen.List
        }
    }

    when (val s = screen) {
        Screen.List -> ServerListScreen(
            servers = servers,
            refreshing = refreshing,
            onRefresh = vm::refreshAll,
            onOpen = { screen = Screen.Detail(it) },
            onAdd = { screen = Screen.Edit(null) },
            onMove = vm::move,
        )
        is Screen.Detail -> {
            val item = servers?.firstOrNull { it.server.id == s.id }
            if (item == null) {
                if (servers != null) screen = Screen.List
            } else {
                ServerDetailScreen(
                    item = item,
                    refreshing = refreshing,
                    onBack = { screen = Screen.List },
                    onRefresh = vm::refreshAll,
                    onEdit = { screen = Screen.Edit(s.id) },
                    onDelete = { vm.delete(s.id); screen = Screen.List },
                )
            }
        }
        is Screen.Edit -> {
            val existing = s.id?.let { id -> servers?.firstOrNull { it.server.id == id }?.server }
            EditServerScreen(
                initial = existing?.let(ServerDraft::from) ?: ServerDraft(),
                onBack = { screen = s.id?.let { Screen.Detail(it) } ?: Screen.List },
                onSave = vm::save,
                onSaved = { screen = Screen.List },
            )
        }
    }
}

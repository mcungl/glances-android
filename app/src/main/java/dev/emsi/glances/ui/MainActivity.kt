package dev.emsi.glances.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GlancesTheme { GlancesAppUi() }
        }
    }
}

private sealed interface Screen {
    data object List : Screen
    data class Detail(val id: String) : Screen
    data class Edit(val id: String?) : Screen
}

@Composable
private fun GlancesAppUi(vm: MainViewModel = viewModel()) {
    val servers by vm.entries.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf<Screen>(Screen.List) }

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
        )
        is Screen.Detail -> {
            val item = servers?.firstOrNull { it.server.id == s.id }
            if (item == null) {
                screen = Screen.List
            } else {
                ServerDetailScreen(
                    item = item,
                    refreshing = refreshing,
                    onBack = { screen = Screen.List },
                    onRefresh = vm::refreshAll,
                    onEdit = { screen = Screen.Edit(s.id) },
                    onMove = { delta -> vm.move(s.id, delta) },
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

@Composable
fun GlancesTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors, content = content)
}

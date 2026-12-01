package dev.emsi.glances.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.emsi.glances.AppGraph
import dev.emsi.glances.ui.GlancesTheme
import dev.emsi.glances.ui.MainActivity
import kotlinx.coroutines.launch

class ServerWidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, result)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val fleet = AppGraph.get(this).fleet

        setContent {
            GlancesTheme {
                val entries by fleet.entries.collectAsStateWithLifecycle(initialValue = null)
                Scaffold { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                        Text("Choose a server", style = MaterialTheme.typography.titleLarge)
                        val list = entries?.map { it.server }
                        when {
                            list == null -> Unit
                            list.isEmpty() -> {
                                Text("Add a server in the app first.", modifier = Modifier.padding(vertical = 16.dp))
                                Button(onClick = { startActivity(Intent(this@ServerWidgetConfigActivity, MainActivity::class.java)); finish() }) {
                                    Text("Open the app")
                                }
                            }
                            else -> LazyColumn {
                                items(list, key = { it.id }) { server ->
                                    Column(
                                        Modifier.fillMaxWidth().clickable {
                                            lifecycleScope.launch {
                                                val glanceId = GlanceAppWidgetManager(this@ServerWidgetConfigActivity).getGlanceIdBy(appWidgetId)
                                                updateAppWidgetState(this@ServerWidgetConfigActivity, glanceId) { it[ServerWidget.SERVER_ID] = server.id }
                                                ServerWidget().update(this@ServerWidgetConfigActivity, glanceId)
                                                setResult(RESULT_OK, result)
                                                finish()
                                            }
                                        }.padding(vertical = 14.dp),
                                    ) {
                                        Text(server.name, style = MaterialTheme.typography.titleMedium)
                                        Text(server.address.toString(), style = MaterialTheme.typography.bodySmall)
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

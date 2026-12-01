package dev.emsi.glances.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import dev.emsi.glances.AppGraph
import dev.emsi.glances.fleet.summary
import dev.emsi.glances.refresh.RefreshScheduler
import dev.emsi.glances.ui.MainActivity

class FleetWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fleet = AppGraph.get(context).fleet
        val initial = fleet.entries()
        provideContent {
            val entries by fleet.entries.collectAsState(initial)
            val refreshing by fleet.refreshing.collectAsState()
            val now = System.currentTimeMillis()
            GlanceTheme {
                FleetTable(
                    rows = entries.map { it.summary(now) },
                    nowMillis = now,
                    refreshing = refreshing,
                    onRefresh = actionRunCallback<RefreshAction>(),
                    onOpen = actionStartActivity<MainActivity>(),
                    onOpenServer = { serverId -> actionStartActivity(MainActivity.openServer(context, serverId)) },
                )
            }
        }
    }
}

class ServerWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val fleet = AppGraph.get(context).fleet
        val initial = fleet.entries()
        provideContent {
            val entries by fleet.entries.collectAsState(initial)
            val refreshing by fleet.refreshing.collectAsState()
            val serverId = currentState(SERVER_ID)
            val now = System.currentTimeMillis()
            GlanceTheme {
                ServerCard(
                    row = entries.firstOrNull { it.server.id == serverId }?.summary(now),
                    nowMillis = now,
                    refreshing = refreshing,
                    onRefresh = actionRunCallback<RefreshAction>(),
                    onOpen = serverId?.let { actionStartActivity(MainActivity.openServer(context, it)) } ?: actionStartActivity<MainActivity>(),
                )
            }
        }
    }

    companion object {
        val SERVER_ID: Preferences.Key<String> = stringPreferencesKey("server_id")
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        AppGraph.get(context).fleet.refreshAll()
    }
}

class FleetWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FleetWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshScheduler.schedule(context)
    }
}

class ServerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ServerWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshScheduler.schedule(context)
    }
}

object Widgets {
    suspend fun updateAll(context: Context) {
        FleetWidget().updateAll(context)
        ServerWidget().updateAll(context)
    }
}

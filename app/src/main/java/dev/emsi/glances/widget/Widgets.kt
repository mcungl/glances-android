package dev.emsi.glances.widget

import android.content.Context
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
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import dev.emsi.glances.AppGraph
import dev.emsi.glances.fleet.ServerSummary
import dev.emsi.glances.fleet.summary
import dev.emsi.glances.refresh.RefreshScheduler
import dev.emsi.glances.ui.MainActivity

class FleetWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadRows(context)
        val now = System.currentTimeMillis()
        provideContent {
            GlanceTheme {
                FleetTable(rows, now, onRefresh = actionRunCallback<RefreshAction>(), onOpen = actionStartActivity<MainActivity>())
            }
        }
    }
}

class ServerWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = loadRows(context).associateBy { it.serverId }
        val now = System.currentTimeMillis()
        provideContent {
            val serverId = currentState(SERVER_ID)
            GlanceTheme {
                ServerCard(rows[serverId], now, onRefresh = actionRunCallback<RefreshAction>(), onOpen = actionStartActivity<MainActivity>())
            }
        }
    }

    companion object {
        val SERVER_ID: Preferences.Key<String> = stringPreferencesKey("server_id")
    }
}

private suspend fun loadRows(context: Context): List<ServerSummary> {
    val now = System.currentTimeMillis()
    return AppGraph.get(context).fleet.entries().map { it.summary(now) }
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

package dev.emsi.glances

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.datastore.preferences.preferencesDataStore
import dev.emsi.glances.data.KeystoreCipher
import dev.emsi.glances.fleet.Fleet
import dev.emsi.glances.glancesapi.GlancesClient
import dev.emsi.glances.refresh.RefreshScheduler
import dev.emsi.glances.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val Context.serversStore by preferencesDataStore("servers")
private val Context.snapshotsStore by preferencesDataStore("snapshots")

class AppGraph private constructor(context: Context) {
    private val app = context.applicationContext

    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    val fleet = Fleet(
        serversStore = app.serversStore,
        snapshotsStore = app.snapshotsStore,
        cipher = KeystoreCipher(),
        client = GlancesClient(http),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        isOnline = ::isOnline,
        onChanged = { Widgets.updateAll(app) },
    )

    private fun isOnline(): Boolean {
        val connectivity = app.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        @Volatile private var instance: AppGraph? = null

        fun get(context: Context): AppGraph =
            instance ?: synchronized(this) { instance ?: AppGraph(context).also { instance = it } }
    }
}

class GlancesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RefreshScheduler.schedule(this)
    }
}

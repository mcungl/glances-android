package dev.emsi.glances.fleet

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dev.emsi.glances.data.SecretCipher
import dev.emsi.glances.glancesapi.GlancesClient
import dev.emsi.glances.model.Format
import dev.emsi.glances.model.Reachability
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.Snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class FleetEntry(val server: Server, val latest: Snapshot?, val lastGood: Snapshot?) {
    val isUp: Boolean? get() = latest?.isUp

    fun isStale(nowMillis: Long): Boolean = lastGood != null && nowMillis - lastGood.fetchedAtMillis > STALE_AFTER_MILLIS

    companion object {
        /** Two missed background refreshes (15 min each). */
        const val STALE_AFTER_MILLIS = 35 * 60 * 1000L
    }
}

sealed interface SaveResult {
    data object Saved : SaveResult

    data class Failed(val reachability: Reachability, val message: String) : SaveResult
}

/**
 * Refreshes run in [scope] so one keeps going for other callers when the caller that started it goes
 * away. While offline a refresh does nothing: failures would say nothing about the servers.
 */
class Fleet(
    serversStore: DataStore<Preferences>,
    snapshotsStore: DataStore<Preferences>,
    cipher: SecretCipher,
    private val client: GlancesClient,
    private val scope: CoroutineScope,
    private val isOnline: () -> Boolean,
    private val onChanged: suspend () -> Unit,
) {
    private val registry = ServerRegistry(serversStore, cipher)
    private val snapshots = SnapshotStore(snapshotsStore)

    /** Serialises every write, so a refresh never stores a Snapshot for a server removed meanwhile. */
    private val writeLock = Mutex()
    private val refreshLock = Mutex()
    private var inFlight: Deferred<Unit>? = null

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    val entries: Flow<List<FleetEntry>> = combine(registry.servers, snapshots.readings) { servers, readings ->
        servers.map { FleetEntry(it, readings[it.id]?.latest, readings[it.id]?.lastGood) }
    }

    suspend fun entries(): List<FleetEntry> = entries.first()

    suspend fun save(server: Server, saveIfUnreachable: Boolean = false): SaveResult {
        val snapshot = client.fetch(server)
        if (!snapshot.isUp && !saveIfUnreachable) {
            return SaveResult.Failed(snapshot.reachability, snapshot.error ?: Format.reachability(snapshot.reachability))
        }
        writeLock.withLock {
            registry.save(server)
            snapshots.record(snapshot)
        }
        onChanged()
        return SaveResult.Saved
    }

    suspend fun remove(id: String) {
        writeLock.withLock {
            registry.remove(id)
            snapshots.remove(id)
        }
        onChanged()
    }

    /** Moves a server up (delta < 0) or down (delta > 0) in the display order. */
    suspend fun move(id: String, delta: Int) {
        writeLock.withLock { registry.move(id, delta) }
        onChanged()
    }

    suspend fun refreshAll() {
        val job = refreshLock.withLock {
            inFlight?.takeIf { it.isActive } ?: scope.async { doRefresh() }.also { inFlight = it }
        }
        job.await()
    }

    private suspend fun doRefresh() {
        if (!isOnline()) return
        _refreshing.value = true
        try {
            val fetched = coroutineScope {
                registry.all().map { server -> async { server to client.fetch(server) } }.awaitAll()
            }
            writeLock.withLock {
                val current = registry.all().associateBy { it.id }
                // Skip servers removed or edited while their fetch was running (reordering doesn't count).
                val fresh = fetched
                    .filter { (server, _) -> current[server.id]?.copy(sortOrder = 0) == server.copy(sortOrder = 0) }
                    .map { it.second }
                snapshots.replace(fresh, keep = current.keys)
            }
            onChanged()
        } finally {
            _refreshing.value = false
        }
    }
}

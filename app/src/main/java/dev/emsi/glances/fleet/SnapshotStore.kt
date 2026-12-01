package dev.emsi.glances.fleet

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.emsi.glances.model.Snapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

internal data class Readings(val latest: Snapshot?, val lastGood: Snapshot?)

/** Data written before `lastgood_` keys existed has only `snapshot_`; an up Snapshot there also counts as last good. */
internal class SnapshotStore(private val store: DataStore<Preferences>) {

    val readings: Flow<Map<String, Readings>> = store.data.map { prefs ->
        val latest = decodeAll(prefs, LATEST)
        val lastGood = decodeAll(prefs, LAST_GOOD)
        (latest.keys + lastGood.keys).associateWith { id ->
            Readings(latest = latest[id], lastGood = lastGood[id] ?: latest[id]?.takeIf { it.isUp })
        }
    }

    suspend fun record(snapshot: Snapshot) = store.edit { it.record(snapshot) }

    suspend fun remove(serverId: String) = store.edit {
        it.remove(key(LATEST, serverId))
        it.remove(key(LAST_GOOD, serverId))
    }

    suspend fun replace(fresh: List<Snapshot>, keep: Set<String>) = store.edit { prefs ->
        prefs.asMap().keys
            .filter { k -> listOf(LATEST, LAST_GOOD).any { k.name.startsWith(it) && k.name.removePrefix(it) !in keep } }
            .forEach { prefs.remove(it) }
        fresh.forEach { prefs.record(it) }
    }

    private fun MutablePreferences.record(snapshot: Snapshot) {
        val encoded = json.encodeToString(snapshot)
        this[key(LATEST, snapshot.serverId)] = encoded
        if (snapshot.isUp) this[key(LAST_GOOD, snapshot.serverId)] = encoded
    }

    private fun decodeAll(prefs: Preferences, prefix: String): Map<String, Snapshot> =
        prefs.asMap().mapNotNull { (key, value) ->
            if (!key.name.startsWith(prefix)) return@mapNotNull null
            runCatching { json.decodeFromString<Snapshot>(value as String) }.getOrNull()
        }.associateBy { it.serverId }

    private fun key(prefix: String, serverId: String) = stringPreferencesKey(prefix + serverId)

    private companion object {
        const val LATEST = "snapshot_"
        const val LAST_GOOD = "lastgood_"
        val json = Json { ignoreUnknownKeys = true }
    }
}

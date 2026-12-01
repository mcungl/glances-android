package dev.emsi.glances.fleet

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.emsi.glances.data.SecretCipher
import dev.emsi.glances.model.AddressResult
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.ServerAddress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal class ServerRegistry(
    private val store: DataStore<Preferences>,
    private val cipher: SecretCipher,
) {
    val servers: Flow<List<Server>> = store.data.map { prefs -> decode(prefs).mapNotNull { it.toServer() } }

    suspend fun all(): List<Server> = servers.first()

    suspend fun get(id: String): Server? = all().firstOrNull { it.id == id }

    suspend fun save(server: Server) = store.edit { prefs ->
        val list = decode(prefs).toMutableList()
        val index = list.indexOfFirst { it.id == server.id }
        if (index >= 0) {
            list[index] = server.toStored(sortOrder = list[index].sortOrder)
        } else {
            list += server.toStored(sortOrder = (list.maxOfOrNull { it.sortOrder } ?: -1) + 1)
        }
        prefs[KEY] = json.encodeToString(list)
    }

    suspend fun remove(id: String) = store.edit { prefs ->
        prefs[KEY] = json.encodeToString(decode(prefs).filterNot { it.id == id })
    }

    suspend fun move(id: String, delta: Int) = store.edit { prefs ->
        val list = decode(prefs).toMutableList()
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return@edit
        val to = (from + delta).coerceIn(0, list.lastIndex)
        list.add(to, list.removeAt(from))
        prefs[KEY] = json.encodeToString(list.mapIndexed { i, s -> s.copy(sortOrder = i) })
    }

    private fun decode(prefs: Preferences): List<StoredServer> =
        prefs[KEY]?.let { runCatching { json.decodeFromString<List<StoredServer>>(it) }.getOrNull() }
            .orEmpty()
            .sortedBy { it.sortOrder }

    private fun Server.toStored(sortOrder: Int) = StoredServer(
        id = id,
        name = name,
        baseUrl = address.toString(),
        username = username?.takeIf { it.isNotBlank() },
        encryptedPassword = password?.takeIf { it.isNotEmpty() }?.let(cipher::encrypt),
        allowPlainHttp = allowPlainHttp,
        sortOrder = sortOrder,
    )

    /** Null for a stored URL that no longer parses; none should exist, every saved address was parsed. */
    private fun StoredServer.toServer(): Server? = Server(
        id = id,
        name = name,
        address = (ServerAddress.parse(baseUrl) as? AddressResult.Valid)?.address ?: return null,
        username = username,
        password = encryptedPassword?.let(cipher::decrypt),
        allowPlainHttp = allowPlainHttp,
        sortOrder = sortOrder,
    )

    @Serializable
    private data class StoredServer(
        val id: String,
        val name: String,
        val baseUrl: String,
        val username: String? = null,
        val encryptedPassword: String? = null,
        val allowPlainHttp: Boolean = false,
        val sortOrder: Int = 0,
    )

    private companion object {
        val KEY = stringPreferencesKey("servers")
        val json = Json { ignoreUnknownKeys = true }
    }
}

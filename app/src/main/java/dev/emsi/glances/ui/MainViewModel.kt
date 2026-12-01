package dev.emsi.glances.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.emsi.glances.AppGraph
import dev.emsi.glances.fleet.FleetEntry
import dev.emsi.glances.fleet.SaveResult
import dev.emsi.glances.model.AddressResult
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.ServerAddress
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val fleet = AppGraph.get(app).fleet

    /** Null until the first load from disk finishes. */
    val entries: StateFlow<List<FleetEntry>?> =
        fleet.entries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val refreshing: StateFlow<Boolean> = fleet.refreshing

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch { fleet.refreshAll() }
    }

    /** Only call with a draft whose address parses ([ServerDraft.canSave]). */
    suspend fun save(draft: ServerDraft, saveIfUnreachable: Boolean): SaveResult =
        fleet.save(draft.toServer(), saveIfUnreachable)

    fun delete(id: String) = viewModelScope.launch { fleet.remove(id) }

    fun move(id: String, delta: Int) = viewModelScope.launch { fleet.move(id, delta) }
}

data class ServerDraft(
    val id: String? = null,
    val name: String = "",
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val allowPlainHttp: Boolean = false,
) {
    val address: AddressResult get() = ServerAddress.parse(url)
    val isPlainHttp: Boolean get() = (address as? AddressResult.Valid)?.address?.isPlainHttp == true
    val canSave: Boolean get() = name.isNotBlank() && address is AddressResult.Valid

    fun toServer() = Server(
        id = id ?: UUID.randomUUID().toString(),
        name = name.trim(),
        address = (address as AddressResult.Valid).address,
        username = username.trim().ifEmpty { null },
        password = password.ifEmpty { null },
        allowPlainHttp = allowPlainHttp,
    )

    companion object {
        fun from(server: Server) = ServerDraft(
            id = server.id,
            name = server.name,
            url = server.address.toString(),
            username = server.username.orEmpty(),
            password = server.password.orEmpty(),
            allowPlainHttp = server.allowPlainHttp,
        )
    }
}

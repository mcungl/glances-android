package dev.emsi.glances.glancesapi

import dev.emsi.glances.model.Reachability
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.Snapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed interface ProbeResult {
    data class Ok(val apiVersion: Int, val plugins: Set<String>, val glancesVersion: String?) : ProbeResult
    data class Failed(val reachability: Reachability, val message: String) : ProbeResult
}

/**
 * Which plugins to read comes from the server's plugin list, not its API version: Glances 3.3 calls
 * containers `docker`, 3.4 already calls them `containers`. A disabled plugin answers HTTP 400.
 */
class GlancesClient(
    private val http: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun probe(server: Server): ProbeResult = withContext(Dispatchers.IO) {
        val base = server.address.url
        if (server.isBlocked) {
            return@withContext ProbeResult.Failed(
                Reachability.INSECURE_BLOCKED,
                "Plain HTTP is not allowed for this server. Use HTTPS or allow plain HTTP in its settings.",
            )
        }
        // Glances 4 answers /api/4/status; Glances 3 answers 404 there.
        when (val v4 = get(server, base, "api/4/status")) {
            is Reply.Ok -> {
                val plugins = pluginList(server, base, 4) ?: return@withContext notGlances()
                val version = (parse(v4.body) as? JsonObject)?.string("version")
                return@withContext ProbeResult.Ok(4, plugins, version)
            }
            is Reply.Failure -> return@withContext v4.toProbeFailure()
            is Reply.Status -> if (v4.code == 401) return@withContext authFailed()
        }
        when (val v3 = get(server, base, "api/3/pluginslist")) {
            is Reply.Ok -> {
                val plugins = (parse(v3.body) as? JsonArray)?.strings()?.toSet() ?: return@withContext notGlances()
                ProbeResult.Ok(3, plugins, null)
            }
            is Reply.Failure -> v3.toProbeFailure()
            is Reply.Status -> if (v3.code == 401) authFailed() else notGlances()
        }
    }

    suspend fun fetch(server: Server): Snapshot {
        val probe = probe(server)
        val now = clock()
        if (probe is ProbeResult.Failed) {
            return Snapshot(server.id, now, probe.reachability, error = probe.message)
        }
        probe as ProbeResult.Ok
        val base = server.address.url
        val v = probe.apiVersion
        val has = probe.plugins

        return coroutineScope {
            fun plugin(name: String) = async(Dispatchers.IO) {
                if (name in has) (get(server, base, "api/$v/$name") as? Reply.Ok)?.let { parse(it.body) } else null
            }
            val cpu = plugin("cpu")
            val mem = plugin("mem")
            val load = plugin("load")
            val fs = plugin("fs")
            val network = plugin("network")
            val uptime = plugin("uptime")
            val sensors = plugin("sensors")
            val containers = plugin(if ("containers" in has) "containers" else "docker")

            Snapshot(
                serverId = server.id,
                fetchedAtMillis = now,
                reachability = Reachability.UP,
                apiVersion = v,
                glancesVersion = probe.glancesVersion,
                cpuPercent = Parsers.cpu(cpu.await()),
                memoryPercent = Parsers.memory(mem.await()),
                load = Parsers.load(load.await()),
                disks = Parsers.disks(fs.await()),
                network = Parsers.network(network.await()),
                uptimeSeconds = Parsers.uptime(uptime.await()),
                containers = Parsers.containers(containers.await()),
                temperatures = Parsers.temperatures(sensors.await()),
            )
        }
    }

    private fun pluginList(server: Server, base: HttpUrl, v: Int): Set<String>? =
        (get(server, base, "api/$v/pluginslist") as? Reply.Ok)?.let { (parse(it.body) as? JsonArray)?.strings()?.toSet() }

    private sealed interface Reply {
        data class Ok(val body: String) : Reply
        data class Status(val code: Int) : Reply
        data class Failure(val error: IOException) : Reply
    }

    private fun get(server: Server, base: HttpUrl, path: String): Reply {
        val url = base.newBuilder().addPathSegments(path).build()
        val request = Request.Builder().url(url).header("Accept", "application/json").apply {
            if (server.hasCredentials) header("Authorization", Credentials.basic(server.username!!, server.password!!))
        }.build()
        return try {
            http.newCall(request).execute().use { response ->
                if (response.isSuccessful) Reply.Ok(response.body.string()) else Reply.Status(response.code)
            }
        } catch (e: IOException) {
            Reply.Failure(e)
        }
    }

    private fun Reply.Failure.toProbeFailure() = when (error) {
        is SocketTimeoutException, is InterruptedIOException ->
            ProbeResult.Failed(Reachability.TIMEOUT, "The server took too long to answer.")
        is UnknownHostException ->
            ProbeResult.Failed(Reachability.UNREACHABLE, "Unknown host name. Check the address, and that Tailscale or your VPN is on.")
        is ConnectException ->
            ProbeResult.Failed(Reachability.UNREACHABLE, "Can't reach the server. Check the address and port, that Glances is running, and that Tailscale or your VPN is on.")
        is SSLException ->
            ProbeResult.Failed(Reachability.UNREACHABLE, "Secure connection failed. Check the HTTPS address or certificate.")
        else -> ProbeResult.Failed(Reachability.UNREACHABLE, "Can't connect to the server.")
    }

    private fun authFailed() = ProbeResult.Failed(Reachability.AUTH_FAILED, "Wrong username or password")
    private fun notGlances() = ProbeResult.Failed(Reachability.NOT_GLANCES, "This URL does not answer like a Glances API")

    private fun parse(body: String): JsonElement? = try {
        json.parseToJsonElement(body)
    } catch (e: IllegalArgumentException) {
        null
    }
}

private fun JsonArray.strings() = mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
private fun JsonObject.string(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

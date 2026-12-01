package dev.emsi.glances.glancesapi

import dev.emsi.glances.model.Container
import dev.emsi.glances.model.Disk
import dev.emsi.glances.model.Load
import dev.emsi.glances.model.NetworkInterface
import dev.emsi.glances.model.Temperature
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

internal object Parsers {

    fun cpu(e: JsonElement?): Double? = (e as? JsonObject)?.double("total")

    fun memory(e: JsonElement?): Double? = (e as? JsonObject)?.double("percent")

    fun load(e: JsonElement?): Load? {
        val o = e as? JsonObject ?: return null
        return Load(
            min1 = o.double("min1") ?: return null,
            min5 = o.double("min5") ?: return null,
            min15 = o.double("min15") ?: return null,
            cpuCores = o.double("cpucore")?.toInt(),
        )
    }

    fun disks(e: JsonElement?): List<Disk> = (e as? JsonArray).orEmpty().mapNotNull { item ->
        val o = item as? JsonObject ?: return@mapNotNull null
        Disk(
            mountPoint = o.string("mnt_point") ?: return@mapNotNull null,
            usedPercent = o.double("percent") ?: return@mapNotNull null,
            usedBytes = o.long("used"),
            totalBytes = o.long("size"),
        )
    }

    /**
     * Glances 4 reports rates directly (`bytes_recv_rate_per_sec`). Glances 3 reports bytes since the
     * previous update (`rx`/`tx`) and how long ago that was (`time_since_update`).
     */
    fun network(e: JsonElement?): List<NetworkInterface> = (e as? JsonArray).orEmpty().mapNotNull { item ->
        val o = item as? JsonObject ?: return@mapNotNull null
        if (o.bool("is_up") == false) return@mapNotNull null
        val name = o.string("interface_name") ?: return@mapNotNull null
        val rate4Rx = o.double("bytes_recv_rate_per_sec")
        val rate4Tx = o.double("bytes_sent_rate_per_sec")
        if (rate4Rx != null && rate4Tx != null) return@mapNotNull NetworkInterface(name, rate4Rx, rate4Tx)
        val seconds = o.double("time_since_update")?.takeIf { it > 0 } ?: return@mapNotNull null
        val rx = o.double("rx") ?: return@mapNotNull null
        val tx = o.double("tx") ?: return@mapNotNull null
        NetworkInterface(name, rx / seconds, tx / seconds)
    }

    private val uptimePattern = Regex("""^\s*(?:(\d+)\s+days?,\s*)?(\d+):(\d{2}):(\d{2})""")

    /** Glances sends uptime as text: "1:26:21", "1 day, 6:26:39", "4 days, 11:08:08". */
    fun uptime(e: JsonElement?): Long? {
        val text = (e as? JsonPrimitive)?.contentOrNull ?: return null
        val m = uptimePattern.find(text) ?: return null
        val (days, h, min, s) = m.destructured
        return (days.toLongOrNull() ?: 0) * 86_400 + h.toLong() * 3_600 + min.toLong() * 60 + s.toLong()
    }

    /** v4: a list of containers. v3 (`docker` or `containers` plugin): an object with a `containers` list. */
    fun containers(e: JsonElement?): List<Container>? {
        val list = when (e) {
            is JsonArray -> e
            is JsonObject -> e["containers"] as? JsonArray ?: return null
            else -> return null
        }
        return list.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            Container(
                name = o.string("name") ?: return@mapNotNull null,
                state = o.string("status") ?: o.string("Status") ?: "unknown",
            )
        }
    }

    fun temperatures(e: JsonElement?): List<Temperature> = (e as? JsonArray).orEmpty().mapNotNull { item ->
        val o = item as? JsonObject ?: return@mapNotNull null
        if (o.string("type")?.startsWith("temperature") != true) return@mapNotNull null
        if (o.string("unit")?.uppercase() != "C") return@mapNotNull null
        Temperature(label = o.string("label") ?: "Temperature", celsius = o.double("value") ?: return@mapNotNull null)
    }

    private fun JsonObject.prim(key: String) = this[key] as? JsonPrimitive
    private fun JsonObject.string(key: String) = prim(key)?.contentOrNull
    private fun JsonObject.double(key: String) = prim(key)?.doubleOrNull
    private fun JsonObject.long(key: String) = prim(key)?.longOrNull ?: prim(key)?.doubleOrNull?.toLong()
    private fun JsonObject.bool(key: String) = prim(key)?.booleanOrNull
}

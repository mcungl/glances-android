package dev.emsi.glances.model

import kotlinx.serialization.Serializable

@Serializable
enum class Reachability {
    UP,
    UNREACHABLE,
    TIMEOUT,
    AUTH_FAILED,
    NOT_GLANCES,
    INSECURE_BLOCKED,
}

@Serializable
data class Snapshot(
    val serverId: String,
    val fetchedAtMillis: Long,
    val reachability: Reachability,
    val error: String? = null,
    val apiVersion: Int? = null,
    val glancesVersion: String? = null,
    val cpuPercent: Double? = null,
    val memoryPercent: Double? = null,
    val load: Load? = null,
    val disks: List<Disk> = emptyList(),
    val network: List<NetworkInterface> = emptyList(),
    val uptimeSeconds: Long? = null,
    /** Null when the server does not report containers at all; empty when it reports none. */
    val containers: List<Container>? = null,
    val temperatures: List<Temperature> = emptyList(),
) {
    val isUp: Boolean get() = reachability == Reachability.UP
    val fullestDisk: Disk? get() = disks.maxByOrNull { it.usedPercent }
    val runningContainers: Int? get() = containers?.count { it.isRunning }
    val loadPerCorePercent: Double? get() = load?.let { l -> l.cpuCores?.takeIf { it > 0 }?.let { l.min5 / it * 100 } }
    val hottest: Temperature? get() = temperatures.maxByOrNull { it.celsius }
    val networkRxBytesPerSec: Double? get() = network.takeIf { it.isNotEmpty() }?.sumOf { it.rxBytesPerSec }
    val networkTxBytesPerSec: Double? get() = network.takeIf { it.isNotEmpty() }?.sumOf { it.txBytesPerSec }
}

@Serializable
data class Load(val min1: Double, val min5: Double, val min15: Double, val cpuCores: Int? = null)

@Serializable
data class Disk(val mountPoint: String, val usedPercent: Double, val usedBytes: Long? = null, val totalBytes: Long? = null)

@Serializable
data class NetworkInterface(val name: String, val rxBytesPerSec: Double, val txBytesPerSec: Double)

@Serializable
data class Container(val name: String, val state: String) {
    val isRunning: Boolean get() = state.equals("running", ignoreCase = true)
}

@Serializable
data class Temperature(val label: String, val celsius: Double)

/** Glances v4.5.9 default warning and critical limits; its "careful" level counts as OK. */
enum class MetricKind(val warningFrom: Double, val criticalFrom: Double) {
    CPU(warningFrom = 75.0, criticalFrom = 85.0),
    MEMORY(warningFrom = 70.0, criticalFrom = 90.0),
    DISK(warningFrom = 70.0, criticalFrom = 90.0),
    LOAD(warningFrom = 100.0, criticalFrom = 500.0),
}

enum class Severity {
    OK, WARNING, CRITICAL;

    companion object {
        fun of(kind: MetricKind, percent: Double?): Severity? = when {
            percent == null -> null
            percent >= kind.criticalFrom -> CRITICAL
            percent >= kind.warningFrom -> WARNING
            else -> OK
        }
    }
}

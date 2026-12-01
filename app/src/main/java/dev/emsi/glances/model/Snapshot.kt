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

enum class Severity {
    OK, WARNING, CRITICAL;

    companion object {
        fun of(percent: Double?): Severity? = when {
            percent == null -> null
            percent > 85.0 -> CRITICAL
            percent >= 70.0 -> WARNING
            else -> OK
        }
    }
}

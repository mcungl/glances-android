package dev.emsi.glances.fleet

import dev.emsi.glances.model.Format
import dev.emsi.glances.model.Severity

enum class Tone { OK, WARNING, CRITICAL, MUTED, NONE }

data class Metric(val percent: Double?, val tone: Tone)

/** Never stored: staleness depends on the time it is drawn. */
data class ServerSummary(
    val serverId: String,
    val name: String,
    val isUp: Boolean?,
    val reason: String,
    val error: String?,
    val cpu: Metric,
    val memory: Metric,
    val disk: Metric,
    val containersRunning: Int?,
    val containersTotal: Int?,
    val checkedAtMillis: Long?,
    val lastSeenUpMillis: Long?,
    val isStale: Boolean,
    val uptimeSeconds: Long? = null,
    val temperatureCelsius: Double? = null,
) {
    val hasMetrics: Boolean get() = lastSeenUpMillis != null

    val isMuted: Boolean get() = isStale || isUp == false
}

fun FleetEntry.summary(nowMillis: Long): ServerSummary {
    val good = lastGood
    val stale = isStale(nowMillis)
    val muted = stale || isUp == false
    fun metric(percent: Double?) = Metric(percent, toneOf(percent, muted))
    return ServerSummary(
        serverId = server.id,
        name = server.name,
        isUp = isUp,
        reason = latest?.let { Format.reachability(it.reachability) } ?: "No data yet",
        error = latest?.error,
        cpu = metric(good?.cpuPercent),
        memory = metric(good?.memoryPercent),
        disk = metric(good?.fullestDisk?.usedPercent),
        containersRunning = good?.runningContainers,
        containersTotal = good?.containers?.size,
        checkedAtMillis = latest?.fetchedAtMillis,
        lastSeenUpMillis = good?.fetchedAtMillis,
        isStale = stale,
        uptimeSeconds = good?.uptimeSeconds,
        temperatureCelsius = good?.hottest?.celsius,
    )
}

fun toneOf(percent: Double?, muted: Boolean): Tone = when {
    percent == null -> Tone.NONE
    muted -> Tone.MUTED
    else -> when (Severity.of(percent)!!) {
        Severity.OK -> Tone.OK
        Severity.WARNING -> Tone.WARNING
        Severity.CRITICAL -> Tone.CRITICAL
    }
}

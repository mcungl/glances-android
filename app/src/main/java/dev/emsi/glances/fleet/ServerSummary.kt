package dev.emsi.glances.fleet

import dev.emsi.glances.model.Format
import dev.emsi.glances.model.MetricKind
import dev.emsi.glances.model.Severity

enum class Tone { OK, WARNING, CRITICAL, MUTED, NONE }

data class Metric(val percent: Double?, val tone: Tone)

data class NamedMetric(val label: String, val metric: Metric)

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
    /** Empty when all run; null when the Server doesn't report containers. */
    val stoppedContainers: List<String>? = null,
    val checkedAtMillis: Long?,
    val lastSeenUpMillis: Long?,
    val isStale: Boolean,
    val uptimeSeconds: Long? = null,
    val temperatureCelsius: Double? = null,
    val load: Metric = Metric(null, Tone.NONE),
) {
    val hasMetrics: Boolean get() = lastSeenUpMillis != null

    val isMuted: Boolean get() = isStale || isUp == false

    val worstMetric: NamedMetric?
        get() = listOf(NamedMetric("CPU", cpu), NamedMetric("Memory", memory), NamedMetric("Disk", disk), NamedMetric("Load", load))
            .filter { it.metric.percent != null }
            .maxWithOrNull(compareBy<NamedMetric> { urgency(it.metric.tone) }.thenBy { it.metric.percent })
}

fun FleetEntry.summary(nowMillis: Long): ServerSummary {
    val good = lastGood
    val stale = isStale(nowMillis)
    val muted = stale || isUp == false
    fun metric(kind: MetricKind, percent: Double?) = Metric(percent, toneOf(kind, percent, muted))
    return ServerSummary(
        serverId = server.id,
        name = server.name,
        isUp = isUp,
        reason = latest?.let { Format.reachability(it.reachability) } ?: "No data yet",
        error = latest?.error,
        cpu = metric(MetricKind.CPU, good?.cpuPercent),
        memory = metric(MetricKind.MEMORY, good?.memoryPercent),
        disk = metric(MetricKind.DISK, good?.fullestDisk?.usedPercent),
        containersRunning = good?.runningContainers,
        containersTotal = good?.containers?.size,
        stoppedContainers = good?.containers?.filterNot { it.isRunning }?.map { it.name },
        checkedAtMillis = latest?.fetchedAtMillis,
        lastSeenUpMillis = good?.fetchedAtMillis,
        isStale = stale,
        uptimeSeconds = good?.uptimeSeconds,
        temperatureCelsius = good?.hottest?.celsius,
        load = metric(MetricKind.LOAD, good?.loadPerCorePercent),
    )
}

fun toneOf(kind: MetricKind, percent: Double?, muted: Boolean): Tone = when {
    percent == null -> Tone.NONE
    muted -> Tone.MUTED
    else -> when (Severity.of(kind, percent)!!) {
        Severity.OK -> Tone.OK
        Severity.WARNING -> Tone.WARNING
        Severity.CRITICAL -> Tone.CRITICAL
    }
}

private fun urgency(tone: Tone): Int = when (tone) {
    Tone.CRITICAL -> 2
    Tone.WARNING -> 1
    Tone.OK, Tone.MUTED, Tone.NONE -> 0
}

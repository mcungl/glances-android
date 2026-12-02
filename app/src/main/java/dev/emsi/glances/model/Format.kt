package dev.emsi.glances.model

import kotlin.math.roundToInt

object Format {
    fun percent(value: Double?): String = value?.let { "${it.roundToInt()}%" } ?: "–"

    fun age(fetchedAtMillis: Long?, nowMillis: Long): String {
        if (fetchedAtMillis == null) return "never"
        val minutes = ((nowMillis - fetchedAtMillis) / 60_000).coerceAtLeast(0)
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 48 * 60 -> "${minutes / 60} h ago"
            else -> "${minutes / (24 * 60)} d ago"
        }
    }

    fun rate(bytesPerSec: Double?): String {
        if (bytesPerSec == null) return "–"
        val units = listOf("B/s", "kB/s", "MB/s", "GB/s")
        var v = bytesPerSec
        var i = 0
        while (v >= 1000 && i < units.lastIndex) { v /= 1000; i++ }
        return if (i == 0 || v >= 100) "${v.roundToInt()} ${units[i]}" else "${"%.1f".format(v)} ${units[i]}"
    }

    fun bytes(value: Long?): String {
        if (value == null) return "–"
        val units = listOf("B", "kB", "MB", "GB", "TB")
        var v = value.toDouble()
        var i = 0
        while (v >= 1000 && i < units.lastIndex) { v /= 1000; i++ }
        return if (i == 0 || v >= 100) "${v.roundToInt()} ${units[i]}" else "${"%.1f".format(v)} ${units[i]}"
    }

    fun uptime(seconds: Long?): String {
        if (seconds == null) return "–"
        val days = seconds / 86_400
        val hours = (seconds % 86_400) / 3_600
        val minutes = (seconds % 3_600) / 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${minutes}m"
            else -> "${minutes}m"
        }
    }

    fun reachability(r: Reachability): String = when (r) {
        Reachability.UP -> "Up"
        Reachability.UNREACHABLE -> "Unreachable"
        Reachability.TIMEOUT -> "Timed out"
        Reachability.AUTH_FAILED -> "Wrong password"
        Reachability.NOT_GLANCES -> "Not a Glances API"
        Reachability.INSECURE_BLOCKED -> "Plain HTTP blocked"
    }

    fun names(names: List<String>, max: Int): String {
        val shown = names.take(max).joinToString(", ")
        val rest = names.size - max
        return if (rest > 0) "$shown +$rest" else shown
    }
}

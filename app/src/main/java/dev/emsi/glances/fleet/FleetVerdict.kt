package dev.emsi.glances.fleet

import dev.emsi.glances.model.Format

enum class IssueLevel { CRITICAL, WARNING, INFO }

data class Issue(val serverId: String, val text: String, val level: IssueLevel)

data class Verdict(val headline: String, val level: IssueLevel?, val issues: List<Issue>)

fun verdictOf(summaries: List<ServerSummary>, now: Long): Verdict {
    val issues = buildList {
        summaries.forEach { s ->
            when {
                s.isUp == false -> add(Issue(s.serverId, "${s.name} is ${s.reason.lowercase()}", IssueLevel.CRITICAL))
                s.isUp == null -> add(Issue(s.serverId, "${s.name} has not been checked yet", IssueLevel.INFO))
                s.isStale -> add(Issue(s.serverId, "${s.name}: no fresh data since ${Format.age(s.lastSeenUpMillis, now)}", IssueLevel.WARNING))
                else -> listOf("CPU" to s.cpu, "memory" to s.memory, "disk" to s.disk, "load" to s.load).forEach { (label, m) ->
                    val level = when (m.tone) {
                        Tone.CRITICAL -> IssueLevel.CRITICAL
                        Tone.WARNING -> IssueLevel.WARNING
                        else -> null
                    }
                    if (level != null) add(Issue(s.serverId, "${s.name} $label at ${Format.percent(m.percent)}", level))
                }
            }
            val total = s.containersTotal
            val running = s.containersRunning
            if (s.isUp == true && !s.isStale && total != null && running != null && running < total) {
                val names = s.stoppedContainers.orEmpty()
                val what = if (names.isNotEmpty()) {
                    Format.names(names, max = 3)
                } else {
                    val stopped = total - running
                    "$stopped container${if (stopped == 1) "" else "s"}"
                }
                add(Issue(s.serverId, "${s.name}: $what not running", IssueLevel.WARNING))
            }
        }
    }.sortedBy { it.level.ordinal }

    val n = summaries.size
    val down = summaries.count { it.isUp == false }
    val watch = issues.count { it.level != IssueLevel.INFO && summaries.firstOrNull { s -> s.serverId == it.serverId }?.isUp == true }
    val headline = when {
        down > 0 && down == n -> if (n == 1) "Down" else "All $n down"
        down > 0 -> "$down of $n down"
        watch > 0 -> if (n == 1) "Up, needs a look" else "All $n up, $watch to watch"
        summaries.all { it.isUp == true } -> if (n == 1) "Up and healthy" else "All $n up"
        else -> "Checking…"
    }
    val level = when {
        down > 0 -> IssueLevel.CRITICAL
        watch > 0 -> IssueLevel.WARNING
        summaries.any { it.isUp == null } -> IssueLevel.INFO
        else -> null
    }
    return Verdict(headline, level, issues)
}

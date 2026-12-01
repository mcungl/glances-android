package dev.emsi.glances.fleet

import com.google.common.truth.Truth.assertThat
import dev.emsi.glances.model.Container
import dev.emsi.glances.model.Disk
import dev.emsi.glances.model.Reachability
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.address
import dev.emsi.glances.model.Snapshot
import org.junit.Test

class ServerSummaryTest {

    private val now = 100 * 60 * 60_000L
    private val box1 = Server(id = "box1", name = "Box 1", address = address("https://box1"))

    private fun up(minutesAgo: Long) = Snapshot(
        serverId = "box1", fetchedAtMillis = now - minutesAgo * 60_000, reachability = Reachability.UP,
        cpuPercent = 12.0, memoryPercent = 72.0,
        disks = listOf(Disk("/", 40.0), Disk("/data", 91.0)),
        containers = listOf(Container("web", "running"), Container("worker", "exited")),
    )

    private fun down(minutesAgo: Long) = Snapshot(
        serverId = "box1", fetchedAtMillis = now - minutesAgo * 60_000, reachability = Reachability.TIMEOUT,
        error = "The server took too long to answer.",
    )

    @Test
    fun `never fetched has no data and no numbers`() {
        val s = FleetEntry(box1, latest = null, lastGood = null).summary(now)

        assertThat(s.isUp).isNull()
        assertThat(s.reason).isEqualTo("No data yet")
        assertThat(s.hasMetrics).isFalse()
        assertThat(s.isMuted).isFalse()
        assertThat(s.cpu).isEqualTo(Metric(null, Tone.NONE))
        assertThat(s.checkedAtMillis).isNull()
    }

    @Test
    fun `up and fresh shows severity tones from the last good snapshot`() {
        val good = up(minutesAgo = 5)
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.isUp).isTrue()
        assertThat(s.reason).isEqualTo("Up")
        assertThat(s.isMuted).isFalse()
        assertThat(s.cpu).isEqualTo(Metric(12.0, Tone.OK))
        assertThat(s.memory).isEqualTo(Metric(72.0, Tone.WARNING))
        assertThat(s.disk).isEqualTo(Metric(91.0, Tone.CRITICAL)) // the fullest disk, not the root disk
        assertThat(s.containersRunning).isEqualTo(1)
        assertThat(s.containersTotal).isEqualTo(2)
        assertThat(s.lastSeenUpMillis).isEqualTo(good.fetchedAtMillis)
    }

    @Test
    fun `up but stale keeps its numbers, muted`() {
        val good = up(minutesAgo = 36)
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.isStale).isTrue()
        assertThat(s.isMuted).isTrue()
        assertThat(s.cpu).isEqualTo(Metric(12.0, Tone.MUTED))
    }

    @Test
    fun `down with a last good snapshot shows the reason and muted last good numbers`() {
        val s = FleetEntry(box1, latest = down(minutesAgo = 1), lastGood = up(minutesAgo = 20)).summary(now)

        assertThat(s.isUp).isFalse()
        assertThat(s.reason).isEqualTo("Timed out")
        assertThat(s.error).isEqualTo("The server took too long to answer.")
        assertThat(s.isStale).isFalse()
        assertThat(s.isMuted).isTrue()
        assertThat(s.disk).isEqualTo(Metric(91.0, Tone.MUTED))
        assertThat(s.checkedAtMillis).isEqualTo(now - 60_000)
        assertThat(s.lastSeenUpMillis).isEqualTo(now - 20 * 60_000)
    }

    @Test
    fun `down and never up has a reason but no numbers`() {
        val s = FleetEntry(box1, latest = down(minutesAgo = 1), lastGood = null).summary(now)

        assertThat(s.reason).isEqualTo("Timed out")
        assertThat(s.hasMetrics).isFalse()
        assertThat(s.lastSeenUpMillis).isNull()
        assertThat(s.cpu).isEqualTo(Metric(null, Tone.NONE))
    }

    @Test
    fun `tone follows severity thresholds unless muted`() {
        assertThat(toneOf(69.9, muted = false)).isEqualTo(Tone.OK)
        assertThat(toneOf(70.0, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(85.0, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(85.1, muted = false)).isEqualTo(Tone.CRITICAL)
        assertThat(toneOf(95.0, muted = true)).isEqualTo(Tone.MUTED)
        assertThat(toneOf(null, muted = true)).isEqualTo(Tone.NONE)
    }
}

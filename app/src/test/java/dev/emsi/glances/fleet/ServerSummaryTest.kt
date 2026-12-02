package dev.emsi.glances.fleet

import com.google.common.truth.Truth.assertThat
import dev.emsi.glances.model.Container
import dev.emsi.glances.model.Disk
import dev.emsi.glances.model.Load
import dev.emsi.glances.model.MetricKind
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
    fun `cpu is warning from 75 and critical from 85`() {
        assertThat(toneOf(MetricKind.CPU, 74.9, muted = false)).isEqualTo(Tone.OK)
        assertThat(toneOf(MetricKind.CPU, 75.0, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.CPU, 84.9, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.CPU, 85.0, muted = false)).isEqualTo(Tone.CRITICAL)
    }

    @Test
    fun `memory is warning from 70 and critical from 90`() {
        assertThat(toneOf(MetricKind.MEMORY, 69.9, muted = false)).isEqualTo(Tone.OK)
        assertThat(toneOf(MetricKind.MEMORY, 70.0, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.MEMORY, 89.9, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.MEMORY, 90.0, muted = false)).isEqualTo(Tone.CRITICAL)
    }

    @Test
    fun `disk is warning from 70 and critical from 90`() {
        assertThat(toneOf(MetricKind.DISK, 69.9, muted = false)).isEqualTo(Tone.OK)
        assertThat(toneOf(MetricKind.DISK, 70.0, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.DISK, 89.9, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.DISK, 90.0, muted = false)).isEqualTo(Tone.CRITICAL)
    }

    @Test
    fun `muted and missing values have no severity`() {
        assertThat(toneOf(MetricKind.CPU, 95.0, muted = true)).isEqualTo(Tone.MUTED)
        assertThat(toneOf(MetricKind.MEMORY, null, muted = true)).isEqualTo(Tone.NONE)
        assertThat(toneOf(MetricKind.DISK, null, muted = false)).isEqualTo(Tone.NONE)
    }

    @Test
    fun `summary tones each metric by its own thresholds`() {
        val good = up(minutesAgo = 5).copy(cpuPercent = 72.0, memoryPercent = 88.0, disks = listOf(Disk("/", 60.0)))
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.cpu).isEqualTo(Metric(72.0, Tone.OK))
        assertThat(s.memory).isEqualTo(Metric(88.0, Tone.WARNING))
        assertThat(s.disk).isEqualTo(Metric(60.0, Tone.OK))
    }

    @Test
    fun `summary names the containers that are not running`() {
        val good = up(minutesAgo = 5)
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.stoppedContainers).containsExactly("worker")
    }

    @Test
    fun `all running containers leave no stopped names`() {
        val good = up(minutesAgo = 5).copy(containers = listOf(Container("web", "running")))
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.stoppedContainers).isEmpty()
    }

    @Test
    fun `a server without a containers plugin has no stopped names at all`() {
        val good = up(minutesAgo = 5).copy(containers = null)
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.stoppedContainers).isNull()
    }

    @Test
    fun `load per core is warning from 100 and critical from 500`() {
        assertThat(toneOf(MetricKind.LOAD, 99.9, muted = false)).isEqualTo(Tone.OK)
        assertThat(toneOf(MetricKind.LOAD, 100.0, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.LOAD, 499.9, muted = false)).isEqualTo(Tone.WARNING)
        assertThat(toneOf(MetricKind.LOAD, 500.0, muted = false)).isEqualTo(Tone.CRITICAL)
    }

    @Test
    fun `load per core is the 5-minute load as a percentage of cores`() {
        val good = up(minutesAgo = 5).copy(load = Load(min1 = 9.0, min5 = 6.0, min15 = 1.0, cpuCores = 4))
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.load).isEqualTo(Metric(150.0, Tone.WARNING))
    }

    @Test
    fun `load per core is absent without a core count`() {
        val good = up(minutesAgo = 5).copy(load = Load(min1 = 1.0, min5 = 1.0, min15 = 1.0, cpuCores = null))
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.load).isEqualTo(Metric(null, Tone.NONE))
    }

    @Test
    fun `load per core is absent without load`() {
        val good = up(minutesAgo = 5)
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.load).isEqualTo(Metric(null, Tone.NONE))
    }

    @Test
    fun `load per core of a stale server is muted`() {
        val good = up(minutesAgo = 36).copy(load = Load(min1 = 9.0, min5 = 6.0, min15 = 1.0, cpuCores = 4))
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.load).isEqualTo(Metric(150.0, Tone.MUTED))
    }

    @Test
    fun `worst metric is the one with the highest tone`() {
        val good = up(minutesAgo = 5)
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.worstMetric).isEqualTo(NamedMetric("Disk", Metric(91.0, Tone.CRITICAL)))
    }

    @Test
    fun `worst metric breaks a tone tie by the highest percentage`() {
        val good = up(minutesAgo = 5).copy(cpuPercent = 12.0, memoryPercent = 30.0, disks = listOf(Disk("/", 40.0)))
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.worstMetric).isEqualTo(NamedMetric("Disk", Metric(40.0, Tone.OK)))
    }

    @Test
    fun `worst metric includes load per core`() {
        val good = up(minutesAgo = 5).copy(
            cpuPercent = 12.0, memoryPercent = 30.0, disks = listOf(Disk("/", 40.0)),
            load = Load(min1 = 6.0, min5 = 6.0, min15 = 6.0, cpuCores = 4),
        )
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.worstMetric).isEqualTo(NamedMetric("Load", Metric(150.0, Tone.WARNING)))
    }

    @Test
    fun `worst metric of a muted server is its highest percentage`() {
        val good = up(minutesAgo = 36)
        val s = FleetEntry(box1, latest = good, lastGood = good).summary(now)

        assertThat(s.worstMetric).isEqualTo(NamedMetric("Disk", Metric(91.0, Tone.MUTED)))
    }

    @Test
    fun `no numbers means no worst metric`() {
        val s = FleetEntry(box1, latest = down(minutesAgo = 1), lastGood = null).summary(now)

        assertThat(s.worstMetric).isNull()
    }
}

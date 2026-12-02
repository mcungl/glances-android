package dev.emsi.glances.fleet

import com.google.common.truth.Truth.assertThat
import dev.emsi.glances.model.MetricKind
import org.junit.Test

class FleetVerdictTest {

    private val now = 100 * 60 * 60_000L

    private fun summary(
        id: String,
        isUp: Boolean? = true,
        memory: Double? = 30.0,
        disk: Double? = 20.0,
        stale: Boolean = false,
        running: Int? = null,
        total: Int? = null,
        stopped: List<String>? = null,
        load: Double? = null,
    ) = ServerSummary(
        serverId = id,
        name = id,
        isUp = isUp,
        reason = if (isUp == false) "Timed out" else "Up",
        error = null,
        cpu = Metric(5.0, toneOf(MetricKind.CPU, 5.0, muted = stale || isUp == false)),
        memory = Metric(memory, toneOf(MetricKind.MEMORY, memory, muted = stale || isUp == false)),
        disk = Metric(disk, toneOf(MetricKind.DISK, disk, muted = stale || isUp == false)),
        containersRunning = running,
        containersTotal = total,
        stoppedContainers = stopped,
        load = Metric(load, toneOf(MetricKind.LOAD, load, muted = stale || isUp == false)),
        checkedAtMillis = now,
        lastSeenUpMillis = now,
        isStale = stale,
    )

    @Test
    fun `healthy fleet says all up with nothing to look at`() {
        val v = verdictOf(listOf(summary("a"), summary("b")), now)

        assertThat(v.headline).isEqualTo("All 2 up")
        assertThat(v.level).isNull()
        assertThat(v.issues).isEmpty()
    }

    @Test
    fun `a filling disk is something to watch`() {
        val v = verdictOf(listOf(summary("a", disk = 75.0), summary("b")), now)

        assertThat(v.headline).isEqualTo("All 2 up, 1 to watch")
        assertThat(v.level).isEqualTo(IssueLevel.WARNING)
        assertThat(v.issues.single().text).isEqualTo("a disk at 75%")
    }

    @Test
    fun `a down server leads, ahead of warnings`() {
        val v = verdictOf(listOf(summary("a", disk = 75.0), summary("b", isUp = false)), now)

        assertThat(v.headline).isEqualTo("1 of 2 down")
        assertThat(v.level).isEqualTo(IssueLevel.CRITICAL)
        assertThat(v.issues.first().text).isEqualTo("b is timed out")
    }

    @Test
    fun `stopped containers are worth a look`() {
        val v = verdictOf(listOf(summary("a", running = 9, total = 10)), now)

        assertThat(v.headline).isEqualTo("Up, needs a look")
        assertThat(v.issues.single().text).isEqualTo("a: 1 container not running")
    }

    @Test
    fun `a stale server does not raise its old numbers`() {
        val v = verdictOf(listOf(summary("a", disk = 90.0, stale = true)), now)

        assertThat(v.issues.map { it.text }).containsExactly("a: no fresh data since just now")
    }

    @Test
    fun `memory between 70 and 90 is a warning, not critical`() {
        val v = verdictOf(listOf(summary("a", memory = 88.0)), now)

        assertThat(v.level).isEqualTo(IssueLevel.WARNING)
        assertThat(v.issues.single().text).isEqualTo("a memory at 88%")
        assertThat(v.issues.single().level).isEqualTo(IssueLevel.WARNING)
    }

    @Test
    fun `a stopped container is named`() {
        val v = verdictOf(listOf(summary("a", running = 1, total = 2, stopped = listOf("worker"))), now)

        assertThat(v.issues.single().text).isEqualTo("a: worker not running")
        assertThat(v.issues.single().level).isEqualTo(IssueLevel.WARNING)
    }

    @Test
    fun `many stopped containers are named up to three, then counted`() {
        val stopped = listOf("worker", "cron", "db", "cache", "mail")
        val v = verdictOf(listOf(summary("a", running = 5, total = 10, stopped = stopped)), now)

        assertThat(v.issues.single().text).isEqualTo("a: worker, cron, db +2 not running")
    }

    @Test
    fun `high load per core is something to watch`() {
        val v = verdictOf(listOf(summary("a", load = 150.0), summary("b")), now)

        assertThat(v.headline).isEqualTo("All 2 up, 1 to watch")
        assertThat(v.issues.single().text).isEqualTo("a load at 150%")
        assertThat(v.issues.single().level).isEqualTo(IssueLevel.WARNING)
    }

    @Test
    fun `extreme load per core is critical`() {
        val v = verdictOf(listOf(summary("a", load = 520.0)), now)

        assertThat(v.issues.single().level).isEqualTo(IssueLevel.CRITICAL)
    }
}

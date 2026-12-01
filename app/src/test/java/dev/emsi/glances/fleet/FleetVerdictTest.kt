package dev.emsi.glances.fleet

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FleetVerdictTest {

    private val now = 100 * 60 * 60_000L

    private fun summary(
        id: String,
        isUp: Boolean? = true,
        disk: Double? = 20.0,
        stale: Boolean = false,
        running: Int? = null,
        total: Int? = null,
    ) = ServerSummary(
        serverId = id,
        name = id,
        isUp = isUp,
        reason = if (isUp == false) "Timed out" else "Up",
        error = null,
        cpu = Metric(5.0, toneOf(5.0, muted = stale || isUp == false)),
        memory = Metric(30.0, toneOf(30.0, muted = stale || isUp == false)),
        disk = Metric(disk, toneOf(disk, muted = stale || isUp == false)),
        containersRunning = running,
        containersTotal = total,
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
}

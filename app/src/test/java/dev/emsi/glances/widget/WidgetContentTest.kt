package dev.emsi.glances.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import dev.emsi.glances.fleet.FleetEntry
import dev.emsi.glances.fleet.summary
import dev.emsi.glances.model.Container
import dev.emsi.glances.model.Disk
import dev.emsi.glances.model.Reachability
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.address
import dev.emsi.glances.model.Snapshot
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A plain Application keeps GlancesApp from scheduling background work during tests. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class WidgetContentTest {

    private val now = 10_000_000L
    private val box1 = Server(id = "box1", name = "Box 1", address = address("http://box1:61208"), allowPlainHttp = true)
    private val box2 = Server(id = "box2", name = "Box 2", address = address("https://box2.example.ts.net"))
    private val box3 = Server(id = "box3", name = "Box 3", address = address("https://box3.example.ts.net"))

    private val box1Up = Snapshot(
        serverId = "box1", fetchedAtMillis = now - 5 * 60_000, reachability = Reachability.UP,
        cpuPercent = 2.4, memoryPercent = 27.4,
        disks = listOf(Disk("/", 18.7), Disk("/mnt/data", 74.5)),
        containers = listOf(Container("web", "running"), Container("worker", "exited")),
    )
    private val box2Down = Snapshot(serverId = "box2", fetchedAtMillis = now, reachability = Reachability.TIMEOUT)
    private val box2Up3hAgo = Snapshot(serverId = "box2", fetchedAtMillis = now - 3 * 3_600_000, reachability = Reachability.UP, cpuPercent = 55.0)

    private fun entry(server: Server, latest: Snapshot?, lastGood: Snapshot? = latest?.takeIf { it.isUp }) =
        FleetEntry(server, latest, lastGood)

    private fun summaries(vararg entries: FleetEntry) = entries.map { it.summary(now) }

    @Test
    fun `table shows every server with its fullest disk`() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(320.dp, 180.dp))
        val rows = summaries(entry(box1, box1Up), entry(box2, box2Down), entry(box3, null))
        provideComposable { GlanceTheme { FleetTable(rows, now) } }

        onNode(hasText("Box 1")).assertExists()
        onNode(hasText("2%")).assertExists()
        onNode(hasText("27%")).assertExists()
        onNode(hasText("75%")).assertExists() // the data drive, not the 19% root disk
        onNode(hasText("19%")).assertDoesNotExist()
    }

    @Test
    fun `table shows why a server is down and marks never-fetched servers`() = runGlanceAppWidgetUnitTest {
        val rows = summaries(entry(box1, box1Up), entry(box2, box2Down), entry(box3, null))
        provideComposable { GlanceTheme { FleetTable(rows, now) } }

        onNode(hasText("Timed out")).assertExists()
        onNode(hasText("No data yet")).assertExists()
    }

    @Test
    fun `table shows the age of its oldest data`() = runGlanceAppWidgetUnitTest {
        val rows = summaries(entry(box1, box1Up), entry(box2, box2Down))
        provideComposable { GlanceTheme { FleetTable(rows, now) } }

        onNode(hasText("Checked 5 min ago")).assertExists()
    }

    @Test
    fun `table headline sums up the fleet`() = runGlanceAppWidgetUnitTest {
        val rows = summaries(entry(box1, box1Up), entry(box2, box2Down))
        provideComposable { GlanceTheme { FleetTable(rows, now) } }

        onNode(hasText("1 of 2 down")).assertExists()
    }

    @Test
    fun `table says when a refresh is running`() = runGlanceAppWidgetUnitTest {
        val rows = summaries(entry(box1, box1Up))
        provideComposable { GlanceTheme { FleetTable(rows, now, refreshing = true) } }

        onNode(hasText("Checking…")).assertExists()
    }

    @Test
    fun `empty table asks the user to add a server`() = runGlanceAppWidgetUnitTest {
        provideComposable { GlanceTheme { FleetTable(emptyList(), now) } }

        onNode(hasText("Add a server in the app")).assertExists()
    }

    @Test
    fun `server card shows metrics and running containers`() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(180.dp, 180.dp))
        val row = summaries(entry(box1, box1Up)).single()
        provideComposable { GlanceTheme { ServerCard(row, now) } }

        onNode(hasText("Box 1")).assertExists()
        onNode(hasText("75%")).assertExists()
        onNode(hasText("1/2 containers")).assertExists()
        onNode(hasText("Checked 5 min ago")).assertExists()
    }

    @Test
    fun `server card for a down server shows the reason instead of metrics`() = runGlanceAppWidgetUnitTest {
        val row = summaries(entry(box2, box2Down)).single()
        provideComposable { GlanceTheme { ServerCard(row, now) } }

        onNode(hasText("Timed out")).assertExists()
        onNode(hasText("CPU")).assertDoesNotExist()
    }

    @Test
    fun `server card for a deleted server explains what to do`() = runGlanceAppWidgetUnitTest {
        provideComposable { GlanceTheme { ServerCard(null, now) } }

        onNode(hasText("Server not found")).assertExists()
    }

    @Test
    fun `server card for a down server shows when it was last seen up`() = runGlanceAppWidgetUnitTest {
        val row = summaries(entry(box2, box2Down, lastGood = box2Up3hAgo)).single()
        provideComposable { GlanceTheme { ServerCard(row, now) } }

        onNode(hasText("Timed out")).assertExists()
        onNode(hasText("Last seen up 3 h ago")).assertExists()
    }

    @Test
    fun `table row for a down server shows the reason, not its last good numbers`() = runGlanceAppWidgetUnitTest {
        val rows = summaries(entry(box2, box2Down, lastGood = box2Up3hAgo))
        provideComposable { GlanceTheme { FleetTable(rows, now) } }

        onNode(hasText("Timed out")).assertExists()
        onNode(hasText("55%")).assertDoesNotExist()
    }

    @Test
    fun `table row for a stale server still shows its numbers`() = runGlanceAppWidgetUnitTest {
        val rows = summaries(entry(box2, box2Up3hAgo))
        assertThat(rows.single().isStale).isTrue()
        provideComposable { GlanceTheme { FleetTable(rows, now) } }

        onNode(hasText("55%")).assertExists()
    }
}

package dev.emsi.glances.fleet

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import dev.emsi.glances.data.SecretCipher
import dev.emsi.glances.glancesapi.FakeGlancesServer
import dev.emsi.glances.glancesapi.GlancesClient
import dev.emsi.glances.model.Reachability
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.address
import dev.emsi.glances.model.Snapshot
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import mockwebserver3.MockResponse
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.TimeUnit

class FleetTest {

    @get:Rule val tmp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http = OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS).connectTimeout(1, TimeUnit.SECONDS).build()
    private val snapshotsStore by lazy { PreferenceDataStoreFactory.create(scope = scope) { tmp.root.resolve("snapshots.preferences_pb") } }
    private val serversStore by lazy { PreferenceDataStoreFactory.create(scope = scope) { tmp.root.resolve("servers.preferences_pb") } }
    private var redraws = 0
    private var online = true

    private val fleet by lazy {
        Fleet(serversStore, snapshotsStore, PlainCipher, GlancesClient(http), scope, isOnline = { online }) { redraws++ }
    }

    @After fun tearDown() = scope.cancel()

    private fun server(id: String, url: String) = Server(id = id, name = id, address = address(url), allowPlainHttp = true)

    /** Glances 4.3 whose cpu endpoint answers late, so a refresh stays in flight for a while. */
    private fun slowGlances() = FakeGlancesServer(
        "glances-4.3", apiVersion = 4,
        overrides = mapOf(
            "api/4/cpu" to MockResponse.Builder().code(200).headersDelay(500, TimeUnit.MILLISECONDS)
                .body(FakeGlancesServer.fixtureFile("glances-4.3", "cpu")!!.readText()).build(),
        ),
    )

    @Test
    fun `saving a reachable server stores it with its first snapshot and redraws widgets`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4).use { fake ->
            val result = fleet.save(server("box1", fake.baseUrl))

            assertThat(result).isEqualTo(SaveResult.Saved)
            val entry = fleet.entries().single()
            assertThat(entry.server.id).isEqualTo("box1")
            assertThat(entry.latest!!.reachability).isEqualTo(Reachability.UP)
            assertThat(redraws).isEqualTo(1)
        }
    }

    @Test
    fun `a failed connection test stores nothing`() = runTest {
        val deadUrl = FakeGlancesServer("glances-4.3", apiVersion = 4).use { it.baseUrl }

        val result = fleet.save(server("box1", deadUrl))

        assertThat(result).isInstanceOf(SaveResult.Failed::class.java)
        assertThat((result as SaveResult.Failed).reachability).isEqualTo(Reachability.UNREACHABLE)
        assertThat(fleet.entries()).isEmpty()
        assertThat(redraws).isEqualTo(0)
    }

    @Test
    fun `save anyway stores an unreachable server as down`() = runTest {
        val deadUrl = FakeGlancesServer("glances-4.3", apiVersion = 4).use { it.baseUrl }

        val result = fleet.save(server("box1", deadUrl), saveIfUnreachable = true)

        assertThat(result).isEqualTo(SaveResult.Saved)
        assertThat(fleet.entries().single().latest!!.reachability).isEqualTo(Reachability.UNREACHABLE)
    }

    @Test
    fun `removing a server drops its snapshot`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4).use { fake ->
            fleet.save(server("box1", fake.baseUrl))

            fleet.remove("box1")

            assertThat(fleet.entries()).isEmpty()
            assertThat(snapshotsStore.data.first().asMap()).isEmpty()
            assertThat(redraws).isEqualTo(2)
        }
    }

    @Test
    fun `a server removed during a refresh leaves no snapshot behind`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4).use { fast ->
            slowGlances().use { slow ->
                fleet.save(server("fast", fast.baseUrl))
                fleet.save(server("slow", slow.baseUrl))
                val before = slow.server.requestCount

                val refresh = async(Dispatchers.Default) { fleet.refreshAll() }
                // Wait until the refresh has started talking to the slow server, then remove it.
                withContext(Dispatchers.IO) { while (slow.server.requestCount == before) Thread.sleep(10) }
                fleet.remove("slow")
                refresh.await()

                assertThat(fleet.entries().map { it.server.id }).containsExactly("fast")
                assertThat(snapshotsStore.data.first().asMap().keys.map { it.name }).containsExactly("snapshot_fast", "lastgood_fast")
            }
        }
    }

    @Test
    fun `move reorders servers`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4).use { fake ->
            fleet.save(server("a", fake.baseUrl))
            fleet.save(server("b", fake.baseUrl))
            fleet.save(server("c", fake.baseUrl))

            fleet.move("c", -2)

            assertThat(fleet.entries().map { it.server.id }).containsExactly("c", "a", "b").inOrder()
        }
    }

    @Test
    fun `concurrent refreshes share one fetch per server`() = runTest {
        slowGlances().use { slow ->
            fleet.save(server("box1", slow.baseUrl))
            val requestsPerFetch = slow.server.requestCount
            redraws = 0

            (1..3).map { async(Dispatchers.Default) { fleet.refreshAll() } }.awaitAll()

            assertThat(slow.server.requestCount).isEqualTo(requestsPerFetch * 2)
            assertThat(redraws).isEqualTo(1)
            assertThat(fleet.refreshing.value).isFalse()
        }
    }

    @Test
    fun `a failed refresh keeps the last good snapshot`() = runTest {
        val fake = FakeGlancesServer("glances-4.3", apiVersion = 4)
        fake.use { fleet.save(server("box1", fake.baseUrl)) } // the server goes away after this

        fleet.refreshAll()

        val entry = fleet.entries().single()
        assertThat(entry.isUp).isFalse()
        assertThat(entry.latest!!.reachability).isEqualTo(Reachability.UNREACHABLE)
        assertThat(entry.lastGood!!.reachability).isEqualTo(Reachability.UP)
        assertThat(entry.lastGood!!.cpuPercent).isNotNull()
    }

    @Test
    fun `a refresh while the phone is offline stores nothing`() = runTest {
        val fake = FakeGlancesServer("glances-4.3", apiVersion = 4)
        fake.use { fleet.save(server("box1", fake.baseUrl)) }
        val before = fleet.entries()
        redraws = 0
        online = false

        fleet.refreshAll()

        assertThat(fleet.entries()).isEqualTo(before)
        assertThat(fleet.entries().single().isUp).isTrue()
        assertThat(redraws).isEqualTo(0)
    }

    @Test
    fun `snapshots stored before last good existed still count as last good`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4).use { fake ->
            fleet.save(server("box1", fake.baseUrl))
            // Turn the stored data into the old format: only the latest snapshot.
            snapshotsStore.edit { prefs -> prefs.asMap().keys.filter { it.name.startsWith("lastgood_") }.forEach { prefs.remove(it) } }

            val entry = fleet.entries().single()
            assertThat(entry.lastGood).isNotNull()
            assertThat(entry.lastGood).isEqualTo(entry.latest)
        }
    }

    @Test
    fun `an entry is stale once its last good snapshot is older than 35 minutes`() {
        val good = Snapshot("box1", fetchedAtMillis = 0, reachability = Reachability.UP)
        val entry = FleetEntry(server("box1", "https://box1"), latest = good, lastGood = good)

        assertThat(entry.isStale(nowMillis = 35 * 60_000L)).isFalse()
        assertThat(entry.isStale(nowMillis = 35 * 60_000L + 1)).isTrue()
        assertThat(entry.copy(latest = null, lastGood = null).isStale(nowMillis = Long.MAX_VALUE)).isFalse()
    }

    private object PlainCipher : SecretCipher {
        override fun encrypt(plain: String) = plain
        override fun decrypt(encoded: String) = encoded
    }
}

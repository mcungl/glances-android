package dev.emsi.glances.glancesapi

import com.google.common.truth.Truth.assertThat
import dev.emsi.glances.model.Reachability
import dev.emsi.glances.model.Server
import dev.emsi.glances.model.address
import kotlinx.coroutines.test.runTest
import okhttp3.Credentials
import okhttp3.OkHttpClient
import org.junit.Test
import java.util.concurrent.TimeUnit

class GlancesClientTest {

    private val http = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).connectTimeout(1, TimeUnit.SECONDS).build()
    private val client = GlancesClient(http, clock = { 1_000L })

    private fun server(url: String, user: String? = null, pass: String? = null) =
        Server(id = "s1", name = "Box", address = address(url), username = user, password = pass, allowPlainHttp = true)

    @Test
    fun `glances 3_3 with docker plugin`() = runTest {
        FakeGlancesServer("glances-3.3", apiVersion = 3).use { fake ->
            val s = client.fetch(server(fake.baseUrl))

            assertThat(s.reachability).isEqualTo(Reachability.UP)
            assertThat(s.apiVersion).isEqualTo(3)
            assertThat(s.fetchedAtMillis).isEqualTo(1_000L)
            assertThat(s.cpuPercent).isEqualTo(1.8)
            assertThat(s.memoryPercent).isEqualTo(27.4)
            assertThat(s.load!!.cpuCores).isEqualTo(4)
            assertThat(s.disks.map { it.mountPoint }).containsExactly("/", "/mnt/data")
            assertThat(s.fullestDisk!!.mountPoint).isEqualTo("/mnt/data")
            assertThat(s.fullestDisk!!.usedPercent).isEqualTo(74.5)
            assertThat(s.uptimeSeconds).isEqualTo(1 * 86_400L + 6 * 3_600 + 26 * 60 + 39)
            assertThat(s.containers).hasSize(10)
            assertThat(s.runningContainers).isEqualTo(10)
            assertThat(s.temperatures.map { it.label }).containsExactly("cpu_thermal 1", "rp1_adc 1")
            assertThat(s.hottest!!.celsius).isEqualTo(56.0)
            val end0 = s.network.single { it.name == "end0" }
            assertThat(end0.rxBytesPerSec).isWithin(0.01).of(107_699 / 47.970065116882324)
        }
    }

    @Test
    fun `glances 3_4 with containers plugin on the v3 api`() = runTest {
        FakeGlancesServer("glances-3.4", apiVersion = 3).use { fake ->
            val s = client.fetch(server(fake.baseUrl))

            assertThat(s.reachability).isEqualTo(Reachability.UP)
            assertThat(s.apiVersion).isEqualTo(3)
            assertThat(s.containers!!.map { it.name }).containsExactly("web-app-1")
            assertThat(s.runningContainers).isEqualTo(1)
            assertThat(s.uptimeSeconds).isEqualTo(1 * 3_600L + 26 * 60 + 21)
            assertThat(s.temperatures).isEmpty()
            assertThat(s.fullestDisk!!.usedPercent).isEqualTo(8.5)
        }
    }

    @Test
    fun `glances 4_3`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4).use { fake ->
            val s = client.fetch(server(fake.baseUrl))

            assertThat(s.reachability).isEqualTo(Reachability.UP)
            assertThat(s.apiVersion).isEqualTo(4)
            assertThat(s.glancesVersion).isEqualTo("4.3.3")
            assertThat(s.cpuPercent).isEqualTo(5.1)
            assertThat(s.memoryPercent).isEqualTo(31.3)
            assertThat(s.uptimeSeconds).isEqualTo(4 * 86_400L + 11 * 3_600 + 8 * 60 + 8)
            assertThat(s.runningContainers).isEqualTo(5)
            assertThat(s.network.single().rxBytesPerSec).isEqualTo(306.0)
            assertThat(s.network.single().txBytesPerSec).isEqualTo(604.0)
        }
    }

    @Test
    fun `listed plugin that answers 400 leaves only that metric empty`() = runTest {
        val overrides = mapOf("api/4/cpu" to FakeGlancesServer.status(400))
        FakeGlancesServer("glances-4.3", apiVersion = 4, overrides = overrides).use { fake ->
            val s = client.fetch(server(fake.baseUrl))

            assertThat(s.reachability).isEqualTo(Reachability.UP)
            assertThat(s.cpuPercent).isNull()
            assertThat(s.memoryPercent).isEqualTo(31.3)
        }
    }

    @Test
    fun `plugins missing from the plugin list are not requested`() = runTest {
        FakeGlancesServer("glances-3.4", apiVersion = 3).use { fake ->
            client.fetch(server(fake.baseUrl))

            val paths = (0 until fake.server.requestCount).map { fake.server.takeRequest().url.encodedPath }
            assertThat(paths).doesNotContain("/api/3/docker")
            assertThat(paths).contains("/api/3/containers")
        }
    }

    @Test
    fun `basic auth is sent and accepted`() = runTest {
        val auth = Credentials.basic("glances", "secret")
        FakeGlancesServer("glances-4.3", apiVersion = 4, requiredAuth = auth).use { fake ->
            val s = client.fetch(server(fake.baseUrl, "glances", "secret"))
            assertThat(s.reachability).isEqualTo(Reachability.UP)
        }
    }

    @Test
    fun `wrong password is auth failed`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4, requiredAuth = Credentials.basic("glances", "secret")).use { fake ->
            val s = client.fetch(server(fake.baseUrl, "glances", "nope"))
            assertThat(s.reachability).isEqualTo(Reachability.AUTH_FAILED)
            assertThat(s.cpuPercent).isNull()
        }
    }

    @Test
    fun `a web page that is not glances is not glances`() = runTest {
        val html = FakeGlancesServer.html()
        val overrides = mapOf("api/4/status" to html, "api/4/pluginslist" to html, "api/3/pluginslist" to html)
        FakeGlancesServer("glances-4.3", apiVersion = 4, overrides = overrides).use { fake ->
            assertThat(client.fetch(server(fake.baseUrl)).reachability).isEqualTo(Reachability.NOT_GLANCES)
        }
    }

    @Test
    fun `nothing listening is unreachable`() = runTest {
        val url = FakeGlancesServer("glances-4.3", apiVersion = 4).use { it.baseUrl }
        val s = client.fetch(server(url))
        assertThat(s.reachability).isEqualTo(Reachability.UNREACHABLE)
        assertThat(s.error).startsWith("Can't reach the server")
    }

    @Test
    fun `slow server is a timeout`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4, overrides = mapOf("api/4/status" to FakeGlancesServer.slow(3))).use { fake ->
            assertThat(client.fetch(server(fake.baseUrl)).reachability).isEqualTo(Reachability.TIMEOUT)
        }
    }

    @Test
    fun `plain http is refused without a request unless allowed`() = runTest {
        FakeGlancesServer("glances-4.3", apiVersion = 4).use { fake ->
            val s = client.fetch(server(fake.baseUrl).copy(allowPlainHttp = false))
            assertThat(s.reachability).isEqualTo(Reachability.INSECURE_BLOCKED)
            assertThat(fake.server.requestCount).isEqualTo(0)
        }
    }
}

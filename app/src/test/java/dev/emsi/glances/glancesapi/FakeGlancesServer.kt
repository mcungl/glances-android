package dev.emsi.glances.glancesapi

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.io.File
import java.util.concurrent.TimeUnit

/** Like real Glances: the other API version's paths answer 404, a plugin with no fixture answers 400. */
class FakeGlancesServer(
    private val fixture: String,
    private val apiVersion: Int,
    private val requiredAuth: String? = null,
    private val overrides: Map<String, MockResponse> = emptyMap(),
) : AutoCloseable {
    val server = MockWebServer()

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath.trimStart('/')
                overrides[path]?.let { return it }
                if (requiredAuth != null && request.headers["Authorization"] != requiredAuth) return status(401)
                val prefix = "api/$apiVersion/"
                if (!path.startsWith(prefix)) return status(404)
                val plugin = path.removePrefix(prefix)
                val file = fixtureFile(fixture, plugin) ?: return status(400)
                return MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(file.readText()).build()
            }
        }
        server.start()
    }

    val baseUrl: String get() = server.url("/").toString().trimEnd('/')

    override fun close() = server.close()

    companion object {
        fun status(code: Int) = MockResponse.Builder().code(code).body("").build()

        fun slow(seconds: Long) = MockResponse.Builder().code(200).headersDelay(seconds, TimeUnit.SECONDS).body("{}").build()

        fun html() = MockResponse.Builder().code(200).addHeader("Content-Type", "text/html").body("<html><body>Router login</body></html>").build()

        fun fixtureFile(fixture: String, plugin: String): File? =
            FakeGlancesServer::class.java.classLoader!!.getResource("fixtures/$fixture/$plugin.json")?.let { File(it.toURI()) }
    }
}

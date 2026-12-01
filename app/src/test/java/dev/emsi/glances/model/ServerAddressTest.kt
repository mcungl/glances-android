package dev.emsi.glances.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ServerAddressTest {

    private fun valid(input: String) = (ServerAddress.parse(input) as AddressResult.Valid).address
    private fun invalid(input: String) = (ServerAddress.parse(input) as AddressResult.Invalid).message

    @Test
    fun `normalises what people type`() {
        assertThat(valid("  https://box1.example.ts.net  ").toString()).isEqualTo("https://box1.example.ts.net")
        assertThat(valid("box1.example.ts.net").toString()).isEqualTo("https://box1.example.ts.net")
        assertThat(valid("http://100.64.0.1:61208/").toString()).isEqualTo("http://100.64.0.1:61208")
        assertThat(valid("HTTPS://Box1.Example.ts.net").toString()).isEqualTo("https://box1.example.ts.net")
        assertThat(valid("http://[fd7a:115c::1]:61208").toString()).isEqualTo("http://[fd7a:115c::1]:61208")
    }

    @Test
    fun `keeps a reverse proxy path but not its trailing slashes`() {
        val a = valid("https://home.example.ts.net/glances//")
        assertThat(a.toString()).isEqualTo("https://home.example.ts.net/glances")
        assertThat(a.url.newBuilder().addPathSegments("api/4/cpu").build().encodedPath).isEqualTo("/glances/api/4/cpu")
    }

    @Test
    fun `never adds a default port`() {
        assertThat(valid("100.64.0.1").url.port).isEqualTo(443)
    }

    @Test
    fun `knows when an address is plain http`() {
        assertThat(valid("http://100.64.0.1:61208").isPlainHttp).isTrue()
        assertThat(valid("100.64.0.1:61208").isPlainHttp).isFalse()
    }

    @Test
    fun `rejects what is not a Glances root address`() {
        assertThat(invalid("   ")).isEqualTo("Enter the server's address")
        assertThat(invalid("ftp://box1")).isEqualTo("Use an http:// or https:// address")
        assertThat(invalid("https://")).isEqualTo("Not a valid address")
        assertThat(invalid("https://box 1")).isEqualTo("Not a valid address")
        assertThat(invalid("https://box1/?token=1")).isEqualTo("Remove the ?… part from the address")
        assertThat(invalid("https://box1/#cpu")).isEqualTo("Remove the #… part from the address")
    }

    @Test
    fun `a server is blocked only for plain http it has not allowed`() {
        val plain = Server(id = "s", name = "s", address = valid("http://box1:61208"))
        assertThat(plain.isBlocked).isTrue()
        assertThat(plain.copy(allowPlainHttp = true).isBlocked).isFalse()
        assertThat(plain.copy(address = valid("https://box1")).isBlocked).isFalse()
    }
}

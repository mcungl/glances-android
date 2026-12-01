package dev.emsi.glances.model

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed interface AddressResult {
    data class Valid(val address: ServerAddress) : AddressResult
    data class Invalid(val message: String) : AddressResult
}

class ServerAddress private constructor(
    val url: HttpUrl,
) {
    val isPlainHttp: Boolean get() = url.scheme == "http"

    override fun toString(): String = url.toString().trimEnd('/')
    override fun equals(other: Any?) = other is ServerAddress && other.url == url
    override fun hashCode() = url.hashCode()

    companion object {
        /** Never adds a default port: `tailscale serve` addresses use 443, not Glances' 61208. */
        fun parse(input: String): AddressResult {
            val text = input.trim()
            if (text.isEmpty()) return AddressResult.Invalid("Enter the server's address")
            val withScheme = if ("://" in text) text else "https://$text"
            val scheme = withScheme.substringBefore("://").lowercase()
            if (scheme != "http" && scheme != "https") return AddressResult.Invalid("Use an http:// or https:// address")
            val url = withScheme.toHttpUrlOrNull() ?: return AddressResult.Invalid("Not a valid address")
            if (url.encodedQuery != null) return AddressResult.Invalid("Remove the ?… part from the address")
            if (url.encodedFragment != null) return AddressResult.Invalid("Remove the #… part from the address")
            val root = url.newBuilder().encodedPath("/").apply {
                url.pathSegments.filter { it.isNotEmpty() }.forEach { addPathSegment(it) }
            }.build()
            return AddressResult.Valid(ServerAddress(root))
        }
    }
}

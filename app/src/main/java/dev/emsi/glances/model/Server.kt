package dev.emsi.glances.model

data class Server(
    val id: String,
    val name: String,
    val address: ServerAddress,
    val username: String? = null,
    val password: String? = null,
    val allowPlainHttp: Boolean = false,
    val sortOrder: Int = 0,
) {
    val hasCredentials: Boolean get() = !username.isNullOrEmpty() && !password.isNullOrEmpty()

    val isBlocked: Boolean get() = address.isPlainHttp && !allowPlainHttp

    override fun toString() = "Server(id=$id, name=$name, address=$address, credentials=${hasCredentials})"
}

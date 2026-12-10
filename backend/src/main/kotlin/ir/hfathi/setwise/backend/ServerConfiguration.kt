package ir.hfathi.setwise.backend

/** Infrastructure settings only; never include environment values in validation failures. */
class ServerConfiguration private constructor(
    val host: String,
    val port: Int,
    val readinessTimeoutMillis: Long,
) {
    companion object {
        fun fromEnvironment(environment: Map<String, String>): ServerConfiguration {
            val host = required(environment, "SETWISE_BACKEND_HOST")
            require(Regex("[A-Za-z0-9._:%\\[\\]-]+").matches(host)) {
                "SETWISE_BACKEND_HOST must be a bind address or hostname"
            }
            val port = required(environment, "SETWISE_BACKEND_PORT").toIntOrNull()
            require(port != null && port in 0..65535) {
                "SETWISE_BACKEND_PORT must be an integer from 0 to 65535"
            }
            val timeout = (environment["SETWISE_BACKEND_READINESS_TIMEOUT_MS"] ?: "1000").toLongOrNull()
            require(timeout != null && timeout in 1..5000) {
                "SETWISE_BACKEND_READINESS_TIMEOUT_MS must be an integer from 1 to 5000"
            }
            return ServerConfiguration(host, port, timeout)
        }

        private fun required(environment: Map<String, String>, name: String): String {
            val value = environment[name]
            require(!value.isNullOrBlank()) { "$name is required" }
            return value
        }
    }
}

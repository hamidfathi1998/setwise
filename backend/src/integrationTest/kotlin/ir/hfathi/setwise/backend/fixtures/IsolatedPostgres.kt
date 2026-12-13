package ir.hfathi.setwise.backend.fixtures

import com.github.dockerjava.api.exception.NotFoundException
import com.github.dockerjava.api.model.ExposedPort
import com.github.dockerjava.api.model.PortBinding
import com.github.dockerjava.api.model.Ports
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID
import org.flywaydb.core.Flyway
import org.testcontainers.DockerClientFactory
import org.testcontainers.images.builder.Transferable
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import org.testcontainers.utility.MountableFile

/** Owns one disposable database. Never accepts a URL, password or reusable container. */
internal class IsolatedPostgres private constructor(
    private val container: PostgreSQLContainer,
    private val migratorPassword: String,
    private val runtimePassword: String,
    val inputs: TestInputs,
) : AutoCloseable {
    val containerId: String get() = container.containerId

    fun connection(): Connection = connect("setwise_runtime", runtimePassword)

    fun schemaConnection(): Connection = connect("setwise_migrator", migratorPassword)

    private fun connect(role: String, password: String): Connection {
        val connection = DriverManager.getConnection(container.jdbcUrl, role, password)
        try {
            // PostgreSQL JDBC sends the JVM TimeZone during startup, overriding
            // the server default and startup options. Initialize every session.
            connection.createStatement().use { it.execute("SET TIME ZONE 'UTC'") }
            return connection
        } catch (failure: Throwable) {
            try {
                connection.close()
            } catch (cleanup: Throwable) {
                failure.addSuppressed(cleanup)
            }
            throw failure
        }
    }

    /** Always roll back, including when an assertion or SQL statement throws. */
    fun <T> rollback(block: (Connection) -> T): T = connection().use { connection ->
        connection.autoCommit = false
        try {
            block(connection)
        } finally {
            connection.rollback()
        }
    }

    override fun close() {
        val id = container.containerId ?: return
        container.stop()
        // Testcontainers logs some cleanup failures instead of throwing. Verify
        // our specific container disappeared so those failures cannot look green.
        try {
            DockerClientFactory.instance().client().inspectContainerCmd(id).exec()
        } catch (_: NotFoundException) {
            return
        }
        error("Disposable PostgreSQL container was not removed")
    }

    private fun initialize() {
        Flyway.configure()
            .dataSource(container.jdbcUrl, "setwise_migrator", migratorPassword)
            .initSql("SET TIME ZONE 'UTC'")
            .defaultSchema("setwise_migrations")
            .schemas("setwise_migrations", "setwise")
            .createSchemas(false)
            .cleanDisabled(true)
            .baselineOnMigrate(false)
            .validateOnMigrate(true)
            .validateMigrationNaming(true)
            .locations("classpath:postgres/migrations")
            .loggers("slf4j")
            .load()
            .migrate()
        schemaConnection().use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(
                    """
                    CREATE TABLE setwise.fixture_records (
                        id uuid PRIMARY KEY,
                        occurred_at timestamp with time zone NOT NULL,
                        amount numeric(8, 2) NOT NULL,
                        content text NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
    }

    companion object {
        // Same multi-platform PostgreSQL image as SW-019, never an image chosen by a test URL.
        // DockerImageName 2.0.5 needs repository@digest without an additional tag.
        private const val POSTGRES_IMAGE = "postgres@sha256:47f917f7409eacd22fc5dfb1dee634e1b55cf0c01d1a7eb701be2227a03e0641"
        private const val EXECUTABLE_MODE = 0b111101101 // 0755
        private const val SECRET_MODE = 0b100000000 // 0400

        fun open(inputs: TestInputs = TestInputs()): IsolatedPostgres {
            val passwords = List(3) { UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "") }
            val container = createContainer(passwords)
            val fixture = IsolatedPostgres(container, passwords[1], passwords[2], inputs)
            try {
                container.start()
                fixture.initialize()
                return fixture
            } catch (failure: Throwable) {
                try {
                    fixture.close()
                } catch (cleanup: Throwable) {
                    failure.addSuppressed(cleanup)
                }
                throw failure
            }
        }

        internal fun createContainer(passwords: List<String>): PostgreSQLContainer {
            // An anonymous PostgreSQLContainer also inherits its own IMAGE="postgres"
            // constant. Keep our name distinct and construct the pinned name explicitly.
            val container = object : PostgreSQLContainer(DockerImageName.parse(POSTGRES_IMAGE)) {
                override fun configure() {
                    super.configure()
                    envMap.remove("POSTGRES_PASSWORD")
                    addEnv("POSTGRES_PASSWORD_FILE", "/run/setwise-passwords/admin")
                }
            }
                .withDatabaseName("setwise_dev")
                .withUsername("postgres")
                .withPassword(passwords[0])
                .withReuse(false)
                .withEnv("POSTGRES_INITDB_ARGS", "--auth-host=scram-sha-256 --auth-local=peer --encoding=UTF8 --locale=C.UTF-8")
                .withEnv("POSTGRES_HOST_AUTH_METHOD", "scram-sha-256")
                .withEnv("TZ", "UTC")
                .withEnv("PGTZ", "UTC")
                .withUrlParam("connectTimeout", "5")
                .withUrlParam("socketTimeout", "15")
                .withTmpFs(mapOf("/var/lib/postgresql/data" to "rw", "/run/setwise-passwords" to "rw"))
                .withCommand("postgres", "-c", "password_encryption=scram-sha-256", "-c", "log_statement=none",
                    "-c", "log_min_error_statement=panic", "-c", "log_error_verbosity=terse")
                .withCopyFileToContainer(MountableFile.forClasspathResource("postgres/postgres-entrypoint.sh"), "/setwise/postgres-entrypoint.sh")
                .withCopyFileToContainer(MountableFile.forClasspathResource("postgres/init-roles.sh", EXECUTABLE_MODE), "/docker-entrypoint-initdb.d/10-setwise-roles.sh")
                .withCreateContainerCmdModifier { command ->
                    command.withEntrypoint("/bin/sh", "/setwise/postgres-entrypoint.sh")
                    command.hostConfig!!.withPortBindings(
                        PortBinding(Ports.Binding.bindIpAndPort("127.0.0.1", 0), ExposedPort(5432)),
                    )
                }
            listOf("admin", "migrator", "runtime").zip(passwords).forEach { (role, password) ->
                container.withCopyToContainer(Transferable.of("$password\n", SECRET_MODE), "/run/secrets/${role}_password")
            }
            return container
        }
    }
}

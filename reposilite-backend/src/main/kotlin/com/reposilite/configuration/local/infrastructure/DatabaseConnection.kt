/*
 * Copyright (c) 2023 dzikoysk
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.reposilite.configuration.local.infrastructure

import com.reposilite.configuration.local.LocalConfiguration.EmbeddedSQLDatabaseSettings
import com.reposilite.configuration.local.LocalConfiguration.StandardSQLDatabaseSettings
import com.reposilite.shared.extensions.loadCommandBasedConfiguration
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import java.io.Closeable
import java.io.File
import java.nio.file.Path
import java.sql.Connection.TRANSACTION_SERIALIZABLE
import java.util.concurrent.TimeUnit
import kotlin.io.path.absolutePathString

data class DatabaseConnection(
    val databaseSource: HikariDataSource,
    val database: Database
) : Closeable {

    override fun close() =
        databaseSource.close()

}

/**
 * The pool timings in the units of Hikari, which are milliseconds.
 */
data class HikariTimings(
    val maxLifetime: Long,
    val connectionTimeout: Long,
    val keepaliveTime: Long,
)

object DatabaseConnectionFactory {

    private val DRIVER_MAPPING = mapOf(
        "jdbc:mariadb" to "org.mariadb.jdbc.Driver",
        "jdbc:mysql" to "com.mysql.cj.jdbc.Driver",
        "jdbc:postgresql" to "org.postgresql.Driver",
        "jdbc:sqlite" to "org.sqlite.JDBC",
        "jdbc:h2" to "org.h2.Driver",
    )

    fun createConnection(
        workingDirectory: Path,
        databaseConfiguration: String,
        databaseThreadPoolSize: Int,
        poolTimings: HikariTimings? = null,
    ): DatabaseConnection =
        when {
            databaseConfiguration.startsWith("mariadb") -> connectWithStandardDatabase(databaseConfiguration, "jdbc:mariadb", databaseThreadPoolSize, poolTimings)
            databaseConfiguration.startsWith("sqlite") -> connectWithEmbeddedDatabase(workingDirectory, databaseConfiguration, "jdbc:sqlite:%file%")
            databaseConfiguration.startsWith("postgresql") -> connectWithStandardDatabase(databaseConfiguration, "jdbc:postgresql", databaseThreadPoolSize, poolTimings)
            /* Experimental implementations (not covered with integration tests) */
            databaseConfiguration.startsWith("mysql") -> connectWithStandardDatabase(databaseConfiguration, "jdbc:mysql", databaseThreadPoolSize, poolTimings)
            databaseConfiguration.startsWith("h2") -> connectWithEmbeddedDatabase(workingDirectory, databaseConfiguration, "jdbc:h2:%file%;MODE=MYSQL")
            /* Raw */
            databaseConfiguration.startsWith("jdbc:") -> connectWithCustomJdbcUrl(databaseConfiguration, databaseThreadPoolSize, poolTimings)
            else -> throw RuntimeException("Unknown database: $databaseConfiguration")
        }

    /**
     * Maps the pool keys of the configuration, which are whole seconds, to the milliseconds of Hikari.
     */
    internal fun hikariTimings(maxLifetimeSeconds: Int, connectionTimeoutSeconds: Int, keepaliveSeconds: Int): HikariTimings =
        HikariTimings(
            maxLifetime = TimeUnit.SECONDS.toMillis(maxLifetimeSeconds.toLong()),
            connectionTimeout = TimeUnit.SECONDS.toMillis(connectionTimeoutSeconds.toLong()),
            keepaliveTime = TimeUnit.SECONDS.toMillis(keepaliveSeconds.toLong()),
        )

    private fun connectWithCustomJdbcUrl(jdbcUrl: String, databaseThreadPoolSize: Int, poolTimings: HikariTimings?): DatabaseConnection =
        createDataSource(jdbcUrl, databaseThreadPoolSize, poolTimings = poolTimings)
            .let { DatabaseConnection(it, Database.connect(it)) }

    private fun connectWithStandardDatabase(
        databaseConfiguration: String,
        dialect: String,
        databaseThreadPoolSize: Int,
        poolTimings: HikariTimings?,
    ): DatabaseConnection =
        with(loadCommandBasedConfiguration(StandardSQLDatabaseSettings(), databaseConfiguration).configuration) {
            createDataSource("$dialect://$host/$database", databaseThreadPoolSize, user, password, poolTimings)
                .let { DatabaseConnection(it, Database.connect(it)) }
        }

    private fun connectWithEmbeddedDatabase(workingDirectory: Path, databaseConfiguration: String, dialect: String): DatabaseConnection =
        with(loadCommandBasedConfiguration(EmbeddedSQLDatabaseSettings(), databaseConfiguration).configuration) {
            val databaseFile =
                if (temporary)
                    File.createTempFile("reposilite-database", ".db")
                        .also { it.deleteOnExit() }
                        .toPath()
                else
                    workingDirectory.resolve(fileName)

            createDataSource(dialect.replace("%file%", databaseFile.absolutePathString()), 1)
                .let { DatabaseConnection(it, Database.connect(it)) }
                .also { TransactionManager.manager.defaultIsolationLevel = TRANSACTION_SERIALIZABLE }
        }

    private fun createDataSource(
        url: String,
        threadPool: Int,
        username: String? = null,
        password: String? = null,
        poolTimings: HikariTimings? = null,
    ): HikariDataSource =
        HikariDataSource(hikariConfig(url, threadPool, poolTimings, username, password))

    /**
     * The pool configuration for [url]. The timings apply to server databases only: SQLite and H2 keep the single connection
     * and the timings of Hikari, so they are never changed here, whatever the configuration says.
     */
    internal fun hikariConfig(
        url: String,
        threadPool: Int,
        poolTimings: HikariTimings? = null,
        username: String? = null,
        password: String? = null,
    ): HikariConfig =
        HikariConfig().apply {
            this.jdbcUrl = withServerPrepStatements(url)
            this.driverClassName = resolveDriver(url)
            this.maximumPoolSize = threadPool
            username?.also { this.username = it }
            password?.also { this.password = it }

            if (poolTimings != null && !url.startsWith("jdbc:sqlite") && !url.startsWith("jdbc:h2")) {
                this.maxLifetime = poolTimings.maxLifetime
                this.connectionTimeout = poolTimings.connectionTimeout
                this.keepaliveTime = poolTimings.keepaliveTime
            }

            if (url.startsWith("jdbc:sqlite")) {
                // SQLite disables foreign key enforcement per connection by default,
                // so declared foreign key constraints (e.g. ON DELETE CASCADE) are not enforced and dependent rows leak on delete.
                this.connectionInitSql = "PRAGMA foreign_keys=ON"
            }
        }

    /**
     * A MariaDB url gets `useServerPrepStmts=true` unless the operator set the option. The Connector/J text protocol writes
     * the bytes of a bound value into the SQL text, where a byte such as `"` is escaped and breaks the statement behind a
     * MaxScale proxy (`Data too long for column 'gav_key'`). Server-side statements send the value as bytes.
     */
    internal fun withServerPrepStatements(url: String): String {
        if (!url.startsWith("jdbc:mariadb:") || Regex("[?&]useServerPrepStmts=").containsMatchIn(url)) return url
        return url + (if (url.contains('?')) "&" else "?") + "useServerPrepStmts=true"
    }

    private fun resolveDriver(jdbcUrl: String): String =
        DRIVER_MAPPING.entries
            .firstOrNull { (prefix, _) -> jdbcUrl.startsWith(prefix) }
            ?.value
            ?: throw RuntimeException("Unsupported JDBC driver for URL: $jdbcUrl")

}

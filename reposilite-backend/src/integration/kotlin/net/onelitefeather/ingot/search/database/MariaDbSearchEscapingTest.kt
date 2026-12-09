/*
 * Copyright (c) 2026 OneLiteFeather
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

@file:OptIn(net.onelitefeather.ingot.search.backend.ExperimentalIngotSearchApi::class)

package net.onelitefeather.ingot.search.database

import com.reposilite.IsolatedResources
import com.reposilite.SharedContainers
import com.reposilite.audit.MutableClock
import com.reposilite.configuration.local.infrastructure.DatabaseConnectionFactory
import com.reposilite.databaseToken
import net.onelitefeather.ingot.search.ArtifactPathParser
import net.onelitefeather.ingot.search.ArtifactPathResult
import net.onelitefeather.ingot.search.IndexRow
import net.onelitefeather.ingot.search.Provenance
import net.onelitefeather.ingot.search.SearchTokens
import net.onelitefeather.ingot.search.backend.ArtifactSearchBackend
import net.onelitefeather.ingot.search.backend.IndexAction
import net.onelitefeather.ingot.search.gavKeyOf
import net.onelitefeather.ingot.search.outbox.OutboxOp
import net.onelitefeather.ingot.search.outbox.OutboxStore
import org.assertj.core.api.Assertions.assertThat
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Instant

/**
 * The rebuild writes values that MariaDB reads as SQL text: the key bytes of a GAV and the strings of its path, classifier and
 * attributes. A value with a backslash, a quote or a NUL byte must be stored as it is, and a key with those bytes must stay 16
 * bytes long. The coordinates of the key tests were searched once so that their key holds the byte named by the test.
 *
 * The contract runs against a server that [provision] opens, so the same statements can be checked directly and through a proxy.
 */
internal abstract class MariaDbSearchEscapingContract {

    @TempDir
    lateinit var directory: Path

    /** The repository the rows are written to. A server shared with other data overrides it. */
    protected open val repository: String get() = "onelitefeather-proxy"

    /** A fresh database as the application reaches it: the token of its connection and the action that removes it. */
    protected class Provisioned(val token: String, val drop: () -> Unit)

    /** Opens a fresh, empty database on the server under test. */
    protected abstract fun provision(): Provisioned

    @Test
    fun `a gav key holding a backslash byte is stored as 16 bytes`() = storesKeyOf(BACKSLASH_KEY_GAV)

    @Test
    fun `a gav key holding a double quote byte is stored as 16 bytes`() = storesKeyOf(DOUBLE_QUOTE_KEY_GAV)

    @Test
    fun `a gav key holding a single quote byte is stored as 16 bytes`() = storesKeyOf(QUOTE_KEY_GAV)

    @Test
    fun `a gav key holding a NUL byte is stored as 16 bytes`() = storesKeyOf(NUL_KEY_GAV)

    @Test
    fun `a path and a classifier with a backslash and a quote are stored unchanged`() {
        withDatabase { backend, database ->
            backend.apply(listOf(IndexAction.Upsert(row(ESCAPED_PATH))))

            assertThat(storedPaths(database))
                .`as`("paths stored for the escaped artifact")
                .containsExactly(ESCAPED_PATH)
            assertThat(storedClassifiers(database))
                .`as`("classifier stored for the escaped artifact")
                .containsExactly(ESCAPED_CLASSIFIER)
        }
    }

    @Test
    fun `a page with an escaped path is written again to the same row`() {
        withDatabase { backend, database ->
            val paths = listOf(ESCAPED_PATH)
            assertThat(backend.existing(repository, paths)).`as`("stored rows before the first page").isEmpty()
            backend.touch(repository, paths, NOW_MILLIS)
            backend.apply(listOf(IndexAction.Upsert(row(ESCAPED_PATH))))

            backend.apply(listOf(IndexAction.Upsert(row(ESCAPED_PATH).copy(sizeBytes = 20L))))

            assertThat(storedPaths(database))
                .`as`("rows stored after the second write of the page")
                .containsExactly(ESCAPED_PATH)
            assertThat(backend.existing(repository, paths)[ESCAPED_PATH]?.sizeBytes)
                .`as`("size of the stored row after the second write")
                .isEqualTo(20L)
        }
    }

    @Test
    fun `the outbox finds a queued path with a backslash and a quote`() {
        withDatabase { _, database ->
            val outbox = OutboxStore(database, MutableClock(Instant.parse(NOW)))
            outbox.enqueue(repository, ESCAPED_PATH, OutboxOp.CHANGED_PATH)

            assertThat(outbox.pendingPaths(repository, listOf(ESCAPED_PATH)))
                .`as`("queued paths among the paths of the page")
                .containsExactly(ESCAPED_PATH)
        }
    }

    @Test
    fun `an attribute value with a backslash and a quote is stored unchanged`() {
        withDatabase { backend, database ->
            val attributes = mapOf(ATTRIBUTE_KEY to listOf(ESCAPED_ATTRIBUTE))
            backend.apply(listOf(IndexAction.Upsert(row(ESCAPED_PATH), attributes)))

            assertThat(storedAttributeValues(database))
                .`as`("attribute values stored for the escaped artifact")
                .containsExactly(ESCAPED_ATTRIBUTE)
        }
    }

    private fun storesKeyOf(gav: Gav) {
        withDatabase { backend, database ->
            val path = "${gav.groupId.replace('.', '/')}/${gav.artifactId}/${gav.version}/${gav.artifactId}-${gav.version}.jar"
            backend.apply(listOf(IndexAction.Upsert(row(path))))

            val expectedKey = gavKeyOf(gav.groupId, gav.artifactId, gav.version)
            assertThat(storedKeys(database))
                .`as`("gav keys stored for the row")
                .containsExactly(expectedKey.toHex())
            assertThat(storedTokenCount(database, expectedKey.toHex()))
                .`as`("tokens stored for the gav")
                .isEqualTo(SearchTokens.of(gav.groupId, gav.artifactId, gav.version).size)
        }
    }

    private fun withDatabase(block: (ArtifactSearchBackend, Database) -> Unit) {
        val provisioned = provision()
        val connection = DatabaseConnectionFactory.createConnection(directory, provisioned.token, 2)
        try {
            val clock = MutableClock(Instant.parse(NOW))
            SearchSchema.ensure(connection.database, clock)
            block(DatabaseSearchBackend(connection.database, clock), connection.database)
        } finally {
            connection.close()
            provisioned.drop()
        }
    }

    private fun storedKeys(database: Database): List<String> =
        query(database, "SELECT HEX(gav_key) FROM search_artifact WHERE repository = '$repository'")

    private fun storedPaths(database: Database): List<String> =
        query(database, "SELECT path FROM search_artifact WHERE repository = '$repository'")

    private fun storedClassifiers(database: Database): List<String> =
        query(database, "SELECT classifier FROM search_artifact WHERE repository = '$repository' AND classifier IS NOT NULL")

    private fun storedAttributeValues(database: Database): List<String> =
        query(database, "SELECT attr_value FROM search_attribute WHERE repository = '$repository'")

    private fun storedTokenCount(database: Database, keyHex: String): Int = transaction(database) {
        exec("SELECT COUNT(*) FROM search_token WHERE gav_key = UNHEX('$keyHex')") { rs -> if (rs.next()) rs.getInt(1) else 0 } ?: 0
    }

    private fun query(database: Database, sql: String): List<String> = transaction(database) {
        exec(sql) { rs ->
            val values = mutableListOf<String>()
            while (rs.next()) values += rs.getString(1)
            values
        } ?: emptyList()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }

    private fun row(path: String): IndexRow {
        val parsed = ArtifactPathParser.parse(repository, path) as ArtifactPathResult.Row
        return IndexRow(
            file = parsed.file,
            provenance = Provenance.HOSTED,
            sizeBytes = 10L,
            lastModified = NOW_MILLIS,
            sha1 = null,
            sha256 = null,
            indexedAt = NOW_MILLIS,
        )
    }

    private data class Gav(val groupId: String, val artifactId: String, val version: String)

    protected companion object {
        const val NOW = "2026-12-09T10:00:00Z"
        val NOW_MILLIS: Long = Instant.parse(NOW).toEpochMilli()

        /** Found by a search over `probeN` artifact ids: the key holds 0x5C at index 11. */
        private val BACKSLASH_KEY_GAV = Gav("org.ingot.probe", "probe20", "1.0")

        /** The key holds 0x22 at index 8: the byte the Connector/J text protocol escapes as a backslash and a quote. */
        private val DOUBLE_QUOTE_KEY_GAV = Gav("com.github.MilkBowl", "VaultAPI", "1.7")

        /** Found by the same search: the key holds 0x27 at index 0. */
        private val QUOTE_KEY_GAV = Gav("org.ingot.probe", "probe25", "1.0")

        /** Found by the same search: the key holds 0x00 at index 10. */
        private val NUL_KEY_GAV = Gav("org.ingot.probe", "probe24", "1.0")

        /** A path whose artifact id and classifier carry a backslash and a single quote. */
        const val ESCAPED_PATH = "org/ingot/escape/esc\\'ape/1.0/esc\\'ape-1.0-bad\\'cl.jar"
        const val ESCAPED_CLASSIFIER = "bad\\'cl"
        const val ATTRIBUTE_KEY = "core.enricher.escape"
        const val ESCAPED_ATTRIBUTE = "it's a \\ value"
    }

}

/** The contract on the server of the integration container, a MariaDB 13 server that its database token reaches directly. */
internal class MariaDbSearchEscapingTest : MariaDbSearchEscapingContract() {

    override fun provision(): Provisioned {
        val container = SharedContainers.mariaDb
        val name = IsolatedResources.createMariaDbDatabase(container)
        return Provisioned(container.databaseToken(name)) { IsolatedResources.dropMariaDbDatabase(container, name) }
    }

}

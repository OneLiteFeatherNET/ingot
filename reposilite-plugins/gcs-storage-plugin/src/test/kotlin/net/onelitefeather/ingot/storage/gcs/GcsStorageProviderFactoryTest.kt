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

@file:OptIn(net.onelitefeather.ingot.storage.ExperimentalIngotStorageApi::class)

package net.onelitefeather.ingot.storage.gcs

import com.reposilite.journalist.Journalist
import com.reposilite.journalist.backend.InMemoryLogger
import com.reposilite.status.FailureFacade
import com.reposilite.storage.StorageEntrySource
import com.reposilite.storage.StorageProviderFactory
import net.onelitefeather.ingot.storage.STORAGE_PROVIDER_API_VERSION
import net.onelitefeather.ingot.storage.StorageProviderContext
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.ServiceLoader

/** The factory of the `gcs` type: its identity, its refusals, and the service file that lets the server find it. */
internal class GcsStorageProviderFactoryTest {

    @TempDir
    lateinit var workingDirectory: Path

    private fun context(variables: Map<String, String> = emptyMap()): FakeProviderContext =
        FakeProviderContext(workingDirectory = workingDirectory, variables = variables)

    private val factory = GcsStorageProviderFactory()

    @Test
    fun `should declare the gcs type and the current storage provider API version`() {
        // then: the factory identifies itself as the gcs type and the version this server accepts
        assertThat(factory.type).`as`("type").isEqualTo("gcs")
        assertThat(factory.apiVersion).`as`("API version").isEqualTo(STORAGE_PROVIDER_API_VERSION)
        assertThat(factory.settingsType).`as`("settings type").isEqualTo(GcsStorageProviderSettings::class.java)
    }

    @Test
    fun `should create a provider with the native listing for a valid repository`() {
        // when: a repository is built from its settings
        val provider = factory.create(context(), GcsStorageProviderSettings(bucket = "repositories"))

        // then: the provider exists and lists natively
        assertThat(provider).`as`("native entry source").isInstanceOf(StorageEntrySource::class.java)
    }

    @Test
    fun `should refuse settings that fail validation and name the key`() {
        // then: the creation fails with the message of the rule, which names the bucket
        assertThatThrownBy { factory.create(context(), GcsStorageProviderSettings(bucket = "")) }
            .hasMessageContaining("bucket")
    }

    @Test
    fun `should refuse an endpoint while the emulator switch is off and name the variable`() {
        // then: the creation fails and names the switch that would allow the endpoint
        assertThatThrownBy {
            factory.create(context(), GcsStorageProviderSettings(bucket = "repositories", endpoint = "http://localhost:4443"))
        }.hasMessageContaining("INGOT_GCS_ALLOW_EMULATOR_ENDPOINT")
    }

    @Test
    fun `should accept an endpoint when the emulator switch is true`() {
        // given: the switch of the gcs type is true in the environment of the provider
        val context = context(mapOf("GCS_ALLOW_EMULATOR_ENDPOINT" to "true"))

        // when: an endpoint is set
        val provider = factory.create(context, GcsStorageProviderSettings(bucket = "repositories", endpoint = "http://localhost:4443"))

        // then: the repository is built without contacting the emulator
        assertThat(provider).`as`("provider").isNotNull()
    }

    @Test
    fun `should refuse an endpoint when the emulator switch is false and name the variable`() {
        // when: the switch is false and an endpoint is set, then the creation fails
        // then: the message names the variable that would allow the endpoint
        assertThatThrownBy {
            factory.create(
                context(mapOf("GCS_ALLOW_EMULATOR_ENDPOINT" to "false")),
                GcsStorageProviderSettings(bucket = "repositories", endpoint = "http://localhost:4443"),
            )
        }.hasMessageContaining("INGOT_GCS_ALLOW_EMULATOR_ENDPOINT")
    }

    @Test
    fun `should ask the context only for the gcs switch name and accept the value it resolves`() {
        // given: the context resolves the switch as the server does, from INGOT_ or the REPOSILITE_ fallback; here it yields true
        val context = context(mapOf("GCS_ALLOW_EMULATOR_ENDPOINT" to "true"))

        // when: an endpoint is set
        factory.create(context, GcsStorageProviderSettings(bucket = "repositories", endpoint = "http://localhost:4443"))

        // then: the plugin asks for its own namespace name; the INGOT_ and REPOSILITE_ fallback belongs to the server context
        assertThat(context.requestedNames).`as`("requested names").containsExactly("GCS_ALLOW_EMULATOR_ENDPOINT")
    }

    @Test
    fun `should refuse a switch value other than true or false even without an endpoint and name the variable`() {
        // when: the switch holds a value that is neither true nor false, and no endpoint is set
        // then: the repository does not load, and the message names the variable
        assertThatThrownBy {
            factory.create(context(mapOf("GCS_ALLOW_EMULATOR_ENDPOINT" to "yes")), GcsStorageProviderSettings(bucket = "repositories"))
        }.hasMessageContaining("INGOT_GCS_ALLOW_EMULATOR_ENDPOINT")
    }

    @Test
    fun `should be found through the storage provider service file of the jar`() {
        // when: the storage provider factories of the class path are listed as the loader lists them
        val factories = ServiceLoader.load(StorageProviderFactory::class.java).map { it.javaClass.name }

        // then: the gcs factory is among them
        assertThat(factories).`as`("registered factories").contains(GcsStorageProviderFactory::class.java.name)
    }

}

/** A context whose environment is an in-memory map. It records the names the factory asks for and never reads the real environment. */
private class FakeProviderContext(
    override val workingDirectory: Path,
    private val variables: Map<String, String>,
) : StorageProviderContext {

    private val logger: Journalist = InMemoryLogger()

    override val journalist: Journalist = logger
    override val failureFacade: FailureFacade = FailureFacade(logger)
    override val repositoryName: String = "repository"

    val requestedNames = mutableListOf<String>()

    override fun environment(name: String): String? {
        requestedNames += name
        return variables[name]
    }

}

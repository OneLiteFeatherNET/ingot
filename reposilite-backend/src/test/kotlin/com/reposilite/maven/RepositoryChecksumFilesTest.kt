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
package com.reposilite.maven

import com.reposilite.maven.RepositoryVisibility.PUBLIC
import com.reposilite.maven.api.Checksum
import com.reposilite.maven.application.RepositorySettings
import com.reposilite.maven.specification.MavenSpecification
import com.reposilite.storage.api.toLocation
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import panda.std.ResultAssertions.assertOk
import java.io.File
import java.io.FilterInputStream
import kotlin.random.Random

/** The checksum files written next to a stored file, and what is left behind when writing them fails. */
internal class RepositoryChecksumFilesTest : MavenSpecification() {

    override fun repositories() = listOf(RepositorySettings("releases", visibility = PUBLIC))

    private val artifact = "com/example/lib/1.0/lib-1.0.jar".toLocation()

    private val repository: Repository
        get() = mavenFacade.getRepository("releases")!!

    @Test
    fun `should write the known checksums of a text`() {
        assertOk(repository.writeFileChecksums(artifact, "abc".toByteArray()))

        assertThat(stored("md5")).isEqualTo("900150983cd24fb0d6963f7d28e17f72")
        assertThat(stored("sha1")).isEqualTo("a9993e364706816aba3e25717850c26c9cd0d89d")
        assertThat(stored("sha256")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        assertThat(stored("sha512")).isEqualTo(
            "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a" +
                "2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f"
        )
    }

    @Test
    fun `should write the same checksums as the single algorithms for empty and large files`() {
        for (content in listOf(ByteArray(0), Random(1).nextBytes(300_001))) {
            assertOk(repository.writeFileChecksums(artifact, content.inputStream()))

            Checksum.entries.forEach {
                assertThat(stored(it.extension)).describedAs("$it of ${content.size} bytes").isEqualTo(it.generate(content.inputStream()))
            }
        }
    }

    @Test
    fun `should close the content before the first checksum file is written`() {
        // The content may hold the read lock of the stored file, which must not be kept during the writes
        var storedWhenClosed: Boolean? = null
        val content = object : FilterInputStream("content".byteInputStream()) {
            override fun close() {
                storedWhenClosed = repository.storageProvider.exists(checksumFile("md5"))
                super.close()
            }
        }

        assertOk(repository.writeFileChecksums(artifact, content))

        assertThat(storedWhenClosed).describedAs("checksum file stored when the content was closed").isFalse
    }

    @Test
    fun `should leave no temporary file behind when a checksum file cannot be written`() {
        // given: a directory with content in the place of the first checksum file
        assertOk(repository.storageProvider.putFile(checksumFile("md5").resolve("blocker"), "x".byteInputStream()))
        val before = temporaryFiles()

        // when: the checksums are written
        val written = runCatching { repository.writeFileChecksums(artifact, "content".toByteArray()) }

        // then: the write fails and no copy of the content stays on the disk
        assertThat(written.isFailure || written.getOrThrow().isErr).describedAs("write is refused").isTrue
        assertThat(temporaryFiles() - before).describedAs("temporary files left behind").isEmpty()
    }

    private fun checksumFile(extension: String) =
        "$artifact.$extension".toLocation()

    private fun stored(extension: String): String =
        assertOk(repository.storageProvider.getFile(checksumFile(extension))).use { it.readBytes().decodeToString() }

    private fun temporaryFiles(): Set<String> =
        File(System.getProperty("java.io.tmpdir")).list().orEmpty().filter { it.endsWith("-file-checksum") }.toSet()

}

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

import com.reposilite.maven.RepositoryVisibility.HIDDEN
import com.reposilite.maven.RepositoryVisibility.PRIVATE
import com.reposilite.maven.RepositoryVisibility.PUBLIC
import com.reposilite.maven.application.RepositorySettings
import com.reposilite.maven.specification.MavenSpecification
import com.reposilite.storage.api.FileDetails
import com.reposilite.storage.api.SimpleDirectoryInfo
import com.reposilite.storage.api.toLocation
import com.reposilite.token.AccessTokenFacade
import com.reposilite.token.AccessTokenIdentifier
import com.reposilite.token.AccessTokenSecurityProvider
import com.reposilite.token.AccessTokenType.PERSISTENT
import com.reposilite.token.ExportService
import com.reposilite.token.infrastructure.InMemoryAccessTokenRepository
import net.onelitefeather.ingot.identity.evaluation.AccessSubjectSource
import net.onelitefeather.ingot.identity.model.AccessLevel
import net.onelitefeather.ingot.identity.model.AccessSubject
import net.onelitefeather.ingot.identity.model.DecisionSource
import net.onelitefeather.ingot.identity.model.Grant
import net.onelitefeather.ingot.identity.model.NodePattern
import net.onelitefeather.ingot.identity.model.PrincipalKind
import net.onelitefeather.ingot.identity.model.PrincipalRecord
import net.onelitefeather.ingot.identity.model.Role
import net.onelitefeather.ingot.identity.model.SourcedRule
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * A directory listing reads the rights of the token once, however many entries it has, and decides every entry as the
 * check of a single path does.
 */
internal class DirectoryListingPermissionTest : MavenSpecification() {

    override fun repositories() = listOf(
        RepositorySettings("open", visibility = PUBLIC),
        RepositorySettings("internal", visibility = PRIVATE),
        RepositorySettings("shadow", visibility = HIDDEN),
    )

    private val token = AccessTokenIdentifier(PERSISTENT, 1)
    private val directory = "com/example".toLocation()
    private val files: List<FileDetails> = (1..50).map { SimpleDirectoryInfo("lib-$it") }

    @Test
    fun `should load the rights once for a listing of many entries`() {
        val source = CountingSubjects(subject(pathPrefix = "/internal/com/example"))

        val shown = provider(source).filterBrowsable(token, repository("internal"), directory, files)

        assertThat(shown).isEqualTo(files)
        assertThat(source.loads).describedAs("loads of the rights").isEqualTo(1)
    }

    @Test
    fun `should load the rights once when every entry is refused`() {
        val source = CountingSubjects(subject(pathPrefix = "/internal/org"))

        val shown = provider(source).filterBrowsable(token, repository("internal"), directory, files)

        assertThat(shown).isEmpty()
        assertThat(source.loads).describedAs("loads of the rights").isEqualTo(1)
    }

    @Test
    fun `should decide every entry like the check of a single path`() {
        val subjects = listOf(
            subject(pathPrefix = "/internal/com/example/lib-7"),
            subject(pathPrefix = "/shadow/com/example"),
            subject("ingot.artifact.com.example:lib-3.read"),
            subject("ingot.repository.internal.read"),
            subject(),
        )

        for (subject in subjects) {
            for (name in listOf("open", "internal", "shadow")) {
                for (caller in listOf(token, UNAUTHORIZED)) {
                    val provider = provider(CountingSubjects(subject))
                    val single = files.filter { provider.canBrowseResource(caller, repository(name), directory.resolve(it.name)).isOk }

                    assertThat(provider.filterBrowsable(caller, repository(name), directory, files))
                        .describedAs("entries of $name for $caller with ${subject.levels}")
                        .isEqualTo(single)
                }
            }
        }
    }

    private fun repository(name: String): Repository =
        mavenFacade.getRepository(name)!!

    private fun provider(source: AccessSubjectSource) = RepositorySecurityProvider(
        AccessTokenFacade(
            journalist = logger,
            temporaryRepository = InMemoryAccessTokenRepository(clock()),
            persistentRepository = InMemoryAccessTokenRepository(clock()),
            exportService = ExportService(),
            subjectSource = source,
            bcryptStrength = AccessTokenSecurityProvider.MIN_BCRYPT_STRENGTH,
        )
    )

    private fun subject(vararg nodes: String, pathPrefix: String? = null) = AccessSubject(
        principalId = 1,
        principalName = "alice",
        kind = PrincipalKind.USER,
        disabled = false,
        levels = listOf(
            AccessLevel(
                source = DecisionSource.TEAM,
                depth = 0,
                rules = nodes.map { SourcedRule("team", NodePattern.of(it), allowed = true) },
                grants = listOfNotNull(pathPrefix?.let { Grant(team = "team", role = Role.LEGACY_READ, repository = null, pathPrefix = it) }),
            )
        ),
        tokenRules = null,
    )

    /** Answers every token with [subject] and counts how often it is asked, as each answer costs several queries. */
    private class CountingSubjects(private val subject: AccessSubject) : AccessSubjectSource {

        var loads = 0
            private set

        override fun subjectOf(identifier: AccessTokenIdentifier): AccessSubject {
            loads++
            return subject
        }

        override fun subjectOfPrincipal(principalId: Int): AccessSubject? = null

        override fun principalOf(principalId: Int): PrincipalRecord? = null

    }

}

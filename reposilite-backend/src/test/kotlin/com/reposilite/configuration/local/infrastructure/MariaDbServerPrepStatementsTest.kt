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

package com.reposilite.configuration.local.infrastructure

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

internal class MariaDbServerPrepStatementsTest {

    @Test
    fun `should use server side prepared statements for a mariadb url without the option`() {
        // given: a MariaDB url that names no statement option

        // when: the pool configuration is built for it
        val pool = DatabaseConnectionFactory.hikariConfig("jdbc:mariadb://localhost:3306/ingot", 2)

        // then: the statements are prepared on the server, so the key bytes are bound and never written as SQL text
        assertThat(pool.jdbcUrl).isEqualTo("jdbc:mariadb://localhost:3306/ingot?useServerPrepStmts=true")
    }

    @Test
    fun `should append the option to a mariadb url that already has query parameters`() {
        // given: a MariaDB url with a query string but no statement option
        val url = "jdbc:mariadb://localhost:3306/ingot?user=ingot&sslMode=verify-full"

        // when: the pool configuration is built for it
        val pool = DatabaseConnectionFactory.hikariConfig(url, 2)

        // then: the option is added to the existing parameters
        assertThat(pool.jdbcUrl).isEqualTo("$url&useServerPrepStmts=true")
    }

    @Test
    fun `should keep a statement option the operator set`() {
        // given: a MariaDB url that sets the option to false
        val url = "jdbc:mariadb://localhost:3306/ingot?useServerPrepStmts=false"

        // when: the pool configuration is built for it
        val pool = DatabaseConnectionFactory.hikariConfig(url, 2)

        // then: the operator's choice is left as it is
        assertThat(pool.jdbcUrl).isEqualTo(url)
    }

    @Test
    fun `should leave a postgresql url unchanged`() {
        // given: a PostgreSQL url
        val url = "jdbc:postgresql://localhost:5432/ingot"

        // when: the pool configuration is built for it
        val pool = DatabaseConnectionFactory.hikariConfig(url, 2)

        // then: the option is a MariaDB option and is not added
        assertThat(pool.jdbcUrl).isEqualTo(url)
    }
}

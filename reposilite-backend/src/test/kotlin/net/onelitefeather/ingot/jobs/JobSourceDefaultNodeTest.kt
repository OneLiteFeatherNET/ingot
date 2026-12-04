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
package net.onelitefeather.ingot.jobs

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class JobSourceDefaultNodeTest {

    /** A plugin source that leaves `requiredNode` to the interface default. */
    private class PluginSource(private val runs: List<JobRun>) : JobSource {

        override val id: String = "plugin"
        override val kinds: Set<String> = setOf("plugin.sync")

        override fun page(query: JobQuery, before: JobCursor?, limit: Int): List<JobRun> = runs

        override fun detail(localId: String): JobRun? = runs.singleOrNull { it.localId == localId }
    }

    private val index = FakeJobSource(
        id = "index",
        kinds = setOf("index.verify"),
        requiredNode = MAINTENANCE_NODE,
        runs = listOf(run("index", "1", BASE_TIME, kind = "index.verify")),
    )

    private val plugin = PluginSource(listOf(run("plugin", "3", BASE_TIME.plusSeconds(1), kind = "plugin.sync")))

    private val aggregator = JobAggregator(registryOf(index, plugin))

    @Test
    fun `a plugin source that omits the node reports the instance admin node`() {
        assertThat(plugin.requiredNode)
            .describedAs("the documented default node of a plugin source")
            .isEqualTo("ingot.admin.*")
    }

    @Test
    fun `runs of a plugin source without its own node are hidden from a visitor who only reads maintenance`() {
        val page = aggregator.page(JobQuery(), accessTo(MAINTENANCE_NODE))

        assertThat(page.items.map { it.id })
            .describedAs("the default node must hide the plugin runs from a maintenance visitor")
            .containsExactly("index:1")
    }

    @Test
    fun `runs of a plugin source without its own node are shown to a full admin`() {
        val page = aggregator.page(JobQuery(), EVERY_NODE)

        assertThat(page.items.map { it.id })
            .describedAs("a full admin reads every source, including one with the default node")
            .containsExactlyInAnyOrder("index:1", "plugin:3")
    }
}

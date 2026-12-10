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

class JobDetailFailuresTest {

    private fun detailWithFailures(count: Int): JobRun? {
        val failures = List(count) { JobFailure("artifact $it could not be indexed") }
        val withFailures = run("index", "run-1", BASE_TIME).copy(failures = failures)
        val aggregator = JobAggregator(registryOf(FakeJobSource("index", runs = listOf(withFailures))))
        return aggregator.detail("index:run-1", EVERY_NODE)
    }

    @Test
    fun `a run with more failures than the listed maximum lists the first fifty and flags the truncation`() {
        val detail = detailWithFailures(MAX_LISTED_FAILURES + 1)

        assertThat(detail).isNotNull
        assertThat(detail!!.failures)
            .describedAs("the detail lists at most $MAX_LISTED_FAILURES failures, the first ones of the run")
            .hasSize(MAX_LISTED_FAILURES)
            .containsExactlyElementsOf(List(MAX_LISTED_FAILURES) { JobFailure("artifact $it could not be indexed") })
        assertThat(detail.failuresTruncated)
            .describedAs("a run with more failures than listed is flagged as truncated")
            .isTrue()
    }

    @Test
    fun `a run with exactly the listed maximum of failures lists all of them untruncated`() {
        val detail = detailWithFailures(MAX_LISTED_FAILURES)

        assertThat(detail).isNotNull
        assertThat(detail!!.failures)
            .describedAs("all failures of a run at the maximum are listed")
            .hasSize(MAX_LISTED_FAILURES)
        assertThat(detail.failuresTruncated)
            .describedAs("no failure was dropped, so the run is not truncated")
            .isFalse()
    }
}

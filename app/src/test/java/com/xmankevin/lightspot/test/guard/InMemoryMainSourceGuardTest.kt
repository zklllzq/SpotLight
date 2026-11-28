package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/** main 内禁止 InMemory* 测试后端。 */
class InMemoryMainSourceGuardTest {
    @Test
    fun mainSources_haveNoInMemoryTestBackends() {
        val hits = SourceGuard.relativePaths { _, text ->
            Regex("""\bclass\s+InMemory\w+""").containsMatchIn(text)
        }
        assertTrue("main 仍有 InMemory 测试后端: $hits", hits.isEmpty())
    }
}

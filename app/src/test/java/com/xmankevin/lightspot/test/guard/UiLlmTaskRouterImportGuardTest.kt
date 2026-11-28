package com.xmankevin.lightspot.test.guard

import org.junit.Assert.assertTrue
import org.junit.Test

/** ui/ 禁止 import LlmTaskRouter；ensureEmbeddingLoaded 只走进程门控或 LlmEngineOperations。 */
class UiLlmTaskRouterImportGuardTest {
    @Test
    fun uiSources_doNotImportLlmTaskRouter() {
        val hits = KotlinAst.mainFiles().filter { (rel, file) ->
            rel.startsWith("ui/") && KotlinAst.importedFqNames(file).any { it == "com.xmankevin.lightspot.data.llm.LlmTaskRouter" }
        }.keys
        SourceGuard.allowlistEqualsExact(hits, emptySet(), "ui/ 仍 import LlmTaskRouter")
    }
}

package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSearchInterruptedRetryGuardTest {

    @Test
    fun retryInterrupted_rerunsAiSearchFromStoredQuery() {
        val retry = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeRetryInterrupted.kt",
        ).readCode()
        val body = KotlinAst.functionTail(retry, "retryInterruptedTaskImpl")
        assertTrue(body.hasCode("AI_SEARCH_TASK_TYPE"))
        assertTrue(body.hasCode("retryInterruptedSemanticSearch"))
        assertTrue(body.hasCode("articleTitle"))
    }

    @Test
    fun homeSearch_retryUsesSameImmediateSemanticPath() {
        val search = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeSearchViewModel.kt",
        ).readCode()
        val body = KotlinAst.functionTail(search, "retryInterruptedSemanticSearch")
        assertTrue(body.hasCode("noteTypedQuery"))
        assertTrue(body.hasCode("runSemanticSearch"))
    }
}

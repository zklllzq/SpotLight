package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingValidateLoadGuardTest {

    @Test
    fun validateSlotLoad_embedUsesInteractiveLoad() {
        val src = SourceGuard.read("data/llm/LlmTaskRouter.kt")
        val fn = KotlinAst.functionTail(src, "validateSlotLoad")
        assertTrue(fn.hasCode("ensureEmbeddingLoaded(interactiveUserSearch = true)"))
        assertFalse(fn.hasCode("ensureEmbeddingLoaded()"))
    }

    @Test
    fun validateSlotLoad_summaryUsesAutoFallbackNotForcedCpu() {
        val src = SourceGuard.read("data/llm/LlmTaskRouter.kt")
        val fn = KotlinAst.functionTail(src, "validateSlotLoad")
        assertTrue(fn.hasCode("ensureEngineLoaded(slot)"))
        assertFalse(fn.hasCode("forceCpuForRetry = true"))
        assertFalse(fn.hasCode("allowCpuGpuForValidation"))
    }

    @Test
    fun validateSlotLoad_onlyUnloadsWhatItLoaded() {
        val fn = KotlinAst.functionTail(SourceGuard.read("data/llm/LlmTaskRouter.kt"), "validateSlotLoad")
        assertTrue(fn.hasCode("if (loaded && !alreadyLoaded) engine.unloadModel()"))
        assertTrue(fn.hasCode("if (loaded && !alreadyLoaded && !runtime.flags.isPreVectorizationEncodeActive())"))
    }
}

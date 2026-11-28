package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.mergeMonotonicBatchProgress
import com.xmankevin.lightspot.data.llm.orchestration.parseAiInsightBatchProgressPhase
class AiInsightBatchProgressMonotonicTest {

    @Test
    fun parseAiInsightBatchProgressPhase_parsesGenerationProgress() {
        assertEquals(1 to 28, parseAiInsightBatchProgressPhase("生成中 1/28"))
        assertEquals(0 to 28, parseAiInsightBatchProgressPhase("生成中 0/28"))
        assertNull(parseAiInsightBatchProgressPhase("待 AI 分流任务生成后决定"))
    }

    @Test
    fun mergeMonotonicBatchProgress_neverRegressesExecutedOrTotal() {
        assertEquals(1 to 28, mergeMonotonicBatchProgress(null, executed = 1, total = 28))
        assertEquals(1 to 28, mergeMonotonicBatchProgress(1 to 28, executed = 0, total = 28))
        assertEquals(2 to 28, mergeMonotonicBatchProgress(1 to 28, executed = 2, total = 29))
        assertEquals(2 to 29, mergeMonotonicBatchProgress(2 to 29, executed = 2, total = 28))
    }
}

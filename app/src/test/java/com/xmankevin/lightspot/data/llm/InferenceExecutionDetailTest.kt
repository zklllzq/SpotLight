package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionDetail
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.stripExecutionDetailFields
import com.xmankevin.lightspot.data.llm.inference.toExecutionDetail
import com.xmankevin.lightspot.data.llm.inference.withExecutionDetail
class InferenceExecutionDetailTest {

    @Test
    fun stripExecutionDetail_keepsCardCloudMetrics() {
        val record = InferenceTaskRecord(
            taskId = "t1",
            taskType = "翻译",
            backend = "云端",
            articleTitle = null,
            articleLink = "https://example.com/a",
            completedAt = 100L,
            durationMs = 5000L,
            firstTokenMs = 120L,
            streamMs = 800L,
            stageEvents = listOf(
                InferenceStageEvent("first_byte", "首包", 0L, 120L),
            ),
            traceId = "t1",
        )
        val slim = record.stripExecutionDetailFields()
        assertNull(slim.stageEvents)
        assertNull(slim.traceId)
        assertEquals(120L, slim.firstTokenMs)
        assertEquals(800L, slim.streamMs)
    }

    @Test
    fun mergeRoundTrip_restoresTimelineFields() {
        val full = InferenceTaskRecord(
            taskId = "bg_prevec_1",
            taskType = "后台预向量化",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 200L,
            durationMs = 3000L,
            stageEvents = listOf(
                InferenceStageEvent("encode_chunk_1", "向量编码 1/2", 0L, 500L),
            ),
            prefillUs = 1000L,
        )
        val detail = full.toExecutionDetail()
        assertNotNull(detail)
        val slim = full.stripExecutionDetailFields()
        val merged = slim.withExecutionDetail(detail)
        assertEquals(1, merged.stageEvents?.size)
        assertEquals(1000L, merged.prefillUs)
    }

    @Test
    fun toExecutionDetail_nullWhenNoDetailPayload() {
        val record = InferenceTaskRecord(
            taskId = "t2",
            taskType = "翻译",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 100L,
            totalTokens = 10,
            tokensPerSec = 5.0,
        )
        assertNull(record.toExecutionDetail())
    }

    @Test
    fun mergeRoundTrip_restoresExecutionLogLines() {
        val slim = InferenceTaskRecord(
            taskId = "log-merge",
            taskType = "翻译",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 10L,
            durationMs = 50L,
        )
        val detail = InferenceExecutionDetail(executionLogLines = listOf("05-29 00:00:00.000 D/Test: line"))
        val merged = slim.withExecutionDetail(detail)
        assertEquals(listOf("05-29 00:00:00.000 D/Test: line"), merged.executionLogLines)
    }

    @Test
    fun mergeRoundTrip_restoresAiProfileSnapshots() {
        val slim = InferenceTaskRecord(
            taskId = "ai-profile",
            taskType = "AI 画像",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 10L,
            durationMs = 50L,
        )
        val before = com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot(
            readerSummary = "旧总结",
        )
        val after = com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot(
            readerSummary = "新总结",
        )
        val detail = InferenceExecutionDetail(
            aiProfileBefore = before,
            aiProfileAfter = after,
        )
        val merged = slim.withExecutionDetail(detail)
        assertEquals("旧总结", merged.aiProfileBefore?.readerSummary)
        assertEquals("新总结", merged.aiProfileAfter?.readerSummary)
        assertNull(merged.stripExecutionDetailFields().aiProfileBefore)
    }
}

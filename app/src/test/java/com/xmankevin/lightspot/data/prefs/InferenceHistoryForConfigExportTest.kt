package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InferenceHistoryForConfigExportTest {

    @Test
    fun `strips executionLogLines but keeps card metrics`() {
        val record = InferenceTaskRecord(
            taskId = "t1",
            taskType = "summary",
            backend = "cloud",
            articleTitle = "Title",
            articleLink = "https://example.com/a",
            completedAt = 100L,
            durationMs = 50L,
            firstTokenMs = 12L,
            executionLogLines = listOf("line1", "line2"),
            stageEvents = listOf(InferenceStageEvent(stageId = "s1", label = "Stage", durationMs = 1L)),
        )
        val exported = listOf(record).forConfigExport().single()
        assertNull(exported.executionLogLines)
        assertEquals(12L, exported.firstTokenMs)
        assertEquals(1, exported.stageEvents?.size)
    }
}

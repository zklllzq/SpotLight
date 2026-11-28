package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import org.junit.Assert.assertNull
import org.junit.Test

class InferenceHistoryImportSanitizeTest {

    @Test
    fun `sanitize clears executionLogLines`() {
        val record = InferenceTaskRecord(
            taskId = "t1",
            taskType = "summary",
            backend = "cloud",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 2L,
            executionLogLines = listOf("old log"),
        )
        val out = listOf(record).sanitizeImportedInferenceHistory().single()
        assertNull(out.executionLogLines)
    }
}

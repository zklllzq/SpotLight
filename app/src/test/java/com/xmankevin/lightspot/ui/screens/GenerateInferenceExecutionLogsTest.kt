package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionReport
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerateInferenceExecutionLogsTest {

    @Test
    fun qwenPipeline_doesNotContainDeepSeekR1FileName() {
        val record = InferenceTaskRecord(
            taskId = "task-qwen-1",
            taskType = "收藏摘要",
            backend = "端侧 NPU",
            articleTitle = "测试",
            articleLink = "https://example.com/a",
            completedAt = 1_700_000_000_000L,
            durationMs = 12_000L,
            success = true,
            totalTokens = 256,
            tokensPerSec = 18.5,
            modelPipeline = "Qwen3.5-4B",
            pipelineDescription = "Qwen3.5 端侧摘要",
        )
        val joined = InferenceExecutionReport.generateSyntheticInferenceExecutionLogs(record).joinToString("\n")
        assertFalse(joined.contains("DeepSeek-R1"))
        assertTrue(joined.contains("Qwen", ignoreCase = true))
        assertTrue(joined.contains("D/InferencePerf:"))
        assertTrue(joined.contains("taskId=task-qwen-1"))
    }
}

package com.xmankevin.lightspot.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class CloudPipelineLabelTest {

    @Test
    fun `resolve placeholder should map translation task to V4 Flash`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = CloudPipelineLabel.LEGACY_CLOUD_PLACEHOLDER,
            modelPipeline = null,
            backend = "云端",
            taskType = "翻译",
        )
        assertEquals(DeepSeekModel.DISPLAY_V4_FLASH, display)
    }

    @Test
    fun `resolve placeholder should map quick read task to V4 Flash`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = CloudPipelineLabel.LEGACY_CLOUD_PLACEHOLDER,
            modelPipeline = null,
            backend = "云端",
            taskType = "AI 速览",
        )
        assertEquals(DeepSeekModel.DISPLAY_V4_FLASH, display)
    }

    @Test
    fun `resolve backend-only cloud triage task should map to V4 Flash during running`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = null,
            modelPipeline = null,
            backend = "云端",
            taskType = "AI 分流",
        )
        assertEquals(DeepSeekModel.DISPLAY_V4_FLASH, display)
    }

    @Test
    fun `resolve backend-only cloud quick-read task should map to V4 Flash during running`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = null,
            modelPipeline = null,
            backend = "云端",
            taskType = "AI 速览",
        )
        assertEquals(DeepSeekModel.DISPLAY_V4_FLASH, display)
    }

    @Test
    fun `resolve placeholder should use explicit mapping for ai triage task`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = CloudPipelineLabel.LEGACY_CLOUD_PLACEHOLDER,
            modelPipeline = null,
            backend = "云端",
            taskType = "AI 分流",
        )
        assertEquals(DeepSeekModel.DISPLAY_V4_FLASH, display)
    }

    @Test
    fun `resolve placeholder should map ai user profile task to V4 Flash`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = CloudPipelineLabel.LEGACY_CLOUD_PLACEHOLDER,
            modelPipeline = null,
            backend = "云端",
            taskType = "AI 画像",
        )
        assertEquals(DeepSeekModel.DISPLAY_V4_FLASH, display)
    }

    @Test
    fun `resolve placeholder should map question box task to V4 Pro`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = CloudPipelineLabel.LEGACY_CLOUD_PLACEHOLDER,
            modelPipeline = null,
            backend = "云端",
            taskType = "问题盒子",
        )
        assertEquals(DeepSeekModel.DISPLAY_V4_PRO, display)
    }

    @Test
    fun questionBoxCapabilityUsesV4Pro() {
        assertEquals(
            DeepSeekModel.V4_PRO,
            DeepSeekModel.modelIdForCapability(com.xmankevin.lightspot.data.prefs.AiCapability.QUESTION_BOX),
        )
    }

    @Test
    fun `resolve placeholder should keep legacy fallback for unknown cloud task`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = CloudPipelineLabel.LEGACY_CLOUD_PLACEHOLDER,
            modelPipeline = null,
            backend = "云端",
            taskType = "未知任务类型",
        )
        assertEquals(CloudPipelineLabel.LEGACY_DEEPSEEK_GENERIC, display)
    }

    @Test
    fun `resolve legacy podcast pipeline should upgrade to V4 Pro volcengine chain`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = "DeepSeek → 火山引擎",
            modelPipeline = null,
            backend = "云端",
            taskType = "文章播客",
        )
        assertEquals(CloudPipelineLabel.VOLCENGINE_DISPLAY, display)
    }

    @Test
    fun `resolve legacy DeepSeek arrow system TTS upgrades to V4 Pro chain`() {
        val display = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = "DeepSeek → 系统 TTS",
            modelPipeline = null,
            backend = "云端",
            taskType = "文章播客",
        )
        assertEquals(
            CloudPipelineLabel.podcastCloudDeepSeekAndSystemTts(DeepSeekModel.DISPLAY_V4_PRO),
            display,
        )
    }
}

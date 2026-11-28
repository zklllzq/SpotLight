package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.podcast.PodcastScriptCompletenessGuard
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.podcast.repairOnDevicePodcastScriptIfNeededImpl
class RepairOnDevicePodcastScriptTest {

    private val rewritePrompt = "你是一个播客文案改写助手。将以下内容改写为适合单人播报的口语化播客文案。"

    @Test
    fun alreadyHasNaturalEnding_returnsUnchanged_withoutCallingGenerate() = runBlocking {
        val script = "大家好，今天我们来聊聊人工智能的最新进展。感谢收听，我们下期再见。"
        var generateCalls = 0
        val out = repairOnDevicePodcastScriptIfNeededImpl(script, maxChars = 1500, rewritePrompt) { _, _ ->
            generateCalls++
            null
        }
        assertEquals(script, out)
        assertEquals(0, generateCalls)
    }

    @Test
    fun incompleteEnding_usesMockRepairWhenValid() = runBlocking {
        val draft = "大家好，今天我们来聊聊人工智能的最新进展，先从大模型说起"
        val repaired = draft + "。以上就是本期内容，感谢收听。"
        var capturedUser: String? = null
        val out = repairOnDevicePodcastScriptIfNeededImpl(draft, maxChars = 1500, rewritePrompt) { _, user ->
            capturedUser = user
            repaired
        }
        assertEquals(repaired, out)
        assertTrue(capturedUser!!.contains(draft))
        assertTrue(PodcastScriptCompletenessGuard.hasProbableNaturalEnding(out))
    }

    @Test
    fun repairReturnsStillIncomplete_appendsFixedClosing() = runBlocking {
        val draft = "大家好，今天我们来聊聊人工智能的最新进展，先从大模型说起"
        val out = repairOnDevicePodcastScriptIfNeededImpl(draft, maxChars = 1500, rewritePrompt) { _, _ ->
            draft + "，继续深入"
        }
        assertTrue(out.endsWith("感谢收听，我们下期再见。"))
        assertTrue(PodcastScriptCompletenessGuard.hasProbableNaturalEnding(out))
    }

    @Test
    fun repairReturnsNull_appendsFixedClosing() = runBlocking {
        val draft = "大家好，今天我们来聊聊人工智能的最新进展，先从大模型说起"
        val out = repairOnDevicePodcastScriptIfNeededImpl(draft, maxChars = 1500, rewritePrompt) { _, _ -> null }
        assertEquals(draft + "感谢收听，我们下期再见。", out)
    }

    @Test
    fun repairReturnsTooShort_fallsBackToFixedClosing() = runBlocking {
        val draft = "大家好，今天我们来聊聊人工智能的最新进展，先从大模型说起，内容相当丰富"
        val out = repairOnDevicePodcastScriptIfNeededImpl(draft, maxChars = 1500, rewritePrompt) { _, _ ->
            "太短。"
        }
        assertFalse(out == "太短。")
        assertTrue(out.endsWith("感谢收听，我们下期再见。"))
    }
}

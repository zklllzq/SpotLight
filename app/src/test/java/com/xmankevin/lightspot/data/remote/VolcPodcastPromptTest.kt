package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.prefs.PodcastStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolcPodcastPromptTest {

    @Test
    fun trimInputForVolc_keepsHead() {
        val long = "a".repeat(VolcPodcastPrompt.VOLC_INPUT_MAX_CHARS + 100)
        val trimmed = VolcPodcastPrompt.trimInputForVolc(long)
        assertEquals(VolcPodcastPrompt.VOLC_INPUT_MAX_CHARS, trimmed.length)
        assertTrue(trimmed.startsWith("aaa"))
    }

    @Test
    fun buildPromptText_emphasizesCompleteEndingNotHardCut() {
        val prompt = VolcPodcastPrompt.buildPromptText(
            style = PodcastStyle.SINGLE_NARRATE,
            maxChars = 1500,
            topicQuery = null,
            topicTags = null,
        )
        assertTrue(prompt.contains("1500"))
        assertTrue(prompt.contains("半途截断") || prompt.contains("完整"))
        assertTrue(prompt.contains("禁止") || prompt.contains("旁白"))
    }

    @Test
    fun buildVolcReadThroughPrompt_forbidsDualDialogueRewrite() {
        val prompt = VolcPodcastPrompt.buildVolcReadThroughPrompt(3000)
        assertTrue(prompt.contains("单人旁白"))
        assertTrue(prompt.contains("不要改写成双人对话"))
    }

    @Test
    fun composeScriptFromNlpRounds_stripsSpeakerPrefixesAndJoins() {
        val script = VolcPodcastPrompt.composeScriptFromNlpRounds(
            listOf(
                PodcastRound("1", "a", "主持人：大家好。"),
                PodcastRound("2", "b", "今天我们来聊 AI。"),
            ),
        )
        assertEquals("大家好。今天我们来聊 AI。", script)
    }

    @Test
    fun buildPromptText_singleIncludesLengthAndTopic() {
        val prompt = VolcPodcastPrompt.buildPromptText(
            style = PodcastStyle.SINGLE_NARRATE,
            maxChars = 6000,
            topicQuery = "大模型",
            topicTags = listOf("AI"),
        )
        assertTrue(prompt.contains("6000"))
        assertTrue(prompt.contains("大模型"))
        assertTrue(prompt.contains("AI"))
    }
}

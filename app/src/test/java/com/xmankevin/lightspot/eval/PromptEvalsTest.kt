package com.xmankevin.lightspot.eval

import com.xmankevin.lightspot.data.json.asArrayOrNull
import com.xmankevin.lightspot.data.json.asIntOrNull
import com.xmankevin.lightspot.data.json.asStringOrNull
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptEvalsTest {

    @Test
    fun `article insight good sample should pass`() {
        assertTrue(articleInsightPasses(GOOD_ARTICLE_INSIGHT_JSON, "AI 稳定性治理"))
    }

    @Test
    fun `article insight truncated sample should fail`() {
        assertFalse(articleInsightPasses(BAD_ARTICLE_INSIGHT_JSON, "AI 稳定性治理"))
    }

    @Test
    fun `podcast single script good sample should pass`() {
        assertTrue(ContentOutputGuard.validatePodcastSingleScript(GOOD_PODCAST_SINGLE, 160).isSuccess)
    }

    @Test
    fun `podcast dual dialogue bad sample should fail`() {
        assertFalse(ContentOutputGuard.validatePodcastDualDialogueScript(BAD_PODCAST_DUAL, 300).isSuccess)
    }

    @Test
    fun `topic classify good sample should pass`() {
        assertTrue(topicClassificationPasses("科技\n财经\n社会", listOf("科技", "财经", "社会")))
    }

    @Test
    fun `topic classify garbage sample should fail`() {
        assertFalse(topicClassificationPasses("！！！！！！\n？？？？？", listOf("科技", "财经")))
    }

    @Test
    fun `triage linewise sample should pass`() {
        assertTrue(ContentOutputGuard.acceptLinewiseOutput(GOOD_TRIAGE_LINES, 3, 3) != null)
    }

    @Test
    fun `research tools linewise sample should fail on garbage`() {
        assertTrue(ContentOutputGuard.acceptLinewiseOutput(BAD_LINEWISE_GARBAGE, 2, 3) == null)
    }

    @Test
    fun `topic follow-up linewise sample should pass`() {
        assertTrue(ContentOutputGuard.acceptLinewiseOutput(GOOD_FOLLOW_UP_LINES, 2, 3) != null)
    }

    private fun articleInsightPasses(raw: String, title: String): Boolean {
        val obj = parseJsonObjectOrNull(raw) ?: return false
        val narrativeBody = obj["narrativeBody"].asStringOrNull()?.trim().orEmpty()
        val quickConclusion = obj["quickConclusion"].asStringOrNull()?.trim().orEmpty()
        val keyPoints = obj["keyPoints"].asArrayOrNull()?.size ?: 0
        val estimatedReadMinutes = obj["estimatedReadMinutes"].asIntOrNull() ?: 0
        if (narrativeBody.isBlank() || ContentOutputGuard.looksLikeGarbageText(narrativeBody)) return false
        if (quickConclusion.isBlank() || ContentOutputGuard.looksLikeGarbageText(quickConclusion)) return false
        if (narrativeBody == title) return false
        if (keyPoints !in 0..3) return false
        if (estimatedReadMinutes !in 1..15) return false
        return true
    }

    private fun topicClassificationPasses(raw: String, allowedTopics: List<String>): Boolean {
        val lines = ContentOutputGuard.acceptLinewiseOutput(raw, minLines = 2, maxLines = allowedTopics.size.coerceAtMost(4)) ?: return false
        return lines.all { it in allowedTopics }
    }

    private companion object {
        private const val GOOD_ARTICLE_INSIGHT_JSON = """
            {
              "narrativeBody": "这篇文章重点讨论了 AI 稳定性治理的工程化路径，包括坏输出拦截、缓存回退和页面首帧稳定。",
              "quickConclusion": "先拦坏输出，再稳首帧。",
              "keyPoints": ["坏输出校验", "首帧稳定", "缓存回退"],
              "relevanceReason": "与 AI 稳定性治理相关",
              "changeSummary": "对现有链路做统一收口",
              "estimatedReadMinutes": 3
            }
        """

        private const val BAD_ARTICLE_INSIGHT_JSON = """
            {
              "narrativeBody": "AI 稳定性治理",
              "quickConclusion": "AI 稳定性治理",
              "keyPoints": [],
              "relevanceReason": "",
              "changeSummary": "",
              "estimatedReadMinutes": 1
            }
        """

        private const val GOOD_PODCAST_SINGLE = "今天我们聊一个关键问题：如何让 AI 输出先过守卫，再进入页面。开场先说结论，再展开几个具体场景，最后总结落地方式。"

        private const val BAD_PODCAST_DUAL = """
            [
              {"speaker":"主持人","text":"！！！！！！！！！！！！！！"},
              {"speaker":"嘉宾","text":"！！！！！！！！！！！！！！"},
              {"speaker":"主持人","text":"！！！！！！！！！！！！！！"},
              {"speaker":"嘉宾","text":"！！！！！！！！！！！！！！"}
            ]
        """

        private val GOOD_TRIAGE_LINES = """
            NOW: 先处理高关注度主题
            LATER: 稍后阅读
            SKIP: 不感兴趣
        """.trimIndent()

        private val BAD_LINEWISE_GARBAGE = """
            ！！！！！！！！！！
            ？？？？？？？？？？
        """.trimIndent()

        private val GOOD_FOLLOW_UP_LINES = """
            主题跟进已补齐
            还需观察后续更新
        """.trimIndent()
    }
}

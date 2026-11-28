package com.xmankevin.lightspot.data.llm.topictimeline
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.llm.normalizeLines
class TopicTimelineRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun buildTopicTimeline(topic: String, items: List<FeedItem>): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicTimelineRunner.buildTopicTimeline") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.TOPIC_TIMELINE,
            taskLabel = "主题时间线",
            taskType = LlmTaskRouter.TaskType.ARTICLE_SUMMARY,
            userPrompt = "请按时间线输出 4-6 条要点（逐行输出，每条不超过 28 字）。\n主题：$topic\n样本：${items.take(8).joinToString("\n") { "${it.pubDate.take(16)} ${it.title}" }}",
        ).getOrElse { "" }
        val timeline = normalizeLines(raw, max = 6)
        return Result.success(if (timeline.isEmpty()) listOf("$topic 暂无足够样本") else timeline)
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

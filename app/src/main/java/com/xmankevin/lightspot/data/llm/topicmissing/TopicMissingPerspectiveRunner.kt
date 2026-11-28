package com.xmankevin.lightspot.data.llm.topicmissing
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
class TopicMissingPerspectiveRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun buildMissingPerspectiveHint(topic: String): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicMissingPerspectiveRunner.buildMissingPerspectiveHint") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.TOPIC_MISSING_PERSPECTIVE,
            taskLabel = "缺失视角提示",
            taskType = LlmTaskRouter.TaskType.ARTICLE_SUMMARY,
            userPrompt = "请输出 2-3 条当前报道缺失视角（逐行输出）。\n主题：$topic",
        ).getOrElse { "" }
        val hints = ContentOutputGuard.acceptLinewiseOutput(raw, minLines = 2, maxLines = 3)
        return Result.success(hints ?: listOf("$topic 缺少地域视角", "$topic 缺少产业链上下游视角"))
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

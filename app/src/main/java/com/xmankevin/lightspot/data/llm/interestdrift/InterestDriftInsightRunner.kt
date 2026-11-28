package com.xmankevin.lightspot.data.llm.interestdrift
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
class InterestDriftInsightRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun buildInterestDriftInsight(historyTopics: List<String>): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("InterestDriftInsightRunner.buildInterestDriftInsight") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.INTEREST_DRIFT,
            taskLabel = "兴趣漂移",
            taskType = LlmTaskRouter.TaskType.FAVORITE_SUMMARY,
            userPrompt = "请输出 2-3 条兴趣漂移/盲点建议（逐行输出）。\n历史主题：${historyTopics.take(20).joinToString("、")}",
        ).getOrElse { "" }
        val lines = ContentOutputGuard.acceptLinewiseOutput(raw, minLines = 2, maxLines = 3)
        if (lines != null) return Result.success(lines)
        if (historyTopics.isEmpty()) return Result.success(listOf("最近阅读分布稳定，无明显漂移。"))
        return Result.success(listOf("近期从${historyTopics.first()}向${historyTopics.last()}迁移，建议补看中间主题桥接内容。"))
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

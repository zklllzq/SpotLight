package com.xmankevin.lightspot.data.llm.topicwatchlist
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.llm.normalizeLines
class TopicWatchlistAnalysisRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun analyze(entries: List<String>): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicWatchlistAnalysisRunner.analyze") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.TOPIC_WATCHLIST_ANALYSIS,
            taskLabel = "关注对象分析",
            taskType = LlmTaskRouter.TaskType.ARTICLE_SUMMARY,
            userPrompt = "请输出 3-5 条关注对象动态要点（逐行，每条不超过 28 字）。\n对象：${entries.take(12).joinToString("、")}",
        ).getOrElse { "" }
        val lines = ContentOutputGuard.acceptLinewiseOutput(raw, minLines = 3, maxLines = 5)
            ?: normalizeLines(raw, max = 5)
        return Result.success(lines.ifEmpty { listOf("暂无足够关注对象样本") })
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

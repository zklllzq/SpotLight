package com.xmankevin.lightspot.data.llm.homeaireview
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
class HomeAiReviewRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun generateDailyReview(highlights: List<String>): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("HomeAiReviewRunner.generateDailyReview") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.HOME_AI_REVIEW,
            taskLabel = "读后回顾",
            taskType = LlmTaskRouter.TaskType.FAVORITE_SUMMARY,
            userPrompt = "请基于以下要点生成 3 条读后回顾（逐行输出，每条不超过 28 字）：\n${highlights.take(8).joinToString("\n")}",
        ).getOrElse { "" }
        val reviews = ContentOutputGuard.acceptLinewiseOutput(raw, minLines = 2, maxLines = 3)
        return Result.success(reviews ?: highlights.take(3).ifEmpty { listOf("今日暂无高价值回顾条目") })
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

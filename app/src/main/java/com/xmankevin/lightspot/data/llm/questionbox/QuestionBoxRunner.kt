package com.xmankevin.lightspot.data.llm.questionbox
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
class QuestionBoxRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun refreshQuestionBox(questions: List<String>): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("QuestionBoxRunner.refreshQuestionBox") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.QUESTION_BOX,
            taskLabel = "问题盒子回捞",
            taskType = LlmTaskRouter.TaskType.ARTICLE_SUMMARY,
            userPrompt = "请为以下问题分别补 1 句最新进展（逐行输出，与输入顺序一致）：\n${questions.take(8).joinToString("\n")}",
        ).getOrElse { "" }
        val needed = questions.size.coerceAtLeast(1)
        val lines = ContentOutputGuard.acceptLinewiseOutput(raw, minLines = needed, maxLines = needed)
        if (lines != null && lines.size >= questions.size && questions.isNotEmpty()) {
            return Result.success(lines.take(questions.size))
        }
        return Result.success(questions.map { "跟进：$it" })
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

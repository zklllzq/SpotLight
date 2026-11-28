package com.xmankevin.lightspot.data.llm.cognitivemap
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.llm.translate.ContentOutputGuard

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
class CognitiveMapRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun buildCognitiveMapSummary(topics: List<String>): Result<List<String>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("CognitiveMapRunner.buildCognitiveMapSummary") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.COGNITIVE_MAP,
            taskLabel = "认知地图",
            taskType = LlmTaskRouter.TaskType.FAVORITE_SUMMARY,
            userPrompt = "请基于以下主题输出 3-5 条“个人认知地图节点”（逐行输出）：\n${topics.take(12).joinToString("、")}",
        ).getOrElse { "" }
        val lines = ContentOutputGuard.acceptLinewiseOutput(raw, minLines = 3, maxLines = 5)
        return Result.success(lines ?: topics.take(5).ifEmpty { listOf("尚未形成稳定关注主题") })
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

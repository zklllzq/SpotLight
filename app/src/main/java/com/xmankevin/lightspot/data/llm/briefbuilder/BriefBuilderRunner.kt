package com.xmankevin.lightspot.data.llm.briefbuilder
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
import com.xmankevin.lightspot.data.llm.policy.OnDeviceOutputAnomalyPolicy
class BriefBuilderRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun buildBrief(topic: String, items: List<FeedItem>): Result<Map<String, List<String>>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("BriefBuilderRunner.buildBrief") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.BRIEF_BUILDER,
            taskLabel = "研究简报",
            taskType = LlmTaskRouter.TaskType.FAVORITE_SUMMARY,
            userPrompt = "请输出三段：\n关键发现:...\n分歧点:...\n下一步:...\n每段用“；”分隔最多 3 条。\n主题：$topic\n样本：${items.take(8).joinToString(" | ") { it.title.take(28) }}",
        ).getOrElse { "" }
        val usable = if (OnDeviceOutputAnomalyPolicy.isUnusableStructuredOutput(raw)) "" else raw
        fun part(prefix: String, fallback: List<String>): List<String> {
            val line = usable.lines().firstOrNull { it.trim().startsWith(prefix) } ?: return fallback
            val parsed = line.substringAfter(':', "").substringAfter('：', "")
                .split('；', ';').map { it.trim() }.filter { it.isNotBlank() }.take(3)
            return parsed.ifEmpty { fallback }
        }
        return Result.success(
            mapOf(
                "主题" to listOf(topic),
                "关键发现" to part("关键发现", items.take(3).map { it.title }),
                "分歧点" to part("分歧点", listOf("结论力度存在差异")),
                "建议下一步" to part("下一步", listOf("补充反方来源", "验证关键数据口径")),
            ),
        )
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

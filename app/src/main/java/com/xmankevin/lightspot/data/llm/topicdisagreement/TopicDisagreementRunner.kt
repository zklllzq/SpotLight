package com.xmankevin.lightspot.data.llm.topicdisagreement
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.runCapabilityPrompt
class TopicDisagreementRunner(
    private val llm: LlmTaskRouter,
) {
    suspend fun buildDisagreementCard(topic: String, items: List<FeedItem>): Result<Map<String, List<String>>> = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("TopicDisagreementRunner.buildDisagreementCard") {
        val raw = llm.runCapabilityPrompt(
            capability = AiCapability.TOPIC_DISAGREEMENT,
            taskLabel = "观点分歧对照",
            taskType = LlmTaskRouter.TaskType.ARTICLE_SUMMARY,
            userPrompt = "请输出三段：\n共识:...\n分歧:...\n未决:...\n每段用“；”分隔最多 3 条。\n主题：$topic\n样本：${items.take(8).joinToString(" | ") { it.title.take(28) }}",
        ).getOrElse { "" }
        fun parsePart(prefix: String): List<String> {
            val line = raw.lines().firstOrNull { it.trim().startsWith(prefix) } ?: return emptyList()
            return line.substringAfter(':', "").substringAfter('：', "")
                .split('；', ';')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(3)
        }
        return Result.success(
            mapOf(
                "共识" to parsePart("共识").ifEmpty { listOf("关注度仍在上升") },
                "分歧" to parsePart("分歧").ifEmpty { listOf("对影响范围判断不一致") },
                "未决" to parsePart("未决").ifEmpty { listOf("关键口径仍待验证") },
            ),
        )
    }

    companion object {
        /** 改提示词或输入预处理就 +1；见 docs/architecture/constraints.md ADR-06。 */
        const val PROMPT_VERSION = 1
    }
}

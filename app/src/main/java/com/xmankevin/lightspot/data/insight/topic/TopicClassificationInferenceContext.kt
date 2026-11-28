package com.xmankevin.lightspot.data.insight.topic
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore

const val TOPIC_CLASSIFICATION_BATCH_SIZE = 20

data class TopicClassificationUserContext(
    val customTopics: Set<String>,
    val hiddenTags: Set<String>,
    val tagToTopic: Map<String, String>,
) {
    companion object {
        suspend fun load(store: TopicClassificationDataStore): TopicClassificationUserContext =
            TopicClassificationUserContext(
                customTopics = store.getCustomTopics(),
                hiddenTags = store.getHiddenTags(),
                tagToTopic = store.getTagToTopic(),
            )
    }
}

fun filterTagsForClassification(
    tags: List<String>,
    ctx: TopicClassificationUserContext,
): List<String> =
    tags.map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .filter { tag ->
            tag !in ctx.hiddenTags &&
                (tag !in ctx.tagToTopic || ctx.tagToTopic[tag] == "其他")
        }

fun buildTopicClassificationTopicListHint(
    customTopics: Collection<String>,
    allowedTopics: List<String> = LlmTaskRouter.ALLOWED_TOPICS,
): String {
    val custom = customTopics.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    val allowedHint = allowedTopics.joinToString("、")
    return if (custom.isNotEmpty()) {
        "优先从以下用户自定义主题中选择：${custom.joinToString("、")}；" +
            "其次从以下默认主题中选择：$allowedHint；" +
            "仍无法归类时输出「其他」。"
    } else {
        "从以下默认主题中选择（每行一个）：$allowedHint；" +
            "无法归类时输出「其他」。"
    }
}

fun buildTopicClassificationPromptExtras(
    ctx: TopicClassificationUserContext,
    customTopicsRef: List<String>? = null,
    maxExamples: Int = 20,
): String = buildString {
    val customAll = (ctx.customTopics + (customTopicsRef ?: emptyList()))
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    appendLine(buildTopicClassificationTopicListHint(customAll))
    val fewShot = buildFewShotExamples(ctx, maxExamples)
    if (fewShot.isNotEmpty()) {
        appendLine("用户已确定的标签—主题映射示例（须尊重，勿覆盖）：")
        fewShot.forEach { (tag, topic) -> appendLine("- $tag → $topic") }
    }
    if (ctx.hiddenTags.isNotEmpty()) {
        appendLine("以下隐藏标签不应出现在输出中，输入中也不会出现：${ctx.hiddenTags.sorted().joinToString("、")}")
    }
}.trim()

private fun buildFewShotExamples(
    ctx: TopicClassificationUserContext,
    maxExamples: Int,
): List<Pair<String, String>> {
    val allowed = LlmTaskRouter.ALLOWED_TOPICS.toSet()
    val prioritized = ctx.tagToTopic.entries
        .filter { (tag, topic) ->
            tag !in ctx.hiddenTags && topic != "其他" && isValidTopicName(topic)
        }
        .sortedWith(
            compareByDescending<Map.Entry<String, String>> { (_, topic) ->
                when {
                    topic in ctx.customTopics -> 3
                    topic !in allowed -> 2
                    else -> 1
                }
            }.thenBy { it.key },
        )
    return prioritized.take(maxExamples).map { it.key to it.value }
}

fun resolveClassifiedTopic(
    raw: String,
    tag: String,
    ctx: TopicClassificationUserContext,
): String {
    val resolved = raw.trim().take(32)
    if (resolved.isBlank()) return "其他"
    if (resolved in ctx.customTopics) return resolved
    if (resolved in LlmTaskRouter.ALLOWED_TOPICS) return resolved
    val knownTopics = ctx.tagToTopic.values.map { it.trim() }.filter { it.isNotBlank() }.toSet()
    if (resolved in knownTopics && isValidTopicName(resolved)) return resolved
    return "其他"
}

internal fun isValidTopicName(s: String): Boolean {
    if (s.length > 32) return false
    val letterDigitCount = s.count { it.isLetterOrDigit() }
    if (letterDigitCount == 0) return false
    if (s.length >= 4 && s.toSet().size <= 2) return false
    if (s.contains(Regex("[！!？?]{3,}"))) return false
    return true
}

package com.xmankevin.lightspot.data.llm.podcast

import com.xmankevin.lightspot.data.llm.LlmTaskRouter.TaskType

/**
 * 播客改写的输入侧文本策略：话题播客的 prompt 补充提示、长正文按段切分（供分段改写）。
 * 纯字符串处理，不调模型。
 */

internal fun buildPodcastTopicRewriteHint(
    taskType: TaskType,
    topicQuery: String?,
    topicTags: List<String>?,
): String {
    if (taskType != TaskType.PODCAST_TOPIC) return ""
    val q = topicQuery?.trim().orEmpty()
    val tags = topicTags.orEmpty().map { it.trim() }.filter { it.isNotBlank() }
    if (q.isBlank() && tags.isEmpty()) return ""
    return buildString {
        append("\n这是话题播客：")
        if (q.isNotBlank()) append("围绕话题「").append(q).append("」")
        if (tags.isNotEmpty()) append("，重点结合标签：").append(tags.joinToString("、"))
        append("组织内容，优先引用与话题/标签最相关的资讯要点。")
    }
}

/** 长正文按 [maxSegChars] 切段：优先在换行处断（不早于 1/3 处），否则硬切。 */
internal fun splitContentForPodcastRewrite(content: String, maxSegChars: Int): List<String> {
    val t = content.trim()
    if (t.length <= maxSegChars) return listOf(t)
    val out = ArrayList<String>()
    var rest = t
    while (rest.isNotEmpty()) {
        if (rest.length <= maxSegChars) {
            out.add(rest)
            break
        }
        var cut = rest.lastIndexOf('\n', maxSegChars).takeIf { it >= maxSegChars / 3 } ?: -1
        if (cut < 0) cut = maxSegChars.coerceAtMost(rest.length)
        out.add(rest.take(cut).trimEnd())
        rest = rest.drop(cut).trimStart()
    }
    return out
}

package com.xmankevin.lightspot.data.insight.triage

data class TriageFollowRelocationResult(
    val customTopics: Set<String>,
    val triageFollows: Set<String>,
)

/**
 * 把关注主题页里、与已存分流组同名的主题挪进分流关注。
 * 被收藏标签归属的主题留在关注主题页，只在分流关注里补一份。
 */
object TriageFollowRelocationPolicy {
    fun relocate(
        customTopics: Set<String>,
        favoriteOwnedTopics: Set<String>,
        heapTitles: Set<String>,
        existingTriageFollows: Set<String> = emptySet(),
    ): TriageFollowRelocationResult {
        val heaps = heapTitles.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val owned = favoriteOwnedTopics.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val follows = existingTriageFollows.map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        val remaining = LinkedHashSet<String>()
        for (raw in customTopics) {
            val topic = raw.trim()
            if (topic.isEmpty()) continue
            if (topic in heaps) {
                follows.add(topic)
                if (topic in owned) remaining.add(topic)
            } else {
                remaining.add(topic)
            }
        }
        return TriageFollowRelocationResult(
            customTopics = remaining,
            triageFollows = follows,
        )
    }
}

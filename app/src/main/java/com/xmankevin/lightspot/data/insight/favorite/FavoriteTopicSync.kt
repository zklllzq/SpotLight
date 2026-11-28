package com.xmankevin.lightspot.data.insight.favorite
/**
 * 取消收藏后 tag→topic prune 与 live / referenced tag universe 纯逻辑。
 */
object FavoriteTopicSync {

    data class TagRenameResult(
        val oldTag: String,
        val newTag: String,
        val updatedSummaryTagsByLink: Map<String, List<String>>,
        val updatedTagToTopic: Map<String, String>,
        val updatedTagRenameAliases: Map<String, String>,
        val shouldRunClassification: Boolean,
    )

    /**
     * 将 [tag] 按重命名别名链解析为当前 canonical 名；遇环则停在当前值。
     */
    fun resolveRenamedTag(tag: String, aliases: Map<String, String>): String {
        var current = tag.trim()
        if (current.isBlank() || aliases.isEmpty()) return current
        val visited = mutableSetOf<String>()
        while (current in aliases) {
            if (current in visited) break
            visited += current
            current = aliases.getValue(current).trim()
        }
        return current
    }

    /** AI/导入落库前：旧名 alias 到新名，去空、去重。 */
    fun applyTagRenameAliases(tags: List<String>, aliases: Map<String, String>): List<String> {
        if (aliases.isEmpty()) {
            return tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        }
        return tags.map { resolveRenamedTag(it, aliases) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    /**
     * 用户重命名后更新 old→new 别名表：凡指向 [oldTag] 的 canonical 改为 [newTag]，并登记 [oldTag]→[newTag]。
     */
    fun planRenameAliasUpdate(
        oldTag: String,
        newTag: String,
        existingAliases: Map<String, String>,
    ): Map<String, String> {
        if (oldTag.isBlank() || newTag.isBlank() || oldTag == newTag) return existingAliases
        val updated = existingAliases
            .mapValues { (_, canonical) -> if (canonical == oldTag) newTag else canonical }
            .toMutableMap()
        updated[oldTag] = newTag
        return updated.filter { (alias, canonical) ->
            alias.isNotBlank() && canonical.isNotBlank() && alias != canonical
        }
    }

    /**
     * 可见标签重命名：更新收藏摘要 tags、从 [tagToTopic] 移除 oldTag（不写入 newTag）。
     * [hiddenTags] 内标签不可重命名；校验失败返回 null。
     */
    fun planRename(
        oldTag: String,
        newTag: String,
        summaryTagsByLink: Map<String, List<String>>,
        favoriteLinks: Set<String>,
        tagToTopic: Map<String, String>,
        hiddenTags: Set<String>,
        tagRenameAliases: Map<String, String> = emptyMap(),
    ): TagRenameResult? {
        val trimmedOld = oldTag.trim()
        val trimmedNew = newTag.trim()
        if (trimmedOld.isBlank() || trimmedNew.isBlank()) return null
        if (trimmedOld == trimmedNew) return null
        if (trimmedOld in hiddenTags) return null

        val updatedSummaries = summaryTagsByLink.mapValues { (link, tags) ->
            if (link !in favoriteLinks) tags
            else {
                tags.map { t -> if (t.trim() == trimmedOld) trimmedNew else t }
                    .filter { it.isNotBlank() }
                    .distinct()
            }
        }
        val updatedMap = tagToTopic - trimmedOld
        val updatedAliases = planRenameAliasUpdate(trimmedOld, trimmedNew, tagRenameAliases)
        return TagRenameResult(
            oldTag = trimmedOld,
            newTag = trimmedNew,
            updatedSummaryTagsByLink = updatedSummaries,
            updatedTagToTopic = updatedMap,
            updatedTagRenameAliases = updatedAliases,
            shouldRunClassification = trimmedNew !in updatedMap,
        )
    }

    data class FavoriteRemovalImpact(
        val removedTags: Set<String>,
        val prunedTagToTopic: Map<String, String>,
        val tagToTopicChanged: Boolean,
    )

    /** 当前收藏摘要中出现的全部 tag（**含 hidden**），用于 prune 孤儿映射。 */
    fun computeReferencedTagsInFavorites(
        summaryTagsByLink: Map<String, List<String>>,
        favoriteLinks: Set<String>,
    ): Set<String> {
        val referenced = mutableSetOf<String>()
        for ((link, tags) in summaryTagsByLink) {
            if (link !in favoriteLinks) continue
            for (tag in tags) {
                val t = tag.trim()
                if (t.isNotBlank()) referenced += t
            }
        }
        return referenced
    }

    /** 当前收藏摘要中出现的全部 tag（排除 hidden），用于主题分类收集。 */
    fun computeLiveFavoriteTagUniverse(
        summaryTagsByLink: Map<String, List<String>>,
        favoriteLinks: Set<String>,
        hiddenTags: Set<String>,
    ): Set<String> =
        computeReferencedTagsInFavorites(summaryTagsByLink, favoriteLinks) - hiddenTags

    /** 主题分类推理用标签列表（去重、排序）。 */
    fun collectTagsForClassification(
        summaryTagsByLink: Map<String, List<String>>,
        favoriteLinks: Set<String>,
        hiddenTags: Set<String>,
    ): List<String> =
        computeLiveFavoriteTagUniverse(summaryTagsByLink, favoriteLinks, hiddenTags)
            .sorted()

    /** 仅移除不再出现在任一收藏摘要中的 tag 键（基准为 [referencedTags]，含 hidden）。 */
    fun pruneTagToTopic(
        tagToTopic: Map<String, String>,
        referencedTags: Set<String>,
    ): Map<String, String> = tagToTopic.filterKeys { it in referencedTags }

    /** 重新分类清表：仅保留 hidden 标签的既有映射。 */
    fun preserveHiddenTagMappingsOnReclassify(
        tagToTopic: Map<String, String>,
        hiddenTags: Set<String>,
    ): Map<String, String> = tagToTopic.filterKeys { it in hiddenTags }

    fun computeRemovalImpact(
        removedLinkTags: Set<String>,
        tagToTopic: Map<String, String>,
        referencedTags: Set<String>,
    ): FavoriteRemovalImpact {
        val pruned = pruneTagToTopic(tagToTopic, referencedTags)
        return FavoriteRemovalImpact(
            removedTags = removedLinkTags - referencedTags,
            prunedTagToTopic = pruned,
            tagToTopicChanged = pruned != tagToTopic,
        )
    }
}

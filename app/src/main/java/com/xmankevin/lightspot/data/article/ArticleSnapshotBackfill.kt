package com.xmankevin.lightspot.data.article

/**
 * 当前 feed 内有 block 缓存但无 snapshot 的 link 回填选择（纯函数，便于单测）。
 */
object ArticleSnapshotBackfill {
    const val DEFAULT_MAX_LINKS = 50

    fun selectLinks(
        feedLinks: Collection<String>,
        blockCachedLinks: Set<String>,
        snapshotExistingLinks: Set<String>,
        maxCount: Int = DEFAULT_MAX_LINKS,
    ): List<String> {
        if (feedLinks.isEmpty() || maxCount <= 0) return emptyList()
        return feedLinks
            .asSequence()
            .filter { it in blockCachedLinks && it !in snapshotExistingLinks }
            .take(maxCount)
            .toList()
    }
}

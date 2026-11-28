package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 主 feed 列表 age-prune 策略：仅收藏条目不因发布时间超窗被裁掉。
 * 刷新合并用 [admitCutoffMs] 挡住超窗的新来条目，与裁剪同一把尺子，免得裁掉的资讯被 RSS 再塞回来。
 */
internal object FeedCachePrunePolicy {

    /** 常规保留天数；冷启动清理与刷新准入共用。 */
    const val DEFAULT_RETENTION_DAYS = 7

    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun cutoffMs(nowMs: Long, maxAgeDays: Int): Long = nowMs - maxAgeDays * DAY_MS

    /** 刷新准入截止：常规保留窗与上次清理截止（只进不退）取更靠后的那个。 */
    fun admitCutoffMs(nowMs: Long, lastPruneCutoffMs: Long): Long =
        maxOf(cutoffMs(nowMs, DEFAULT_RETENTION_DAYS), lastPruneCutoffMs)

    /** 新来条目（不在缓存里）是否该被刷新挡在外面：非收藏且发布时间可解析、早于 [admitCutoffMs]。 */
    fun shouldRejectNewArrival(
        item: FeedItem,
        favoriteLinks: Set<String>,
        admitCutoffMs: Long,
        parsePubDate: (String) -> Long,
    ): Boolean = shouldRemoveForAgePrune(item, favoriteLinks, admitCutoffMs, parsePubDate)

    fun filterItemsForPrune(
        cached: List<FeedItem>,
        retainLinks: Set<String>,
        cutoffMs: Long,
        parsePubDate: (String) -> Long,
    ): Pair<List<FeedItem>, Set<String>> {
        val filtered = cached.filter { item ->
            if (item.link in retainLinks) {
                true
            } else {
                val time = parsePubDate(item.pubDate)
                time <= 0L || time >= cutoffMs
            }
        }
        val removedLinks = cached.map { it.link }.toSet() - filtered.map { it.link }.toSet()
        return filtered to removedLinks
    }

    /** 单条是否应被 [filterItemsForPrune] 裁掉（非收藏且发布时间早于 [cutoffMs]）。 */
    fun shouldRemoveForAgePrune(
        item: FeedItem,
        retainLinks: Set<String>,
        cutoffMs: Long,
        parsePubDate: (String) -> Long,
    ): Boolean {
        if (item.link in retainLinks) return false
        val time = parsePubDate(item.pubDate)
        return time > 0L && time < cutoffMs
    }
}

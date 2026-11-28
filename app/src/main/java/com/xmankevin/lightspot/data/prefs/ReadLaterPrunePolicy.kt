package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
/**
 * 稍后阅读 age-prune：按资讯 [ReadLaterEntry.pubDate] 裁掉超窗条目；
 * 无 pubDate 时回退 [ReadLaterEntry.addedAt]（与列表排序口径一致）。
 */
internal object ReadLaterPrunePolicy {

    fun entryRetentionAgeMs(entry: ReadLaterEntry): Long {
        if (entry.pubDate.isNotBlank()) {
            val parsed = parsePubDateForLabel(entry.pubDate)
            // 与 feed prune 一致：无法解析时不按年龄裁掉
            return if (parsed > 0L) parsed else 0L
        }
        return entry.addedAt
    }

    fun partitionByAge(
        entries: Map<String, ReadLaterEntry>,
        cutoffMs: Long,
        entryAgeMs: (ReadLaterEntry) -> Long,
    ): Pair<Map<String, ReadLaterEntry>, Set<String>> {
        if (entries.isEmpty()) return emptyMap<String, ReadLaterEntry>() to emptySet()
        val keep = linkedMapOf<String, ReadLaterEntry>()
        val removed = linkedSetOf<String>()
        for ((link, entry) in entries) {
            val ageMs = entryAgeMs(entry)
            if (ageMs > 0L && ageMs < cutoffMs) {
                removed += link
            } else {
                keep[link] = entry
            }
        }
        return keep to removed
    }

    fun filterOrderedLinks(orderedLinks: List<String>, keepLinks: Set<String>): List<String> =
        orderedLinks.filter { it in keepLinks }
}

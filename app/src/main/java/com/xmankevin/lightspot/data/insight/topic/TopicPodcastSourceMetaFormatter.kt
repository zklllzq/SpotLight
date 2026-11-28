package com.xmankevin.lightspot.data.insight.topic
import com.xmankevin.lightspot.data.llm.orchestration.formatAbsoluteChineseCalendarDateTimeFromEpochMs
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
/** 话题播客取材元数据：截止时刻与来源列表。 */
object TopicPodcastSourceMetaFormatter {

    data class Meta(
        val cutoffEpochMs: Long,
        val sourceNames: List<String>,
    )

    fun computeFromMatchedItems(items: List<FeedItem>): Meta? {
        if (items.isEmpty()) return null
        val sources = LinkedHashSet<String>()
        for (item in items) {
            val name = item.source.trim()
            if (name.isNotEmpty()) sources += name
        }
        if (sources.isEmpty()) return null
        var maxEpochMs = Long.MIN_VALUE
        var anyDate = false
        for (item in items) {
            val parsed = parsePubDateForLabel(item.pubDate)
            if (parsed <= 0L) continue
            anyDate = true
            if (parsed > maxEpochMs) maxEpochMs = parsed
        }
        if (!anyDate) return null
        return Meta(cutoffEpochMs = maxEpochMs, sourceNames = sources.toList())
    }

    data class SubtitleLines(
        val cutoffLine: String,
        val sourceLine: String,
    )

    /** 话题播客卡片副文案：截止时刻一行、来源一行（展示层再经 DisplayCopy 格式化）。 */
    fun formatSubtitleLines(cutoffEpochMs: Long?, sourceNames: List<String>?): SubtitleLines? {
        if (cutoffEpochMs == null || cutoffEpochMs <= 0L) return null
        val names = sourceNames?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct().orEmpty()
        if (names.isEmpty()) return null
        val dateTimePart = formatAbsoluteChineseCalendarDateTimeFromEpochMs(cutoffEpochMs) ?: return null
        return SubtitleLines(
            cutoffLine = "取材时间截止至 $dateTimePart",
            sourceLine = "来源自：${names.joinToString("、")}",
        )
    }

    /** 兼容旧单段副标题（截止日与来源同一行，中间 · 分隔）。 */
    fun formatSubtitle(cutoffEpochMs: Long?, sourceNames: List<String>?): String? {
        val lines = formatSubtitleLines(cutoffEpochMs, sourceNames) ?: return null
        return "${lines.cutoffLine} · ${lines.sourceLine}"
    }

    fun applyTopicSourceMeta(entry: PodcastEntry, matchedItems: List<FeedItem>?): PodcastEntry {
        if (entry.type != PodcastType.TOPIC && entry.type != PodcastType.DAILY) return entry
        val items = matchedItems.orEmpty()
        if (items.isEmpty()) return entry
        val meta = computeFromMatchedItems(items) ?: return entry
        return entry.copy(
            topicSourceCutoffEpochMs = meta.cutoffEpochMs,
            topicSourceNames = meta.sourceNames,
        )
    }

}

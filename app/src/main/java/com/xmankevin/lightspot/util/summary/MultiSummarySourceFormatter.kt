package com.xmankevin.lightspot.util.summary
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry

/** 多文摘要 / 播客素材拼接（阶段 2），非选材、非最终用户可见成品。 */
object MultiSummarySourceFormatter {

    fun formatTitleDescription(items: List<FeedItem>): String =
        items.joinToString("\n\n") { "${it.title}\n${it.description}" }

    /**
     * 收藏摘要 + 话题播客：title+description 基底；若 link 在 [existingSummaries] 中有条目，追加 oneLineSummary / tags。
     */
    fun formatFavoriteSummarySource(
        items: List<FeedItem>,
        existingSummaries: Map<String, FavoriteAutoSummaryEntry>,
    ): String = items.joinToString("\n\n") { item ->
        buildString {
            append(item.title)
            append('\n')
            append(item.description)
            existingSummaries[item.link]?.let { entry ->
                if (entry.oneLineSummary.isNotBlank()) {
                    append("\n一句话摘要: ")
                    append(entry.oneLineSummary)
                }
                if (entry.tags.isNotEmpty()) {
                    append("\n标签: ")
                    append(entry.tags.joinToString(", "))
                }
            }
        }
    }
}

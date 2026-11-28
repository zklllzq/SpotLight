package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.insight.topic.TopicPodcastSourceMetaFormatter
class TopicPodcastSourceMetaFormatterTest {

    @Test
    fun formatSubtitleLines_splitsCutoffAndSource() {
        val cal = Calendar.getInstance().apply {
            set(2025, Calendar.MAY, 31, 17, 47, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val lines = TopicPodcastSourceMetaFormatter.formatSubtitleLines(
            cutoffEpochMs = cal.timeInMillis,
            sourceNames = listOf("IT之家", "钛媒体", "爱范儿"),
        )
        assertEquals("取材时间截止至 2025年5月31日 17:47", lines?.cutoffLine)
        assertEquals("来源自：IT之家、钛媒体、爱范儿", lines?.sourceLine)
    }

    @Test
    fun formatSubtitle_buildsExpectedLine() {
        val subtitle = TopicPodcastSourceMetaFormatter.formatSubtitle(
            cutoffEpochMs = 1_718_784_000_000L,
            sourceNames = listOf("IT之家", "钛媒体", "爱范儿"),
        )
        assertEquals(true, subtitle?.contains("取材时间截止至"))
        assertEquals(true, subtitle?.contains("来源自：IT之家、钛媒体、爱范儿"))
    }

    @Test
    fun computeFromMatchedItems_usesMaxPubDateIncludingTime() {
        val earlier = Calendar.getInstance().apply {
            set(2025, Calendar.MAY, 31, 9, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val later = Calendar.getInstance().apply {
            set(2025, Calendar.MAY, 31, 17, 47, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val items = listOf(
            FeedItem(
                title = "t1",
                link = "https://a/1",
                description = "",
                pubDate = epochMillisToRfc822PubDate(later),
                source = "IT之家",
            ),
            FeedItem(
                title = "t2",
                link = "https://a/2",
                description = "",
                pubDate = epochMillisToRfc822PubDate(earlier),
                source = "钛媒体",
            ),
        )
        val meta = TopicPodcastSourceMetaFormatter.computeFromMatchedItems(items)
        assertEquals(later, meta?.cutoffEpochMs)
    }

    @Test
    fun applyTopicSourceMeta_dailyPodcast_persistsCutoffAndSources() {
        val later = Calendar.getInstance().apply {
            set(2025, Calendar.MAY, 31, 17, 47, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val items = listOf(
            FeedItem(
                title = "t1",
                link = "https://a/1",
                description = "",
                pubDate = epochMillisToRfc822PubDate(later),
                source = "IT之家",
            ),
        )
        val entry = com.xmankevin.lightspot.data.prefs.PodcastEntry(
            id = "daily-1",
            type = com.xmankevin.lightspot.data.prefs.PodcastType.DAILY,
            style = com.xmankevin.lightspot.data.prefs.PodcastStyle.SINGLE_NARRATE,
            title = "每日播客",
            dailyDate = "2025-05-31",
            status = com.xmankevin.lightspot.data.prefs.PodcastStatus.SUCCESS,
            createdAt = System.currentTimeMillis(),
        )
        val updated = TopicPodcastSourceMetaFormatter.applyTopicSourceMeta(entry, items)
        assertEquals(later, updated.topicSourceCutoffEpochMs)
        assertEquals(listOf("IT之家"), updated.topicSourceNames)
    }

    @Test
    fun computeFromMatchedItems_returnsNullWhenNoDates() {
        val items = listOf(
            FeedItem(
                title = "t1",
                link = "https://a/1",
                description = "",
                pubDate = "",
                source = "IT之家",
            ),
        )
        assertNull(TopicPodcastSourceMetaFormatter.computeFromMatchedItems(items))
    }
}

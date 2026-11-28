package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import com.xmankevin.lightspot.util.time.resolveSummaryContentDateYmd
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

import com.xmankevin.lightspot.data.llm.orchestration.dailyPodcastDisplayTitle
import com.xmankevin.lightspot.data.llm.orchestration.dailySummarySourceDateSubtitle
import com.xmankevin.lightspot.data.llm.orchestration.formatDailyPodcastSourceSubtitle
import com.xmankevin.lightspot.data.llm.orchestration.inferenceArticleTitleForPodcast
import com.xmankevin.lightspot.data.llm.orchestration.inferenceTaskListCardSubtitle
import com.xmankevin.lightspot.data.llm.orchestration.summaryCutoffDateSubtitle
import com.xmankevin.lightspot.data.llm.orchestration.withDailyPodcastStoredTitle
class InferenceTaskDisplayTest {

    @Test
    fun formatDailyPodcastSourceSubtitle_usesAbsoluteCalendarDate() {
        assertEquals("资讯来源 2025年5月31日", formatDailyPodcastSourceSubtitle("2025-05-31"))
    }

    @Test
    fun inferenceTaskListCardSubtitle_dailyPodcast_usesSourceDateNotTypeLabel() {
        assertEquals(
            "资讯来源 2025年5月31日",
            inferenceTaskListCardSubtitle(
                taskType = "每日播客",
                articleTitle = "每日播客",
                podcastDailyDate = "2025-05-31",
            ),
        )
    }

    @Test
    fun dailyPodcastDisplayTitle_matchesInferenceTaskSubtitle() {
        assertEquals(
            "每日播客 · 资讯来源 2025年5月31日",
            dailyPodcastDisplayTitle("2025-05-31"),
        )
        assertEquals("每日播客", dailyPodcastDisplayTitle(null))
    }

    @Test
    fun dailySummarySourceDateSubtitle_usesYmdDateLabelDirectly() {
        assertEquals(
            "资讯来源 2025年5月28日",
            dailySummarySourceDateSubtitle("2025-05-28", null),
        )
    }

    @Test
    fun dailySummarySourceDateSubtitle_matchesPodcastSourceFormat() {
        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .parse("2025-05-31 09:00:00")!!
            .time
        assertEquals(
            "资讯来源 2025年5月30日",
            dailySummarySourceDateSubtitle("昨天", generatedAt),
        )
        assertEquals(
            "资讯来源 2025年5月31日",
            dailySummarySourceDateSubtitle("今天", generatedAt),
        )
    }

    @Test
    fun summaryCutoffDateSubtitle_usesAbsoluteCalendarDate() {
        assertEquals(
            "截止至 2025年5月31日",
            summaryCutoffDateSubtitle("截止至 2025-05-31", null),
        )
        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .parse("2025-05-31 09:00:00")!!
            .time
        assertEquals(
            "截止至 2025年5月31日",
            summaryCutoffDateSubtitle(null, generatedAt),
        )
        assertEquals(
            "截止至 2025年5月30日",
            summaryCutoffDateSubtitle("2025-05-30", generatedAt),
        )
    }

    @Test
    fun withDailyPodcastStoredTitle_persistsDisplayTitle() {
        val entry = PodcastEntry(
            id = "d1",
            type = PodcastType.DAILY,
            style = PodcastStyle.SINGLE_NARRATE,
            title = "每日播客",
            articleLink = null,
            articleTitle = null,
            articleSource = null,
            articleImageUrl = null,
            articleSourceIconUrl = null,
            articlePubDate = null,
            topicQuery = null,
            topicTags = null,
            dailyDate = "2025-05-31",
            script = "",
            rounds = null,
            preRoundAudioBytes = null,
            audioFilePath = null,
            audioDurationMs = null,
            status = PodcastStatus.GENERATING,
            createdAt = 0L,
            generatedAt = null,
            isFavoriteLinked = false,
            isFavorite = false,
            lastPlaybackPositionMs = 0L,
            failureReason = null,
        )
        assertEquals(
            "每日播客 · 资讯来源 2025年5月31日",
            entry.withDailyPodcastStoredTitle().title,
        )
    }

    @Test
    fun inferenceArticleTitleForPodcast_dailyEntry() {
        val entry = PodcastEntry(
            id = "d1",
            type = PodcastType.DAILY,
            style = PodcastStyle.SINGLE_NARRATE,
            title = "每日播客",
            articleLink = null,
            articleTitle = null,
            articleSource = null,
            articleImageUrl = null,
            articleSourceIconUrl = null,
            articlePubDate = null,
            topicQuery = null,
            topicTags = null,
            dailyDate = "2025-05-31",
            script = "",
            rounds = null,
            preRoundAudioBytes = null,
            audioFilePath = null,
            audioDurationMs = null,
            status = PodcastStatus.GENERATING,
            createdAt = 0L,
            generatedAt = null,
            isFavoriteLinked = false,
            isFavorite = false,
            lastPlaybackPositionMs = 0L,
            failureReason = null,
        )
        assertEquals("资讯来源 2025年5月31日", inferenceArticleTitleForPodcast(entry))
    }
}

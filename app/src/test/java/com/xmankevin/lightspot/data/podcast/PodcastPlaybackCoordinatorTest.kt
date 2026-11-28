package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PodcastPlaybackCoordinatorTest {

    @Test
    fun articleLinkedFavoriteLink_onlyWhenArticleNewlyFavorited() {
        val article = PodcastEntry(
            id = "p1",
            type = PodcastType.ARTICLE,
            style = com.xmankevin.lightspot.data.prefs.PodcastStyle.SINGLE_NARRATE,
            title = "t",
            articleLink = "https://a/b",
            status = com.xmankevin.lightspot.data.prefs.PodcastStatus.SUCCESS,
            createdAt = 1L,
        )
        assertEquals(
            "https://a/b",
            PodcastPlaybackCoordinator.articleLinkedFavoriteLink(article, nowFavorite = true),
        )
        assertNull(PodcastPlaybackCoordinator.articleLinkedFavoriteLink(article, nowFavorite = false))
        val daily = article.copy(type = PodcastType.DAILY, articleLink = "https://a/b")
        assertNull(PodcastPlaybackCoordinator.articleLinkedFavoriteLink(daily, nowFavorite = true))
    }

    @Test
    fun fallback_exposesIdleTransportAndNoops() {
        val fallback = PodcastPlaybackCoordinator.fallback()
        assertNull(fallback.transport.value.currentPodcastId)
        assertEquals(0L, fallback.currentProgress.value.positionMs)
        fallback.connect()
        fallback.pause()
        fallback.invalidateBgmPreview("owner")
    }
}

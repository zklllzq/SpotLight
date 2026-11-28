package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PodcastScreenPerfHelpersTest {

    @Test
    fun buildPodcastNavigationContext_keepsFlatOrderAndNeighbors() {
        val a = podcast("a")
        val b = podcast("b")
        val c = podcast("c")
        val d = podcast("d")

        val context = buildPodcastNavigationContext(
            sectionsByDate = listOf(
                "今天" to listOf(a, b),
                "昨天" to listOf(c, d)
            )
        )

        assertEquals(listOf("a", "b", "c", "d"), context.flatOrderedIds)
        assertEquals(0, context.indexInSectionById.getValue("a"))
        assertEquals(1, context.indexInSectionById.getValue("b"))
        assertEquals(0, context.indexInSectionById.getValue("c"))
        assertEquals(3, context.indexInFlatById.getValue("d"))
        assertFalse(context.hasPrevious("a"))
        assertTrue(context.hasNext("a"))
        assertTrue(context.hasPrevious("c"))
        assertFalse(context.hasNext("d"))
    }

    @Test
    fun podcastListItemNeedsScrollIntoView_whenPartiallyVisible() {
        assertTrue(
            podcastListItemNeedsScrollIntoView(
                itemOffset = 10,
                itemSize = 200,
                viewportStart = 0,
                viewportEnd = 150,
            )
        )
        assertFalse(
            podcastListItemNeedsScrollIntoView(
                itemOffset = 20,
                itemSize = 100,
                viewportStart = 0,
                viewportEnd = 200,
            )
        )
        assertTrue(
            podcastListItemNeedsScrollIntoView(
                itemOffset = null,
                itemSize = 0,
                viewportStart = 0,
                viewportEnd = 200,
            )
        )
    }

    @Test
    fun podcast_list_reuses_card_list_soft_motion_without_ui_protect_toggle() {
        val scroll = readSrc("ui/screens/PodcastListScroll.kt")
        assertTrue(scroll.hasCode("ProvidePodcastListScroll"))
        assertTrue(scroll.hasCode("ProvideUnifiedListScroll"))
        assertTrue(scroll.hasCode("rememberCardListSoftMotionPolicy"))
        assertTrue(scroll.hasCode("cardListSoftAnimateItemModifier"))
        assertFalse(scroll.hasCode("rememberHomeFeedListMotionPolicy"))
        assertFalse(scroll.hasCode("newsFeedAnimateItemModifier"))
        assertFalse(
            "禁止滑动起停打 setUiPerformanceProtected（会广播资源压力逼整树重组）",
            scroll.hasCode("setUiPerformanceProtected("),
        )
        assertFalse(
            "禁止依赖 LocalListScrollInProgress 切换 motion（滑动起停换整表 Modifier）",
            scroll.hasCode("LocalListScrollInProgress.current") ||
                scroll.hasCode("LocalListScrollInProgress provides"),
        )
        val unified = readSrc("ui/unified/UnifiedListScroll.kt")
        assertFalse(
            "卡片独立采样源已拆除",
            unified.hasCode("ProvideUnifiedCardLayerBackdropPool"),
        )
        assertTrue(unified.hasCode("ProvideFastScrolling"))
        val screen = readSrc("ui/screens/PodcastScreen.kt")
        assertTrue(screen.hasCode("ProvidePodcastListScroll(listState = resolvedListState)"))
        assertTrue(screen.hasCode("rememberPodcastListMotionPolicy(sectionsByDate, listState = resolvedListState)"))
        assertFalse(screen.hasCode("rememberPodcastListMotionSpecs()"))
        assertFalse(screen.hasCode("rememberListItemMotionSpecs()"))
        assertTrue(
            "空列表须 overlay 空态，LazyColumn 保持挂载才能播进出",
            screen.hasCode("visible = uiState.podcasts.isEmpty()"),
        )
        assertFalse(
            "禁止 if (podcasts.isEmpty()) 整列卸树导致闪现闪没",
            screen.hasCode("if (uiState.podcasts.isEmpty())"),
        )
    }

    @Test
    fun podcastListLazyKeysForMotion_matchesSectionHeaderSpacerAndCardOrder() {
        val a = podcast("a")
        val b = podcast("b")
        val c = podcast("c")
        assertEquals(
            listOf("header_今天", "a", "b", "spacer_昨天", "header_昨天", "c"),
            podcastListLazyKeysForMotion(
                listOf(
                    "今天" to listOf(a, b),
                    "昨天" to listOf(c),
                ),
            ),
        )
    }

    private fun readSrc(relative: String): String {
        val roots = listOf(
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/$relative"),
        )
        return roots.first { it.exists() }.readCode()
    }

    private fun podcast(id: String) = PodcastEntry(
        id = id,
        type = PodcastType.TOPIC,
        style = PodcastStyle.SINGLE_NARRATE,
        title = id,
        articleLink = null,
        articleTitle = null,
        articleSource = null,
        articleImageUrl = null,
        articleSourceIconUrl = null,
        articlePubDate = null,
        topicQuery = null,
        topicTags = null,
        dailyDate = null,
        script = "",
        rounds = null,
        preRoundAudioBytes = null,
        audioFilePath = null,
        audioDurationMs = null,
        status = PodcastStatus.SUCCESS,
        createdAt = 0L,
        generatedAt = null,
        isFavoriteLinked = false,
        isFavorite = false,
        lastPlaybackPositionMs = 0L,
        failureReason = null
    )
}

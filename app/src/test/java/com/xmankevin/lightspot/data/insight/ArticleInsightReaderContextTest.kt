package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.article.ArticleInsightReaderContextMode
import com.xmankevin.lightspot.data.insight.article.buildArticleChangeFallbackLineFromSnapshot
import com.xmankevin.lightspot.data.insight.article.buildArticleInsightReaderContextBlockFromSnapshot
import com.xmankevin.lightspot.data.insight.article.narrowArticleInsightPeerPool
import com.xmankevin.lightspot.data.insight.article.resolveEntityMatchedRecentReadForInsight
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.store.buildArticleRelevanceFallbackLineFromSnapshot
class ArticleInsightReaderContextTest {

    /** 同类样本测试锚点：与下列 Apr 2026 pubDate 同窗口，避免 3 天池误排除。 */
    private val peerPoolAnchorMs =
        parsePubDateForLabelWithFallback("Thu, 02 Apr 2026 12:00:00 +0800")

    @Test
    fun buildArticleRelevanceFallbackLineFromSnapshot_mentionsMatchedSignalAndCounts() {
        val item = FeedItem(
            title = "英伟达下一代推理芯片发布时间提前",
            link = "https://example.com/current",
            description = "云厂商同步上修算力资本开支",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "测试源"
        )

        val line = buildArticleRelevanceFallbackLineFromSnapshot(
            item = item,
            tagToTopic = mapOf("英伟达" to "AI芯片", "云厂商" to "云基础设施"),
            customTopics = setOf("半导体", "算力链条")
        )

        assertTrue(line.contains("AI芯片") || line.contains("英伟达"))
        assertTrue(line.contains("共"))
    }

    @Test
    fun buildArticleChangeFallbackLineFromSnapshot_mentionsFeedOrFavoritePeer() {
        val current = FeedItem(
            title = "英伟达下一代推理芯片发布时间提前",
            link = "https://example.com/current",
            description = "云厂商同步上修算力资本开支",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "测试源"
        )
        val favoritePeer = FeedItem(
            title = "云厂商今年算力资本开支超预期",
            link = "https://example.com/fav-peer",
            description = "AI 基础设施与 GPU 投入持续增加，算力链条与资本开支预期同步上修",
            pubDate = "Wed, 01 Apr 2026 20:00:00 +0800",
            source = "收藏源"
        )

        val line = buildArticleChangeFallbackLineFromSnapshot(
            currentItem = current,
            cachedFeedItems = listOf(current, favoritePeer),
            favoriteLinks = setOf(favoritePeer.link),
            favoriteSummaries = mapOf(
                favoritePeer.link to FavoriteAutoSummaryEntry(
                    oneLineSummary = "云厂商算力资本开支继续上修。",
                    tags = listOf("云厂商", "算力链条"),
                    generatedAt = 1L
                )
            ),
            followTerms = setOf("英伟达", "云厂商", "算力链条", "AI芯片"),
            peerPoolAnchorMs = peerPoolAnchorMs,
        )

        assertTrue(line.contains("已收藏") || line.contains("列表"))
        assertTrue(line.contains("云厂商") || line.contains("算力"))
    }

    @Test
    fun buildArticleChangeFallbackLineFromSnapshot_emptyWhenNoComparablePeer() {
        val current = FeedItem(
            title = "孤立标题无重合",
            link = "https://example.com/only",
            description = "正文",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "源"
        )
        val line = buildArticleChangeFallbackLineFromSnapshot(
            currentItem = current,
            cachedFeedItems = listOf(current),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
            followTerms = emptySet(),
            peerPoolAnchorMs = peerPoolAnchorMs,
        )
        assertEquals("", line)
    }

    @Test
    fun buildArticleInsightReaderContextBlockFromSnapshot_followSliceOnly_includesFollowSliceWithoutProfileLayers() {
        val profile = AiUserProfile(
            readerSummary = "读者长期关注 AI 芯片与云算力资本开支。",
            topFollowTopics = listOf("AI芯片"),
            topFollowTags = listOf("英伟达"),
            notInterestedThemes = listOf("娱乐八卦"),
            followTopicCount = 3,
            followTagMappingCount = 5,
        )
        val slice = FollowMatchSlice(
            topicNamesForMatch = setOf("AI芯片"),
            tagsForMatch = setOf("英伟达"),
            topicFollowCount = 3,
            tagFollowCount = 5,
        )
        val context = buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = FeedItem(
                title = "测试",
                link = "https://example.com/t",
                description = "",
                pubDate = "",
                source = "",
            ),
            tagToTopic = mapOf("不应出现" to "不应出现"),
            customTopics = setOf("不应出现"),
            recentReadItems = emptyList(),
            cachedFeedItems = emptyList(),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
            profile = profile,
            slice = slice,
            mode = ArticleInsightReaderContextMode.FollowSliceOnly,
        )
        assertTrue(context.contains("读者关注上下文"))
        assertTrue(context.contains("AI芯片"))
        assertTrue(context.contains("英伟达"))
        assertTrue(context.contains("changeSummary：必须精确为 \"\""))
        assertTrue(!context.contains("读者画像总结"))
        assertTrue(!context.contains("娱乐八卦"))
        assertTrue(!context.contains("【近期阅读"))
        assertTrue(!context.contains("资讯列表/已收藏"))
        assertTrue(!context.contains("不应出现"))
    }

    @Test
    fun buildArticleInsightReaderContextBlockFromSnapshot_includesFollowSliceTopicsTagsAndCounts() {
        val current = FeedItem(
            title = "英伟达下一代推理芯片发布时间提前",
            link = "https://example.com/current",
            description = "算力链条与云厂商资本开支预期同步上修",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "测试源"
        )
        val slice = FollowMatchSlice(
            topicNamesForMatch = setOf("AI芯片", "AI基础设施", "半导体"),
            tagsForMatch = setOf("英伟达", "云计算"),
            topicFollowCount = 4,
            tagFollowCount = 2,
        )

        val context = buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = current,
            tagToTopic = mapOf("不应出现" to "不应出现"),
            customTopics = setOf("不应出现"),
            recentReadItems = emptyList(),
            cachedFeedItems = emptyList(),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
            slice = slice,
        )

        assertTrue(context.contains("主题侧关注数"))
        assertTrue(context.contains("标签侧关注数"))
        assertTrue(context.contains("AI芯片"))
        assertTrue(context.contains("AI基础设施"))
        assertTrue(context.contains("英伟达"))
        assertTrue(context.contains("云计算"))
        assertTrue(!context.contains("用户配置的关注主题名"))
        assertTrue(!context.contains("用户已关注标签"))
        assertTrue(!context.contains("不应出现"))
    }

    @Test
    fun buildArticleInsightReaderContextBlockFromSnapshot_includesSimilarFeedAndFavoriteReferences() {
        val current = FeedItem(
            title = "英伟达下一代推理芯片发布时间提前",
            link = "https://example.com/current",
            description = "算力链条与云厂商资本开支预期同步上修",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "测试源"
        )
        val feedPeer = FeedItem(
            title = "AMD 加码推理卡，云厂商同步调整采购节奏",
            link = "https://example.com/feed-peer",
            description = "算力链条、云基础设施和资本开支预期继续变化",
            pubDate = "Thu, 02 Apr 2026 08:00:00 +0800",
            source = "另一家媒体"
        )
        val favoritePeer = FeedItem(
            title = "云厂商今年算力资本开支超预期",
            link = "https://example.com/fav-peer",
            description = "AI 基础设施与 GPU 投入持续增加，算力链条与资本开支预期同步上修",
            pubDate = "Wed, 01 Apr 2026 20:00:00 +0800",
            source = "收藏源"
        )

        val context = buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = current,
            tagToTopic = mapOf("英伟达" to "AI芯片", "云厂商" to "云基础设施"),
            customTopics = setOf("算力链条"),
            recentReadItems = emptyList(),
            cachedFeedItems = listOf(current, feedPeer, favoritePeer),
            favoriteLinks = setOf(favoritePeer.link),
            favoriteSummaries = mapOf(
                favoritePeer.link to FavoriteAutoSummaryEntry(
                    oneLineSummary = "云厂商算力资本开支继续上修。",
                    tags = listOf("云厂商", "算力链条"),
                    generatedAt = 1L
                )
            ),
            peerPoolAnchorMs = peerPoolAnchorMs,
        )

        assertTrue(context.contains("资讯列表/已收藏资讯中的同类信息"))
        assertTrue(context.contains(feedPeer.title))
        assertTrue(context.contains(favoritePeer.title))
        assertTrue(context.contains("已收藏"))
        assertTrue(context.contains("云厂商算力资本开支继续上修"))
    }

    @Test
    fun buildArticleInsightReaderContextBlockFromSnapshot_fullMode_omitsProfileSummaryAndNi() {
        val profile = AiUserProfile(
            readerSummary = "读者长期关注 AI 芯片。",
            notInterestedThemes = listOf("娱乐八卦"),
            topFollowTopics = listOf("AI芯片"),
        )
        val slice = FollowMatchSlice(
            topicNamesForMatch = setOf("AI芯片"),
            tagsForMatch = setOf("英伟达"),
            topicFollowCount = 2,
            tagFollowCount = 1,
        )
        val context = buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = FeedItem(
                title = "英伟达新品",
                link = "https://example.com/x",
                description = "AI芯片相关",
                pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
                source = "源",
            ),
            tagToTopic = emptyMap(),
            customTopics = emptySet(),
            recentReadItems = emptyList(),
            cachedFeedItems = emptyList(),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
            profile = profile,
            slice = slice,
        )
        assertTrue(context.contains("AI芯片"))
        assertTrue(!context.contains("读者画像总结"))
        assertTrue(!context.contains("娱乐八卦"))
        assertTrue(!context.contains("读者 AI 画像尚未生成"))
    }

    @Test
    fun buildArticleInsightReaderContextBlockFromSnapshot_notesMissingFollowSlice() {
        val context = buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = FeedItem(
                title = "测试标题",
                link = "https://example.com/x",
                description = "正文",
                pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
                source = "源",
            ),
            tagToTopic = mapOf("标签" to "主题"),
            customTopics = emptySet(),
            recentReadItems = emptyList(),
            cachedFeedItems = emptyList(),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
            profile = null,
            slice = null,
        )
        assertTrue(context.contains("当前无可用 B-关注 slice"))
    }

    @Test
    fun resolveEntityMatchedRecentReadForInsight_picksMostRecentlyReadAmongEntityHits() {
        val now = System.currentTimeMillis()
        val entity = "专项测试实体词甲"
        val current = FeedItem(
            title = "${entity}相关下一代产品发布时间提前",
            link = "https://example.com/current",
            description = "正文补充",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "测试源",
        )
        val olderHit = FeedItem(
            title = "${entity}路线图更新",
            link = "https://example.com/older",
            description = "预期变化",
            pubDate = "Wed, 01 Apr 2026 10:00:00 +0800",
            source = "旧源",
        )
        val newerHit = FeedItem(
            title = "${entity}量产节奏加快",
            link = "https://example.com/newer",
            description = "继续推进",
            pubDate = "Thu, 02 Apr 2026 08:00:00 +0800",
            source = "新源",
        )
        val cached = mapOf(
            olderHit.link to olderHit,
            newerHit.link to newerHit,
        )
        val match = resolveEntityMatchedRecentReadForInsight(
            currentItem = current,
            retainedReadLinks = mapOf(
                olderHit.link to now - 3 * 24 * 60 * 60 * 1000L,
                newerHit.link to now - 2 * 60 * 60 * 1000L,
            ),
            cachedByLink = cached,
        )
        assertEquals(newerHit.link, match?.item?.link)
        assertTrue(match?.hitSignals?.any { it.contains(entity) } == true)
    }

    @Test
    fun resolveEntityMatchedRecentReadForInsight_skipsCacheMissAndWeakOverlap() {
        val now = System.currentTimeMillis()
        val current = FeedItem(
            title = "英伟达下一代推理芯片发布时间提前",
            link = "https://example.com/current",
            description = "正文",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "测试源",
        )
        val match = resolveEntityMatchedRecentReadForInsight(
            currentItem = current,
            retainedReadLinks = mapOf(
                "https://example.com/missing" to now - 60 * 60 * 1000L,
                "https://example.com/weak" to now - 30 * 60 * 1000L,
            ),
            cachedByLink = mapOf(
                "https://example.com/weak" to FeedItem(
                    title = " unrelated topic only ",
                    link = "https://example.com/weak",
                    description = "no overlap",
                    pubDate = "Thu, 02 Apr 2026 09:00:00 +0800",
                    source = "源",
                ),
            ),
        )
        assertEquals(null, match)
    }

    @Test
    fun buildArticleInsightReaderContextBlockFromSnapshot_showsEntityMatchedRecentReadLine() {
        val current = FeedItem(
            title = "英伟达下一代推理芯片发布时间提前",
            link = "https://example.com/current",
            description = "算力链条与云厂商资本开支预期同步上修",
            pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
            source = "测试源",
        )
        val readPeer = FeedItem(
            title = "英伟达 Blackwell 推理卡量产节奏加快",
            link = "https://example.com/read-peer",
            description = "云厂商资本开支继续上修",
            pubDate = "Thu, 02 Apr 2026 08:00:00 +0800",
            source = "阅读源",
        )
        val context = buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = current,
            tagToTopic = emptyMap(),
            customTopics = emptySet(),
            recentReadItems = listOf(readPeer to "今天 08:30"),
            recentReadHitSignals = listOf("英伟达", "推理"),
            cachedFeedItems = emptyList(),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
        )
        assertTrue(context.contains("重合实体"))
        assertTrue(context.contains(readPeer.title))
        assertTrue(context.contains("3 天内"))
    }

    @Test
    fun narrowArticleInsightPeerPool_excludesFeedAndFavoriteOlderThan3Days() {
        val now = System.currentTimeMillis()
        val dayMs = 24 * 60 * 60 * 1000L
        val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", java.util.Locale.US)
        val recent = FeedItem(
            title = "近三天英伟达推理芯片",
            link = "https://example.com/recent",
            description = "云厂商算力资本开支",
            pubDate = fmt.format(java.util.Date(now - dayMs)),
            source = "新",
        )
        val stale = FeedItem(
            title = "旧文英伟达推理芯片",
            link = "https://example.com/stale",
            description = "云厂商算力资本开支",
            pubDate = fmt.format(java.util.Date(now - 10 * dayMs)),
            source = "旧",
        )
        val (feed, favLinks, favSummaries) = narrowArticleInsightPeerPool(
            cachedFeedItems = listOf(recent, stale),
            favoriteLinks = setOf(recent.link, stale.link),
            favoriteSummaries = mapOf(
                recent.link to FavoriteAutoSummaryEntry(oneLineSummary = "新", tags = emptyList(), generatedAt = 1L),
                stale.link to FavoriteAutoSummaryEntry(oneLineSummary = "旧", tags = emptyList(), generatedAt = 1L),
            ),
            nowMs = now,
        )
        assertEquals(listOf(recent.link), feed.map { it.link })
        assertEquals(setOf(recent.link), favLinks)
        assertEquals(setOf(recent.link), favSummaries.keys)
    }
}

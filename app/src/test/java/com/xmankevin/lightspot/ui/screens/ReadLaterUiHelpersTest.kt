package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLaterUiHelpersTest {

    @Test
    fun readLaterEntryToFeedItem_usesPubDateWhenPresent() {
        val e = ReadLaterEntry(
            link = "https://a",
            title = "T",
            source = "S",
            summary = "sum",
            pubDate = "2025-01-02T12:00:00",
        )
        val f = readLaterEntryToFeedItem(e)
        assertEquals("2025-01-02T12:00:00", f.pubDate)
        assertEquals("T", f.title)
        assertEquals("https://a", f.link)
        assertEquals("sum", f.description)
    }

    @Test
    fun applyReadLaterDisplayOrder_sortsByPubDateDescWhenNoOrganizeResult() {
        val e1 = ReadLaterEntry(
            link = "a",
            title = "a",
            source = "s",
            addedAt = 300L,
            pubDate = "2025-01-01T00:00:00",
        )
        val e2 = ReadLaterEntry(
            link = "b",
            title = "b",
            source = "s",
            addedAt = 100L,
            pubDate = "2025-01-03T00:00:00",
        )
        val e3 = ReadLaterEntry(
            link = "c",
            title = "c",
            source = "s",
            addedAt = 200L,
            pubDate = "2025-01-02T00:00:00",
        )
        val ordered = applyReadLaterDisplayOrder(listOf(e1, e2, e3))
        assertEquals(listOf("b", "c", "a"), ordered.map { it.link })
    }

    @Test
    fun applyReadLaterDisplayOrder_usesOrderedLinksWhenPresent() {
        val e1 = ReadLaterEntry(link = "a", title = "a", source = "s", pubDate = "2025-01-03T00:00:00")
        val e2 = ReadLaterEntry(link = "b", title = "b", source = "s", pubDate = "2025-01-01T00:00:00")
        val ordered = applyReadLaterDisplayOrder(listOf(e1, e2), orderedLinks = listOf("b", "a"))
        assertEquals(listOf("b", "a"), ordered.map { it.link })
    }

    @Test
    fun mergeReadLaterOrganizeLinks_includesAllActiveEvenWhenAiReturnsSubset() {
        val e1 = ReadLaterEntry(link = "a", title = "a", source = "s", pubDate = "2025-01-03T00:00:00")
        val e2 = ReadLaterEntry(link = "b", title = "b", source = "s", pubDate = "2025-01-02T00:00:00")
        val e3 = ReadLaterEntry(link = "c", title = "c", source = "s", pubDate = "2025-01-01T00:00:00")
        val activeByLink = mapOf("a" to e1, "b" to e2, "c" to e3)
        val merged = mergeReadLaterOrganizeLinks(
            existingOrderedLinks = emptyList(),
            activeByLink = activeByLink,
            pendingAiOrderedLinks = listOf("b"),
        )
        assertEquals(listOf("a", "b", "c"), merged)
    }

    @Test
    fun entriesNeedingReadLaterOrganize_onlyReturnsNewOrMissingFromOrder() {
        val existing = ReadLaterEntry(
            link = "old",
            title = "o",
            source = "s",
            addedAt = 100L,
            organizedAt = 200L,
        )
        val fresh = ReadLaterEntry(
            link = "new",
            title = "n",
            source = "s",
            addedAt = 500L,
        )
        val pending = entriesNeedingReadLaterOrganize(
            activeEntries = listOf(existing, fresh),
            orderedLinks = listOf("old"),
            lastOrganizeAt = 400L,
        )
        assertEquals(listOf("new"), pending.map { it.link })
    }

    @Test
    fun deriveReadLaterOrderFromInboxBuckets_nullWhenLinkNotInBuckets() {
        val inBucket = FeedItem(
            title = "a",
            link = "https://a",
            description = "",
            pubDate = "2025-01-02T12:00:00",
            source = "s",
        )
        val missing = FeedItem(
            title = "b",
            link = "https://b",
            description = "",
            pubDate = "2025-01-02T12:00:00",
            source = "s",
        )
        val buckets = mapOf(
            InboxTriageBucketsResult.BUCKET_NOW to listOf(inBucket),
        )
        assertNull(deriveReadLaterOrderFromInboxBuckets(listOf(inBucket, missing), buckets))
    }

    @Test
    fun deriveReadLaterOrderFromInboxBuckets_nowBeforeLaterThenSkip() {
        val now = FeedItem(
            title = "n",
            link = "https://n",
            description = "",
            pubDate = "2025-01-01T00:00:00",
            source = "s",
        )
        val later = FeedItem(
            title = "l",
            link = "https://l",
            description = "",
            pubDate = "2025-01-03T00:00:00",
            source = "s",
        )
        val skip = FeedItem(
            title = "k",
            link = "https://k",
            description = "",
            pubDate = "2025-01-02T00:00:00",
            source = "s",
        )
        val buckets = mapOf(
            InboxTriageBucketsResult.BUCKET_NOW to listOf(now),
            InboxTriageBucketsResult.BUCKET_LATER to listOf(later),
            InboxTriageBucketsResult.BUCKET_SKIP to listOf(skip),
        )
        val ordered = deriveReadLaterOrderFromInboxBuckets(listOf(skip, later, now), buckets)
        assertEquals(listOf("https://n", "https://l", "https://k"), ordered!!.map { it.link })
    }

    @Test
    fun groupReadLaterByFollowMatch_bucketsUnmatched() {
        val slice = FollowMatchSlice(
            topicFollowCount = 1,
            tagFollowCount = 0,
            topicNamesForMatch = setOf("人工智能"),
            tagsForMatch = emptySet(),
        )
        val hit = ReadLaterEntry(
            link = "1",
            title = "人工智能突破",
            source = "x",
            summary = "摘要",
        )
        val miss = ReadLaterEntry(
            link = "2",
            title = "无关标题",
            source = "y",
            summary = "无关键词",
        )
        val groups = groupReadLaterByFollowMatch(listOf(hit, miss), slice)
        val keys = groups.map { it.first }.toSet()
        assertTrue(keys.contains("人工智能"))
        assertTrue(groups.any { it.first == "未匹配" })
    }

    @Test
    fun readLaterEntryToFeedItem_roundTripForOrganizePrompt() {
        val f = FeedItem(
            title = "标题",
            link = "https://x",
            description = "desc",
            pubDate = "2024-06-01T00:00:00",
            source = "src",
            imageUrl = "https://img",
        )
        val e = ReadLaterEntry(
            link = f.link,
            title = f.title,
            source = f.source,
            summary = f.description,
            pubDate = f.pubDate,
            imageUrl = f.imageUrl,
        )
        val back = readLaterEntryToFeedItem(e)
        assertEquals(f.link, back.link)
        assertEquals(f.pubDate, back.pubDate)
        assertEquals(f.imageUrl, back.imageUrl)
    }

    @Test
    fun readLaterEntryToFeedItem_mergesCoverFieldsFromHomeCache() {
        val entry = ReadLaterEntry(
            link = "https://same",
            title = "T",
            source = "Src",
            summary = "s",
            pubDate = "2024-01-01T00:00:00",
            imageUrl = null,
        )
        val fromCache = FeedItem(
            title = "other",
            link = "https://same",
            description = "d",
            pubDate = "2024-01-01T00:00:00",
            source = "Src",
            imageUrl = "https://cover.example/a.jpg",
            imageUrls = listOf("https://cover.example/b.jpg"),
            sourceUrl = "https://rss.example/feed.xml",
        )
        val merged = readLaterEntryToFeedItem(entry, fromCache)
        assertEquals("https://cover.example/a.jpg", merged.imageUrl)
        assertEquals(listOf("https://cover.example/b.jpg"), merged.imageUrls)
        assertEquals("https://rss.example/feed.xml", merged.sourceUrl)
        assertEquals("T", merged.title)
        assertEquals("https://same", merged.link)
    }

    @Test
    fun readLaterEntryToFeedItem_mergesDescriptionHtmlFromHomeCache() {
        val entry = ReadLaterEntry(
            link = "https://same",
            title = "T",
            source = "Src",
            summary = "short",
            pubDate = "2024-01-01T00:00:00",
        )
        val fromCache = FeedItem(
            title = "T",
            link = "https://same",
            description = "longer plain desc",
            pubDate = "2024-01-01T00:00:00",
            source = "Src",
            descriptionHtml = "<p>full html body</p>",
        )
        val merged = readLaterEntryToFeedItem(entry, fromCache)
        assertEquals("<p>full html body</p>", merged.descriptionHtml)
        assertEquals("longer plain desc", merged.description)
    }

    @Test
    fun shouldRebindLazyListStartToIndexZero_onlyWhenParkedAtListStart() {
        assertTrue(shouldRebindLazyListStartToIndexZero(0, 0))
        assertFalse(shouldRebindLazyListStartToIndexZero(1, 0))
        assertFalse(shouldRebindLazyListStartToIndexZero(0, 12))
        assertFalse(shouldRebindLazyListStartToIndexZero(3, 40))
    }
}

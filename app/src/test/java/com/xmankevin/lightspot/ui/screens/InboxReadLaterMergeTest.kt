package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxReadLaterMergeTest {

    /** 固定「当前时间」，便于构造落在近 24h 窗内的 pubDate */
    private val fixedNowMs = 1_740_960_000_000L

    @Test
    fun buildInboxTriageCandidates_includesItemsWithUnparseablePubDate_usesAnchorNow() {
        val badDate = FeedItem(
            title = "36氪快讯",
            link = "https://36kr.com/p/x",
            description = "d",
            pubDate = "非标准日期-与部分源RSS一致",
            source = "36氪",
        )
        val candidates = buildInboxTriageCandidates(
            items = listOf(badDate),
            readLinks = emptySet(),
            triageDoneLinks = emptySet(),
            nowMs = fixedNowMs,
            maxForLlm = 30,
        )
        assertEquals(1, candidates.size)
        assertEquals(badDate.link, candidates[0].link)
    }

    private fun feed(link: String, title: String, pubOffsetMs: Long) = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = epochMillisToRfc822PubDate(fixedNowMs + pubOffsetMs),
        source = "S",
    )

    @Test
    fun activeReadLaterBucketLinks_includesLaterBucket_excludesArchived_andOtherBuckets() {
        val later = ReadLaterEntry(
            link = "https://later",
            title = "L",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
        )
        val laterAlt = ReadLaterEntry(
            link = "https://later-alt",
            title = "A",
            source = "S",
            bucket = "稍后读",
            archived = false,
        )
        val archived = ReadLaterEntry(
            link = "https://archived",
            title = "X",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = true,
        )
        val otherBucket = ReadLaterEntry(
            link = "https://other-bucket",
            title = "O",
            source = "S",
            bucket = "可跳过",
            archived = false,
        )
        val map = mapOf(
            later.link to later,
            laterAlt.link to laterAlt,
            archived.link to archived,
            otherBucket.link to otherBucket,
        )
        val links = activeReadLaterBucketLinks(map)
        assertEquals(setOf("https://later", "https://later-alt"), links)
    }

    @Test
    fun inboxNowBucket_excludesFeedItemWhenInActiveReadLaterStore() {
        val f = feed("https://dup", "Dup", pubOffsetMs = -3_600_000L)
        val manual = ReadLaterEntry(
            link = f.link,
            title = f.title,
            source = f.source,
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
        )
        val rlLinks = activeReadLaterBucketLinks(mapOf(manual.link to manual))
        val nowFiltered = listOf(f).filter { it.link !in rlLinks }
        assertTrue(nowFiltered.isEmpty())
    }

    @Test
    fun fallback_manualInFeedWithin24h_included() {
        val f = feed("https://manual", "Manual", pubOffsetMs = -3_600_000L) // 1h 前
        val manual = ReadLaterEntry(
            link = f.link,
            title = "Manual",
            source = "Src",
            summary = "Sum",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
        )
        val merged = mergeAiLaterBucketWithReadLaterStore(
            hasTriageResult = false,
            aiLaterRaw = emptyList(),
            readLaterEntries = mapOf(manual.link to manual),
            feedItems = listOf(f),
            mergedReadLinks = emptySet(),
            nowMs = fixedNowMs,
        )
        assertEquals(1, merged.size)
        assertEquals("https://manual", merged[0].link)
    }

    @Test
    fun fallback_manualNotInFeed_excluded() {
        val manual = ReadLaterEntry(
            link = "https://only-in-store",
            title = "X",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
        )
        val merged = mergeAiLaterBucketWithReadLaterStore(
            hasTriageResult = false,
            aiLaterRaw = emptyList(),
            readLaterEntries = mapOf(manual.link to manual),
            feedItems = emptyList(),
            mergedReadLinks = emptySet(),
            nowMs = fixedNowMs,
        )
        assertTrue(merged.isEmpty())
    }

    @Test
    fun fallback_pubOlderThan24h_excluded() {
        val f = feed("https://old", "Old", pubOffsetMs = -25 * 3_600_000L) // 约 25h 前
        val manual = ReadLaterEntry(
            link = f.link,
            title = "Old",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
        )
        val merged = mergeAiLaterBucketWithReadLaterStore(
            hasTriageResult = false,
            aiLaterRaw = emptyList(),
            readLaterEntries = mapOf(manual.link to manual),
            feedItems = listOf(f),
            mergedReadLinks = emptySet(),
            nowMs = fixedNowMs,
        )
        assertTrue(merged.isEmpty())
    }

    @Test
    fun fallback_manualList_sortedByPubDateDesc() {
        val fOld = feed("https://older", "Old", pubOffsetMs = -3 * 3_600_000L)
        val fNew = feed("https://newer", "New", pubOffsetMs = -30 * 60_000L)
        val older = ReadLaterEntry(
            link = fOld.link,
            title = "Old",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
            addedAt = 500L,
            pubDate = fOld.pubDate,
        )
        val newer = ReadLaterEntry(
            link = fNew.link,
            title = "New",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
            addedAt = 100L,
            pubDate = fNew.pubDate,
        )
        val merged = mergeAiLaterBucketWithReadLaterStore(
            hasTriageResult = false,
            aiLaterRaw = emptyList(),
            readLaterEntries = mapOf(older.link to older, newer.link to newer),
            feedItems = listOf(fOld, fNew),
            mergedReadLinks = emptySet(),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf("https://newer", "https://older"), merged.map { it.link })
    }

    @Test
    fun hasTriage_mergesAiLaterWithManualOnlyFromStoreWhenInFeed() {
        val fa = feed("https://a", "A", pubOffsetMs = -3_600_000L)
        val fm = feed("https://manual", "M", pubOffsetMs = -2 * 3_600_000L)
        val manual = ReadLaterEntry(
            link = fm.link,
            title = "M",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = false,
        )
        val merged = mergeAiLaterBucketWithReadLaterStore(
            hasTriageResult = true,
            aiLaterRaw = listOf(fa),
            readLaterEntries = mapOf(manual.link to manual),
            feedItems = listOf(fa, fm),
            mergedReadLinks = emptySet(),
            nowMs = fixedNowMs,
        )
        val links = merged.map { it.link }.toSet()
        assertTrue(links.contains("https://a"))
        assertTrue(links.contains("https://manual"))
    }

    @Test
    fun archivedEntry_excluded() {
        val fa = feed("https://a", "A", pubOffsetMs = -3_600_000L)
        val archived = ReadLaterEntry(
            link = fa.link,
            title = "A",
            source = "S",
            bucket = InboxTriageBucketsResult.BUCKET_LATER,
            archived = true,
        )
        val merged = mergeAiLaterBucketWithReadLaterStore(
            hasTriageResult = true,
            aiLaterRaw = listOf(fa),
            readLaterEntries = mapOf(archived.link to archived),
            feedItems = listOf(fa),
            mergedReadLinks = emptySet(),
            nowMs = fixedNowMs,
        )
        assertTrue(merged.none { it.link == "https://a" })
    }

    @Test
    fun mergeInboxTriageDisplayBuckets_keepsBucketItemsInCurrentFeedTimeOrder() {
        val newer = feed("https://new", "New", pubOffsetMs = -30 * 60_000L)
        val older = feed("https://old", "Old", pubOffsetMs = -2 * 3_600_000L)

        val merged = mergeInboxTriageDisplayBuckets(
            previous = mapOf(
                InboxTriageBucketsResult.BUCKET_NOW to listOf(older),
                InboxTriageBucketsResult.BUCKET_LATER to emptyList(),
                InboxTriageBucketsResult.BUCKET_SKIP to emptyList(),
            ),
            runNow = listOf(newer),
            runLater = emptyList(),
            runSkip = emptyList(),
            processedLinks = setOf(newer.link),
            feedItems = listOf(newer, older),
        )

        assertEquals(
            listOf(newer.link, older.link),
            merged.getValue(InboxTriageBucketsResult.BUCKET_NOW).map { it.link }
        )
    }

    @Test
    fun mergeInboxTriageDisplayBuckets_dropsItemsMissingFromCurrentFeed() {
        val stale = feed("https://stale", "Stale", pubOffsetMs = -2 * 3_600_000L)
        val current = feed("https://current", "Current", pubOffsetMs = -30 * 60_000L)

        val merged = mergeInboxTriageDisplayBuckets(
            previous = mapOf(
                InboxTriageBucketsResult.BUCKET_NOW to listOf(stale),
                InboxTriageBucketsResult.BUCKET_LATER to emptyList(),
                InboxTriageBucketsResult.BUCKET_SKIP to emptyList(),
            ),
            runNow = listOf(current),
            runLater = emptyList(),
            runSkip = emptyList(),
            processedLinks = setOf(current.link),
            feedItems = listOf(current),
        )

        assertEquals(
            listOf(current.link),
            merged.getValue(InboxTriageBucketsResult.BUCKET_NOW).map { it.link }
        )
    }

    @Test
    fun resolveInboxTriageBucketsFromFeed_dropsSnapshotItemsMissingFromCurrentFeed() {
        val stale = feed("https://stale", "Stale", pubOffsetMs = -2 * 3_600_000L)
        val current = feed("https://current", "Current", pubOffsetMs = -30 * 60_000L)

        val resolved = resolveInboxTriageBucketsFromFeed(
            buckets = mapOf(
                InboxTriageBucketsResult.BUCKET_NOW to listOf(stale, current),
                InboxTriageBucketsResult.BUCKET_LATER to emptyList(),
                InboxTriageBucketsResult.BUCKET_SKIP to emptyList(),
            ),
            feedItems = listOf(current),
        )

        assertEquals(
            listOf(current.link),
            resolved.getValue(InboxTriageBucketsResult.BUCKET_NOW).map { it.link }
        )
    }
}

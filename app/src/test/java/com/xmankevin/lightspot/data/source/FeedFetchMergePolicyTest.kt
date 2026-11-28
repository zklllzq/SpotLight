package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFetchMergePolicyTest {

    private val ithome = FeedSource(url = "https://www.ithome.com/rss/", name = "IT之家")
    private val tmt = FeedSource(url = "https://www.tmtpost.com/rss.xml", name = "钛媒体")

    @Test
    fun fetchedUpdates_areAddedOntoLatestCache() {
        val stale = listOf(item("cached-old", tmt.name, "Tue, 01 Sep 2026 00:00:00 GMT"))
        val fetchedIthome = listOf(item("ithome-new", ithome.name, "Wed, 02 Sep 2026 00:00:00 GMT"))
        val lost = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = stale,
            sources = listOf(ithome, tmt),
            fetchedBySource = listOf(fetchedIthome, emptyList()),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = emptyMap(),
        )
        assertEquals(setOf("cached-old", "ithome-new"), lost.items.map { it.link }.toSet())
    }

    @Test
    fun commitAgainstLatestCache_keepsFirstRefreshLinks_whenSecondFetchIsNotModified() {
        val firstCommit = listOf(
            item("ithome-new", ithome.name, "Wed, 02 Sep 2026 00:00:00 GMT"),
            item("cached-old", tmt.name, "Tue, 01 Sep 2026 00:00:00 GMT"),
            item("tmt-new", tmt.name, "Wed, 02 Sep 2026 12:00:00 GMT"),
        )
        val second = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = firstCommit,
            sources = listOf(ithome, tmt),
            fetchedBySource = listOf(emptyList(), emptyList()),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = emptyMap(),
        )
        assertEquals(firstCommit.map { it.link }.toSet(), second.items.map { it.link }.toSet())
        assertEquals(3, second.items.size)
        assertTrue(second.updatedSourceNames.isEmpty())
    }

    @Test
    fun secondFetchWithPartialUpdates_mergesIntoLatestNotStaleBase() {
        val latest = (1..430).map { item("keep-$it", ithome.name, "Wed, 02 Sep 2026 00:00:00 GMT") }
        val staleWouldHaveBeen = latest.take(323)
        val extra = item("brand-new", tmt.name, "Wed, 02 Sep 2026 12:00:00 GMT")
        val merged = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = latest,
            sources = listOf(ithome, tmt),
            fetchedBySource = listOf(emptyList(), listOf(extra)),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = emptyMap(),
        )
        assertTrue(merged.items.size >= 430)
        assertTrue(merged.items.any { it.link == "brand-new" })
        assertTrue(merged.items.map { it.link }.containsAll(staleWouldHaveBeen.map { it.link }))
        assertTrue(latest.map { it.link }.all { link -> merged.items.any { it.link == link } })
    }

    @Test
    fun fetchedSameLinkLaterRssPubDate_keepsFirstIngestedPubDateAndFirstSeen() {
        val link = "https://example.com/clock-only"
        val firstPub = "Sat, 05 Sep 2026 12:05:28 +0800"
        val cached = item(link, tmt.name, firstPub)
            .copy(firstSeenAt = 1_788_586_917_109L, title = "同一标题")
        val incoming = item(link, tmt.name, "Sat, 05 Sep 2026 18:05:00 +0800")
            .copy(firstSeenAt = 0L, title = "同一标题")
        val merged = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = listOf(cached),
            sources = listOf(tmt),
            fetchedBySource = listOf(listOf(incoming)),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = emptyMap(),
        )
        val got = merged.items.single { it.link == link }
        assertEquals(firstPub, got.pubDate)
        assertEquals(1_788_586_917_109L, got.firstSeenAt)
    }

    @Test
    fun fetchedSameLinkContentRefresh_updatesPubDate() {
        val link = "https://www.tmtpost.com/content-refresh.html"
        val cached = item(link, tmt.name, "Sat, 05 Sep 2026 12:05:28 +0800")
            .copy(title = "旧标题", firstSeenAt = 1_788_586_917_109L)
        val incoming = item(link, tmt.name, "Sat, 05 Sep 2026 16:42:00 +0800")
            .copy(title = "新标题", firstSeenAt = 0L)
        val merged = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = listOf(cached),
            sources = listOf(tmt),
            fetchedBySource = listOf(listOf(incoming)),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = emptyMap(),
        )
        val got = merged.items.single { it.link == link }
        assertEquals("Sat, 05 Sep 2026 16:42:00 +0800", got.pubDate)
        assertEquals("新标题", got.title)
        assertEquals(1_788_586_917_109L, got.firstSeenAt)
    }

    /** 缓存行不带 HTML：同一份正文按已存指纹判定没变，不算更新、不改时间；正文改了才跟这次 RSS。 */
    @Test
    fun listRowWithoutHtml_comparesIncomingHtmlAgainstStoredFingerprint() {
        val link = "https://www.tmtpost.com/html-only.html"
        val firstPub = "Sat, 05 Sep 2026 12:05:28 +0800"
        val html = "<p>正文</p>"
        val cached = item(link, tmt.name, firstPub).copy(description = "摘要")
        val stored = mapOf(link to FeedDescriptionHtmlPolicy.fingerprint(html))
        val unchanged = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = listOf(cached),
            sources = listOf(tmt),
            fetchedBySource = listOf(listOf(cached.copy(descriptionHtml = html))),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = stored,
        )
        assertTrue(unchanged.updatedSourceNames.isEmpty())

        val sameBody = cached.copy(descriptionHtml = html, pubDate = "Sat, 05 Sep 2026 18:05:00 +0800")
        val clockOnly = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = listOf(cached),
            sources = listOf(tmt),
            fetchedBySource = listOf(listOf(sameBody)),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = stored,
        )
        assertEquals(firstPub, clockOnly.items.single().pubDate)

        val newBody = sameBody.copy(descriptionHtml = "<p>改过的正文</p>")
        val refreshed = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = listOf(cached),
            sources = listOf(tmt),
            fetchedBySource = listOf(listOf(newBody)),
            favoriteLinks = emptySet(),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = stored,
        )
        assertEquals(setOf(tmt.name), refreshed.updatedSourceNames)
        assertEquals(newBody.pubDate, refreshed.items.single().pubDate)
        assertEquals(newBody.descriptionHtml, refreshed.items.single().descriptionHtml)
    }

    @Test
    fun favoriteMissingFromMerge_isKept() {
        val favorite = item("fav", "独立源", "Sat, 01 Aug 2026 00:00:00 GMT")
        val cached = listOf(favorite, item("a", ithome.name, "Wed, 02 Sep 2026 00:00:00 GMT"))
        val merged = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = cached,
            sources = listOf(ithome),
            fetchedBySource = listOf(listOf(item("a", ithome.name, "Wed, 02 Sep 2026 00:00:00 GMT"))),
            favoriteLinks = setOf("fav"),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = emptyMap(),
        )
        assertTrue(merged.items.any { it.link == "fav" })
    }

    /** 清理裁掉的资讯，RSS 还在给也不再进；缓存里已有的照常更新；收藏和读不出时间的照收。 */
    @Test
    fun newArrivalsBeforeAdmitCutoff_areRejected_cachedAndFavoritesAndUndatedStay() {
        val cutoff = parsePubDateForLabel("Sun, 30 Aug 2026 00:00:00 GMT")
        val cachedOld = item("cached-old", ithome.name, "Fri, 28 Aug 2026 00:00:00 GMT")
        val merged = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
            latestCache = listOf(cachedOld),
            sources = listOf(ithome),
            fetchedBySource = listOf(
                listOf(
                    cachedOld.copy(title = "已在缓存，更新标题"),
                    item("pruned-old", ithome.name, "Sat, 29 Aug 2026 00:00:00 GMT"),
                    item("fav-old", ithome.name, "Sat, 29 Aug 2026 00:00:00 GMT"),
                    item("undated", ithome.name, ""),
                    item("fresh", ithome.name, "Mon, 31 Aug 2026 00:00:00 GMT"),
                ),
            ),
            favoriteLinks = setOf("fav-old"),
            parsePubDate = ::parsePubDateForLabel,
            storedHtmlFingerprints = emptyMap(),
            admitCutoffMs = cutoff,
        )
        assertEquals(setOf("cached-old", "fav-old", "undated", "fresh"), merged.items.map { it.link }.toSet())
        assertEquals("已在缓存，更新标题", merged.items.single { it.link == "cached-old" }.title)
    }

    @Test
    fun admitCutoff_takesTheLaterOfDefaultWindowAndLastPrune() {
        val day = 24L * 60 * 60 * 1000
        val now = 100 * day
        assertEquals(now - 7 * day, FeedCachePrunePolicy.admitCutoffMs(now, lastPruneCutoffMs = Long.MIN_VALUE))
        assertEquals("上次清理截止比常规窗更靠后时以它为准", now - 3 * day, FeedCachePrunePolicy.admitCutoffMs(now, now - 3 * day))
        assertEquals("过了 7 天这道截止自然失效", now - 7 * day, FeedCachePrunePolicy.admitCutoffMs(now, now - 10 * day))
    }

    private fun item(link: String, source: String, pubDate: String): FeedItem = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = pubDate,
        source = source,
    )
}

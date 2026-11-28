package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RssConditionalGetPolicyTest {

    @Test
    fun applyTo_addsBothValidators() {
        val req = RssConditionalGetPolicy.applyTo(
            Request.Builder().url("https://example.com/rss"),
            RssConditionalValidators(etag = "\"abc\"", lastModified = "Wed, 01 Jan 2026 00:00:00 GMT"),
        ).build()
        assertEquals("\"abc\"", req.header("If-None-Match"))
        assertEquals("Wed, 01 Jan 2026 00:00:00 GMT", req.header("If-Modified-Since"))
    }

    @Test
    fun applyTo_skipsBlank() {
        val req = RssConditionalGetPolicy.applyTo(
            Request.Builder().url("https://example.com/rss"),
            RssConditionalValidators(etag = "  ", lastModified = null),
        ).build()
        assertNull(req.header("If-None-Match"))
        assertNull(req.header("If-Modified-Since"))
    }

    @Test
    fun isNotModified_only304() {
        assertTrue(RssConditionalGetPolicy.isNotModified(304))
        assertFalse(RssConditionalGetPolicy.isNotModified(200))
        assertFalse(RssConditionalGetPolicy.isNotModified(500))
    }

    @Test
    fun validatorsFromResponse_requiresAtLeastOneField() {
        assertNull(RssConditionalGetPolicy.validatorsFromResponse(null, null))
        assertEquals(
            "\"x\"",
            RssConditionalGetPolicy.validatorsFromResponse("\"x\"", null)?.etag,
        )
    }

    @Test
    fun itemsNeedingPersist_skipsUnchangedSourcesEntirely() {
        val cached = feed("https://a.example/1", "IT之家", "旧")
        val merged = listOf(
            cached,
            feed("https://b.example/1", "少数派", "新"),
        )
        val persist = FeedSidecarRefreshPolicy.itemsNeedingPersist(
            mergedResult = merged,
            cachedByLink = mapOf(cached.link to cached),
            updatedSourceNames = setOf("少数派"),
        )
        assertEquals(1, persist.size)
        assertEquals("少数派", persist.single().source)
    }

    @Test
    fun itemsNeedingPersist_emptyWhenNoSourceUpdated() {
        val item = feed("https://a.example/1", "IT之家", "标题")
        val persist = FeedSidecarRefreshPolicy.itemsNeedingPersist(
            mergedResult = listOf(item),
            cachedByLink = mapOf(item.link to item),
            updatedSourceNames = emptySet(),
        )
        assertTrue(persist.isEmpty())
    }

    @Test
    fun itemsNeedingPersist_skipsUnchangedItemsInsideUpdatedSource() {
        val old = feed("https://a.example/1", "IT之家", "旧")
        val same = old
        val changed = feed("https://a.example/2", "IT之家", "新")
        val persist = FeedSidecarRefreshPolicy.itemsNeedingPersist(
            mergedResult = listOf(same, changed),
            cachedByLink = mapOf(
                old.link to old,
                changed.link to changed.copy(title = "更旧"),
            ),
            updatedSourceNames = setOf("IT之家"),
        )
        assertEquals(listOf(changed.link), persist.map { it.link })
    }

    private fun feed(link: String, source: String, title: String): FeedItem = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = "Mon, 01 Jan 2026 00:00:00 GMT",
        source = source,
    )
}

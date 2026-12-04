package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedListCompareTest {

    @Test
    fun feedSourceHasVisibleUpdates_detectsNewLinkAndTitleChange() {
        val cached = listOf(feed("a", "旧标题"))
        val noStoredHtml: (FeedItem) -> Long? = { null }
        assertTrue(feedSourceHasVisibleUpdates(cached, listOf(feed("b", "新")), noStoredHtml))
        assertTrue(feedSourceHasVisibleUpdates(cached, listOf(feed("a", "新标题")), noStoredHtml))
        assertFalse(feedSourceHasVisibleUpdates(cached, listOf(feed("a", "旧标题")), noStoredHtml))
        val oldDate = feed("a", "旧标题").copy(pubDate = "Sat, 05 Sep 2026 18:05:28 +0800")
        val newDate = oldDate.copy(pubDate = "Sat, 05 Sep 2026 12:05:28 +0800")
        assertTrue(feedSourceHasVisibleUpdates(listOf(oldDate), listOf(newDate), noStoredHtml))
    }

    @Test
    fun feedSourceHasVisibleUpdates_comparesHtmlAgainstStoredFingerprint() {
        val listRow = feed("a", "t").copy(description = "摘要")
        val oldHtml = "<p>旧正文</p>"
        val stored: (FeedItem) -> Long? = { FeedDescriptionHtmlPolicy.fingerprint(oldHtml) }
        assertFalse(feedSourceHasVisibleUpdates(listOf(listRow), listOf(listRow.copy(descriptionHtml = oldHtml)), stored))
        assertTrue(feedSourceHasVisibleUpdates(listOf(listRow), listOf(listRow.copy(descriptionHtml = "<p>新正文</p>")), stored))
        assertFalse(feedSourceHasVisibleUpdates(listOf(listRow), listOf(listRow), stored))
    }

    @Test
    fun visibleRefreshSignature_countsHtmlOnlyWhenDescriptionBlank() {
        val withDesc = feed("a", "t").copy(description = "摘要")
        assertEquals(
            withDesc.visibleRefreshSignature(),
            withDesc.copy(descriptionHtml = "<p>正文</p>").visibleRefreshSignature(),
        )
        val blankDesc = feed("a", "t")
        assertTrue(
            blankDesc.copy(descriptionHtml = "<p>一</p>").visibleRefreshSignature() !=
                blankDesc.copy(descriptionHtml = "<p>二</p>").visibleRefreshSignature(),
        )
    }

    @Test
    fun buildFeedVisibleRefreshSignature_changesWhenTitleChangesSameCount() {
        val a = listOf(feed("a", "t1"), feed("b", "t2"))
        val b = listOf(feed("a", "t1-changed"), feed("b", "t2"))
        assertTrue(buildFeedVisibleRefreshSignature(a) != buildFeedVisibleRefreshSignature(b))
        assertEquals(
            false,
            isFeedUnchangedForRefresh(a, b),
        )
    }

    @Test
    fun visibleRefreshFieldsEqual_agreesWithSignatureEquality() {
        val base = feed("a", "t").copy(imageUrl = "https://img/1")
        val variants = listOf(
            base,
            base.copy(link = "b"),
            base.copy(title = "t2"),
            base.copy(description = "摘要"),
            base.copy(description = "摘要", descriptionHtml = "<p>x</p>"),
            base.copy(descriptionHtml = "<p>x</p>"),
            base.copy(descriptionHtml = ""),
            base.copy(pubDate = "2026-03-22 12:00:00"),
            base.copy(source = "src2"),
            base.copy(imageUrl = null),
            base.copy(imageUrl = ""),
            base.copy(sourceUrl = "https://example.com/feed"),
        )
        for (x in variants) {
            for (y in variants) {
                assertEquals(
                    "$x vs $y",
                    x.visibleRefreshSignature() == y.visibleRefreshSignature(),
                    x.visibleRefreshFieldsEqual(y),
                )
            }
        }
    }

    @Test
    fun subscriptionRenameRewritesMatchingItemsAndOverlayKeepsOrder() {
        val previous = FeedSource("https://example.com/feed", "旧名")
        val updated = FeedSource("https://example.com/feed", "新名")
        val matched = feed("a", "t").copy(source = "旧名", sourceUrl = "https://example.com/feed")
        val other = feed("b", "t").copy(source = "别的", sourceUrl = "https://other.example/feed")
        assertEquals("新名", matched.withSubscriptionRename(previous, updated).source)
        assertEquals("别的", other.withSubscriptionRename(previous, updated).source)
        val shown = overlayVisibleFeedFields(
            current = listOf(matched, other),
            cached = listOf(
                other,
                matched.copy(source = "新名"),
            ),
        )
        assertEquals(listOf("a", "b"), shown.map { it.link })
        assertEquals("新名", shown.first().source)
    }

    private fun feed(link: String, title: String) = FeedItem(
        title = title,
        link = link,
        description = "",
        pubDate = "2026-03-21 12:00:00",
        source = "src",
    )
}

package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPubDateRetentionPolicyTest {

    @Test
    fun retainedPubDate_keepsExistingWhenOnlyClockChanges() {
        val existing = item(
            title = "IFA",
            pubDate = "Sat, 05 Sep 2026 12:05:28 +0800",
            description = "摘要",
        )
        val incoming = existing.copy(pubDate = "Sat, 05 Sep 2026 18:05:00 +0800")
        assertFalse(FeedPubDateRetentionPolicy.contentRefreshed(existing, incoming, null))
        assertEquals(existing.pubDate, FeedPubDateRetentionPolicy.retainedPubDate(existing, incoming, null))
    }

    @Test
    fun retainedPubDate_takesIncomingWhenTitleRefreshed() {
        val existing = item(
            title = "旧标题",
            pubDate = "Sat, 05 Sep 2026 12:05:28 +0800",
            description = "摘要",
        )
        val incoming = existing.copy(
            title = "新标题",
            pubDate = "Sat, 05 Sep 2026 18:05:00 +0800",
        )
        assertTrue(FeedPubDateRetentionPolicy.contentRefreshed(existing, incoming, null))
        assertEquals(incoming.pubDate, FeedPubDateRetentionPolicy.retainedPubDate(existing, incoming, null))
    }

    @Test
    fun retainedPubDate_takesIncomingWhenDescriptionRefreshed() {
        val existing = item(
            title = "IFA",
            pubDate = "Sat, 05 Sep 2026 12:05:28 +0800",
            description = "旧摘要",
        )
        val incoming = existing.copy(
            description = "新摘要",
            pubDate = "Sat, 05 Sep 2026 16:42:00 +0800",
        )
        assertEquals(incoming.pubDate, FeedPubDateRetentionPolicy.retainedPubDate(existing, incoming, null))
    }

    @Test
    fun retainedPubDate_takesIncomingWhenExistingBlank() {
        val existing = item(title = "IFA", pubDate = "", description = "摘要")
        val incoming = existing.copy(pubDate = "Sat, 05 Sep 2026 12:05:28 +0800")
        assertEquals(incoming.pubDate, FeedPubDateRetentionPolicy.retainedPubDate(existing, incoming, null))
    }

    @Test
    fun retainedPubDate_comparesHtmlAgainstStoredFingerprint() {
        val listRow = item(title = "IFA", pubDate = "Sat, 05 Sep 2026 12:05:28 +0800", description = "摘要")
        val storedHtml = "<p>正文</p>"
        val storedFp = FeedDescriptionHtmlPolicy.fingerprint(storedHtml)
        val sameHtml = listRow.copy(descriptionHtml = storedHtml, pubDate = "Sat, 05 Sep 2026 18:05:00 +0800")
        assertEquals(listRow.pubDate, FeedPubDateRetentionPolicy.retainedPubDate(listRow, sameHtml, storedFp))
        val newHtml = sameHtml.copy(descriptionHtml = "<p>改过的正文</p>")
        assertEquals(newHtml.pubDate, FeedPubDateRetentionPolicy.retainedPubDate(listRow, newHtml, storedFp))
    }

    private fun item(title: String, pubDate: String, description: String): FeedItem = FeedItem(
        title = title,
        link = "https://example.com/a",
        description = description,
        pubDate = pubDate,
        source = "钛媒体",
    )
}

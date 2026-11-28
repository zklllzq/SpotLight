package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.screens.buildInboxTriageCandidates
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageHeapCandidates
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriagePendingForLlm
import com.xmankevin.lightspot.data.insight.triage.inboxTriageCandidateKey
class InboxTriageHeapCandidatesTest {

    private val fixedNowMs = 1_740_960_000_000L
    private val dayMs = 24L * 60L * 60L * 1000L

    private fun feed(link: String, title: String, pubOffsetMs: Long) = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = epochMillisToRfc822PubDate(fixedNowMs + pubOffsetMs),
        source = "S",
    )

    @Test
    fun buildInboxTriageCandidates_stillDropsOlderRead_whenUsing24hUnreadWindow() {
        val olderRead = feed("https://old-read", "Old read", pubOffsetMs = -2 * dayMs)
        val recentUnread = feed("https://fresh", "Fresh", pubOffsetMs = -3_600_000L)
        val candidates = buildInboxTriageCandidates(
            items = listOf(olderRead, recentUnread),
            readLinks = setOf(olderRead.link),
            triageDoneLinks = emptySet(),
            nowMs = fixedNowMs,
        )
        assertFalse(candidates.any { it.link == olderRead.link })
        assertEquals(listOf(recentUnread.link), candidates.map { it.link })
    }

    @Test
    fun buildInboxTriageHeapCandidates_includesOlderReadHomeArticle() {
        val olderRead = feed("https://old-read", "Old read", pubOffsetMs = -2 * dayMs)
        val recentUnread = feed("https://fresh", "Fresh", pubOffsetMs = -3_600_000L)
        val candidates = buildInboxTriageHeapCandidates(
            items = listOf(olderRead, recentUnread),
            nowMs = fixedNowMs,
        )
        assertTrue(candidates.any { it.link == olderRead.link })
        assertTrue(candidates.any { it.link == recentUnread.link })
        assertEquals(2, candidates.size)
    }

    @Test
    fun inboxTriageCandidateKey_isNotPubDateJoin() {
        val newer = feed("https://z-new", "Z", pubOffsetMs = -1_000L)
        val older = feed("https://a-old", "A", pubOffsetMs = -2_000L)
        val byDate = listOf(newer, older).joinToString("\u0001") { it.link }
        val stable = inboxTriageCandidateKey(listOf(newer, older))
        assertEquals("https://a-old\u0001https://z-new", stable)
        assertEquals("https://z-new\u0001https://a-old", byDate)
        assertTrue(byDate != stable)
    }

    @Test
    fun inboxTriageCandidateKey_isOrderIndependent() {
        val a = feed("https://a", "A", pubOffsetMs = -1_000L)
        val b = feed("https://b", "B", pubOffsetMs = -2_000L)
        assertEquals(
            inboxTriageCandidateKey(listOf(a, b)),
            inboxTriageCandidateKey(listOf(b, a)),
        )
    }

    @Test
    fun pendingForLlm_skipsAssignedAndDone_keepsNewOnly() {
        val assigned = feed("https://old-heap", "Old heap", pubOffsetMs = -2_000L)
        val done = feed("https://old-done", "Old done", pubOffsetMs = -3_000L)
        val fresh = feed("https://fresh-new", "Fresh", pubOffsetMs = -1_000L)
        val all = listOf(assigned, done, fresh)
        val pending = buildInboxTriagePendingForLlm(
            allCandidates = all,
            assignedLinks = setOf(assigned.link),
            doneLinks = setOf(done.link),
            nowMs = fixedNowMs,
        )
        assertEquals(listOf(fresh.link), pending.map { it.link })
        assertEquals(inboxTriageCandidateKey(listOf(fresh)), inboxTriageCandidateKey(pending))
    }

    @Test
    fun pendingForLlm_forceRerun_sendsFullSet() {
        val assigned = feed("https://old-heap", "Old heap", pubOffsetMs = -2_000L)
        val fresh = feed("https://fresh-new", "Fresh", pubOffsetMs = -1_000L)
        val all = listOf(assigned, fresh)
        val pending = buildInboxTriagePendingForLlm(
            allCandidates = all,
            assignedLinks = setOf(assigned.link),
            doneLinks = emptySet(),
            ignoreAssigned = true,
            nowMs = fixedNowMs,
        )
        assertEquals(all.map { it.link }, pending.map { it.link })
    }

    @Test
    fun pendingForLlm_forceRerun_sendsFullSetIncludingOlderArchive() {
        val stale = feed("https://old-story", "Old reprint", pubOffsetMs = -5 * dayMs)
        val fresh = feed("https://fresh-new", "Fresh", pubOffsetMs = -1_000L)
        val pending = buildInboxTriagePendingForLlm(
            allCandidates = listOf(stale, fresh),
            assignedLinks = setOf(stale.link),
            doneLinks = emptySet(),
            ignoreAssigned = true,
            nowMs = fixedNowMs,
        )
        assertEquals(listOf(stale.link, fresh.link), pending.map { it.link })
    }
}

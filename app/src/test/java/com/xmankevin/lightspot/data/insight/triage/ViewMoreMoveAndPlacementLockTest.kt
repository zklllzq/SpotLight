package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewMoreMoveAndPlacementLockTest {
    @Test
    fun viewMoreUsesTheSameSwipeAsTheMainListAndLeavesWhenEmptied() {
        val page = SourceGuard.read("ui/screens/TopicHeapArticlesScreen.kt")
        val main = SourceGuard.read("ui/screens/HomeScreenHeapsAndFeed.kt")
        assertTrue(page.hasCode("rememberMoveOutSwipeAction("))
        assertTrue(main.hasCode("internal fun rememberMoveOutSwipeAction("))
        assertTrue(page.hasCode("heap?.isAnomaly == true"))
        assertTrue(page.hasCode("else if (hadArticles) onBack()"))
        assertFalse(page.hasCode("selectedTab"))
        assertFalse(page.hasCode("openSubPage"))
    }

    @Test
    fun confirmedMoveLeavesTheSourceAndReordersOnlyInsideTheDestination() {
        val records = listOf(
            record("g1", "甲", "a" to "SKIP", "b" to "NOW"),
            record("g2", "乙", "c" to "LATER"),
            record("g3", "丙", "d" to "NOW"),
        )
        val moved = InboxTriageHeapUserPolicy.moveMember(
            records = records,
            link = "a",
            sourceHeapId = "g1",
            targetHeapId = "g3",
            targetTitle = "丙",
            targetIsAnomaly = false,
            bucket = "SKIP",
        )
        assertEquals(listOf("g1", "g2", "g3"), moved.map { it.heapId })
        assertFalse(moved.first { it.heapId == "g1" }.members.any { it.link == "a" })
        val ordered = InboxTriageHeapMemberOrderPolicy.orderRecords(
            moved,
            pubMsByLink = mapOf("a" to 3_000L, "b" to 1_000L, "c" to 2_000L, "d" to 500L),
        )
        assertEquals(listOf("g1", "g2", "g3"), ordered.map { it.heapId })
        assertEquals(listOf("b"), ordered.first { it.heapId == "g1" }.members.map { it.link })
        assertTrue(ordered.first { it.heapId == "g3" }.members.map { it.link }.contains("a"))
    }

    @Test
    fun placementIsStoredAndReappliedWithoutSendingTheArticleBack() {
        val rules = InboxTriageHeapUserPolicy.withMemberPlacement(
            InboxTriageUserRules(),
            link = "a",
            targetTitle = "丙",
        )
        assertEquals("丙", rules.memberPlacements.single().targetTitle)
        val replaced = InboxTriageHeapUserPolicy.withMemberPlacement(rules, "a", "乙")
        assertEquals(listOf("乙"), replaced.memberPlacements.map { it.targetTitle })
        val records = listOf(
            record("g1", "甲", "a" to "NOW"),
            record("g2", "乙", "c" to "LATER"),
        )
        val applied = InboxTriageHeapUserPolicy.applyMemberPlacements(records, replaced.memberPlacements)
        assertEquals(listOf("g2"), applied.map { it.heapId })
        assertEquals(listOf("c", "a"), applied.single().members.map { it.link })
        val kept = listOf(
            record("g1", "甲", "a" to "NOW", "b" to "LATER"),
            record("g2", "乙", "c" to "LATER"),
        )
        val keptApplied = InboxTriageHeapUserPolicy.applyMemberPlacements(kept, replaced.memberPlacements)
        assertEquals(listOf("g1", "g2"), keptApplied.map { it.heapId })
        assertFalse(keptApplied.first().members.any { it.link == "a" })
        assertTrue(keptApplied.last().members.any { it.link == "a" })
        val missing = InboxTriageHeapUserPolicy.applyMemberPlacements(
            records,
            listOf(InboxTriageMemberPlacement("a", "不存在")),
        )
        assertEquals(listOf("a"), missing.first { it.heapId == "g1" }.members.map { it.link })
        val move = SourceGuard.read("ui/screens/HomeInboxActions.kt")
        val body = move.let { KotlinAst.functionTail(it, "moveArticleToHeapImpl") }
        assertTrue(body.hasCode("withMemberPlacement("))
        assertTrue(body.hasCode("persistUserHeapEdit(cur, orderedRecords, placedRules)"))
        val persist = KotlinAst.functionTail(move, "persistUserHeapEdit")
        assertTrue(persist.hasCode("setUserRules(rules)"))
        assertTrue(persist.hasCode("saveHomeDisplaySnapshot("))
        val later = SourceGuard.read("ui/screens/HomeViewModelInitTriageRun.kt") +
            SourceGuard.read("ui/screens/HomeInboxHeaps.kt")
        assertTrue(later.hasCode("applyMemberPlacements("))
    }

    @Test
    fun favoritePromotesSkipLabelInsideTheSameGroup() {
        val item = com.xmankevin.lightspot.data.model.FeedItem(
            title = "a",
            link = "a",
            description = "",
            pubDate = "",
            source = "S",
        )
        val other = item.copy(link = "b", title = "b")
        val heap = HomeTopicVisibleHeap(
            heapId = "g1",
            title = "甲",
            articles = listOf(
                HomeTopicHeapArticle(item, "SKIP", InboxTriageHeapBucketRank.SKIP),
                HomeTopicHeapArticle(other, "LATER", InboxTriageHeapBucketRank.LATER),
            ),
            hero = item,
            bestRank = InboxTriageHeapBucketRank.LATER,
        )
        val next = promoteSkipToNowHeaps(listOf(heap, heap.copy(heapId = "g2", title = "乙")), "a")
        assertEquals(listOf("g1", "g2"), next.map { it.heapId })
        val promoted = next.first().articles.first { it.item.link == "a" }
        assertEquals("NOW", promoted.bucket)
        assertEquals(InboxTriageHeapBucketRank.NOW, promoted.rank)
    }

    private fun record(id: String, title: String, vararg members: Pair<String, String>) =
        InboxTriageHeapRecord(
            heapId = id,
            title = title,
            members = members.map { InboxTriageHeapMember(it.first, it.second) },
        )
}

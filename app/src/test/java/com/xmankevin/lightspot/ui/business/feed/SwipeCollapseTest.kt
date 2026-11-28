package com.xmankevin.lightspot.ui.business.feed

import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeCollapseTest {

    @Test
    fun anotherCardExpanded_collapsesSelf() {
        assertTrue(shouldCollapseSwipe(epoch = 0, seenEpoch = 0, expandedKey = "b", selfKey = "a"))
    }

    @Test
    fun selfExpandedOrNoneExpanded_staysOpen() {
        assertFalse(shouldCollapseSwipe(epoch = 0, seenEpoch = 0, expandedKey = "a", selfKey = "a"))
        assertFalse(shouldCollapseSwipe(epoch = 0, seenEpoch = 0, expandedKey = null, selfKey = "a"))
    }

    @Test
    fun epochAdvance_collapsesRegardlessOfExpandedKey() {
        assertTrue(shouldCollapseSwipe(epoch = 1, seenEpoch = 0, expandedKey = "a", selfKey = "a"))
        assertTrue(shouldCollapseSwipe(epoch = 1, seenEpoch = 0, expandedKey = null, selfKey = "a"))
    }

    @Test
    fun firstSample_adoptsEpoch_andOnlyCollapsesOtherCard() {
        val other = collapseSwipeOnSample(seenEpoch = null, epoch = 4, expandedKey = "b", selfKey = "a")
        assertTrue(other.collapse)
        assertEquals(4, other.seenEpoch)
        val self = collapseSwipeOnSample(seenEpoch = null, epoch = 4, expandedKey = "a", selfKey = "a")
        assertFalse(self.collapse)
        val none = collapseSwipeOnSample(seenEpoch = null, epoch = 4, expandedKey = null, selfKey = "a")
        assertFalse(none.collapse)
    }

    @Test
    fun laterEpoch_collapsesTheOpenCard() {
        val decision = collapseSwipeOnSample(seenEpoch = 4, epoch = 5, expandedKey = "a", selfKey = "a")
        assertTrue(decision.collapse)
        assertEquals(5, decision.seenEpoch)
    }

    @Test
    fun coldStart_doesNotBumpWhenArticleOrSearchAlreadyActive() {
        val started = advanceSwipeCollapseEpoch(
            cursor = SwipeCollapseEpochCursor(),
            searchMode = true,
            articleOpen = true,
        )
        assertEquals(0, started.epoch)
    }

    @Test
    fun enterSearch_bumps_leaveSearch_doesNot() {
        val idle = advanceSwipeCollapseEpoch(SwipeCollapseEpochCursor(), searchMode = false, articleOpen = false)
        val entered = advanceSwipeCollapseEpoch(idle, searchMode = true, articleOpen = false)
        assertEquals(1, entered.epoch)
        val left = advanceSwipeCollapseEpoch(entered, searchMode = false, articleOpen = false)
        assertEquals(1, left.epoch)
    }

    @Test
    fun searchAlreadyOpen_openingArticle_bumpsOnce() {
        val searching = advanceSwipeCollapseEpoch(
            cursor = SwipeCollapseEpochCursor(),
            searchMode = true,
            articleOpen = false,
        )
        assertEquals(0, searching.epoch)
        val opened = advanceSwipeCollapseEpoch(searching, searchMode = true, articleOpen = true)
        assertEquals(1, opened.epoch)
        val still = advanceSwipeCollapseEpoch(opened, searchMode = true, articleOpen = true)
        assertEquals(1, still.epoch)
        val closed = advanceSwipeCollapseEpoch(still, searchMode = true, articleOpen = false)
        assertEquals(1, closed.epoch)
        val reopened = advanceSwipeCollapseEpoch(closed, searchMode = true, articleOpen = true)
        assertEquals(2, reopened.epoch)
    }

    @Test
    fun articleOpenOnFeed_bumps_closeDoesNot() {
        val idle = advanceSwipeCollapseEpoch(SwipeCollapseEpochCursor(), searchMode = false, articleOpen = false)
        val opened = advanceSwipeCollapseEpoch(idle, searchMode = false, articleOpen = true)
        assertEquals(1, opened.epoch)
        val closed = advanceSwipeCollapseEpoch(opened, searchMode = false, articleOpen = false)
        assertEquals(1, closed.epoch)
    }

    @Test
    fun swipeLists_useSharedEpoch_notStickyReset() {
        listOf(
            "ui/screens/HomeScreen.kt",
            "ui/screens/ReadLaterScreen.kt",
            "ui/screens/NotInterestedScreen.kt",
            "ui/screens/TopicHeapArticlesScreen.kt",
        ).forEach { rel ->
            assertTrue(rel, SourceGuard.read(rel).hasCode("rememberSwipeCollapseEpoch("))
        }
        val home = SourceGuard.read("ui/screens/HomeScreen.kt")
        val heaps = SourceGuard.read("ui/screens/HomeScreenHeapsAndFeed.kt")
        val card = SourceGuard.read("ui/business/feed/SwipeActionCard.kt")
        assertFalse(home.hasCode("isSearchMode || articleMeta.selectedArticle"))
        assertFalse(heaps.hasCode("isSearchMode || articleMeta.selectedArticle"))
        assertTrue(heaps.hasCode("collapseEpoch = collapseEpoch"))
        assertTrue(card.hasCode("collapseSwipeOnSample("))
        assertFalse(card.hasCode("resetTrigger"))
        assertFalse(SourceGuard.read("ui/screens/ReadLaterScreen.kt").hasCode("swipeReset"))
        assertFalse(SourceGuard.read("ui/screens/NotInterestedScreen.kt").hasCode("swipeReset"))
        listOf("ReadLaterScreen" to "ui/screens/ReadLaterScreen.kt", "NotInterestedScreen" to "ui/screens/NotInterestedScreen.kt")
            .forEach { (fn, rel) ->
                val params = com.xmankevin.lightspot.test.guard.KotlinAst
                    .function(com.xmankevin.lightspot.test.guard.KotlinAst.parseMain(rel), fn)
                    .valueParameters
                    .mapNotNull { it.name }
                assertFalse("$fn 不得把 articleOpen 放进组合参数", "articleOpen" in params)
                val code = SourceGuard.read(rel)
                assertTrue(code.hasCode("articlePresented"))
                assertFalse(code.hasCode("article.collectAsState"))
            }
    }
}

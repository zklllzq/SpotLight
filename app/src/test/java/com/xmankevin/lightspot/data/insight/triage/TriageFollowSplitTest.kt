package com.xmankevin.lightspot.data.insight.triage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TriageFollowSplitTest {

    @Test
    fun relocate_movesMatchingTopicOutOfTopicPage() {
        val result = TriageFollowRelocationPolicy.relocate(
            customTopics = setOf("芯片", "摄影"),
            favoriteOwnedTopics = emptySet(),
            heapTitles = setOf("芯片"),
        )
        assertEquals(setOf("摄影"), result.customTopics)
        assertEquals(setOf("芯片"), result.triageFollows)
    }

    @Test
    fun relocate_keepsFavoriteOwnedTopicAndCopiesFollow() {
        val result = TriageFollowRelocationPolicy.relocate(
            customTopics = setOf("芯片"),
            favoriteOwnedTopics = setOf("芯片"),
            heapTitles = setOf("芯片"),
        )
        assertEquals(setOf("芯片"), result.customTopics)
        assertEquals(setOf("芯片"), result.triageFollows)
    }

    @Test
    fun relocate_leavesUnrelatedTopics() {
        val result = TriageFollowRelocationPolicy.relocate(
            customTopics = setOf("摄影"),
            favoriteOwnedTopics = emptySet(),
            heapTitles = setOf("芯片"),
        )
        assertEquals(setOf("摄影"), result.customTopics)
        assertTrue(result.triageFollows.isEmpty())
    }

    @Test
    fun followToggle_doesNotTouchTopicPageSet() {
        val rules = InboxTriageUserRules()
        val followed = InboxTriageHeapUserPolicy.withFollowedHeap(rules, "芯片")
        assertEquals(listOf("芯片"), followed.followedHeapTitles)
        assertFalse(followed.followedHeapTitles.isEmpty())
        val cleared = InboxTriageHeapUserPolicy.withoutFollowedHeap(followed, "芯片")
        assertTrue(cleared.followedHeapTitles.isEmpty())
    }
}

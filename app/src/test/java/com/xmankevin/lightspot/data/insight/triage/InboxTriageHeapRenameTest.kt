package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTriageHeapRenameTest {

    @Test
    fun renameKeepsHeapIdAndRewritesRules() {
        val records = listOf(record("t-huawei", "华为"), record("t-apple", "苹果"))
        val rules = InboxTriageUserRules(
            merges = listOf(
                InboxTriageHeapMergeRule(
                    sourceCatalogId = "t-huawei",
                    targetCatalogId = "t-apple",
                    sourceTitle = "华为",
                    targetTitle = "苹果",
                ),
            ),
            followedHeapTitles = listOf("华为"),
            memberPlacements = listOf(InboxTriageMemberPlacement("https://a", "华为")),
        )
        val renamed = InboxTriageHeapUserPolicy.renameNamedHeap(records, rules, "t-huawei", "华为手机")
        val (nextRecords, nextRules) = renamed!!
        assertEquals(listOf("t-huawei", "t-apple"), nextRecords.map { it.heapId })
        assertEquals("华为手机", nextRecords.first().title)
        assertEquals(listOf("华为手机"), nextRules.followedHeapTitles)
        assertEquals("华为手机", nextRules.merges.single().sourceTitle)
        assertEquals("苹果", nextRules.merges.single().targetTitle)
        assertEquals("华为手机", nextRules.memberPlacements.single().targetTitle)
        assertEquals("t-huawei", nextRules.lockedHeapTitles.single().heapId)
        assertEquals("华为手机", nextRules.lockedHeapTitles.single().title)
    }

    @Test
    fun restoreLockedTitle_keepsUserNameWhenModelShortensSameHeap() {
        val previous = listOf(record("t-huawei", "华为三折叠屏"))
        val merged = listOf(record("t-huawei", "华为折叠"))
        val locks = listOf(InboxTriageLockedHeapTitle("t-huawei", "华为三折叠屏"))
        val restored = InboxTriageHeapUserPolicy.restoreUserLockedHeapTitles(previous, merged, locks)
        assertEquals("华为三折叠屏", restored.single().title)
        assertEquals("t-huawei", restored.single().heapId)
    }

    @Test
    fun restoreLockedTitle_rewritesHeapThatAbsorbedTheMembers() {
        val previous = listOf(record("t-huawei", "华为三折叠屏"))
        val merged = listOf(
            InboxTriageHeapRecord(
                heapId = "t-short",
                title = "华为折叠",
                members = listOf(InboxTriageHeapMember("https://t-huawei", "NOW")),
            ),
        )
        val locks = listOf(InboxTriageLockedHeapTitle("t-huawei", "华为三折叠屏"))
        val restored = InboxTriageHeapUserPolicy.restoreUserLockedHeapTitles(previous, merged, locks)
        assertEquals(listOf("t-huawei"), restored.map { it.heapId })
        assertEquals("华为三折叠屏", restored.single().title)
    }

    @Test
    fun importWithoutLockField_keepsLocalLocks_andExplicitLocksReplaceThem() {
        val local = InboxTriageUserRules(
            merges = listOf(InboxTriageHeapMergeRule("a", "b", "甲", "乙")),
            lockedHeapTitles = listOf(InboxTriageLockedHeapTitle("t-huawei", "华为三折叠屏")),
        )
        val kept = InboxTriageHeapUserPolicy.inboxUserRulesFromImport(
            local = local,
            merges = listOf(InboxTriageHeapMergeRule("a", "b", "甲", "乙")),
            lockedHeapTitles = null,
        )
        assertEquals(local.lockedHeapTitles, kept.lockedHeapTitles)
        val replaced = InboxTriageHeapUserPolicy.inboxUserRulesFromImport(
            local = local,
            lockedHeapTitles = listOf(InboxTriageLockedHeapTitle("t-apple", "苹果")),
        )
        assertEquals("t-apple", replaced.lockedHeapTitles.single().heapId)
        val cleared = InboxTriageHeapUserPolicy.inboxUserRulesFromImport(
            local = local,
            lockedHeapTitles = emptyList(),
        )
        assertTrue(cleared.lockedHeapTitles.isEmpty())
    }

    @Test
    fun renameRejectsAnotherHeapsName() {
        val records = listOf(record("t-huawei", "华为"), record("t-apple", "苹果"))
        assertEquals(
            "已有同名分组",
            InboxTriageHeapUserPolicy.userHeapTitleError("苹果", records, ignoreHeapId = "t-huawei"),
        )
        assertNull(InboxTriageHeapUserPolicy.renameNamedHeap(records, InboxTriageUserRules.Empty, "t-huawei", "苹果"))
    }

    @Test
    fun allocateNamedHeapIdAvoidsTakenIds() {
        val first = InboxTriageHeapUserPolicy.allocateNamedHeapId("新分组", emptySet())
        val second = InboxTriageHeapUserPolicy.allocateNamedHeapId("新分组", setOf(first!!))
        assertEquals("t-新分组", first)
        assertEquals("t-新分组-2", second)
    }

    private fun record(id: String, title: String) = InboxTriageHeapRecord(
        heapId = id,
        title = title,
        members = listOf(InboxTriageHeapMember("https://$id", "NOW")),
    )
}

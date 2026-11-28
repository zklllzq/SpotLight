package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTriageHeapMoveMemberTest {
    @Test
    fun moveMember_confirmLeavesSourceAndJoinsTarget() {
        val records = listOf(
            record("now", "现在读", "a" to "NOW", "b" to "LATER"),
            record("later", "稍后读", "c" to "SKIP"),
        )
        val moved = move(records, link = "a", from = "now", to = "later", title = "稍后读")
        val source = moved.single { it.heapId == "now" }
        val target = moved.single { it.heapId == "later" }
        assertFalse(source.members.any { it.link == "a" })
        assertEquals(listOf("b"), source.members.map { it.link })
        assertEquals(listOf("c", "a"), target.members.map { it.link })
        assertEquals("NOW", target.members.last().bucket)
    }

    @Test
    fun moveMember_emptySourceHeapIsDropped() {
        val records = listOf(record("now", "现在读", "a" to "NOW"))
        val moved = move(records, link = "a", from = "now", to = "uncategorized", title = "未分类")
        assertEquals(listOf("uncategorized"), moved.map { it.heapId })
        assertEquals(listOf("a"), moved.single().members.map { it.link })
    }

    @Test
    fun moveMember_blankLinkKeepsOriginal() {
        val records = listOf(record("now", "现在读", "a" to "NOW"))
        assertEquals(records, move(records, link = " ", from = "now", to = "later", title = "稍后读"))
    }

    @Test
    fun moveMember_sameHeapKeepsOriginalOrder() {
        val records = listOf(record("now", "现在读", "a" to "NOW", "b" to "LATER"))
        assertEquals(records, move(records, link = "a", from = "now", to = "now", title = "现在读"))
    }

    @Test
    fun moveMember_anomalyTargetKeepsOriginal() {
        val records = listOf(record("now", "现在读", "a" to "NOW"))
        assertEquals(records, move(records, link = "a", from = "now", to = "surge", title = "骤增", anomaly = true))
    }

    @Test
    fun canMoveMember_onlyOrdinaryOtherHeapsAndUncategorized() {
        assertTrue(InboxTriageHeapUserPolicy.canMoveMember("now", "later", targetIsAnomaly = false))
        assertTrue(InboxTriageHeapUserPolicy.canMoveMember("now", UNCATEGORIZED_HEAP_ID, targetIsAnomaly = false))
        assertFalse(InboxTriageHeapUserPolicy.canMoveMember("now", "now", targetIsAnomaly = false))
        assertFalse(InboxTriageHeapUserPolicy.canMoveMember("now", "surge", targetIsAnomaly = true))
        assertFalse(InboxTriageHeapUserPolicy.canMoveMember(null, "later", targetIsAnomaly = false))
    }

    private fun move(
        records: List<InboxTriageHeapRecord>,
        link: String,
        from: String,
        to: String,
        title: String,
        anomaly: Boolean = false,
    ) = InboxTriageHeapUserPolicy.moveMember(
        records = records,
        link = link,
        sourceHeapId = from,
        targetHeapId = to,
        targetTitle = title,
        targetIsAnomaly = anomaly,
        bucket = "NOW",
    )

    private fun record(id: String, title: String, vararg members: Pair<String, String>) =
        InboxTriageHeapRecord(
            heapId = id,
            title = title,
            members = members.map { InboxTriageHeapMember(it.first, it.second) },
        )
}

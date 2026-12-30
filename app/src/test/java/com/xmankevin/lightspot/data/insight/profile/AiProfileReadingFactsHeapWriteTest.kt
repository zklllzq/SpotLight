package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID
import com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_TITLE
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProfileReadingFactsHeapWriteTest {

    @Test
    fun namedHeap_keepsIdAndTitle() {
        val identity = namedHeapIdentityForReadingFact("heap-1", "芯片")
        assertEquals("heap-1", identity.heapId)
        assertEquals("芯片", identity.heapTitle)
    }

    @Test
    fun uncategorizedOrBlankHeap_isNotStoredAsUsableName() {
        val uncategorized = namedHeapIdentityForReadingFact(
            UNCATEGORIZED_HEAP_ID,
            UNCATEGORIZED_HEAP_TITLE,
        )
        assertTrue(uncategorized.heapId.isBlank())
        assertTrue(uncategorized.heapTitle.isBlank())

        val blank = namedHeapIdentityForReadingFact("", "")
        assertTrue(blank.heapId.isBlank())
        assertTrue(blank.heapTitle.isBlank())
    }

    @Test
    fun heapIdentityForLink_usesCurrentNamedHeap() {
        val heaps = listOf(
            InboxTriageHeapRecord(
                heapId = "heap-1",
                title = "芯片",
                members = listOf(InboxTriageHeapMember(link = "https://example.com/a", bucket = "NOW")),
            ),
            InboxTriageHeapRecord(
                heapId = UNCATEGORIZED_HEAP_ID,
                title = UNCATEGORIZED_HEAP_TITLE,
                members = listOf(InboxTriageHeapMember(link = "https://example.com/b", bucket = "LATER")),
            ),
        )
        val lookup = readingFactHeapLookup(heaps)
        val named = lookup.identityFor("https://example.com/a", ReadingFactHeapIdentity())
        assertEquals("heap-1", named.heapId)
        assertEquals("芯片", named.heapTitle)

        val uncategorized = lookup.identityFor("https://example.com/b", ReadingFactHeapIdentity())
        assertTrue(uncategorized.heapId.isBlank())
        assertTrue(uncategorized.heapTitle.isBlank())
    }

    @Test
    fun readingFactRecord_defaultsHeapFieldsBlank() {
        val fact = AiProfileReadingFactRecord(
            link = "https://example.com/a",
            title = "标题",
            lastReadAtMillis = 1L,
            totalDwellMs = 3_000L,
            wordCount = 100,
            engagementRatio = 0.2f,
        )
        assertEquals("", fact.heapId)
        assertEquals("", fact.heapTitle)
    }

    @Test
    fun accumulate_keepsRecordedHeapWhenArticleLeftCurrentHeaps() {
        val kept = readingFactHeapLookup(emptyList())
            .identityFor("https://example.com/a", ReadingFactHeapIdentity("heap-1", "芯片"))
        assertEquals("heap-1", kept.heapId)
        assertEquals("芯片", kept.heapTitle)
    }

    @Test
    fun accumulate_clearsHeapWhenMovedToUncategorized() {
        val cleared = readingFactHeapLookup(
            listOf(
                InboxTriageHeapRecord(
                    heapId = UNCATEGORIZED_HEAP_ID,
                    title = UNCATEGORIZED_HEAP_TITLE,
                    members = listOf(InboxTriageHeapMember(link = "https://example.com/a", bucket = "NOW")),
                ),
            ),
        ).identityFor("https://example.com/a", ReadingFactHeapIdentity("heap-1", "芯片"))
        assertTrue(cleared.heapId.isBlank())
        assertTrue(cleared.heapTitle.isBlank())
    }

    @Test
    fun writer_recordsHeapAndDoesNotWriteYearTriageLabel() {
        val writer = SourceGuard.read("data/insight/profile/AiProfileReadingFactsWriter.kt")
        val append = KotlinAst.functionTail(writer, "appendOrAccumulateSession")
        val promoted = KotlinAst.functionTail(writer, "recordPromotedNow")
        assertTrue(append.hasCode("withHeapIdentity"))
        assertTrue(append.hasCode("loadReadingFactHeapLookup"))
        assertFalse(append.hasCode("triageLabel"))
        assertFalse(append.hasCode("getTriageLabel"))
        assertTrue(promoted.hasCode("withHeapIdentity"))
        assertFalse("读改写必须在同一个事务里", writer.hasCode("setProfile("))
        assertFalse(promoted.hasCode("triageLabel"))
    }
}

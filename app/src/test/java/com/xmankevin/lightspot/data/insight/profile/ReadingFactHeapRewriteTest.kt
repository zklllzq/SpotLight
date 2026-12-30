package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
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

class ReadingFactHeapRewriteTest {

    @Test
    fun rename_updatesHistoricalFactByHeapId() {
        val facts = listOf(fact("https://old", heapId = "heap-a", heapTitle = "旧名"))
        val heaps = listOf(heap("heap-a", "新名", emptyList()))
        val next = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heaps))
        assertEquals("heap-a", next.single().heapId)
        assertEquals("新名", next.single().heapTitle)
        assertEquals(facts.single().title, next.single().title)
        assertEquals(facts.single().totalDwellMs, next.single().totalDwellMs)
        assertEquals(facts.single().engagementRatio, next.single().engagementRatio)
    }

    @Test
    fun merge_movesFactsToTargetHeap() {
        val facts = listOf(
            fact("https://a", heapId = "heap-a", heapTitle = "组A"),
            fact("https://gone", heapId = "heap-a", heapTitle = "组A"),
        )
        val next = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heapsAB, listOf(mergeAToB)))
        next.forEach { fact ->
            assertEquals("heap-b", fact.heapId)
            assertEquals("组B", fact.heapTitle)
        }
    }

    @Test
    fun readingAgainAfterMerge_recordsTargetHeap() {
        val identity = readingFactHeapLookup(heapsAB, listOf(mergeAToB))
            .identityFor("https://a", ReadingFactHeapIdentity())
        assertEquals("heap-b", identity.heapId)
        assertEquals("组B", identity.heapTitle)
        assertEquals("组B", readingFactHeapLookup(heapsAB, listOf(mergeAToB)).namedTitleByLink()["https://a"])
    }

    @Test
    fun cancelMerge_restoresSourceHeap_includingArticlesThatLeftTheList() {
        val facts = listOf(
            fact("https://a", heapId = "heap-a", heapTitle = "组A"),
            fact("https://gone", heapId = "heap-a", heapTitle = "组A"),
            fact("https://always-b", heapId = "heap-b", heapTitle = "组B"),
        )
        val merged = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heapsAB, listOf(mergeAToB)))
        assertEquals(facts, rewriteReadingFactsForCurrentHeaps(merged, readingFactHeapLookup(heapsAB)))
    }

    @Test
    fun mergeRule_followsRetriagedHeapByTitle() {
        val retriaged = listOf(heap("heap-a2", "组A", listOf("https://a")), heap("heap-b2", "组B", emptyList()))
        val rule = mergeAToB.copy(sourceTitle = "组A", targetTitle = "组B")
        val next = rewriteReadingFactsForCurrentHeaps(
            listOf(fact("https://a", heapId = "", heapTitle = "")),
            readingFactHeapLookup(retriaged, listOf(rule)),
        )
        assertEquals("heap-b2", next.single().heapId)
    }

    @Test
    fun uncategorizedFact_laterMovedIntoNamedHeap_backfillsByLink() {
        val facts = listOf(fact("https://u", heapId = "", heapTitle = ""))
        val heaps = listOf(heap("heap-b", "组B", listOf("https://u")))
        val next = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heaps))
        assertEquals("heap-b", next.single().heapId)
        assertEquals("组B", next.single().heapTitle)
    }

    @Test
    fun unrelatedFact_isNotRewritten() {
        val keep = fact("https://keep", heapId = "heap-keep", heapTitle = "留下")
        val facts = listOf(
            keep,
            fact("https://a", heapId = "heap-a", heapTitle = "组A"),
        )
        val heaps = listOf(
            heap("heap-keep", "留下", emptyList()),
            heap("heap-a", "新A", emptyList()),
        )
        val next = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heaps))
        assertEquals(keep, next.first())
        assertEquals("新A", next.last().heapTitle)
    }

    @Test
    fun retriageRename_updatesByHeapId() {
        val facts = listOf(fact("https://gone", heapId = "heap-a", heapTitle = "旧议题"))
        val heaps = listOf(heap("heap-a", "新议题", emptyList()))
        val next = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heaps))
        assertEquals("新议题", next.single().heapTitle)
    }

    @Test
    fun movedToUncategorized_clearsRecordedHeap() {
        val facts = listOf(fact("https://u", heapId = "heap-a", heapTitle = "组A"))
        val heaps = listOf(
            heap("heap-a", "组A", emptyList()),
            heap(UNCATEGORIZED_HEAP_ID, UNCATEGORIZED_HEAP_TITLE, listOf("https://u")),
        )
        val next = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heaps))
        assertTrue(next.single().heapId.isBlank())
        assertTrue(next.single().heapTitle.isBlank())
    }

    @Test
    fun uncategorizedHeap_doesNotWriteUsableName() {
        val facts = listOf(fact("https://u", heapId = "", heapTitle = ""))
        val heaps = listOf(
            heap(UNCATEGORIZED_HEAP_ID, UNCATEGORIZED_HEAP_TITLE, listOf("https://u")),
        )
        val next = rewriteReadingFactsForCurrentHeaps(facts, readingFactHeapLookup(heaps))
        assertTrue(next.single().heapId.isBlank())
        assertTrue(next.single().heapTitle.isBlank())
    }

    @Test
    fun rewrite_doesNotPretendThereIsNewReading() {
        val writer = SourceGuard.read("data/insight/profile/AiProfileReadingFactsWriter.kt")
        val rewrite = KotlinAst.functionTail(writer, "rewriteHeapsFromCurrentTriage")
        assertFalse("只改组名不得多触发画像刷新", rewrite.hasCode("readingFactsUpdatedAtMillis"))
        assertTrue(rewrite.hasCode("runCatchingCancellable"))
    }

    @Test
    fun persistPaths_callInjectedWriterRewrite() {
        val writer = SourceGuard.read("data/insight/profile/AiProfileReadingFactsWriter.kt")
        assertTrue(KotlinAst.functionTail(writer, "rewriteHeapsFromCurrentTriage").hasCode("rewriteReadingFactsForCurrentHeaps"))
        val actions = SourceGuard.read("ui/screens/HomeInboxActions.kt")
        assertTrue(actions.hasCode("rewriteHeapsFromCurrentTriage"))
        val triage = SourceGuard.read("ui/screens/HomeViewModelInitTriageRun.kt")
        assertTrue(triage.hasCode("rewriteHeapsFromCurrentTriage"))
        assertFalse(writer.hasCode("AppContainer"))
        assertFalse(SourceGuard.read("data/llm/LlmTaskRouter.kt").hasCode("rewriteHeapsFromCurrentTriage"))
    }

    private val heapsAB = listOf(heap("heap-a", "组A", listOf("https://a")), heap("heap-b", "组B", emptyList()))
    private val mergeAToB = InboxTriageHeapMergeRule(sourceCatalogId = "heap-a", targetCatalogId = "heap-b")

    private fun fact(link: String, heapId: String, heapTitle: String) = AiProfileReadingFactRecord(
        link = link,
        title = "标题",
        lastReadAtMillis = 1L,
        totalDwellMs = 4_000L,
        wordCount = 90,
        engagementRatio = 0.4f,
        heapId = heapId,
        heapTitle = heapTitle,
    )

    private fun heap(id: String, title: String, links: List<String>) = InboxTriageHeapRecord(
        heapId = id,
        title = title,
        members = links.map { InboxTriageHeapMember(it, "NOW") },
    )
}

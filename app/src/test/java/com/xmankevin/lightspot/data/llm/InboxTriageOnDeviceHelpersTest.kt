package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageTopicEntry
import com.xmankevin.lightspot.data.llm.inboxtriage.buildOnDeviceInboxTriageBatchUserPrompt
import com.xmankevin.lightspot.data.llm.inboxtriage.extractBracketJsonArraySubstring
import com.xmankevin.lightspot.data.llm.inboxtriage.filterAffinityAppendixLinesForBatchIndices
import com.xmankevin.lightspot.data.llm.inboxtriage.heuristicBucketByGlobalIndexForBatch
import com.xmankevin.lightspot.data.llm.inboxtriage.inboxTriageSharedClassificationAndHeapPreamble
import com.xmankevin.lightspot.data.llm.inboxtriage.parseOnDeviceInboxTriageAssignments
import com.xmankevin.lightspot.data.llm.inboxtriage.parseOnDeviceInboxTriageModelOutput
import com.xmankevin.lightspot.data.llm.inboxtriage.parseOnDeviceOrderedTriageLines
import com.xmankevin.lightspot.data.llm.inboxtriage.parseOnDeviceTriageJsonArray
class InboxTriageOnDeviceHelpersTest {

    @Test
    fun parseOnDeviceOrderedTriageLines_acceptsExactLineCount() {
        val raw = """
            NOW
            LATER
            skip
        """.trimIndent()
        val out = parseOnDeviceOrderedTriageLines(raw, 3)
        assertEquals(listOf("NOW", "LATER", "SKIP"), out)
    }

    @Test
    fun parseOnDeviceOrderedTriageLines_filtersNoiseAndStopsAtN() {
        val raw = """
            foo
            现在读
            READLATER_ORDER: 1,2
            LATER
        """.trimIndent()
        val out = parseOnDeviceOrderedTriageLines(raw, 2)
        assertEquals(listOf("NOW", "LATER"), out)
    }

    @Test
    fun parseOnDeviceOrderedTriageLines_returnsNullWhenShort() {
        assertNull(parseOnDeviceOrderedTriageLines("NOW\nLATER", 3))
    }

    @Test
    fun parseOnDeviceOrderedTriageLines_skipsAnomalyNoiseLines() {
        val raw = """
            ANOMALY_ALERT: FOO | bar | 0
            NOW
            LATER
        """.trimIndent()
        val out = parseOnDeviceOrderedTriageLines(raw, 2)
        assertEquals(listOf("NOW", "LATER"), out)
    }

    @Test
    fun parseOnDeviceOrderedTriageLines_acceptsPunctuationAfterToken() {
        val raw = """
            NOW.
            LATER,
            SKIP。
        """.trimIndent()
        val out = parseOnDeviceOrderedTriageLines(raw, 3)
        assertEquals(listOf("NOW", "LATER", "SKIP"), out)
    }

    @Test
    fun parseOnDeviceOrderedTriageLines_acceptsNumberedLines() {
        val raw = """
            1. NOW
            2) LATER
            （3）SKIP
        """.trimIndent()
        val out = parseOnDeviceOrderedTriageLines(raw, 3)
        assertEquals(listOf("NOW", "LATER", "SKIP"), out)
    }

    @Test
    fun parseOnDeviceTriageJsonArray_acceptsStrictArray() {
        val raw = """["NOW","LATER","SKIP"]"""
        val out = parseOnDeviceTriageJsonArray(raw, 3)
        assertEquals(listOf("NOW", "LATER", "SKIP"), out)
    }

    @Test
    fun parseOnDeviceTriageJsonArray_rejectsWrongLength() {
        assertNull(parseOnDeviceTriageJsonArray("""["NOW","LATER"]""", 3))
    }

    @Test
    fun parseOnDeviceInboxTriageAssignments_readsCloudHeapLines() {
        val raw = """
            0|NOW|evt-a|人形机器人格斗
            1|LATER|evt-a|人形机器人格斗
            2|SKIP||
        """.trimIndent()
        val out = parseOnDeviceInboxTriageAssignments(raw, 3)
        assertEquals(3, out?.size)
        assertEquals("NOW", out!![0].bucket)
        assertEquals("evt-a", out[0].heapId)
        assertEquals("人形机器人格斗", out[0].heapTitle)
        assertEquals(null, out[2].heapId)
    }

    @Test
    fun parseOnDeviceInboxTriageAssignments_fallsBackToJsonBuckets() {
        val out = parseOnDeviceInboxTriageAssignments("""["NOW","SKIP"]""", 2)
        assertEquals(listOf("NOW", "SKIP"), out?.map { it.bucket })
        assertEquals(null, out!![0].heapId)
    }

    @Test
    fun onDevicePrompt_sharesCloudTopicClusterRules() {
        val items = List(2) { i ->
            FeedItem("t$i", "https://x/$i", "d", "2025-01-01", "源")
        }
        val prompt = buildOnDeviceInboxTriageBatchUserPrompt(
            batchItems = items,
            followBlock = "",
            affinityByLink = emptyMap(),
            buildSnippet = { it.description },
        )
        val cloud = inboxTriageSharedClassificationAndHeapPreamble(2)
        assertEquals(true, prompt.contains(cloud))
        assertEquals(true, prompt.contains("0|源|t0|"))
        assertEquals(true, prompt.contains("索引|类别|堆名"))
        assertEquals(false, prompt.contains("堆id|堆名"))
        assertEquals(false, prompt.contains("索引|类别|堆id|堆名"))
        assertEquals(false, prompt.contains("只能抄这些堆id"))
    }

    @Test
    fun onDevicePrompt_withTopicCatalog_requiresHeapIdColumn() {
        val items = List(2) { i ->
            FeedItem("t$i", "https://x/$i", "d", "2025-01-01", "源")
        }
        val prompt = buildOnDeviceInboxTriageBatchUserPrompt(
            batchItems = items,
            followBlock = "",
            affinityByLink = emptyMap(),
            buildSnippet = { it.description },
            topicCatalog = listOf(InboxTriageTopicEntry("fed-cut", "美联储降息")),
        )
        assertEquals(true, prompt.contains("索引|类别|堆名"))
        assertEquals(true, prompt.contains("美联储降息"))
        assertEquals(true, prompt.contains("建议专题名"))
        assertEquals(false, prompt.contains("索引|类别|堆id|堆名"))
        assertEquals(false, prompt.contains("只能抄这些堆id"))
        assertEquals(false, prompt.lineSequence().any { it.trim() == "1|LATER|" })
    }

    @Test
    fun parseOnDeviceInboxTriageAssignments_keepsHeapFieldsWhenJsonAlsoPresent() {
        val raw = """
            0|NOW|美联储降息
            1|LATER|美联储降息
            ["NOW","LATER"]
        """.trimIndent()
        val out = parseOnDeviceInboxTriageAssignments(raw, 2)
        assertEquals(2, out?.size)
        assertEquals("NOW", out!![0].bucket)
        assertEquals("美联储降息", out[0].heapTitle ?: out[0].heapId)
        assertEquals("美联储降息", out[1].heapTitle ?: out[1].heapId)
    }

    @Test
    fun parseOnDeviceInboxTriageModelOutput_prefersJsonThenLines() {
        val jsonFirst = """["LATER","SKIP"] trailing noise"""
        assertEquals(listOf("LATER", "SKIP"), parseOnDeviceInboxTriageModelOutput(jsonFirst, 2))
        val linesOnly = "NOW\nSKIP"
        assertEquals(listOf("NOW", "SKIP"), parseOnDeviceInboxTriageModelOutput(linesOnly, 2))
    }

    @Test
    fun extractBracketJsonArraySubstring_handlesQuotesInStrings() {
        val raw = """prefix ["NOW","LATER"] suffix"""
        assertEquals("""["NOW","LATER"]""", extractBracketJsonArraySubstring(raw))
    }

    @Test
    fun heuristicBucketByGlobalIndexForBatch_partitionsBatch() {
        val items = List(6) { i ->
            FeedItem(
                title = "t$i",
                link = "https://e$i",
                description = "",
                pubDate = "",
                source = "s",
            )
        }
        val compact = items
        val global = listOf(0, 1, 2, 3, 4, 5)
        val followSlice = FollowMatchSlice(
            topicFollowCount = 0,
            tagFollowCount = 0,
            topicNamesForMatch = emptySet(),
            tagsForMatch = emptySet(),
        )
        val map = heuristicBucketByGlobalIndexForBatch(
            compact = compact,
            globalIndices = global,
            followSlice = followSlice,
            notInterestedLinks = emptySet(),
            affinityByLink = emptyMap(),
        )
        assertEquals(6, map.size)
        for (i in 0..4) assertEquals("NOW", map[i])
        assertEquals("LATER", map[5])
    }

    @Test
    fun filterAffinityAppendix_keepsOnlyBatchIndices() {
        val appendix = """
            【语义软权重（样本数已满足最低要求）：下列索引与下方资讯行一一对应，为与「不感兴趣」已向量化样本的最高余弦相似度（0-1）。规则：弱信号。】
            - 索引 1：与不感兴趣(已向量化)样本最高余弦相似度约 0.88
            - 索引 99：与不感兴趣(已向量化)样本最高余弦相似度约 0.90
        """.trimIndent()
        val f = filterAffinityAppendixLinesForBatchIndices(appendix, setOf(99))
        assertNotNull(f)
        assertEquals(true, f.contains("索引 99"))
        assertEquals(false, f.contains("索引 1"))
    }
}

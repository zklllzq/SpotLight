package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inboxtriage.CLOUD_INBOX_TRIAGE_BATCH_SIZE
import com.xmankevin.lightspot.data.llm.inboxtriage.CLOUD_INBOX_TRIAGE_PARALLELISM
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageTopicEntry
import com.xmankevin.lightspot.data.llm.inboxtriage.ONDEVICE_INBOX_TRIAGE_BATCH_SIZE
import com.xmankevin.lightspot.data.llm.inboxtriage.assembleInboxTriageHeapRecordsFromCatalog
import com.xmankevin.lightspot.data.llm.inboxtriage.buildCloudInboxTriageBatchUserPrompt
import com.xmankevin.lightspot.data.llm.inboxtriage.buildCloudInboxTriageFormatRepairUserPrompt
import com.xmankevin.lightspot.data.llm.inboxtriage.looksLikeCloudTriageDigestOrNonFormat
import com.xmankevin.lightspot.data.llm.inboxtriage.parseCloudInboxTriageAssignmentsByIndex
import com.xmankevin.lightspot.data.llm.inboxtriage.parseCloudInboxTriageByIndex
import com.xmankevin.lightspot.data.llm.inboxtriage.remapLocalTriageByIndexToGlobal
import com.xmankevin.lightspot.data.llm.inboxtriage.shouldRetryCloudInboxTriageForFormat
class InboxTriageCloudParseTest {

    @Test
    fun parse_strictLines_succeeds() {
        val raw = """
            0|NOW
            1|LATER
            2|SKIP
        """.trimIndent()
        val map = parseCloudInboxTriageByIndex(raw, 3)
        assertEquals(mapOf(0 to "NOW", 1 to "LATER", 2 to "SKIP"), map)
    }

    @Test
    fun parse_chineseBucket_viaLoose() {
        val raw = "0|现在读\n1|稍后阅读\n2|可跳过"
        val map = parseCloudInboxTriageByIndex(raw, 3)
        assertEquals("NOW", map[0])
        assertEquals("LATER", map[1])
        assertEquals("SKIP", map[2])
    }

    @Test
    fun parse_bulletDigest_yieldsEmpty() {
        val raw = """
            • 华为乾崑智驾与鸿蒙座舱总搭载量将突破200万
            • Anthropic计划几周内召开IPO投资者会议
            • 全球首个人形机器人自由格斗联赛在深圳揭幕
        """.trimIndent()
        assertTrue(parseCloudInboxTriageByIndex(raw, 226).isEmpty())
        assertTrue(looksLikeCloudTriageDigestOrNonFormat(raw))
        assertTrue(shouldRetryCloudInboxTriageForFormat(raw, emptyMap(), 226))
        assertFalse(shouldRetryCloudInboxTriageForFormat("", emptyMap(), 80))
        assertFalse(shouldRetryCloudInboxTriageForFormat("   \n", emptyMap(), 80))
    }

    @Test
    fun shouldRetry_falseWhenCoverageAdequate() {
        val byIndex = (0 until 80).associateWith { if (it % 3 == 0) "NOW" else "LATER" }
        assertFalse(shouldRetryCloudInboxTriageForFormat("0|NOW\n1|LATER", byIndex, 100))
    }

    @Test
    fun repairPrompt_forbidsBulletsAndRequiresExactLines() {
        val items = listOf(
            FeedItem("标题A", "https://a", "摘要", "2025-01-01", "源"),
            FeedItem("标题B", "https://b", "摘要", "2025-01-01", "源"),
        )
        val prompt = buildCloudInboxTriageFormatRepairUserPrompt(
            compact = items,
            previousRawHead = "• 无效要点",
            buildSnippet = { it.description },
        )
        assertTrue(prompt.contains("恰好 2 行"))
        assertTrue(prompt.contains("禁止：新闻要点"))
        assertTrue(prompt.contains("0|源|标题A|"))
        assertFalse(prompt.contains("ANOMALY_ALERT: kind"))
    }

    @Test
    fun assembleHeapRecords_groupsSameHeapId() {
        val items = listOf(
            FeedItem("A", "https://a", "d", "2025-01-01", "源"),
            FeedItem("B", "https://b", "d", "2025-01-01", "源"),
            FeedItem("C", "https://c", "d", "2025-01-01", "源"),
        )
        val records = assembleInboxTriageHeapRecordsFromCatalog(
            items = items,
            bucketByIndex = mapOf(0 to "NOW", 1 to "LATER", 2 to "SKIP"),
            heapIdByIndex = mapOf(0 to "evt-a", 1 to "evt-a"),
            catalog = listOf(InboxTriageTopicEntry("evt-a", "议题甲")),
        )
        assertEquals(1, records.size)
        assertEquals("evt-a", records.single().heapId)
        assertEquals(listOf("https://a", "https://b"), records.single().members.map { it.link })
    }

    @Test
    fun remapLocalToGlobal_mapsBatchOffsets() {
        val local = mapOf(0 to "NOW", 1 to "SKIP", 2 to "LATER")
        val globalIndices = listOf(24, 25, 26)
        assertEquals(
            mapOf(24 to "NOW", 25 to "SKIP", 26 to "LATER"),
            remapLocalTriageByIndexToGlobal(local, globalIndices),
        )
    }

    @Test
    fun cloudBatchSize_isEightyWithFiveWayParallel() {
        assertEquals(80, CLOUD_INBOX_TRIAGE_BATCH_SIZE)
        assertEquals(5, CLOUD_INBOX_TRIAGE_PARALLELISM)
        assertEquals(60_000L, DEEPSEEK_CLOUD_CALL_TIMEOUT_MS)
        assertEquals(24, ONDEVICE_INBOX_TRIAGE_BATCH_SIZE)
    }

    @Test
    fun parse_legacyIndexBucketOnly_hasNoHeapIdOrTitle() {
        val raw = """
            0|NOW
            1|LATER
            2|SKIP
        """.trimIndent()
        val assignments = parseCloudInboxTriageAssignmentsByIndex(raw, 3)
        assertEquals(3, assignments.size)
        assignments.values.forEach { row ->
            assertEquals(null, row.heapId)
            assertEquals(null, row.heapTitle)
        }
    }

    @Test
    fun parse_samePassHeapFields_assignsHeapIdAndTitle() {
        val raw = """
            0|NOW|evt-huawei|华为智驾搭载量突破
            1|LATER|evt-huawei|华为智驾搭载量突破
            2|SKIP||
        """.trimIndent()
        val assignments = parseCloudInboxTriageAssignmentsByIndex(raw, 3)
        assertEquals("NOW", assignments.getValue(0).bucket)
        assertEquals("evt-huawei", assignments.getValue(0).heapId)
        assertEquals("华为智驾搭载量突破", assignments.getValue(0).heapTitle)
        assertEquals("evt-huawei", assignments.getValue(1).heapId)
        assertEquals(null, assignments.getValue(2).heapId)
        assertEquals(null, assignments.getValue(2).heapTitle)
    }

    @Test
    fun parse_titleOnlyHeapField_derivesSharedHeapId() {
        val raw = """
            0|NOW||人形机器人格斗联赛
            1|SKIP||人形机器人格斗联赛
        """.trimIndent()
        val assignments = parseCloudInboxTriageAssignmentsByIndex(raw, 2)
        val id0 = assignments.getValue(0).heapId
        val id1 = assignments.getValue(1).heapId
        assertEquals("人形机器人格斗联赛", assignments.getValue(0).heapTitle)
        assertEquals(id0, id1)
        assertTrue(id0 != null && id0.isNotBlank())
    }

    @Test
    fun batchPrompt_usesLocalIndicesAndExactLineCount() {
        val items = List(3) { i ->
            FeedItem("t$i", "https://x/$i", "d", "2025-01-01", "源")
        }
        val prompt = buildCloudInboxTriageBatchUserPrompt(
            batchItems = items,
            followBlock = "",
            affinityByLink = emptyMap(),
            buildSnippet = { it.description },
        )
        assertTrue(prompt.contains("恰好 3 行"))
        assertTrue(prompt.contains("0|源|t0|"))
        assertTrue(prompt.contains("2|源|t2|"))
        assertTrue(prompt.contains("索引|类别|堆名"))
        assertFalse(prompt.contains("堆id|堆名"))
        assertFalse(prompt.contains("专题提炼"))
        assertFalse(prompt.contains("ANOMALY_ALERT"))
        assertFalse(prompt.contains("只能抄这些堆id"))
        assertFalse(prompt.lineSequence().any { it.trim() == "1|LATER|" })
    }

    @Test
    fun batchPrompt_withTopicCatalog_requiresHeapIdColumn() {
        val items = List(2) { i ->
            FeedItem("t$i", "https://x/$i", "d", "2025-01-01", "源")
        }
        val prompt = buildCloudInboxTriageBatchUserPrompt(
            batchItems = items,
            followBlock = "",
            affinityByLink = emptyMap(),
            buildSnippet = { it.description },
            topicCatalog = listOf(InboxTriageTopicEntry("fed-cut", "美联储降息")),
        )
        assertTrue(prompt.contains("索引|类别|堆名"))
        assertTrue(prompt.contains("美联储降息"))
        assertTrue(prompt.contains("建议专题名"))
        assertTrue(prompt.contains("第三列优先抄建议堆名"))
        assertTrue(prompt.contains("禁止给每一条另起堆名"))
        assertFalse(prompt.contains("第三列必须写该条自己的短专名"))
        assertFalse(prompt.contains("禁止新开"))
        assertFalse(prompt.contains("索引|类别|堆id|堆名"))
        assertFalse(prompt.lineSequence().any { it.trim() == "1|LATER|" || it.trim() == "2|SKIP|" })
    }

    @Test
    fun parse_markdownDashThreeColumn_keepsHeapTitle() {
        val raw = """
            - 0|NOW|华为三折叠
            • 1|SKIP|苹果iPhone
        """.trimIndent()
        val assignments = parseCloudInboxTriageAssignmentsByIndex(raw, 2)
        assertEquals("NOW", assignments.getValue(0).bucket)
        assertEquals("华为三折叠", assignments.getValue(0).heapTitle)
        assertEquals("SKIP", assignments.getValue(1).bucket)
        assertEquals("苹果iPhone", assignments.getValue(1).heapTitle)
    }

    @Test
    fun repairPrompt_includesCatalogAndForbidsPocketStuffing() {
        val items = listOf(
            FeedItem("标题A", "https://a", "摘要", "2025-01-01", "源"),
            FeedItem("标题B", "https://b", "摘要", "2025-01-01", "源"),
        )
        val prompt = buildCloudInboxTriageFormatRepairUserPrompt(
            compact = items,
            previousRawHead = "• 无效要点",
            buildSnippet = { it.description },
            suggestedCatalog = listOf(InboxTriageTopicEntry("fold", "华为三折叠")),
        )
        assertTrue(prompt.contains("华为三折叠"))
        assertTrue(prompt.contains("禁止把无关资讯塞进最近口袋"))
        assertTrue(prompt.contains("Mate XT 2 不得离开华为三折叠"))
        assertTrue(prompt.contains("对不上且不是多篇同一新事件则留空"))
        assertFalse(prompt.contains("第三列必须是不超过12字的短专名"))
    }

    @Test
    fun batchPrompt_doesNotAskModelForAnomalyAlerts() {
        val items = listOf(
            FeedItem("标题A", "https://a", "摘要", "2025-01-01", "源"),
        )
        val prompt = buildCloudInboxTriageBatchUserPrompt(
            batchItems = items,
            followBlock = "",
            affinityByLink = emptyMap(),
            buildSnippet = { it.description },
        )
        assertFalse(prompt.contains("ANOMALY_ALERT"))
        assertFalse(prompt.contains("近 7 日统计摘要"))
        assertTrue(prompt.contains("索引|类别|堆名"))
    }
}

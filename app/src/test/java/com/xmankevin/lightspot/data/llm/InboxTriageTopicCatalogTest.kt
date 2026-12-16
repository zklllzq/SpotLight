package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inboxtriage.CLOUD_TOPIC_CATALOG_CHUNK_SIZE
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageAssignment
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageHeapTitleMaxChars
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageMinNamedHeapMembers
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageNovelHeapMinMembers
import com.xmankevin.lightspot.data.llm.inboxtriage.InboxTriageTopicEntry
import com.xmankevin.lightspot.data.llm.inboxtriage.assembleInboxTriageHeapRecordsFromCatalog
import com.xmankevin.lightspot.data.llm.inboxtriage.buildCloudInboxTriageBatchUserPrompt
import com.xmankevin.lightspot.data.llm.inboxtriage.buildInboxTriageTopicCatalogMergeUserPrompt
import com.xmankevin.lightspot.data.llm.inboxtriage.buildInboxTriageTopicCatalogUserPrompt
import com.xmankevin.lightspot.data.llm.inboxtriage.capInboxTriageTopicCatalog
import com.xmankevin.lightspot.data.llm.inboxtriage.collapseInboxTriageTopicCatalog
import com.xmankevin.lightspot.data.llm.inboxtriage.finalizeInboxTriageTopicCatalog
import com.xmankevin.lightspot.data.llm.inboxtriage.heapIdsFromInboxTriageAssignments
import com.xmankevin.lightspot.data.llm.inboxtriage.inboxTriageCatalogGlobalCap
import com.xmankevin.lightspot.data.llm.inboxtriage.inboxTriageCatalogTargetSize
import com.xmankevin.lightspot.data.llm.inboxtriage.matchInboxTriageCatalogToken
import com.xmankevin.lightspot.data.llm.inboxtriage.materializeInboxTriageHeapsFromAssignments
import com.xmankevin.lightspot.data.llm.inboxtriage.overlayInboxTriageLocalCatalogAssignments
import com.xmankevin.lightspot.data.llm.inboxtriage.parseInboxTriageTopicCatalog
import com.xmankevin.lightspot.data.llm.inboxtriage.resolveInboxTriageHeapEntry
import com.xmankevin.lightspot.data.llm.inboxtriage.seedTopicCatalogFromFollowedTitles
import com.xmankevin.lightspot.data.llm.inboxtriage.seedTopicCatalogFromMergeRules
import com.xmankevin.lightspot.data.llm.inboxtriage.unionInboxTriageTopicCatalog
class InboxTriageTopicCatalogTest {

    private val testNowMs = 1_740_960_000_000L

    private fun item(
        link: String,
        title: String,
        description: String = title,
        pubOffsetMs: Long = -3_600_000L,
    ) = FeedItem(
        title = title,
        link = link,
        description = description,
        pubDate = epochMillisToRfc822PubDate(testNowMs + pubOffsetMs),
        source = "S",
    )

    @Test
    fun catalogPrompt_usesTitles_coversAllClusterableEvents() {
        val items = listOf(item("https://a", "标题甲", "RSS摘要甲"))
        val prompt = buildInboxTriageTopicCatalogUserPrompt(items)
        assertTrue(prompt.contains("本批每一条资讯都要考虑"))
        assertTrue(prompt.contains("只根据标题列出专题目录"))
        assertTrue(prompt.contains("不要阅读正文"))
        assertTrue(prompt.contains("0|标题甲"))
        assertFalse(prompt.contains("0|标题甲|RSS摘要甲"))
        assertTrue(prompt.contains("堆id|堆名"))
        assertTrue(prompt.contains("不要做 NOW/LATER/SKIP"))
        assertFalse(prompt.contains("索引|类别"))
        assertFalse(prompt.contains("目录宜少"))
        assertTrue(prompt.contains("大约 ${inboxTriageCatalogTargetSize(1)} 个专题"))
        assertTrue(prompt.contains("不超过${InboxTriageHeapTitleMaxChars}个汉字"))
        assertTrue(prompt.contains("事件短语"))
        assertTrue(prompt.contains("禁止只写一个人名或一个词"))
        assertTrue(prompt.contains("禁止只列两三个大口袋"))
        assertTrue(prompt.contains("禁止只编篇数最多的旧连载而把新事件漏掉"))
        assertFalse(prompt.contains("禁止把过期旧闻、连载旧稿列成专题"))
    }

    @Test
    fun catalogPrompt_reusesSeedTitles() {
        val prompt = buildInboxTriageTopicCatalogUserPrompt(
            items = listOf(item("https://a", "标题")),
            seedCatalog = listOf(InboxTriageTopicEntry("fed-cut", "美联储降息")),
        )
        assertTrue(prompt.contains("美联储降息"))
        assertTrue(prompt.contains("已有专题优先抄同一堆名"))
    }

    @Test
    fun parseCatalog_skipsBucketLines() {
        val raw = """
            fed-cut|美联储降息
            0|NOW
            zelensky|泽连斯基访美
        """.trimIndent()
        val catalog = parseInboxTriageTopicCatalog(raw)
        assertEquals(listOf("fed-cut", "zelensky"), catalog.map { it.heapId })
    }

    @Test
    fun parseCatalog_numericId_usesTitleSlug() {
        val catalog = parseInboxTriageTopicCatalog(
            """
            1|美联储降息
            0|NOW
            泽连斯基访美
            """.trimIndent(),
        )
        assertEquals(listOf("t-美联储降息", "t-泽连斯基访美"), catalog.map { it.heapId })
        assertEquals(listOf("美联储降息", "泽连斯基访美"), catalog.map { it.title })
    }

    @Test
    fun resolveHeapEntry_acceptsIdOrTitle_andKeepsUnknownShortName() {
        val catalog = listOf(
            InboxTriageTopicEntry("fed-cut", "美联储降息"),
            InboxTriageTopicEntry("zelensky", "泽连斯基访美"),
        )
        assertEquals("fed-cut", resolveInboxTriageHeapEntry("fed-cut", "fed-cut", catalog)?.heapId)
        assertEquals("zelensky", resolveInboxTriageHeapEntry(null, "泽连斯基访美", catalog)?.heapId)
        assertEquals("t-人形机器人格斗", resolveInboxTriageHeapEntry(null, "人形机器人格斗", catalog)?.heapId)
        assertNull(resolveInboxTriageHeapEntry(null, "", catalog)?.heapId)
    }

    @Test
    fun assemble_keepsOneArticleNamedHeaps() {
        val items = listOf(
            item("https://a", "A"),
            item("https://b", "B"),
            item("https://c", "C"),
            item("https://d", "D"),
        )
        val catalog = listOf(
            InboxTriageTopicEntry("big", "大专题"),
            InboxTriageTopicEntry("tiny", "碎专题"),
        )
        val records = assembleInboxTriageHeapRecordsFromCatalog(
            items = items,
            bucketByIndex = mapOf(0 to "NOW", 1 to "LATER", 2 to "SKIP", 3 to "NOW"),
            heapIdByIndex = mapOf(0 to "big", 1 to "big", 2 to "big", 3 to "tiny"),
            catalog = catalog,
        )
        assertEquals(2, records.size)
        val byId = records.associateBy { it.heapId }
        assertEquals(listOf("https://a", "https://b", "https://c"), byId.getValue("big").members.map { it.link })
        assertEquals(listOf("https://d"), byId.getValue("tiny").members.map { it.link })
    }

    @Test
    fun heapIdsFromAssignments_fallsBackToTitleWhenIdIsNumeric() {
        val catalog = listOf(InboxTriageTopicEntry("t-美联储降息", "美联储降息"))
        val mapped = heapIdsFromInboxTriageAssignments(
            mapOf(0 to InboxTriageAssignment("NOW", "1", "美联储降息")),
            catalog,
        )
        assertEquals("t-美联储降息", mapped[0])
    }

    @Test
    fun unionCatalog_keepsSeedId_skipsDuplicateTitle() {
        val seed = listOf(InboxTriageTopicEntry("old", "美联储降息"))
        val incoming = listOf(
            InboxTriageTopicEntry("new", "美联储降息"),
            InboxTriageTopicEntry("other", "泽连斯基访美"),
        )
        val union = unionInboxTriageTopicCatalog(seed, incoming)
        assertEquals(listOf("old", "other"), union.map { it.heapId })
    }

    @Test
    fun catalogTarget_scalesWithItemCount_andNeverTwoPockets() {
        assertEquals(5, inboxTriageCatalogTargetSize(12))
        assertEquals(48, inboxTriageCatalogTargetSize(800))
        assertEquals(8, inboxTriageCatalogGlobalCap(12))
        assertEquals(80, inboxTriageCatalogGlobalCap(800))
        val target = inboxTriageCatalogTargetSize(800)
        val cap = inboxTriageCatalogGlobalCap(800)
        val hi = (target + 8).coerceAtMost(cap)
        assertTrue(hi > 24)
    }

    @Test
    fun parseCatalog_rejectsLongHeadlineAndCoarseBuckets() {
        val catalog = parseInboxTriageTopicCatalog(
            """
            fed-cut|美联储宣布超预期降息并发表长篇讲话
            ok|美联储降息
            tech|科技
            finance|财经
            """.trimIndent(),
        )
        assertEquals(listOf("ok"), catalog.map { it.heapId })
        assertEquals("美联储降息", catalog.single().title)
    }

    @Test
    fun parseCatalog_rejectsBareNameAndSingleWord() {
        val catalog = parseInboxTriageTopicCatalog(
            """
            musk|马斯克
            chip|芯片
            brand|华为
            openai|OpenAI
            name|泽连斯基
            visit|泽连斯基访美
            cut|美联储降息
            fold|华为三折叠
            """.trimIndent(),
        )
        assertEquals(listOf("泽连斯基访美", "美联储降息", "华为三折叠"), catalog.map { it.title })
    }

    @Test
    fun collapseCatalog_keepsDistinctNames_doesNotPrefixMerge() {
        val collapsed = collapseInboxTriageTopicCatalog(
            listOf(
                InboxTriageTopicEntry("long", "美联储降息决议"),
                InboxTriageTopicEntry("short", "美联储降息"),
            ),
        )
        assertEquals(listOf("美联储降息决议", "美联储降息"), collapsed.map { it.title })
    }

    @Test
    fun matchCatalog_longestPrefix_mapsLongTokenToShortTitle() {
        val catalog = listOf(
            InboxTriageTopicEntry("fed", "美联储"),
            InboxTriageTopicEntry("fed-cut", "美联储降息"),
        )
        assertEquals("fed-cut", matchInboxTriageCatalogToken("美联储降息决议通过", catalog))
        assertEquals("fed-cut", matchInboxTriageCatalogToken("fed-cut", catalog))
    }

    @Test
    fun matchCatalog_lcpAlignsMidInsertedChars_withoutBrandOnlyPrefix() {
        val catalog = listOf(
            InboxTriageTopicEntry("pengcheng", "小米澎程上海首批交付"),
            InboxTriageTopicEntry("fold", "华为三折叠"),
            InboxTriageTopicEntry("pad", "华为MatePad"),
        )
        assertEquals("pengcheng", matchInboxTriageCatalogToken("小米澎程上海交付", catalog))
        assertEquals("fold", matchInboxTriageCatalogToken("华为三折叠发货", catalog))
        assertEquals("pad", matchInboxTriageCatalogToken("华为MatePad", catalog))
        assertEquals(null, matchInboxTriageCatalogToken("华为MatePad", listOf(InboxTriageTopicEntry("fold", "华为三折叠"))))
    }

    @Test
    fun parseCatalog_rejectsCoarsePhrasesAndTruncation() {
        val catalog = parseInboxTriageTopicCatalog(
            """
            a|多家厂商发布新品
            b|电视销量疲软背景下
            c|华为三折叠
            """.trimIndent(),
        )
        assertEquals(listOf("华为三折叠"), catalog.map { it.title })
    }

    @Test
    fun mergePrompt_asksForCap_notTwoPockets() {
        val prompt = buildInboxTriageTopicCatalogMergeUserPrompt(
            parts = listOf(
                listOf(InboxTriageTopicEntry("a", "美联储降息")),
                listOf(InboxTriageTopicEntry("b", "泽连斯基访美")),
            ),
            itemCount = 120,
        )
        assertTrue(prompt.contains("大约 ${inboxTriageCatalogGlobalCap(120)} 个"))
        assertTrue(prompt.contains("禁止压成两三个大类"))
        assertTrue(prompt.contains("不超过${InboxTriageHeapTitleMaxChars}个汉字"))
    }

    @Test
    fun finalizeCatalog_collapsesThenCaps() {
        val parts = listOf(
            listOf(
                InboxTriageTopicEntry("a", "美联储降息"),
                InboxTriageTopicEntry("b", "美联储降息决议"),
            ),
            listOf(InboxTriageTopicEntry("c", "泽连斯基访美")),
        )
        val out = finalizeInboxTriageTopicCatalog(emptyList(), parts, itemCount = 120)
        assertEquals(listOf("美联储降息", "美联储降息决议", "泽连斯基访美"), out.map { it.title })
    }

    @Test
    fun materialize_openLabels_keepsTwoArticleHeaps() {
        val items = listOf(
            item("https://a", "A"),
            item("https://b", "B"),
            item("https://c", "C"),
            item("https://d", "D"),
            item("https://e", "E"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = mapOf(0 to "NOW", 1 to "LATER", 2 to "SKIP", 3 to "NOW", 4 to "LATER"),
            assignments = mapOf(
                0 to InboxTriageAssignment("NOW", null, "美联储降息"),
                1 to InboxTriageAssignment("LATER", null, "美联储降息"),
                2 to InboxTriageAssignment("SKIP", null, "美联储降息"),
                3 to InboxTriageAssignment("NOW", null, "碎专题开庭"),
                4 to InboxTriageAssignment("LATER", null, "碎专题开庭"),
            ),
            seedCatalog = emptyList(),
        )
        assertEquals(2, records.size)
        val byTitle = records.associateBy { it.title }
        assertEquals(3, byTitle.getValue("美联储降息").members.size)
        assertEquals(2, byTitle.getValue("碎专题开庭").members.size)
    }

    @Test
    fun materialize_catalogSingleArticleHeaps_areKept() {
        val items = listOf(
            item("https://a", "美联储宣布降息"),
            item("https://b", "泽连斯基抵达华盛顿"),
            item("https://c", "人形机器人深圳开打"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = mapOf(0 to "NOW", 1 to "LATER", 2 to "SKIP"),
            assignments = mapOf(
                0 to InboxTriageAssignment("NOW", null, "美联储降息"),
                1 to InboxTriageAssignment("LATER", null, "泽连斯基访美"),
                2 to InboxTriageAssignment("SKIP", null, "人形机器人格斗"),
            ),
            seedCatalog = listOf(
                InboxTriageTopicEntry("fed", "美联储降息"),
                InboxTriageTopicEntry("zelensky", "泽连斯基访美"),
                InboxTriageTopicEntry("robot", "人形机器人格斗"),
            ),
        )
        assertEquals(3, records.size)
        assertEquals(setOf("美联储降息", "泽连斯基访美", "人形机器人格斗"), records.map { it.title }.toSet())
        assertTrue(records.all { it.members.size == 1 })
    }

    @Test
    fun materialize_blankHeapTitle_staysOutOfNamedHeaps() {
        val items = listOf(
            item("https://a", "美联储宣布降息"),
            item("https://b", "泽连斯基抵达华盛顿"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = mapOf(0 to "NOW", 1 to "LATER"),
            assignments = mapOf(
                0 to InboxTriageAssignment("NOW", null, "美联储降息"),
                1 to InboxTriageAssignment("LATER", null, null),
            ),
            seedCatalog = listOf(InboxTriageTopicEntry("fed", "美联储降息")),
        )
        assertEquals(1, records.size)
        assertEquals("美联储降息", records.single().title)
        assertEquals(listOf("https://a"), records.single().members.map { it.link })
    }

    @Test
    fun materialize_iphoneDoesNotEnterHuaweiFold_andMateXtJoins() {
        val items = listOf(
            item("https://iphone", "苹果iPhone 18 Pro预售火爆，官网崩溃"),
            item("https://xt1", "华为发布Mate XT 2三折叠手机及麒麟芯片"),
            item("https://xt2", "华为Mate XT 2三折叠开启预约"),
            item("https://xt3", "华为三折叠首销：Mate XT 2 发货"),
            item("https://xt4", "余承东官宣华为三折叠发布会"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = (0..4).associateWith { "NOW" },
            assignments = mapOf(
                0 to InboxTriageAssignment("NOW", null, "华为三折叠"),
                1 to InboxTriageAssignment("NOW", null, "MateXT2影像"),
                2 to InboxTriageAssignment("NOW", null, "MateXT2"),
                3 to InboxTriageAssignment("NOW", null, "华为三折叠发货"),
                4 to InboxTriageAssignment("NOW", null, "华为三折叠"),
            ),
            seedCatalog = listOf(InboxTriageTopicEntry("fold", "华为三折叠")),
        )
        assertEquals(1, records.size)
        assertEquals("华为三折叠", records.single().title)
        val links = records.single().members.map { it.link }
        assertFalse(links.contains("https://iphone"))
        assertTrue(links.containsAll(listOf("https://xt1", "https://xt2", "https://xt3", "https://xt4")))
    }

    @Test
    fun materialize_localCatalogOverlay_groupsByTitle_andStripsBrandConflict() {
        val items = listOf(
            item("https://iphone", "苹果iPhone 18 Pro预售火爆，官网崩溃"),
            item("https://xt1", "华为发布Mate XT 2三折叠手机及麒麟芯片"),
            item("https://xt2", "华为Mate XT 2三折叠开启预约"),
            item("https://xt3", "华为三折叠首销：Mate XT 2 发货"),
            item("https://xt4", "余承东官宣华为三折叠发布会"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = (0..4).associateWith { "LATER" },
            assignments = mapOf(
                0 to InboxTriageAssignment("NOW", null, "华为三折叠"),
                1 to InboxTriageAssignment("LATER", null, "独立名甲"),
                2 to InboxTriageAssignment("LATER", null, "独立名乙"),
                3 to InboxTriageAssignment("LATER", null, "独立名丙"),
                4 to InboxTriageAssignment("LATER", null, "独立名丁"),
            ),
            seedCatalog = listOf(InboxTriageTopicEntry("fold", "华为三折叠")),
        )
        assertEquals(1, records.size)
        assertEquals("华为三折叠", records.single().title)
        val links = records.single().members.map { it.link }
        assertFalse(links.contains("https://iphone"))
        assertTrue(links.containsAll(listOf("https://xt1", "https://xt2", "https://xt3", "https://xt4")))
    }

    @Test
    fun materialize_emptyAssignments_overlayCatalogStillGroupsByTitle() {
        val items = listOf(
            item("https://iphone", "苹果iPhone 18 Pro预售火爆，官网崩溃"),
            item("https://xt1", "华为发布Mate XT 2三折叠手机及麒麟芯片"),
            item("https://xt2", "华为Mate XT 2三折叠开启预约"),
            item("https://xt3", "华为三折叠首销：Mate XT 2 发货"),
            item("https://xt4", "余承东官宣华为三折叠发布会"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = (0..4).associateWith { "LATER" },
            assignments = emptyMap(),
            seedCatalog = listOf(InboxTriageTopicEntry("fold", "华为三折叠")),
        )
        assertEquals(1, records.size)
        assertEquals("华为三折叠", records.single().title)
        val links = records.single().members.map { it.link }
        assertFalse(links.contains("https://iphone"))
        assertTrue(links.containsAll(listOf("https://xt1", "https://xt2", "https://xt3", "https://xt4")))
    }

    @Test
    fun catalogChunk_staysOneShot_notHundredSixty() {
        assertEquals(2000, CLOUD_TOPIC_CATALOG_CHUNK_SIZE)
        assertEquals(1, InboxTriageMinNamedHeapMembers)
        assertEquals(2, InboxTriageNovelHeapMinMembers)
    }

    @Test
    fun materialize_olderSameNameCluster_isStillANamedTopic() {
        val items = listOf(
            item("https://old-a", "旧闻连载甲", pubOffsetMs = -5 * 24L * 60 * 60 * 1000L),
            item("https://old-b", "旧闻连载乙", pubOffsetMs = -5 * 24L * 60 * 60 * 1000L),
            item("https://old-c", "旧闻连载丙", pubOffsetMs = -5 * 24L * 60 * 60 * 1000L),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = mapOf(0 to "NOW", 1 to "LATER", 2 to "SKIP"),
            assignments = mapOf(
                0 to InboxTriageAssignment("NOW", null, "过期连载"),
                1 to InboxTriageAssignment("LATER", null, "过期连载"),
                2 to InboxTriageAssignment("SKIP", null, "过期连载"),
            ),
            seedCatalog = emptyList(),
        )
        assertEquals(1, records.size)
        assertEquals("过期连载", records.single().title)
        assertEquals(3, records.single().members.size)
    }

    @Test
    fun capCatalog_keepsLiveEventAheadOfOlderHighCountNames() {
        val oldItems = (1..12).map { i ->
            item(
                link = "https://old/$i",
                title = "过期专题${i}续报",
                pubOffsetMs = -5 * 24L * 60 * 60 * 1000L,
            )
        }
        val liveItems = listOf(
            item("https://n1", "今日突发案现场", pubOffsetMs = -3_600_000L),
            item("https://n2", "今日突发案进展", pubOffsetMs = -3_600_000L),
            item("https://n3", "今日突发案通报", pubOffsetMs = -3_600_000L),
        )
        val entries = (1..12).map { i ->
            InboxTriageTopicEntry("old$i", "过期专题$i")
        } + InboxTriageTopicEntry("live", "今日突发案")
        val capped = capInboxTriageTopicCatalog(
            entries = entries,
            cap = 8,
            items = oldItems + liveItems,
        )
        assertEquals(8, capped.size)
        assertEquals("今日突发案", capped.first().title)
        assertTrue(capped.any { it.title == "今日突发案" })
    }

    @Test
    fun catalogPrompt_coversLiveAndOlderClusters() {
        val prompt = buildInboxTriageTopicCatalogUserPrompt(listOf(item("https://a", "标题")))
        assertTrue(prompt.contains("目录必须同时覆盖"))
        assertTrue(prompt.contains("禁止因为稿件较早就不编"))
    }

    @Test
    fun batchPrompt_neverShowsEmptyHeapColumnExample() {
        val items = List(3) { i -> item("https://x/$i", "t$i") }
        val prompt = buildCloudInboxTriageBatchUserPrompt(
            batchItems = items,
            followBlock = "",
            affinityByLink = emptyMap(),
            buildSnippet = { it.description },
        )
        assertTrue(prompt.contains("索引|类别|堆名"))
        assertFalse(prompt.lineSequence().any { it.trim() == "1|LATER|" || it.trim() == "2|SKIP|" })
        assertFalse(prompt.contains("只能抄这些堆id"))
        assertFalse(prompt.contains("索引|类别|堆id|堆名"))
    }

    @Test
    fun materialize_manyUnrelatedSingletonNames_finishesInSeconds() {
        val items = (0 until 400).map { i ->
            val a = ('甲'.code + (i / 22)).toChar()
            val b = ('子'.code + (i % 22)).toChar()
            item("https://u/$i", "${a}${b}独立续报$i")
        }
        val assignments = items.indices.associateWith { i ->
            val a = ('甲'.code + (i / 22)).toChar()
            val b = ('子'.code + (i % 22)).toChar()
            InboxTriageAssignment("LATER", null, "${a}${b}专名")
        }
        val started = System.nanoTime()
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = items.indices.associateWith { "LATER" },
            assignments = assignments,
            seedCatalog = emptyList(),
        )
        val elapsedMs = (System.nanoTime() - started) / 1_000_000L
        assertTrue("elapsedMs=$elapsedMs", elapsedMs < 5_000)
        assertTrue(records.all { it.members.size >= InboxTriageNovelHeapMinMembers })
        assertEquals(0, records.count { it.members.size == 1 })
    }

    @Test
    fun materialize_abortThrowsCancellation() {
        val items = List(8) { i -> item("https://a/$i", "美联储降息续报$i") }
        try {
            materializeInboxTriageHeapsFromAssignments(
                items = items,
                bucketByIndex = items.indices.associateWith { "LATER" },
                assignments = items.indices.associateWith {
                    InboxTriageAssignment("LATER", null, "美联储降息")
                },
                seedCatalog = listOf(InboxTriageTopicEntry("fed", "美联储降息")),
                shouldAbort = { true },
            )
            org.junit.Assert.fail("expected CancellationException")
        } catch (_: kotlinx.coroutines.CancellationException) {
        }
    }

    @Test
    fun overlay_prefersFollowedCatalogOverExistingHeap() {
        val item = item("https://xt", "华为发布三折叠手机今晚开售")
        val followed = listOf(InboxTriageTopicEntry("huawei-fold", "三折叠手机"))
        val existing = listOf(InboxTriageTopicEntry("huawei-launch", "华为发布"))
        val out = overlayInboxTriageLocalCatalogAssignments(
            items = listOf(item),
            catalog = existing,
            assignments = mapOf(0 to InboxTriageAssignment("NOW", "huawei-launch", "华为发布")),
            priorityCatalog = followed,
        )
        assertEquals("huawei-fold", out.getValue(0).heapId)
        assertEquals("三折叠手机", out.getValue(0).heapTitle)
    }

    @Test
    fun seedFollowedTitles_keepsLongNameAndReusesExistingHeapId() {
        val followed = seedTopicCatalogFromFollowedTitles(
            titles = setOf("这是一个超过十二个汉字的已关注专题名"),
            existingHeaps = listOf(
                InboxTriageHeapRecord(
                    heapId = "keep-id",
                    title = "这是一个超过十二个汉字的已关注专题名",
                    members = emptyList(),
                ),
            ),
        )
        assertEquals(1, followed.size)
        assertEquals("keep-id", followed.single().heapId)
        assertEquals("这是一个超过十二个汉字的已关注专题名", followed.single().title)
    }

    @Test
    fun catalogPrompt_listsFollowedTitlesFirst() {
        val prompt = buildInboxTriageTopicCatalogUserPrompt(
            items = listOf(item("https://a", "标题甲")),
            seedCatalog = listOf(InboxTriageTopicEntry("chip", "芯片出口")),
            followedCatalog = listOf(InboxTriageTopicEntry("fold", "华为三折叠")),
        )
        assertTrue(prompt.contains("已关注专题必须优先命中这些堆名"))
        assertTrue(prompt.contains("华为三折叠"))
        assertTrue(prompt.contains("已有专题优先抄同一堆名"))
        assertTrue(prompt.contains("芯片出口"))
        assertTrue(prompt.indexOf("华为三折叠") < prompt.indexOf("芯片出口"))
    }

    @Test
    fun materialize_dropsNovelSingleton_keepsCatalogAndFollowedSingle() {
        val items = listOf(
            item("https://fed", "美联储宣布降息25个基点"),
            item("https://weather", "北京今日晴转多云气温回升"),
            item("https://fold", "华为发布Mate XT 2三折叠手机"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = items.indices.associateWith { "LATER" },
            assignments = mapOf(
                0 to InboxTriageAssignment("LATER", null, "美联储降息"),
                1 to InboxTriageAssignment("LATER", null, "北京天气"),
                2 to InboxTriageAssignment("LATER", null, "余承东专访"),
            ),
            seedCatalog = listOf(InboxTriageTopicEntry("fed", "美联储降息")),
            followedCatalog = listOf(InboxTriageTopicEntry("fold", "华为三折叠")),
        )
        assertEquals(setOf("美联储降息", "华为三折叠"), records.map { it.title }.toSet())
        assertEquals(1, records.first { it.title == "美联储降息" }.members.size)
        assertEquals(1, records.first { it.title == "华为三折叠" }.members.size)
        assertFalse(records.any { it.title == "北京天气" || it.title == "余承东专访" })
    }

    @Test
    fun materialize_novelSharedName_becomesNamedHeap() {
        val items = listOf(
            item("https://a", "某公司年报营收超预期"),
            item("https://b", "某公司年报净利润翻倍"),
            item("https://c", "北京今日晴转多云"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = items.indices.associateWith { "LATER" },
            assignments = mapOf(
                0 to InboxTriageAssignment("LATER", null, "年报披露"),
                1 to InboxTriageAssignment("LATER", null, "年报披露"),
                2 to InboxTriageAssignment("LATER", null, "北京天气"),
            ),
            seedCatalog = emptyList(),
        )
        assertEquals(1, records.size)
        assertEquals("年报披露", records.single().title)
        assertEquals(2, records.single().members.size)
        assertFalse(records.single().members.any { it.link == "https://c" })
    }

    @Test
    fun fullRerun_mergeRuleGroupsSeedCatalog_keepRuleIds_soMergeStillApplies() {
        val rule = com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule(
            sourceCatalogId = "huawei-zj",
            targetCatalogId = "huawei-car",
            sourceTitle = "华为智驾",
            targetTitle = "华为汽车",
        )
        val seed = seedTopicCatalogFromMergeRules(
            listOf(rule, com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule("legacy-a", "legacy-b")),
        )
        assertEquals(
            listOf(InboxTriageTopicEntry("huawei-zj", "华为智驾"), InboxTriageTopicEntry("huawei-car", "华为汽车")),
            seed,
        )
        val items = listOf(
            item("https://zj", "华为智驾新版本推送"),
            item("https://car", "华为汽车销量创新高"),
        )
        val records = materializeInboxTriageHeapsFromAssignments(
            items = items,
            bucketByIndex = mapOf(0 to "NOW", 1 to "LATER"),
            assignments = mapOf(
                0 to InboxTriageAssignment("NOW", null, "华为智驾"),
                1 to InboxTriageAssignment("LATER", null, "华为汽车"),
            ),
            seedCatalog = seed,
        )
        assertEquals(setOf("huawei-zj", "huawei-car"), records.map { it.heapId }.toSet())
        val merged = com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
            .applyMergesToRecords(records, listOf(rule))
        assertEquals(listOf("huawei-car"), merged.map { it.heapId })
        assertEquals(setOf("https://zj", "https://car"), merged.single().members.map { it.link }.toSet())
    }
}

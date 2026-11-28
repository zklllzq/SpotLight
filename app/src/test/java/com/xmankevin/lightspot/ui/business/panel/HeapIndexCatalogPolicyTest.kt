package com.xmankevin.lightspot.ui.business.panel

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeapIndexCatalogPolicyTest {
    @Test
    fun sections_sortFollowedAndOthersByTitle_anomalyStaysFirst() {
        val items = listOf(
            entry("b", "北京", followed = true),
            entry("a", "安徽", followed = true),
            entry("z", "上海"),
            entry("y", "广州"),
            entry("an", "异常骤增", anomaly = true),
        )
        val sections = HeapIndexCatalogPolicy.sections(items)
        assertEquals(listOf("an"), sections.anomaly.map { it.heapId })
        assertEquals(listOf("a", "b"), sections.followed.map { it.heapId })
        assertEquals(listOf("y", "z"), sections.others.map { it.heapId })
    }

    @Test
    fun renameDialogInitialTitle_usesMergeSourceThenMoveSource() {
        val items = listOf(
            entry("src", "华为三折叠屏"),
            entry("other", "别的组"),
        )
        assertEquals(
            "华为三折叠屏",
            HeapIndexCatalogPolicy.renameDialogInitialTitle(items, "src", null),
        )
        assertEquals(
            "华为三折叠屏",
            HeapIndexCatalogPolicy.renameDialogInitialTitle(items, null, "src"),
        )
        assertEquals(
            "华为三折叠屏",
            HeapIndexCatalogPolicy.renameDialogInitialTitle(items, "src", "other"),
        )
        assertEquals("", HeapIndexCatalogPolicy.renameDialogInitialTitle(items, null, null))
        assertEquals("", HeapIndexCatalogPolicy.renameDialogInitialTitle(items, "missing", null))
    }

    @Test
    fun sectionTags_arePanelGroupLabels_notHeapTitles() {
        val tags = HeapIndexCatalogPolicy.sectionTags(
            followedCount = 2,
            othersCount = 1,
            mergeCount = 1,
            ignoreCount = 1,
        )
        assertEquals(
            listOf("已关注", "其他议题", "合并规则", "已忽略的骤增话题"),
            tags.map { it.label },
        )
        assertEquals(
            listOf(
                HeapIndexCatalogPolicy.SECTION_FOLLOWED,
                HeapIndexCatalogPolicy.SECTION_OTHERS,
                HeapIndexCatalogPolicy.SECTION_MERGE,
                HeapIndexCatalogPolicy.SECTION_IGNORE,
            ),
            tags.map { it.id },
        )
        assertEquals(
            listOf("已关注"),
            HeapIndexCatalogPolicy.sectionTags(followedCount = 1, othersCount = 0, mergeCount = 0, ignoreCount = 0)
                .map { it.label },
        )
    }

    @Test
    fun sectionTags_actionCatalogHidesMergeAndIgnoredSurge() {
        val tags = HeapIndexCatalogPolicy.sectionTags(
            followedCount = 1,
            othersCount = 1,
            mergeCount = 2,
            ignoreCount = 3,
            includeMaintenance = false,
        )
        assertEquals(listOf("已关注", "其他议题"), tags.map { it.label })
    }

    @Test
    fun panel_filterTagsUseSectionLabels() {
        val src = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/business/panel/HeapIndexPanelContent.kt",
        ).readCode()
        assertTrue(src.hasCode("UnifiedTopBarFilterTagRow"))
        assertTrue(src.hasCode("label = \"全部\""))
        assertTrue(src.hasCode("HeapIndexCatalogPolicy.sectionTags("))
        assertTrue(src.hasCode("label = tag.label"))
        assertFalse(src.hasCode("label = entry.title"))
        val all = src.indexOf("label = \"全部\"")
        val section = src.indexOf("label = tag.label")
        assertTrue(all in 0 until section)
    }

    @Test
    fun catalogOrder_mergesChineseIntoLetters_chineseBeforeEnglish_thenDigitsAndSymbols() {
        val titles = listOf("Apple", "北京", "啊", "10", "#标签", "apricot", "安徽", "上海", "Zebra")
        val ordered = HeapIndexCatalogPolicy.sortedByCatalogTitle(titles) { it }
        assertEquals(
            listOf("啊", "安徽", "Apple", "apricot", "北京", "上海", "Zebra", "10", "#标签"),
            ordered,
        )
    }

    @Test
    fun letterGroups_splitOthersByInitial_andKeepOneFilterTag() {
        val items = listOf(
            entry("a", "啊"),
            entry("ap", "Apple"),
            entry("bj", "北京"),
            entry("n", "10"),
            entry("sym", "#号"),
            entry("f", "安徽", followed = true),
        )
        val sections = HeapIndexCatalogPolicy.sections(items)
        val groups = HeapIndexCatalogPolicy.letterGroups(sections.others)
        assertEquals(listOf("A", "B", "digit", "symbol"), groups.map { it.id })
        assertEquals(listOf("A", "B", "数字", "符号"), groups.map { it.label })
        assertEquals(listOf("a", "ap"), groups.first().entries.map { it.heapId })
        assertEquals(listOf("f"), sections.followed.map { it.heapId })
        assertEquals(
            listOf("已关注", "其他议题"),
            HeapIndexCatalogPolicy.sectionTags(
                followedCount = sections.followed.size,
                othersCount = sections.others.size,
                mergeCount = 0,
                ignoreCount = 0,
            ).map { it.label },
        )
        assertEquals("header_heap_index_letter_A", HeapIndexCatalogPolicy.letterHeaderKey("A"))
    }

    @Test
    fun mergeAndIgnoredGroups_useTheSameOrder() {
        val rules = listOf(
            InboxTriageHeapMergeRule("bj", "sh", "北京", "上海"),
            InboxTriageHeapMergeRule("ap", "ah", "Apple", "安徽"),
            InboxTriageHeapMergeRule("a", "bj", "啊", "北京"),
        )
        val orderedRules = HeapIndexCatalogPolicy.sortedByCatalogTitles(rules) { rule ->
            listOf(rule.sourceTitle, rule.targetTitle)
        }
        assertEquals(listOf("a", "ap", "bj"), orderedRules.map { it.sourceCatalogId })
        val ignored = HeapIndexCatalogPolicy.sortedByCatalogTitle(
            listOf("上海", "Apple", "啊", "2", "*"),
        ) { it }
        assertEquals(listOf("啊", "Apple", "上海", "2", "*"), ignored)
    }

    @Test
    fun letterJump_landsWhenHeaderIsAtContentTop_orListCannotScrollFurther() {
        assertTrue(heapIndexLetterJumpLanded(4, 0, true, 4, true))
        assertTrue(heapIndexLetterJumpLanded(4, 1, true, 4, true))
        assertFalse(heapIndexLetterJumpLanded(4, 24, true, 4, true))
        assertFalse(heapIndexLetterJumpLanded(3, 0, true, 4, false))
        assertTrue(heapIndexLetterJumpLanded(8, 40, false, 10, true))
        assertFalse(heapIndexLetterJumpLanded(8, 40, true, 10, true))
    }

    @Test
    fun letterColumns_followContentWidth_andKeepCellFromStretching() {
        val cell = 72
        val gap = 8
        assertEquals(3, heapIndexLetterColumnCount(264, cell, gap))
        assertEquals(6, heapIndexLetterColumnCount(512, cell, gap))
        assertEquals(2, heapIndexLetterColumnCount(160, cell, gap))
        assertEquals(1, heapIndexLetterColumnCount(40, cell, gap))
    }

    private fun entry(
        id: String,
        title: String,
        followed: Boolean = false,
        anomaly: Boolean = false,
    ) = HomeHeapIndexEntry(
        heapId = id,
        title = title,
        count = 1,
        isAnomaly = anomaly,
        isFollowed = followed,
    )
}

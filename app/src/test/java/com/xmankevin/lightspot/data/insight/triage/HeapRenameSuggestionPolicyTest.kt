package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeapRenameSuggestionPolicyTest {
    @Test
    fun article_keepsTriageHitsAndTitleWords_marksExistingGroups_dropsCurrentName() {
        val suggestions = HeapRenameSuggestionPolicy.forArticle(
            articleTitle = "华为发布三折叠 Mate XT 2 售价公布",
            currentHeapTitle = "华为三折叠",
            existingGroupTitles = listOf("华为三折叠", "Mate XT", "苹果发布会"),
        )
        val texts = suggestions.map { it.text }
        assertFalse(texts.contains("华为三折叠"))
        assertFalse(texts.contains("苹果发布会"))
        assertTrue(texts.contains("Mate XT"))
        assertTrue(suggestions.first { it.text == "Mate XT" }.existingGroup)
        assertTrue(texts.contains("三折叠"))
        assertFalse(suggestions.first { it.text == "三折叠" }.existingGroup)
        assertTrue(texts.contains("华为"))
        assertTrue(texts.contains("售价") || texts.contains("售价公布"))
        assertTrue(suggestions.size <= HeapRenameSuggestionPolicy.Limit)
        assertFalse(texts.any { it == "为三折" || it == "折叠手" || it == "iPho" || it == "Phon" })
    }

    @Test
    fun article_titleTokenMatchingExistingGroup_usesOfficialNameAndIcon() {
        val suggestions = HeapRenameSuggestionPolicy.forArticle(
            articleTitle = "小米 发布新机",
            currentHeapTitle = "未分类",
            existingGroupTitles = listOf("小米"),
        )
        val xiaomi = suggestions.first { it.text == "小米" }
        assertTrue(xiaomi.existingGroup)
        assertFalse(suggestions.any { it.text == "未分类" })
        assertFalse(suggestions.any { it.text == "发布" })
    }

    @Test
    fun article_capsAtTen_keepsEarlierTitleWords() {
        val title = "甲乙 丙丁 戊己 庚辛 壬癸 子丑 寅卯 辰巳 午未 申酉 戌亥"
        val suggestions = HeapRenameSuggestionPolicy.forArticle(
            articleTitle = title,
            currentHeapTitle = "其它",
            existingGroupTitles = emptyList(),
        )
        assertEquals(HeapRenameSuggestionPolicy.Limit, suggestions.size)
        assertEquals("甲乙", suggestions.first().text)
        assertFalse(suggestions.any { it.text == "戌亥" })
    }

    @Test
    fun article_dropsNamesLongerThanUserLimit() {
        val huge = "甲".repeat(33)
        val suggestions = HeapRenameSuggestionPolicy.forArticle(
            articleTitle = huge,
            currentHeapTitle = "其它",
            existingGroupTitles = listOf(huge),
        )
        assertFalse(suggestions.any { it.text == huge })
    }

    @Test
    fun group_ranksByHowManyMembersHit_omitsTitleOnlyWords() {
        val suggestions = HeapRenameSuggestionPolicy.forGroup(
            memberTitles = listOf(
                "华为三折叠开启预订",
                "三折叠销量创新高",
                "余承东谈三折叠",
                "本地天气预报",
            ),
            currentHeapTitle = "华为三折叠",
            existingGroupTitles = listOf("华为三折叠", "Mate XT"),
        )
        val texts = suggestions.map { it.text }
        assertEquals("三折叠", texts.first())
        assertFalse(texts.contains("华为三折叠"))
        assertTrue(texts.contains("余承东"))
        assertTrue(texts.contains("华为"))
        assertTrue(suggestions.size > 3)
    }

    @Test
    fun article_longTitle_keepsWholeWordsNotSlices() {
        val suggestions = HeapRenameSuggestionPolicy.forArticle(
            articleTitle = "华为三折叠手机今日开售 iPhone Pro 售价公布",
            currentHeapTitle = "其它",
            existingGroupTitles = emptyList(),
        )
        val texts = suggestions.map { it.text }
        assertTrue(suggestions.size > 3)
        assertTrue(suggestions.size <= HeapRenameSuggestionPolicy.Limit)
        assertTrue(texts.contains("华为"))
        assertTrue(texts.contains("iPhone"))
        assertTrue(texts.contains("开售"))
        assertFalse(texts.any { it == "为三折" || it == "折叠手" || it == "机今日" || it == "iPho" || it == "Phon" || it == "hone" })
        assertFalse(texts.contains("Pro"))
    }

    @Test
    fun group_sameWordInOneTitle_countsOnce() {
        val suggestions = HeapRenameSuggestionPolicy.forGroup(
            memberTitles = listOf(
                "华为三折叠手机今日发布",
                "全新 Mate XT 开售",
            ),
            currentHeapTitle = "华为三折叠手机",
            existingGroupTitles = listOf("三折叠手机", "Mate XT"),
        )
        assertEquals("Mate XT", suggestions.first().text)
        assertTrue(suggestions.first().existingGroup)
    }

    @Test
    fun visibleGroup_skipsAnomalyAndBlocksAnomalyTitles() {
        val item = FeedItem(
            title = "突发：某地连降暴雨",
            link = "https://example.test/a",
            description = "",
            pubDate = "",
            source = "",
        )
        val anomaly = HomeTopicVisibleHeap(
            heapId = "anomaly_1",
            title = "突发：某地连降暴雨",
            articles = listOf(
                HomeTopicHeapArticle(item, "NOW", InboxTriageHeapBucketRank.NOW),
            ),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
        )
        val named = HomeTopicVisibleHeap(
            heapId = "fold",
            title = "华为三折叠",
            articles = listOf(
                HomeTopicHeapArticle(
                    item.copy(title = "华为三折叠开启预订", link = "https://example.test/b"),
                    "NOW",
                    InboxTriageHeapBucketRank.NOW,
                ),
            ),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        assertTrue(HeapRenameSuggestionPolicy.forVisibleGroup(listOf(anomaly, named), anomaly.heapId).isEmpty())
        val namedSuggestions = HeapRenameSuggestionPolicy.forVisibleGroup(listOf(anomaly, named), named.heapId)
        assertFalse(namedSuggestions.any { it.text == anomaly.title })
        assertTrue(namedSuggestions.any { it.text == "三折叠" })
    }

    @Test
    fun visibleArticle_readsTitleFromTheSourceHeap() {
        val item = FeedItem(
            title = "华为三折叠开启预订",
            link = "https://example.test/b",
            description = "",
            pubDate = "",
            source = "",
        )
        val named = HomeTopicVisibleHeap(
            heapId = "fold",
            title = "华为三折叠",
            articles = listOf(HomeTopicHeapArticle(item, "NOW", InboxTriageHeapBucketRank.NOW)),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )
        val suggestions = HeapRenameSuggestionPolicy.forVisibleArticle(
            heaps = listOf(named),
            heapId = named.heapId,
            link = item.link,
        )
        assertTrue(suggestions.any { it.text == "三折叠" })
        assertFalse(suggestions.any { it.text == "华为三折叠" })
    }

    @Test
    fun emptyArticle_hasNoSuggestions() {
        assertTrue(
            HeapRenameSuggestionPolicy.forArticle(
                articleTitle = "   ",
                currentHeapTitle = "华为三折叠",
                existingGroupTitles = listOf("Mate XT"),
            ).isEmpty(),
        )
        assertTrue(
            HeapRenameSuggestionPolicy.forGroup(
                memberTitles = emptyList(),
                currentHeapTitle = "华为三折叠",
                existingGroupTitles = listOf("Mate XT"),
            ).isEmpty(),
        )
    }
}

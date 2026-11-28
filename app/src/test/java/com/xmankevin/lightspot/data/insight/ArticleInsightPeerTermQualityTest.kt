package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.article.isLowSpecificityInsightTerm
import com.xmankevin.lightspot.data.insight.article.isStrongEnoughArticleInsightPeer
import com.xmankevin.lightspot.data.insight.article.isUnusableInsightComparisonSignal
import com.xmankevin.lightspot.data.insight.article.shouldSuppressChangeSummaryCrossBrand
class ArticleInsightPeerTermQualityTest {

    @Test
    fun lowSpecificityTerms_filtered() {
        assertTrue(isLowSpecificityInsightTerm("科技"))
        assertTrue(isLowSpecificityInsightTerm("公司"))
        assertTrue(isLowSpecificityInsightTerm("AI"))
        assertFalse(isLowSpecificityInsightTerm("英伟达"))
        assertFalse(isLowSpecificityInsightTerm("OpenAI"))
    }

    @Test
    fun broadFollowOnly_requiresStrongLexicalOverlap() {
        assertFalse(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = listOf("科技", "美国"),
                specificSharedTerms = emptyList(),
                favoriteTagHitsFiltered = emptyList(),
                isFavoriteCandidate = false,
            )
        )
        assertFalse(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = listOf("科技", "美国"),
                specificSharedTerms = listOf("英伟达", "上市"),
                favoriteTagHitsFiltered = emptyList(),
                isFavoriteCandidate = false,
            )
        )
        assertTrue(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = listOf("科技", "美国"),
                specificSharedTerms = listOf("英伟达推理", "推理芯片"),
                favoriteTagHitsFiltered = emptyList(),
                isFavoriteCandidate = false,
            )
        )
    }

    @Test
    fun substantiveFollow_requiresTwoHitsOrStrongSpecOrLongTopic() {
        assertFalse(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = listOf("英伟达"),
                specificSharedTerms = emptyList(),
                favoriteTagHitsFiltered = emptyList(),
                isFavoriteCandidate = false,
            )
        )
        assertTrue(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = listOf("英伟达", "推理芯片"),
                specificSharedTerms = emptyList(),
                favoriteTagHitsFiltered = emptyList(),
                isFavoriteCandidate = false,
            )
        )
        assertTrue(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = listOf("英伟达"),
                specificSharedTerms = listOf("推理芯片"),
                favoriteTagHitsFiltered = emptyList(),
                isFavoriteCandidate = false,
            )
        )
        assertTrue(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = listOf("OpenAI推理业务线"),
                specificSharedTerms = emptyList(),
                favoriteTagHitsFiltered = emptyList(),
                isFavoriteCandidate = false,
            )
        )
    }

    @Test
    fun favoriteCandidate_requiresTwoTagsOrLongTagPlusEvidence() {
        assertFalse(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = emptyList(),
                specificSharedTerms = emptyList(),
                favoriteTagHitsFiltered = listOf("奥迪"),
                isFavoriteCandidate = true,
            )
        )
        assertTrue(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = emptyList(),
                specificSharedTerms = emptyList(),
                favoriteTagHitsFiltered = listOf("奥迪", "新能源"),
                isFavoriteCandidate = true,
            )
        )
        assertTrue(
            isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = false,
                sharedFollowHitsAll = emptyList(),
                specificSharedTerms = listOf("奥迪A6L"),
                favoriteTagHitsFiltered = listOf("奥迪"),
                isFavoriteCandidate = true,
            )
        )
    }

    @Test
    fun unusableComparisonSignals_filterUrlAndDiscourseFragments() {
        assertTrue(isUnusableInsightComparisonSignal("https"))
        assertTrue(isUnusableInsightComparisonSignal("http"))
        assertTrue(isUnusableInsightComparisonSignal("的说法"))
        assertTrue(isUnusableInsightComparisonSignal("报道称"))
        assertFalse(isUnusableInsightComparisonSignal("英伟达"))
        assertFalse(isUnusableInsightComparisonSignal("臭氧监测"))
    }

    @Test
    fun changeSummaryCrossBrand_suppressesWhenPeerTitleIsDifferentOem() {
        val currentTitle = "一汽奥迪 A6L e-tron 车型 4 月 10 日正式上市：搭载华为乾崑智驾，预售 31.3 万元起"
        val peerTitle = "《别克至境E7 SUV展车已到店》"
        val line = "相比昨天$peerTitle，本文主体为奥迪A6L e-tron，补充了华为智驾、800V平台及具体续航充电信息。"
        assertTrue(shouldSuppressChangeSummaryCrossBrand(currentTitle, "", line))
    }

    @Test
    fun changeSummaryCrossBrand_keepsWhenSameOemInPeerTitle() {
        val currentTitle = "一汽奥迪 A6L e-tron 正式上市"
        val line = "相比《一汽奥迪 Q6 e-tron 海外首发》，本篇聚焦国产长轴距与智驾方案。"
        assertFalse(shouldSuppressChangeSummaryCrossBrand(currentTitle, "奥迪新能源", line))
    }
}

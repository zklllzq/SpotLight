package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfileNiFeatures
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.mergeNiFeaturesForProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.resolveNiFeaturesForProfileRefresh
class AiProfileNiFeaturesMergeTest {

    @Test
    fun incrementalNiRemoval_dropsRemovedSample_keepsOrderOfSurvivors() {
        val previous = AiUserProfile(
            notInterestedThemes = listOf("英伟达芯片", "电动车补贴"),
            notInterestedSampleTitles = listOf("英伟达发布新芯片", "某品牌电动车降价", "地方补贴调整"),
        )
        val fresh = AiProfileNiFeatures(
            themes = listOf("英伟达芯片"),
            sampleTitles = listOf("英伟达发布新芯片"),
        )
        val merged = mergeNiFeaturesForProfileRefresh(
            previous = previous,
            fresh = fresh,
            trigger = AiProfileRefreshTrigger.IncrementalNiRemoval,
        )
        assertEquals(listOf("英伟达发布新芯片"), merged.sampleTitles)
        assertTrue(merged.themes.any { it.contains("英伟达") })
    }

    @Test
    fun incrementalNiConsolidation_appendsNewSampleWithoutReorderingExisting() {
        val previous = AiUserProfile(
            notInterestedThemes = listOf("旧主题A"),
            notInterestedSampleTitles = listOf("旧标题一", "旧标题二"),
        )
        val fresh = AiProfileNiFeatures(
            themes = listOf("旧主题A", "新主题B"),
            sampleTitles = listOf("旧标题二", "旧标题一", "全新标题三"),
        )
        val merged = mergeNiFeaturesForProfileRefresh(
            previous = previous,
            fresh = fresh,
            trigger = AiProfileRefreshTrigger.IncrementalNiConsolidation,
        )
        assertEquals(
            listOf("旧标题一", "旧标题二", "全新标题三"),
            merged.sampleTitles,
        )
    }

    @Test
    fun noPreviousProfile_usesFreshNiFeatures() {
        val fresh = AiProfileNiFeatures(listOf("t"), listOf("标题"))
        assertEquals(
            fresh,
            mergeNiFeaturesForProfileRefresh(
                previous = null,
                fresh = fresh,
                trigger = AiProfileRefreshTrigger.IncrementalNiConsolidation,
            ),
        )
    }

    @Test
    fun fullRefreshTrigger_usesFreshWithoutMerge() {
        val previous = AiUserProfile(
            notInterestedThemes = listOf("应被覆盖"),
            notInterestedSampleTitles = listOf("旧标题"),
        )
        val fresh = AiProfileNiFeatures(listOf("新主题"), listOf("新标题"))
        assertEquals(
            fresh,
            mergeNiFeaturesForProfileRefresh(
                previous = previous,
                fresh = fresh,
                trigger = AiProfileRefreshTrigger.AfterCleanup,
            ),
        )
    }

    @Test
    fun incrementalAfterClassification_preservesPreviousNiFeatures() {
        val previous = AiUserProfile(
            notInterestedThemes = listOf("旧排斥主题"),
            notInterestedSampleTitles = listOf("旧排斥标题"),
        )
        val fresh = AiProfileNiFeatures(listOf("新主题"), listOf("新标题"))
        assertEquals(
            AiProfileNiFeatures(listOf("旧排斥主题"), listOf("旧排斥标题")),
            resolveNiFeaturesForProfileRefresh(
                previous = previous,
                fresh = fresh,
                trigger = AiProfileRefreshTrigger.IncrementalAfterClassification,
                liveLinkCount = 2,
            ),
        )
    }

    @Test
    fun incrementalAfterClassification_clearsNiFeaturesWhenLiveListEmpty() {
        val previous = AiUserProfile(
            notInterestedThemes = listOf("旧排斥主题"),
            notInterestedSampleTitles = listOf("旧排斥标题"),
        )
        val fresh = AiProfileNiFeatures(listOf("新主题"), listOf("新标题"))
        assertEquals(
            AiProfileNiFeatures(emptyList(), emptyList()),
            resolveNiFeaturesForProfileRefresh(
                previous = previous,
                fresh = fresh,
                trigger = AiProfileRefreshTrigger.IncrementalAfterClassification,
                liveLinkCount = 0,
            ),
        )
    }
}

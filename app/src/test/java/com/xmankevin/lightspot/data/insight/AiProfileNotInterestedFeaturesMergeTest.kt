package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfileNiFeatures
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.isNiOnlyIncrementalProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.mergeNiFeaturesPreservingPrevious
class AiProfileNotInterestedFeaturesMergeTest {

    @Test
    fun mergeNiFeaturesPreservingPrevious_keepsOrderAndDropsRemoved() {
        val merged = mergeNiFeaturesPreservingPrevious(
            previousThemes = listOf("旧主题", "移除主题"),
            previousSamples = listOf("旧标题 A", "移除标题"),
            fresh = AiProfileNiFeatures(
                themes = listOf("新主题"),
                sampleTitles = listOf("旧标题 A", "新标题 B"),
            ),
        )
        assertEquals(listOf("新主题"), merged.themes)
        assertEquals(listOf("旧标题 A", "新标题 B"), merged.sampleTitles)
    }

    @Test
    fun isNiOnlyIncrementalProfileRefresh_matchesNiTriggersOnly() {
        assertTrue(isNiOnlyIncrementalProfileRefresh(AiProfileRefreshTrigger.IncrementalNiConsolidation))
        assertTrue(isNiOnlyIncrementalProfileRefresh(AiProfileRefreshTrigger.IncrementalNiRemoval))
        assertFalse(isNiOnlyIncrementalProfileRefresh(AiProfileRefreshTrigger.IncrementalAfterClassification))
    }
}

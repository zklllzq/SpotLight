package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.follow.FollowLayerWriteMode
import com.xmankevin.lightspot.data.insight.follow.buildFollowLayerDiffHint
import com.xmankevin.lightspot.data.insight.follow.resolveFollowLayerWriteMode
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
class FollowLayerSyncTest {

    @Test
    fun resolveFollowLayerWriteMode_niOnly_skipsFollowLayer() {
        assertEquals(
            FollowLayerWriteMode.SkipFollowLayer,
            resolveFollowLayerWriteMode(
                AiProfileRefreshTrigger.IncrementalNiConsolidation,
                AiUserProfile(topFollowTopics = listOf("AI")),
                snapshotUpdatedAtMillis = 100L,
            ),
        )
    }

    @Test
    fun resolveFollowLayerWriteMode_classificationWithinEpsilon_skipsFollowLayer() {
        val previous = AiUserProfile(
            topFollowTopics = listOf("AI"),
            followLayerSyncedAtMillis = 5_000L,
        )
        assertEquals(
            FollowLayerWriteMode.SkipFollowLayer,
            resolveFollowLayerWriteMode(
                AiProfileRefreshTrigger.IncrementalAfterClassification,
                previous,
                snapshotUpdatedAtMillis = 5_500L,
            ),
        )
    }

    @Test
    fun resolveFollowLayerWriteMode_classificationOutsideEpsilon_rewritesFollowLayer() {
        val previous = AiUserProfile(
            topFollowTopics = listOf("AI"),
            followLayerSyncedAtMillis = 1_000L,
        )
        assertEquals(
            FollowLayerWriteMode.RewriteFollowLayer,
            resolveFollowLayerWriteMode(
                AiProfileRefreshTrigger.IncrementalAfterClassification,
                previous,
                snapshotUpdatedAtMillis = 5_000L,
            ),
        )
    }

    @Test
    fun buildFollowLayerDiffHint_listsTopicChanges() {
        val hint = buildFollowLayerDiffHint(
            old = AiUserProfile(topFollowTopics = listOf("旧主题")),
            newTopics = listOf("新主题"),
            newTags = emptyList(),
            newTopicCount = 1,
            newTagCount = 0,
        )
        assertTrue(hint.contains("新增主题"))
        assertTrue(hint.contains("新主题"))
        assertTrue(hint.contains("旧主题"))
    }
}

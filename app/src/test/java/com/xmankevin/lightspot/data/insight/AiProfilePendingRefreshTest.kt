package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfilePendingChanges
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.niMergeTriggerForProfileRefresh
import com.xmankevin.lightspot.data.insight.profile.toPendingDelta
class AiProfilePendingRefreshTest {

    @Test
    fun merge_followAndNi_resolvesToIncrementalFollowAndNi() {
        val merged = AiProfilePendingChanges(favoriteFollow = true)
            .merge(AiProfilePendingChanges(niSide = true, niRemovalOnly = false))
        assertEquals(AiProfileRefreshTrigger.IncrementalFollowAndNi, merged.toTrigger())
    }

    @Test
    fun merge_classificationOnly_preservesNiSkipTrigger() {
        val merged = AiProfilePendingChanges()
            .merge(AiProfileRefreshTrigger.IncrementalAfterClassification.toPendingDelta())
        assertEquals(AiProfileRefreshTrigger.IncrementalAfterClassification, merged.toTrigger())
    }

    @Test
    fun merge_niRemovalAndNiAdd_usesConsolidationTrigger() {
        val merged = AiProfilePendingChanges(niSide = true, niRemovalOnly = true)
            .merge(AiProfilePendingChanges(niSide = true, niRemovalOnly = false))
        assertEquals(AiProfileRefreshTrigger.IncrementalNiConsolidation, merged.toTrigger())
    }

    @Test
    fun merge_fullRebuildOverridesSideFlagsForNextRun() {
        val merged = AiProfilePendingChanges(favoriteFollow = true, niSide = true)
            .merge(AiProfilePendingChanges(fullRebuild = AiProfileRefreshTrigger.ManualRefresh))
        assertEquals(AiProfileRefreshTrigger.ManualRefresh, merged.toTrigger())
        assertTrue(merged.followSide)
        assertTrue(merged.niSide)
    }

    @Test
    fun toPendingDelta_followAndNi_roundTrip() {
        val delta = AiProfileRefreshTrigger.IncrementalFollowAndNi.toPendingDelta()
        assertTrue(delta.followSide || delta.niSide)
        assertEquals(
            AiProfileRefreshTrigger.IncrementalFollowAndNi,
            AiProfilePendingChanges(niSide = true, niRemovalOnly = false)
                .merge(AiProfilePendingChanges(favoriteFollow = true))
                .toTrigger(),
        )
    }

    @Test
    fun niMergeTrigger_followAndNi_mapsToNiConsolidation() {
        assertEquals(
            AiProfileRefreshTrigger.IncrementalNiConsolidation,
            niMergeTriggerForProfileRefresh(AiProfileRefreshTrigger.IncrementalFollowAndNi),
        )
    }

    @Test
    fun emptyPending_returnsNullTrigger() {
        assertNull(AiProfilePendingChanges().toTrigger())
        assertTrue(AiProfilePendingChanges().isEmpty)
    }
}

package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.backgroundPreVecTaskFromKeys
import com.xmankevin.lightspot.data.llm.orchestration.toIdentityKey
import com.xmankevin.lightspot.data.llm.orchestration.toListStructure
import com.xmankevin.lightspot.data.llm.orchestration.toProgressKey
/**
 * 后台预向量化分轨订阅：仅 executedCount 变化时列表骨架与身份键不变，进度键更新。
 */
class BackgroundPreVecLaneDistinctSubscriptionTest {

    private val runningStandard = BackgroundPreVectorizationState.default().standard.copy(
        status = BackgroundPreVectorizationStatus.Running,
        totalCount = 12,
        executedCount = 3,
        totalSumMs = 900L,
    )

    @Test
    fun listStructure_unchanged_whenOnlyExecutedCountChanges() {
        val before = BackgroundPreVectorizationState.default().copy(standard = runningStandard)
        val after = before.copy(
            standard = runningStandard.copy(executedCount = 7, totalSumMs = 2_100L),
        )
        assertEquals(before.toListStructure(), after.toListStructure())
    }

    @Test
    fun progressKey_changes_whenExecutedCountChanges() {
        val before = runningStandard
        val after = runningStandard.copy(executedCount = 7, totalSumMs = 2_100L)
        assertNotEquals(before.toProgressKey(), after.toProgressKey())
    }

    @Test
    fun identityKey_unchanged_whenOnlyExecutedCountChanges() {
        val before = runningStandard
        val after = runningStandard.copy(executedCount = 7, totalSumMs = 2_100L)
        assertEquals(before.toIdentityKey(), after.toIdentityKey())
    }

    @Test
    fun backgroundPreVecTaskFromKeys_mergesIdentityAndProgress() {
        val task = runningStandard.copy(executedCount = 5)
        val merged = backgroundPreVecTaskFromKeys(task.toIdentityKey(), task.toProgressKey())
        assertEquals(task, merged)
    }
}

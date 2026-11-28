package com.xmankevin.lightspot.data.llm.orchestration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
/**
 * 前台 batch slot 的 runPending 统一门面：读写仍落在各能力 DataStore / Scheduler，
 * 调用方与 UI 只认 [ForegroundWorkSlot]，避免每能力一套 key / Flow。
 */
object ForegroundWorkRunPendingStore {
    private val rt get() = ForegroundWorkResumeGraph.require()

    suspend fun markPending(slot: ForegroundWorkSlot) {
        when (slot) {
            ForegroundWorkSlot.HomeInboxTriage ->
                rt.inboxTriageDataStore.setRunPending(true)
            ForegroundWorkSlot.HomeAiInsight ->
                rt.articleInsightDataStore.markAiInsightBatchRunPending()
            ForegroundWorkSlot.HomeAiProfile -> Unit
        }
    }

    suspend fun clearPending(slot: ForegroundWorkSlot) {
        when (slot) {
            ForegroundWorkSlot.HomeInboxTriage ->
                rt.inboxTriageDataStore.setRunPending(false)
            ForegroundWorkSlot.HomeAiInsight ->
                rt.articleInsightDataStore.clearAiInsightBatchRunPending()
            ForegroundWorkSlot.HomeAiProfile -> Unit
        }
    }

    suspend fun isPending(slot: ForegroundWorkSlot): Boolean = when (slot) {
        ForegroundWorkSlot.HomeInboxTriage ->
            rt.inboxTriageDataStore.getRunPending()
        ForegroundWorkSlot.HomeAiInsight ->
            rt.articleInsightDataStore.isAiInsightBatchRunPending()
        ForegroundWorkSlot.HomeAiProfile ->
            rt.isAiProfileSchedulerInitialized() &&
                rt.aiProfileScheduler.hasPendingWork()
    }

    /** 任一首页 batch slot 仍有 runPending（冷启动 LaunchedEffect 订阅）。 */
    fun anyHomeBatchPendingFlow(): Flow<Boolean> {
        val triage = rt.inboxTriageDataStore.runPendingFlow
        val insight = rt.articleInsightDataStore.batchRunPendingFlow
        return combine(triage, insight) { t, i -> t || i }
            .distinctUntilChanged()
    }
}

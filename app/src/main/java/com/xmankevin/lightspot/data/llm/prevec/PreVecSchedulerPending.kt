package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVectorizationHistoryWriter
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor
import com.xmankevin.lightspot.data.llm.orchestration.laneState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationPreparingStallContext
import com.xmankevin.lightspot.data.llm.prevec.formatPreVectorizationPreparingStallLog
import com.xmankevin.lightspot.data.llm.prevec.hasCloudSummaryQueuedForDiagnostics
import com.xmankevin.lightspot.data.llm.isBackgroundPreVectorizationMainLaneNotRunning
import com.xmankevin.lightspot.data.llm.PREVEC_EMBEDDING_DEFER_PAUSED_REASON
import com.xmankevin.lightspot.data.llm.isPreVectorizationEmbeddingDeferPausedReason
import com.xmankevin.lightspot.data.llm.prevec.isPreVectorizationPreparingNotificationSubstate
import com.xmankevin.lightspot.data.llm.preVectorizationCardLabelsFromConfiguredMode
import com.xmankevin.lightspot.data.llm.resolvePreVectorizationNotificationLane
import com.xmankevin.lightspot.data.llm.shouldCancelPreVectorizationNativeFirstProgressStall
import com.xmankevin.lightspot.data.llm.shouldFirePreVectorizationWatchdog
import com.xmankevin.lightspot.data.llm.prevec.shouldLogPreVectorizationPreparingStall
import com.xmankevin.lightspot.data.llm.shouldSkipPreVectorizationWatchdogDuringNativeWork
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.native.MnnEmbeddingNative
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong

internal suspend fun PreVecScheduler.snapshotPendingPreVectorizationWork(
    items: List<FeedItem>? = null,
    bypassEligibilityFilter: Boolean = false,
): PreVecScheduler.PreVecPendingSnapshot? {
    val awaitingEncode = NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization()
    val cached = items ?: stores.feedRepository.getCachedOnly()
    if (cached.isEmpty()) {
        if (awaitingEncode.isNotEmpty()) {
            return PreVecScheduler.PreVecPendingSnapshot(awaitingEncode.size, 0)
        }
        return null
    }
    val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
    val favoriteLinks = stores.favoritesDataStore.getFavoriteLinks()
    val candidates = if (bypassEligibilityFilter) {
        cached.distinctBy { it.link }
    } else {
        eligibleForPreVectorization(cached, favoriteLinks, todayCutoff)
    }
    if (candidates.isEmpty()) {
        if (awaitingEncode.isNotEmpty()) {
            return PreVecScheduler.PreVecPendingSnapshot(awaitingEncode.size, 0)
        }
        return null
    }
    val existingIds = stores.vectorStore.containsIds(candidates.map { it.link }.toSet())
    val niPriorityLinks = niPreVectorizationPriorityLinksSnapshot()
    val effectiveNi = resolveEffectiveNiEncodeLinks(awaitingEncode)
    val niBoost = resolveNiBoostFeedItems(cached, effectiveNi)
    val unvectorizedCount = computeStandardBatchPendingCount(
        candidates = candidates,
        favoriteLinks = favoriteLinks,
        todayCutoff = todayCutoff,
        existingIdsInMainStore = existingIds,
        awaitingEncodeLinks = awaitingEncode,
        niPriorityLinks = niPriorityLinks,
        niBoostItems = niBoost,
        effectiveNiEncodeLinks = effectiveNi,
    )
    val needEnh = computeNeedEnhanceCount(candidates)
    if (unvectorizedCount == 0 && needEnh == 0) return null
    return PreVecScheduler.PreVecPendingSnapshot(unvectorizedCount, needEnh)
}

internal suspend fun PreVecScheduler.publishPreVectorizationPendingUi(snapshot: PreVecScheduler.PreVecPendingSnapshot) {
    if (snapshot.unvectorizedCount > 0) {
        val prevStd = runtime.backgroundPreVectorizationState.value.standard
        notifier.updateBackgroundPreVectorizationState { s ->
            s.copy(
                standard = notifier.scheduleTask(
                    transitionStandardPreVectorTaskToRunning(
                        current = s.standard,
                        prevStatus = prevStd.status,
                        unvectorizedCount = snapshot.unvectorizedCount,
                    ),
                ),
            )
        }
    } else {
        clearPreVectorizationPendingPlaceholderUi()
    }
    if (snapshot.needEnhanceCount > 0) {
        val prevEnh = runtime.backgroundPreVectorizationState.value.enhancement
        val standardStillPending = snapshot.unvectorizedCount > 0
        notifier.updateBackgroundPreVectorizationState { s ->
            val transitioned = if (standardStillPending) {
                transitionEnhancementPreVectorTaskToDeferredPaused(
                    current = s.enhancement,
                    prevStatus = prevEnh.status,
                    needEnhanceCount = snapshot.needEnhanceCount,
                )
            } else {
                transitionEnhancementPreVectorTaskToRunning(
                    current = s.enhancement,
                    prevStatus = prevEnh.status,
                    needEnhanceCount = snapshot.needEnhanceCount,
                )
            }
            s.copy(
                enhancement = notifier.scheduleTask(
                    transitioned,
                    isEnhancementLane = true,
                ),
            )
        }
    }
}

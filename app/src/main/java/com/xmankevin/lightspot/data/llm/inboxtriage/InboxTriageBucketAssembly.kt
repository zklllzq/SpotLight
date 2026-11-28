package com.xmankevin.lightspot.data.llm.inboxtriage

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.InboxTriageNotInterestedAffinity
import com.xmankevin.lightspot.data.insight.triage.OnDeviceTriageRunOutcome
import com.xmankevin.lightspot.data.insight.triage.mergePreSkipIntoSkipBucket
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 端侧分流「索引 → 桶」结果装配：不感兴趣硬置 SKIP、NI 亲和 × 关注分软推、预跳过合并进 SKIP，
 * 产出 [InboxTriageBucketsResult]（heapRecords 由调用方在整理专题后补齐）。渐进回调与终态共用。
 */
internal fun buildInboxTriageBucketsFromByIndexOnDevice(
    byIndex: Map<Int, String>,
    compact: List<FeedItem>,
    preSkipItems: List<FeedItem>,
    notInterestedLinks: Set<String>,
    affinityByLink: Map<String, Float>,
    followCtx: TriageFollowPromptContext?,
    readLaterOrderFromSameRun: List<FeedItem>?,
    onDeviceRunOutcome: OnDeviceTriageRunOutcome?,
    anomalyAlertsFromSameRun: List<AnomalyAlert> = emptyList(),
    assignmentsByIndex: Map<Int, InboxTriageAssignment> = emptyMap(),
): InboxTriageBucketsResult {
    val now = mutableListOf<FeedItem>()
    val later = mutableListOf<FeedItem>()
    val skip = mutableListOf<FeedItem>()
    for (idx in compact.indices) {
        val bucket = byIndex[idx] ?: continue
        var normalizedBucket = bucket
        val item = compact[idx]
        if (item.link in notInterestedLinks) {
            normalizedBucket = "SKIP"
        } else {
            val aff = affinityByLink[item.link]
            val followScore = followCtx?.scoreFeedItem(item) ?: 0
            normalizedBucket = InboxTriageNotInterestedAffinity.applySoftNudgeBucket(
                normalizedBucket,
                aff,
                followScore,
            )
        }
        when (normalizedBucket) {
            "NOW" -> now.add(item)
            "SKIP" -> skip.add(item)
            else -> later.add(item)
        }
    }
    mergePreSkipIntoSkipBucket(skip, preSkipItems)
    return InboxTriageBucketsResult(
        mapOf(
            InboxTriageBucketsResult.BUCKET_NOW to now,
            InboxTriageBucketsResult.BUCKET_LATER to later,
            InboxTriageBucketsResult.BUCKET_SKIP to skip,
        ),
        readLaterOrderFromSameRun = readLaterOrderFromSameRun,
        anomalyAlertsFromSameRun = anomalyAlertsFromSameRun,
        onDeviceRunOutcome = onDeviceRunOutcome,
        heapRecords = emptyList(),
    )
}

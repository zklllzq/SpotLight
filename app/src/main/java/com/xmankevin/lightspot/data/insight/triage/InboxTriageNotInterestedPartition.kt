package com.xmankevin.lightspot.data.insight.triage
import com.xmankevin.lightspot.data.model.FeedItem

/** 块 2：将 NI 链接从模型分类批次中预剥离为硬 SKIP。 */
data class InboxTriageNotInterestedPartition(
    val preSkipItems: List<FeedItem>,
    val toClassifyItems: List<FeedItem>,
)

fun partitionInboxTriageByNotInterested(
    items: List<FeedItem>,
    notInterestedLinks: Set<String>,
): InboxTriageNotInterestedPartition {
    if (notInterestedLinks.isEmpty()) {
        return InboxTriageNotInterestedPartition(emptyList(), items)
    }
    val preSkip = mutableListOf<FeedItem>()
    val toClassify = mutableListOf<FeedItem>()
    for (item in items) {
        if (item.link in notInterestedLinks) {
            preSkip += item
        } else {
            toClassify += item
        }
    }
    return InboxTriageNotInterestedPartition(preSkip, toClassify)
}

fun mergePreSkipIntoSkipBucket(
    skip: MutableList<FeedItem>,
    preSkipItems: List<FeedItem>,
) {
    if (preSkipItems.isEmpty()) return
    val existing = skip.asSequence().map { it.link }.toHashSet()
    for (item in preSkipItems) {
        if (item.link !in existing) {
            skip += item
            existing += item.link
        }
    }
}

fun buildInboxTriageAllPreSkipResult(
    preSkipItems: List<FeedItem>,
    readLaterOrderFromSameRun: List<FeedItem>? = null,
): InboxTriageBucketsResult = InboxTriageBucketsResult(
    buckets = mapOf(
        InboxTriageBucketsResult.BUCKET_NOW to emptyList(),
        InboxTriageBucketsResult.BUCKET_LATER to emptyList(),
        InboxTriageBucketsResult.BUCKET_SKIP to preSkipItems,
    ),
    readLaterOrderFromSameRun = readLaterOrderFromSameRun,
    anomalyAlertsFromSameRun = emptyList(),
)

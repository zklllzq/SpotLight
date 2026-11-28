package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
internal const val NI_CONSOLIDATION_PAUSE_WAIT_PREVEC = "等待预向量化完成"
internal const val NI_CONSOLIDATION_PAUSE_WAIT_LANE = "等待其他后台任务"
/** v14810 QA：AI 搜索（Embedding）能力关闭时 NI 整理不可运行，须显示不可用而非已暂停。 */
internal const val NI_CONSOLIDATION_UNAVAILABLE_CAPABILITY = "需开启 AI 搜索（Embedding）后才能整理"

/** CPU 合并不再受前台预向量化 pause 拦截；仅 awaiting encode 非空时需等待标准 prevec。 */
internal fun canRunNotInterestedCpuConsolidation(awaitingEncodeEmpty: Boolean): Boolean =
    awaitingEncodeEmpty

internal data class NotInterestedConsolidationUiPatch(
    val totalCount: Int,
    val status: BackgroundPreVectorizationStatus,
    val failureReason: String?,
    val resetToDefault: Boolean,
)

internal fun resolveNotInterestedConsolidationUiPatch(
    pending: Boolean,
    scopeCount: Int,
    awaitingEncodeNonEmpty: Boolean,
    mainLaneRunning: Boolean,
    preVectorizationQueuedOrRunning: Boolean,
    capabilityDisabled: Boolean = false,
): NotInterestedConsolidationUiPatch {
    if (!pending) {
        return NotInterestedConsolidationUiPatch(
            totalCount = 0,
            status = BackgroundPreVectorizationStatus.NotStarted,
            failureReason = null,
            resetToDefault = true,
        )
    }
    val total = scopeCount.coerceAtLeast(1)
    // v14810 QA：能力关闭时诚实显示「不可用」，不得显示「已暂停」让用户误以为被前台任务卡住
    if (capabilityDisabled) {
        return NotInterestedConsolidationUiPatch(
            totalCount = total,
            status = BackgroundPreVectorizationStatus.Unavailable,
            failureReason = NI_CONSOLIDATION_UNAVAILABLE_CAPABILITY,
            resetToDefault = false,
        )
    }
    return when {
        awaitingEncodeNonEmpty && (mainLaneRunning || preVectorizationQueuedOrRunning) ->
            NotInterestedConsolidationUiPatch(
                totalCount = total,
                status = BackgroundPreVectorizationStatus.Paused,
                failureReason = NI_CONSOLIDATION_PAUSE_WAIT_LANE,
                resetToDefault = false,
            )
        awaitingEncodeNonEmpty -> NotInterestedConsolidationUiPatch(
            totalCount = total,
            status = BackgroundPreVectorizationStatus.Paused,
            failureReason = NI_CONSOLIDATION_PAUSE_WAIT_PREVEC,
            resetToDefault = false,
        )
        else -> NotInterestedConsolidationUiPatch(
            // v14810 QA：pending 且无待编码、无车道占用时，CPU 合并可直接跑——不得显示「已暂停」
            totalCount = total,
            status = BackgroundPreVectorizationStatus.NotStarted,
            failureReason = null,
            resetToDefault = false,
        )
    }
}

internal fun standardBatchEligibleNarrowed(
    candidates: List<FeedItem>,
    favoriteLinks: Set<String>,
    todayCutoff: Long,
): List<FeedItem> =
    candidates.filter { item ->
        item.link in favoriteLinks || parsePubDateForLabelWithFallback(item.pubDate) >= todayCutoff
    }

internal fun buildNiBoostItems(
    cached: List<FeedItem>,
    awaitingEncodeLinks: Set<String>,
    pinnedFeedItems: Map<String, FeedItem> = emptyMap(),
    resolvedByLink: Map<String, FeedItem> = emptyMap(),
): List<FeedItem> {
    if (awaitingEncodeLinks.isEmpty()) return emptyList()
    val byLink = cached.associateBy { it.link }.toMutableMap()
    pinnedFeedItems.filterKeys { it in awaitingEncodeLinks }.forEach { (link, item) ->
        byLink[link] = item
    }
    resolvedByLink.filterKeys { it in awaitingEncodeLinks }.forEach { (link, item) ->
        byLink[link] = item
    }
    return awaitingEncodeLinks.mapNotNull { byLink[it] }
}

internal fun mergeStandardBatchNarrowed(
    baseNarrowed: List<FeedItem>,
    niBoost: List<FeedItem>,
): List<FeedItem> = (baseNarrowed + niBoost).distinctBy { it.link }

internal fun sortStandardPreVectorizeBatch(
    unvectorized: List<FeedItem>,
    favoriteLinks: Set<String>,
    niPriorityLinks: Set<String>,
    awaitingEncodeLinks: Set<String> = niPriorityLinks,
): List<FeedItem> {
    val niBoostLinks = niPriorityLinks + awaitingEncodeLinks
    return unvectorized.sortedWith(
        compareByDescending<FeedItem> { it.link in favoriteLinks }
            .thenByDescending { it.link in niBoostLinks },
    )
}

internal fun shouldSkipStandardLaneEmptyCandidatesExit(
    candidatesEmpty: Boolean,
    cachedEmpty: Boolean,
    niAwaitingCount: Int,
): Boolean = candidatesEmpty && !cachedEmpty && niAwaitingCount > 0

internal fun effectiveStandardPendingCount(
    computedFromCandidates: Int,
    niAwaitingCount: Int,
): Int = maxOf(computedFromCandidates, niAwaitingCount)

/**
 * 与 [com.xmankevin.lightspot.data.llm.prevec.PreVecLaneExecutor.runStandardBatch] 一致：
 * 仅统计「当天 + 收藏」常规项与 NI 批次可处理条数，避免 pending 含大量旧文导致 Running 后批处理全 null 并静默 reset。
 */
internal fun computeStandardBatchPendingCount(
    candidates: List<FeedItem>,
    favoriteLinks: Set<String>,
    todayCutoff: Long,
    existingIdsInMainStore: Set<String>,
    awaitingEncodeLinks: Set<String>,
    niPriorityLinks: Set<String>,
    niBoostItems: List<FeedItem>,
    effectiveNiEncodeLinks: Set<String>,
): Int {
    val narrowed = standardBatchEligibleNarrowed(candidates, favoriteLinks, todayCutoff)
    val regularUnvectorized = excludeNiPriorityFromRegularUnvectorized(
        narrowed.filter { it.link !in existingIdsInMainStore },
        niPriorityLinks,
    )
    val niUnvectorizedLinks = niBoostItems
        .filter { it.link in effectiveNiEncodeLinks && it.link !in existingIdsInMainStore }
        .map { it.link }
        .toSet()
    val niOrphan = additionalNiSnapshotUnvectorizedCount(
        awaitingEncodeLinks = awaitingEncodeLinks,
        alreadyCountedLinks = regularUnvectorized.map { it.link }.toSet() + niUnvectorizedLinks,
    )
    return regularUnvectorized.size + niUnvectorizedLinks.size + niOrphan
}

internal fun niPriorityAwaitingCount(
    niPriorityLinks: Set<String>,
    awaitingEncodeLinks: Set<String>,
): Int = niPriorityLinks.intersect(awaitingEncodeLinks).size

internal fun additionalNiSnapshotUnvectorizedCount(
    awaitingEncodeLinks: Set<String>,
    alreadyCountedLinks: Set<String>,
): Int = (awaitingEncodeLinks - alreadyCountedLinks).size

internal enum class StandardBatchVectorizationMode {
    /** 仍有 NI awaiting：本批只 encode NI，不混跑当天/收藏常规项 */
    NI_PRIORITY_ONLY,
    /** awaiting 非空但无 FeedItem：暂缓常规批，等待 pin/回查 */
    DEFER_REGULAR_AWAITING_FEED,
    /** 无 NI awaiting：常规当天+收藏批 */
    REGULAR,
}

internal data class StandardBatchVectorizationPlan(
    val mode: StandardBatchVectorizationMode,
    val toVectorize: List<FeedItem>,
    val awaitingEncodeCount: Int,
    val niBoostResolvedCount: Int,
    val niUnvectorizedCount: Int,
    val regularUnvectorizedCount: Int,
)

/** priority 保留至 NI 库已有副本或用户取消标记；不因主库已 encode（常规批抢先）而丢弃。 */
internal fun shouldRetainNiPreVectorizationPriority(
    link: String,
    markedLinks: Set<String>,
    niStoreHasLink: Boolean,
): Boolean = link in markedLinks && !niStoreHasLink

/** 常规批不得 encode 仍挂在 NI priority 上的 link（由 NI-only 批或 sync 处理）。 */
internal fun excludeNiPriorityFromRegularUnvectorized(
    regularUnvectorized: List<FeedItem>,
    niPriorityLinks: Set<String>,
): List<FeedItem> = if (niPriorityLinks.isEmpty()) {
    regularUnvectorized
} else {
    regularUnvectorized.filter { it.link !in niPriorityLinks }
}

/** NI 批次目标 link：priority 与 awaiting 合并，再排除主库已有向量。 */
internal fun resolveNiBatchTargetLinks(
    awaitingEncodeLinks: Set<String>,
    niPriorityLinks: Set<String>,
): Set<String> {
    if (awaitingEncodeLinks.isEmpty() && niPriorityLinks.isEmpty()) return emptySet()
    if (awaitingEncodeLinks.isEmpty()) return niPriorityLinks
    if (niPriorityLinks.isEmpty()) return awaitingEncodeLinks
    val priorityAwaiting = niPriorityLinks.intersect(awaitingEncodeLinks)
    return if (priorityAwaiting.isNotEmpty()) priorityAwaiting else awaitingEncodeLinks + niPriorityLinks
}

internal fun planStandardBatchVectorization(
    regularUnvectorized: List<FeedItem>,
    niBoostItems: List<FeedItem>,
    effectiveNiEncodeLinks: Set<String>,
    favoriteLinks: Set<String>,
    batchLimit: Int,
): StandardBatchVectorizationPlan {
    val niUnvectorized = niBoostItems.filter { it.link in effectiveNiEncodeLinks }.distinctBy { it.link }
    return when {
        effectiveNiEncodeLinks.isNotEmpty() && niUnvectorized.isEmpty() -> {
            // 无法解析 NI FeedItem 时不阻塞常规批（NI 由 resolveNiBoostFeedItems 的 link-only 降级处理）
            val toVectorize = sortStandardPreVectorizeBatch(
                regularUnvectorized,
                favoriteLinks,
                niPriorityLinks = emptySet(),
                awaitingEncodeLinks = emptySet(),
            ).take(batchLimit)
            StandardBatchVectorizationPlan(
                mode = StandardBatchVectorizationMode.REGULAR,
                toVectorize = toVectorize,
                awaitingEncodeCount = effectiveNiEncodeLinks.size,
                niBoostResolvedCount = niBoostItems.size,
                niUnvectorizedCount = 0,
                regularUnvectorizedCount = regularUnvectorized.size,
            )
        }
        niUnvectorized.isNotEmpty() -> {
            val toVectorize = sortStandardPreVectorizeBatch(
                niUnvectorized,
                favoriteLinks,
                niPriorityLinks = effectiveNiEncodeLinks,
                awaitingEncodeLinks = effectiveNiEncodeLinks,
            ).take(batchLimit)
            StandardBatchVectorizationPlan(
                mode = StandardBatchVectorizationMode.NI_PRIORITY_ONLY,
                toVectorize = toVectorize,
                awaitingEncodeCount = effectiveNiEncodeLinks.size,
                niBoostResolvedCount = niBoostItems.size,
                niUnvectorizedCount = niUnvectorized.size,
                regularUnvectorizedCount = regularUnvectorized.size,
            )
        }
        else -> {
            val toVectorize = sortStandardPreVectorizeBatch(
                regularUnvectorized,
                favoriteLinks,
                niPriorityLinks = emptySet(),
                awaitingEncodeLinks = emptySet(),
            ).take(batchLimit)
            StandardBatchVectorizationPlan(
                mode = StandardBatchVectorizationMode.REGULAR,
                toVectorize = toVectorize,
                awaitingEncodeCount = 0,
                niBoostResolvedCount = niBoostItems.size,
                niUnvectorizedCount = 0,
                regularUnvectorizedCount = regularUnvectorized.size,
            )
        }
    }
}

package com.xmankevin.lightspot.ui.business.panel

import android.annotation.SuppressLint
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.components.FollowTagSelectChipGrid
import com.xmankevin.lightspot.ui.components.PagedFlowTagLayout
import com.xmankevin.lightspot.ui.components.UnifiedPanelBody
import com.xmankevin.lightspot.ui.components.UnifiedPanelHeaderBar
import com.xmankevin.lightspot.ui.components.UnifiedPanelScrollMetrics
import com.xmankevin.lightspot.ui.components.rememberUnifiedPanelScrollableMaxHeight
import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import com.xmankevin.lightspot.ui.business.feed.FeedCard
import com.xmankevin.lightspot.ui.screens.buildFollowTopicDisplayCounts
import com.xmankevin.lightspot.ui.screens.buildFollowTopicsOrdered
import com.xmankevin.lightspot.ui.screens.buildTagsForFollowTopic
import com.xmankevin.lightspot.ui.business.feed.rememberFeedSidecarDisplayCopy
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs
import com.xmankevin.lightspot.ui.unified.UnifiedFilterTagItem
import com.xmankevin.lightspot.ui.unified.UnifiedTopBarFilterTagRow
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.CardListSoftHoldMs
import com.xmankevin.lightspot.ui.unified.CardListSoftSpringPlacement
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.cardListSoftContentKey
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.unified.LocalUnifiedCardElevatedShadow
import com.xmankevin.lightspot.ui.unified.ProvideDenseTagAppearMotionHold
import com.xmankevin.lightspot.ui.unified.ProvideFastScrolling
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelLazyColumnWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedSelectableLargeTag
import com.xmankevin.lightspot.ui.unified.denseTagFlowContentSize
import com.xmankevin.lightspot.ui.unified.groupPositionOf
import com.xmankevin.lightspot.ui.unified.icon.inboxAnomalyIconTint
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
import com.xmankevin.lightspot.ui.unified.shouldComposeTagChipMenu
import com.xmankevin.lightspot.util.display.DisplayTextKind
@Composable
fun HeapIndexPanelContent(
    items: List<HomeHeapIndexEntry>,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onUnfollow: (String) -> Unit = {},
    mergeSourceHeapId: String? = null,
    mergeRules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule> = emptyList(),
    ignoredSurgeTopics: List<String> = emptyList(),
    onMergeHere: (String) -> Unit = {},
    onCancelMerge: (String) -> Unit = {},
    onCancelIgnore: (String) -> Unit = {},
    moveSourceHeapId: String? = null,
    onMoveHere: (String) -> Unit = {},
    onRenameToNewGroup: ((String) -> Boolean)? = null,
    loadRenameSuggestions: (() -> List<com.xmankevin.lightspot.data.insight.triage.HeapRenameSuggestion>)? = null,
) {
    var liveItems by remember(items) { mutableStateOf(items) }
    var selectedSectionId by remember { mutableStateOf<String?>(null) }
    val catalog = remember(liveItems) { HeapIndexCatalogPolicy.sections(liveItems) }
    val followed = catalog.followed
    val others = catalog.others
    val anomaly = catalog.anomaly
    val letterGroups = remember(others) { HeapIndexCatalogPolicy.letterGroups(others) }
    var letterDialogOpen by remember { mutableStateOf(false) }
    val letterScrollScope = rememberCoroutineScope()
    val orderedMergeRules = remember(mergeRules, liveItems) {
        HeapIndexCatalogPolicy.sortedByCatalogTitles(mergeRules) { rule ->
            heapIndexMergeTitles(rule, liveItems)
        }
    }
    val orderedIgnoredTopics = remember(ignoredSurgeTopics) {
        HeapIndexCatalogPolicy.sortedByCatalogTitle(ignoredSurgeTopics) { it }
    }
    val includeMaintenance = mergeSourceHeapId == null && moveSourceHeapId == null
    var renameNonce by remember { mutableIntStateOf(0) }
    val renameNonceLive = remember { intArrayOf(0) }
    SideEffect { renameNonceLive[0] = renameNonce }
    val sectionTags = remember(
        followed.size,
        others.size,
        orderedMergeRules.size,
        orderedIgnoredTopics.size,
        includeMaintenance,
    ) {
        HeapIndexCatalogPolicy.sectionTags(
            followedCount = followed.size,
            othersCount = others.size,
            mergeCount = orderedMergeRules.size,
            ignoreCount = orderedIgnoredTopics.size,
            includeMaintenance = includeMaintenance,
        )
    }
    val activeSectionId = selectedSectionId?.takeIf { id -> sectionTags.any { it.id == id } }
    val showAll = activeSectionId == null
    val showAnomaly = showAll && anomaly.isNotEmpty()
    val showFollowed = (showAll || activeSectionId == HeapIndexCatalogPolicy.SECTION_FOLLOWED) && followed.isNotEmpty()
    val showOthers = (showAll || activeSectionId == HeapIndexCatalogPolicy.SECTION_OTHERS) && others.isNotEmpty()
    val showMerge = includeMaintenance &&
        (showAll || activeSectionId == HeapIndexCatalogPolicy.SECTION_MERGE) &&
        orderedMergeRules.isNotEmpty()
    val showIgnore = includeMaintenance &&
        (showAll || activeSectionId == HeapIndexCatalogPolicy.SECTION_IGNORE) &&
        orderedIgnoredTopics.isNotEmpty()
    val showFollowedSpacer = showFollowed && showAll && showAnomaly
    val showOthersSpacer = showOthers && showAll && (showAnomaly || showFollowed)
    val showMergeSpacer = showMerge && showAll && (showAnomaly || showFollowed || showOthers)
    val showIgnoreSpacer = showIgnore && showAll && (showAnomaly || showFollowed || showOthers || showMerge)
    val scrollableMaxHeight = rememberUnifiedPanelScrollableMaxHeight(
        UnifiedPanelScrollMetrics.heapIndexFilterHeaderFixedHeight(),
    )
    val listState = rememberLazyListState()
    val lazyKeys = heapIndexLazyKeys(
        anomaly = anomaly,
        followed = followed,
        showAnomaly = showAnomaly,
        showFollowed = showFollowed,
        showOthers = showOthers,
        showFollowedSpacer = showFollowedSpacer,
        showOthersSpacer = showOthersSpacer,
        letterGroups = letterGroups,
        showMerge = showMerge,
        showIgnore = showIgnore,
        showMergeSpacer = showMergeSpacer,
        showIgnoreSpacer = showIgnoreSpacer,
        mergeRules = orderedMergeRules,
        ignoredSurgeTopics = orderedIgnoredTopics,
    )
    val indexMotion = rememberCardListSoftMotionPolicy(
        lazyKeys = lazyKeys,
        listState = listState,
    )
    var previousLazyKeys by remember { mutableStateOf<List<String>?>(null) }
    var orderSpring by remember { mutableStateOf(false) }
    val previousKeys = previousLazyKeys
    val reorderedNow = previousKeys != null &&
        previousKeys != lazyKeys &&
        previousKeys.toSet() == lazyKeys.toSet()
    val springThisFrame = orderSpring || reorderedNow
    SideEffect {
        if (reorderedNow) orderSpring = true
        previousLazyKeys = lazyKeys
    }
    LaunchedEffect(springThisFrame, lazyKeys) {
        if (!springThisFrame) return@LaunchedEffect
        delay(CardListSoftHoldMs.toLong())
        orderSpring = false
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
    ) {
        UnifiedPanelHeaderBar(
            title = "议题目录 · ${liveItems.size} 组",
            leftAction = {
                UnifiedCapsuleButton(
                    onClick = onClose,
                    icon = Icons.Default.Close,
                    text = "关闭",
                    cliId = "panel.heap.close",
                )
            },
            rightAction = if (onRenameToNewGroup != null) {
                {
                    UnifiedCapsuleButton(
                        onClick = { renameNonce += 1 },
                        icon = Icons.Default.Edit,
                        text = "更名",
                        cliId = "panel.heap.rename",
                    )
                }
            } else {
                null
            },
        )
        UnifiedPanelBody {
            Spacer(Modifier.height(8.dp))
            UnifiedTopBarFilterTagRow(
                items = buildList {
                    add(
                        UnifiedFilterTagItem(
                            key = "all",
                            label = "全部",
                            selected = showAll,
                            trailingCount = liveItems.size,
                            cliId = "panel.heap.filter.ALL",
                            onClick = { selectedSectionId = null },
                        ),
                    )
                    sectionTags.forEach { tag ->
                        add(
                            UnifiedFilterTagItem(
                                key = tag.id,
                                label = tag.label,
                                selected = activeSectionId == tag.id,
                                trailingCount = tag.count,
                                cliId = "panel.heap.filter.${tag.id}",
                                onClick = { selectedSectionId = tag.id },
                            ),
                        )
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            CompositionLocalProvider(
                LocalHeapIndexSoftMotion provides indexMotion,
                LocalHeapIndexOrderSpring provides springThisFrame,
            ) {
            ProvideFastScrolling(listState = listState) {
                UnifiedPanelLazyColumnWithFadeEdge(
                    listState = listState,
                    scrollableMaxHeight = scrollableMaxHeight,
                    verticalArrangement = Arrangement.Top,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
                ) {
                    if (showAnomaly) {
                        item(key = "header_heap_index_anomaly", contentType = "section_label") {
                            UnifiedSectionLabelItem(
                                text = "话题骤增",
                                modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("header_heap_index_anomaly")),
                            )
                        }
                        heapIndexCards(
                            entries = anomaly,
                            onPick = onPick,
                            onUnfollow = {},
                            mergeSourceHeapId = mergeSourceHeapId,
                            onMergeHere = onMergeHere,
                            moveSourceHeapId = moveSourceHeapId,
                            onMoveHere = onMoveHere,
                        )
                    }
                    if (showFollowedSpacer) {
                        item(key = "spacer_heap_index_followed", contentType = "spacer") {
                            UnifiedSectionLabelSpacerItem(modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("spacer_heap_index_followed")))
                        }
                    }
                    if (showFollowed) {
                        item(key = "header_heap_index_followed", contentType = "section_label") {
                            UnifiedSectionLabelItem(
                                text = "已关注",
                                modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("header_heap_index_followed")),
                            )
                        }
                        heapIndexCards(
                            entries = followed,
                            onPick = onPick,
                            onUnfollow = { entry ->
                                liveItems = liveItems.map {
                                    if (it.heapId == entry.heapId) it.copy(isFollowed = false) else it
                                }
                                onUnfollow(entry.title)
                            },
                            mergeSourceHeapId = mergeSourceHeapId,
                            onMergeHere = onMergeHere,
                            moveSourceHeapId = moveSourceHeapId,
                            onMoveHere = onMoveHere,
                        )
                    }
                    if (showOthersSpacer) {
                        item(key = "spacer_heap_index_other", contentType = "spacer") {
                            UnifiedSectionLabelSpacerItem(modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("spacer_heap_index_other")))
                        }
                    }
                    if (showOthers) {
                        letterGroups.forEachIndexed { index, group ->
                            if (index > 0) {
                                val spacerKey = HeapIndexCatalogPolicy.letterSpacerKey(group.id)
                                item(key = spacerKey, contentType = "spacer") {
                                    UnifiedSectionLabelSpacerItem(
                                        modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion(spacerKey)),
                                    )
                                }
                            }
                            val headerKey = HeapIndexCatalogPolicy.letterHeaderKey(group.id)
                            item(key = headerKey, contentType = "section_label") {
                                UnifiedSectionLabelItem(
                                    text = group.label,
                                    modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion(headerKey)),
                                    onTitleClick = { letterDialogOpen = true },
                                    titleCliId = "panel.heap.letter.${group.id}",
                                    titleShowsJumpAffordance = true,
                                )
                            }
                            heapIndexCards(
                                entries = group.entries,
                                onPick = onPick,
                                onUnfollow = {},
                                mergeSourceHeapId = mergeSourceHeapId,
                                onMergeHere = onMergeHere,
                                moveSourceHeapId = moveSourceHeapId,
                                onMoveHere = onMoveHere,
                            )
                        }
                    }
                    if (showMergeSpacer) {
                        item(key = "spacer_heap_index_merge", contentType = "spacer") {
                            UnifiedSectionLabelSpacerItem(modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("spacer_heap_index_merge")))
                        }
                    }
                    if (showMerge) {
                        item(key = "header_heap_index_merge", contentType = "section_label") {
                            UnifiedSectionLabelItem(
                                text = "合并规则",
                                modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("header_heap_index_merge")),
                            )
                        }
                        itemsIndexed(orderedMergeRules, key = { _, rule -> "merge_${rule.sourceCatalogId}_${rule.targetCatalogId}" }) { index, rule ->
                            val ruleKey = "merge_${rule.sourceCatalogId}_${rule.targetCatalogId}"
                            val (sourceTitle, targetTitle) = heapIndexMergeTitles(rule, liveItems)
                            UnifiedCard(
                                onClick = {},
                                modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion(ruleKey))
                                    .cliHit("panel.heap.cancel_merge.${rule.sourceCatalogId}"),
                                groupPosition = groupPositionOf(index, orderedMergeRules.size),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    UnifiedCardRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        leading = {
                                            DisplayText(
                                                text = "$sourceTitle → $targetTitle",
                                                kind = DisplayTextKind.Title,
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                        },
                                        trailing = {
                                            UnifiedCapsuleButton(
                                                onClick = { onCancelMerge(rule.sourceCatalogId) },
                                                icon = Icons.Default.Close,
                                                text = "取消合并",
                                                cliId = "panel.heap.cancel_merge.${rule.sourceCatalogId}",
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (showIgnoreSpacer) {
                        item(key = "spacer_heap_index_ignore", contentType = "spacer") {
                            UnifiedSectionLabelSpacerItem(modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("spacer_heap_index_ignore")))
                        }
                    }
                    if (showIgnore) {
                        item(key = "header_heap_index_ignore", contentType = "section_label") {
                            UnifiedSectionLabelItem(
                                text = "已忽略的骤增话题",
                                modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("header_heap_index_ignore")),
                            )
                        }
                        itemsIndexed(orderedIgnoredTopics, key = { _, topic -> "ignore_$topic" }) { index, topic ->
                            UnifiedCard(
                                onClick = {},
                                modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion("ignore_$topic"))
                                    .cliHit("panel.heap.cancel_ignore.$topic"),
                                groupPosition = groupPositionOf(index, orderedIgnoredTopics.size),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    UnifiedCardRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        leading = {
                                            DisplayText(
                                                text = topic,
                                                kind = DisplayTextKind.Title,
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                        },
                                        trailing = {
                                            UnifiedCapsuleButton(
                                                onClick = { onCancelIgnore(topic) },
                                                icon = Icons.Default.VisibilityOff,
                                                text = "取消忽略",
                                                cliId = "panel.heap.cancel_ignore.$topic",
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }
        if (renameNonce != 0 && onRenameToNewGroup != null) {
            val renameToken = renameNonce
            val renameInitialName = HeapIndexCatalogPolicy.renameDialogInitialTitle(
                items = liveItems,
                mergeSourceHeapId = mergeSourceHeapId,
                moveSourceHeapId = moveSourceHeapId,
            )
            key(renameToken) {
                HeapRenameDialog(
                    initialName = renameInitialName,
                    fieldCliId = "panel.heap.rename.field",
                    loadSuggestions = loadRenameSuggestions,
                    suggestionCliPrefix = PanelHeapRenameSuggestCliPrefix,
                    onDismiss = { if (renameNonceLive[0] == renameToken) renameNonce = 0 },
                    onSave = { title ->
                        val saved = onRenameToNewGroup(title)
                        if (saved && renameNonceLive[0] == renameToken) renameNonce = 0
                        saved
                    },
                )
            }
        }
        if (letterDialogOpen && letterGroups.isNotEmpty()) {
            UnifiedDialog(
                onDismissRequest = { letterDialogOpen = false },
                title = "其他议题",
                showDismissButton = false,
                confirmText = "关闭",
                onConfirm = { letterDialogOpen = false },
            ) {
                HeapIndexLetterJumpGrid(
                    groups = letterGroups,
                    onPick = { group ->
                        letterDialogOpen = false
                        val index = lazyKeys.indexOf(HeapIndexCatalogPolicy.letterHeaderKey(group.id))
                        if (index >= 0) {
                            letterScrollScope.launch {
                                listState.animateHeapIndexLetterJump(index)
                            }
                        }
                    },
                )
            }
        }
    }
}

/**
 * 组标签是否已经贴在内容区顶部。
 * 末尾组顶不到顶时，只要已经滚到底且目标还在视口里，也算到位。
 */
internal fun heapIndexLetterJumpLanded(
    firstVisibleIndex: Int,
    firstVisibleOffset: Int,
    canScrollForward: Boolean,
    targetIndex: Int,
    targetVisible: Boolean,
): Boolean {
    if (targetIndex < 0) return true
    if (firstVisibleIndex == targetIndex && firstVisibleOffset <= 1) return true
    return !canScrollForward && targetVisible && firstVisibleIndex <= targetIndex
}

/**
 * 先播滚动，再在弹窗退场期间按实测高度对齐。
 * 远距会按平均行高估算，停稳后真实高度会把组标签顶离内容区顶；弹窗收起若改了列表高度，也会再偏一截。
 * 手指一接管滑动就停止对齐，不和用户抢列表。
 */
private suspend fun LazyListState.animateHeapIndexLetterJump(index: Int) {
    animateScrollToItem(index)
    val settleUntilNs = System.nanoTime() + HeapIndexLetterJumpWatchNs
    while (System.nanoTime() < settleUntilNs) {
        withFrameNanos { }
        if (isScrollInProgress) return
        val landed = heapIndexLetterJumpLanded(
            firstVisibleIndex = firstVisibleItemIndex,
            firstVisibleOffset = firstVisibleItemScrollOffset,
            canScrollForward = canScrollForward,
            targetIndex = index,
            targetVisible = layoutInfo.visibleItemsInfo.any { it.index == index },
        )
        if (!landed) {
            scrollToItem(index)
        }
    }
}

/** 盖过统一弹窗退场（280ms），再留一两帧给列表把真实高度写回滚动位置。 */
private const val HeapIndexLetterJumpWatchNs = 360_000_000L

/** 比撑满 3 列略窄，宽屏按这个宽度能放下几列就放几列。 */
private val HeapIndexLetterCellWidth = 72.dp
private val HeapIndexLetterCellGap = 8.dp

/** 按内容区宽度算列数：格子保持 [cellPx]，放不下就换行，不把格子拉满整行。 */
internal fun heapIndexLetterColumnCount(contentWidthPx: Int, cellPx: Int, gapPx: Int): Int {
    if (contentWidthPx <= 0 || cellPx <= 0) return 1
    val stride = cellPx + gapPx.coerceAtLeast(0)
    if (stride <= 0) return 1
    var columns = (contentWidthPx + gapPx.coerceAtLeast(0)) / stride
    if (columns < 1) columns = 1
    while (columns > 1 && columns * cellPx + (columns - 1) * gapPx > contentWidthPx) {
        columns -= 1
    }
    return columns
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeapIndexLetterJumpGrid(
    groups: List<HeapIndexLetterGroup>,
    onPick: (HeapIndexLetterGroup) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = HeapIndexLetterCellGap
        val cell = HeapIndexLetterCellWidth
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            maxItemsInEachRow = with(LocalDensity.current) {
                heapIndexLetterColumnCount(maxWidth.roundToPx(), cell.roundToPx(), gap.roundToPx())
            },
        ) {
            groups.forEach { group ->
                Box(modifier = Modifier.width(cell)) {
                    UnifiedTag(
                        text = group.label,
                        modifier = Modifier.fillMaxWidth(),
                        size = UnifiedTagSize.Large,
                        selected = false,
                        fillCell = true,
                        onClick = { onPick(group) },
                        cliId = "panel.heap.letter_pick.${group.id}",
                    )
                }
            }
        }
    }
}

@Composable
private fun heapIndexItemMotion(itemKey: String): ListItemMotionSpecs {
    val motion = LocalHeapIndexSoftMotion.current.motionForKey(itemKey)
    return if (
        LocalHeapIndexOrderSpring.current &&
        motion.placementSpec == null &&
        cardListSoftContentKey(itemKey)
    ) {
        motion.copy(placementSpec = CardListSoftSpringPlacement)
    } else {
        motion
    }
}

private fun Modifier.heapIndexListItem(itemScope: LazyItemScope, motion: ListItemMotionSpecs): Modifier =
    then(
        with(itemScope) {
            cardListSoftAnimateItemModifier(
                motion = motion,
                motionSuppress = false,
                base = Modifier.fillMaxWidth(),
            )
        },
    )

private val LocalHeapIndexOrderSpring = androidx.compose.runtime.staticCompositionLocalOf { false }

private val LocalHeapIndexSoftMotion = androidx.compose.runtime.staticCompositionLocalOf {
    com.xmankevin.lightspot.ui.unified.CardListSoftMotionPolicy { 
        com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs(
            placementSpec = com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec,
            fadeInSpec = com.xmankevin.lightspot.ui.unified.ListItemFadeInSpec,
            fadeOutSpec = com.xmankevin.lightspot.ui.unified.ListItemFadeOutSpec,
        )
    }
}

private fun LazyListScope.heapIndexCards(
    entries: List<HomeHeapIndexEntry>,
    onPick: (String) -> Unit,
    onUnfollow: (HomeHeapIndexEntry) -> Unit,
    mergeSourceHeapId: String? = null,
    onMergeHere: (String) -> Unit = {},
    moveSourceHeapId: String? = null,
    onMoveHere: (String) -> Unit = {},
) {
    itemsIndexed(entries, key = { _, it -> it.heapId }) { index, entry ->
        val canMergeHere = mergeSourceHeapId != null &&
            entry.heapId != mergeSourceHeapId &&
            !entry.isAnomaly &&
            !entry.isUncategorized &&
            entry.heapId != com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID
        val canMoveHere = InboxTriageHeapUserPolicy.canMoveMember(moveSourceHeapId, entry.heapId, entry.isAnomaly)
        UnifiedCard(
            onClick = {
                if (canMoveHere) onMoveHere(entry.heapId) else onPick(entry.heapId)
            },
            modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion(entry.heapId)).cliHit("home.heap.index.${entry.heapId}"),
            groupPosition = groupPositionOf(index, entries.size),
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                if (entry.isFollowed || canMergeHere || canMoveHere) {
                    UnifiedCardRow(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        leading = {
                            Column(Modifier.fillMaxWidth()) {
                                HeapIndexTitleRow(entry)
                                Spacer(Modifier.height(4.dp))
                                DisplayText(
                                    text = "${entry.count} 篇",
                                    kind = DisplayTextKind.Description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailing = {
                            when {
                                canMoveHere -> UnifiedCapsuleButton(
                                    onClick = { onMoveHere(entry.heapId) },
                                    icon = Icons.AutoMirrored.Outlined.CallMerge,
                                    text = "更换到这里",
                                    cliId = "panel.heap.move_here.${entry.heapId}",
                                )
                                canMergeHere -> UnifiedCapsuleButton(
                                    onClick = { onMergeHere(entry.heapId) },
                                    icon = Icons.Default.Star,
                                    text = "合并到这里",
                                    cliId = "panel.heap.merge_here.${entry.heapId}",
                                )
                                else -> UnifiedCapsuleButton(
                                    onClick = { onUnfollow(entry) },
                                    icon = Icons.Default.Close,
                                    text = "取消关注",
                                    cliId = "panel.heap.unfollow.${entry.heapId}",
                                )
                            }
                        },
                    )
                } else {
                    HeapIndexTitleRow(entry)
                    Spacer(Modifier.height(4.dp))
                    DisplayText(
                        text = "${entry.count} 篇",
                        kind = DisplayTextKind.Description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun heapIndexMergeTitles(
    rule: com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule,
    items: List<HomeHeapIndexEntry>,
): List<String> {
    val source = items.firstOrNull { it.heapId == rule.sourceCatalogId }?.title
        ?: rule.sourceTitle.ifBlank { rule.sourceCatalogId }
    val target = items.firstOrNull { it.heapId == rule.targetCatalogId }?.title
        ?: rule.targetTitle.ifBlank { rule.targetCatalogId }
    return listOf(source, target)
}

private fun heapIndexLazyKeys(
    anomaly: List<HomeHeapIndexEntry>,
    followed: List<HomeHeapIndexEntry>,
    showAnomaly: Boolean,
    showFollowed: Boolean,
    showOthers: Boolean,
    showFollowedSpacer: Boolean,
    showOthersSpacer: Boolean,
    letterGroups: List<HeapIndexLetterGroup>,
    showMerge: Boolean,
    showIgnore: Boolean,
    showMergeSpacer: Boolean,
    showIgnoreSpacer: Boolean,
    mergeRules: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule>,
    ignoredSurgeTopics: List<String>,
): List<String> {
    val keys = ArrayList<String>()
    if (showAnomaly) {
        keys.add("header_heap_index_anomaly")
        for (entry in anomaly) keys.add(entry.heapId)
    }
    if (showFollowedSpacer) keys.add("spacer_heap_index_followed")
    if (showFollowed) {
        keys.add("header_heap_index_followed")
        for (entry in followed) keys.add(entry.heapId)
    }
    if (showOthersSpacer) keys.add("spacer_heap_index_other")
    if (showOthers) {
        letterGroups.forEachIndexed { index, group ->
            if (index > 0) keys.add(HeapIndexCatalogPolicy.letterSpacerKey(group.id))
            keys.add(HeapIndexCatalogPolicy.letterHeaderKey(group.id))
            for (entry in group.entries) keys.add(entry.heapId)
        }
    }
    if (showMergeSpacer) keys.add("spacer_heap_index_merge")
    if (showMerge) {
        keys.add("header_heap_index_merge")
        for (rule in mergeRules) {
            keys.add("merge_${rule.sourceCatalogId}_${rule.targetCatalogId}")
        }
    }
    if (showIgnoreSpacer) keys.add("spacer_heap_index_ignore")
    if (showIgnore) {
        keys.add("header_heap_index_ignore")
        for (topic in ignoredSurgeTopics) keys.add("ignore_$topic")
    }
    return keys
}

@Composable
private fun HeapIndexTitleRow(entry: HomeHeapIndexEntry) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entry.isAnomaly) {
            UnifiedIcon(
                image = Icons.InboxAnomaly,
                contentDescription = "异常",
                tint = inboxAnomalyIconTint(),
                modifier = Modifier.padding(end = 4.dp),
                size = UnifiedIconSize.Dp16,
            )
        }
        DisplayText(
            text = entry.title,
            kind = DisplayTextKind.Title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

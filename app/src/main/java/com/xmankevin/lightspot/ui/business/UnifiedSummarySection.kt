package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.ui.adaptive.LocalListExtendsUnderNavigationRail
import com.xmankevin.lightspot.ui.adaptive.listUnderNavigationRailStartPadding
import com.xmankevin.lightspot.ui.unified.UnifiedHorizontalPager
import com.xmankevin.lightspot.ui.unified.UnifiedPagerIndicator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.orchestration.dailySummarySourceDateSubtitle
import com.xmankevin.lightspot.data.llm.orchestration.summaryCutoffDateSubtitle
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.remote.CloudModelResolver
import com.xmankevin.lightspot.util.time.last7DaysDatesYmd
import com.xmankevin.lightspot.util.time.normalizeDailySummaryDateYmd
import com.xmankevin.lightspot.util.time.todayDateYmd
import com.xmankevin.lightspot.ui.unified.ExpandableContentMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

/**
 * 摘要区展示与加载状态的数据类，用于 [UnifiedSummarySection] 入参稳定化、减少重组。
 */
data class SummarySectionState(
    val summary: String = "",
    val lastDailySummaryTopic: String? = null,
    val summaryLoading: Boolean = false,
    val summaryWaiting: Boolean = false,
    val summaryLastFailed: Boolean = false,
    val summaryForDate: String? = null,
    val summaryGeneratedAt: Long? = null,
    val weeklySummary: String = "",
    val lastWeeklySummaryTopic: String? = null,
    val weeklySummaryLoading: Boolean = false,
    val weeklySummaryWaiting: Boolean = false,
    val weeklySummaryLastFailed: Boolean = false,
    val weeklySummaryGeneratedAt: Long? = null,
    val weeklySummaryDateLabel: String? = null,
    val favoriteSummary: String = "",
    val favoriteSummaryLoading: Boolean = false,
    val favoriteSummaryWaiting: Boolean = false,
    val favoriteSummaryLastFailed: Boolean = false,
    val favoriteSummaryGeneratedAt: Long? = null,
    val summaryUsedOnDevice: Boolean = false,
    val weeklySummaryUsedOnDevice: Boolean = false,
    val favoriteSummaryUsedOnDevice: Boolean = false,
    /** 每日/7天简报云端底栏模型名（含 AI 能力管理 override）。 */
    val multiSummaryCloudModelDisplayName: String =
        CloudModelResolver.displayNameForCapability(AiCapability.MULTI_SUMMARY),
    /** 收藏摘要云端底栏模型名（含 AI 能力管理 override）。 */
    val favoriteSummaryCloudModelDisplayName: String =
        CloudModelResolver.displayNameForCapability(AiCapability.FAVORITE_SUMMARY),
)

/**
 * 统一摘要区域：每日简报、7 天档案、收藏摘要三张卡片的横向 Pager + 圆点指示器。
 * 内部维护 pagerState 与 expandedPage；接收 showBackToTop、searchFocused、isSearchMode 以在适当时收起展开态。
 */
@Composable
fun UnifiedSummarySection(
    modifier: Modifier = Modifier,
    summarySectionState: SummarySectionState = SummarySectionState(),
    /** 首卡（如 AI 分流）需与摘要卡共用 [instantSummaryCollapseNonce] 的瞬时高度时，由外层传入与 [CollapsibleBar] 相同的 `instantHeightCollapseWhenCollapsed` */
    leadingCard: (@Composable (instantHeightCollapseWhenCollapsed: Boolean) -> Unit)? = null,
    searchFocused: Boolean = false,
    isSearchMode: Boolean = false,
    onGenerateDaily: (topic: String?, dateYmd: String) -> Unit = { _, _ -> },
    onCancelDaily: () -> Unit = {},
    onGenerateWeekly: (topic: String?) -> Unit = {},
    onCancelWeekly: () -> Unit = {},
    onGenerateFavorite: (topic: String?) -> Unit = {},
    onCancelFavorite: () -> Unit = {},
    onDotsAreaClick: () -> Unit = {},
    onOpenTagPanel: (
        currentKeyword: String,
        onTagPicked: (String) -> Unit,
        onPanelClosed: () -> Unit,
    ) -> Unit = { _, _, _ -> },
    /** 任一张摘要卡收起时回调，供首页在收起后触发冷却期等 */
    onSummaryCollapsed: () -> Unit = {},
    /** 摘要横向切页时回调当前页索引，供首页仅在切页后短暂启用不裁切高度形变，避免同页展开/收起被双层动画干扰 */
    onSummaryPageChange: (Int) -> Unit = {},
    onSummaryHeightMotion: (Boolean) -> Unit = {},
    /** 递增时收起摘要区各卡展开态，并在短时内使用瞬时高度（与回到顶部联动，避免误播收起动画） */
    instantSummaryCollapseNonce: Int = 0,
) {
    val summary = summarySectionState.summary
    val lastDailySummaryTopic = summarySectionState.lastDailySummaryTopic
    val summaryLoading = summarySectionState.summaryLoading
    val summaryWaiting = summarySectionState.summaryWaiting
    val summaryLastFailed = summarySectionState.summaryLastFailed
    val summaryForDate = summarySectionState.summaryForDate
    val summaryGeneratedAt = summarySectionState.summaryGeneratedAt
    val weeklySummary = summarySectionState.weeklySummary
    val lastWeeklySummaryTopic = summarySectionState.lastWeeklySummaryTopic
    val weeklySummaryLoading = summarySectionState.weeklySummaryLoading
    val weeklySummaryWaiting = summarySectionState.weeklySummaryWaiting
    val weeklySummaryLastFailed = summarySectionState.weeklySummaryLastFailed
    val weeklySummaryGeneratedAt = summarySectionState.weeklySummaryGeneratedAt
    val weeklySummaryDateLabel = summarySectionState.weeklySummaryDateLabel
    val favoriteSummary = summarySectionState.favoriteSummary
    val favoriteSummaryLoading = summarySectionState.favoriteSummaryLoading
    val favoriteSummaryWaiting = summarySectionState.favoriteSummaryWaiting
    val favoriteSummaryLastFailed = summarySectionState.favoriteSummaryLastFailed
    val favoriteSummaryGeneratedAt = summarySectionState.favoriteSummaryGeneratedAt
    val summaryUsedOnDevice = summarySectionState.summaryUsedOnDevice
    val weeklySummaryUsedOnDevice = summarySectionState.weeklySummaryUsedOnDevice
    val favoriteSummaryUsedOnDevice = summarySectionState.favoriteSummaryUsedOnDevice
    val multiSummaryCloudModelDisplayName = summarySectionState.multiSummaryCloudModelDisplayName
    val favoriteSummaryCloudModelDisplayName = summarySectionState.favoriteSummaryCloudModelDisplayName
    val pageCount = if (leadingCard != null) 4 else 3
    val pagerState = rememberPagerState(pageCount = { pageCount })
    var expandedPage by remember { mutableStateOf<Int?>(null) }
    val currentOnSummaryHeightMotion by rememberUpdatedState(onSummaryHeightMotion)
    // 首次组合不算高度运动：冷启动时摘要区没滑没展开，发信号只会让首页根作用域白重组两次。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress to expandedPage }
            .drop(1)
            .collectLatest { (scrolling, _) ->
                currentOnSummaryHeightMotion(true)
                if (!scrolling) {
                    delay(ExpandableContentMotion.expandDurationMillis.toLong())
                    if (!pagerState.isScrollInProgress) currentOnSummaryHeightMotion(false)
                }
            }
    }
    var instantSummaryHeightCollapse by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val defaultDotsClick: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
        onDotsAreaClick()
    }
    val resolvedDailyCacheDateYmd = normalizeDailySummaryDateYmd(summaryForDate, summaryGeneratedAt)
    var selectedDailyDateYmd by rememberSaveable {
        mutableStateOf(resolvedDailyCacheDateYmd ?: todayDateYmd())
    }
    LaunchedEffect(resolvedDailyCacheDateYmd) {
        val cached = resolvedDailyCacheDateYmd ?: return@LaunchedEffect
        if (selectedDailyDateYmd != cached) selectedDailyDateYmd = cached
    }

    // 进入搜索模式等时自动收起；切到另一摘要卡时也收起当前展开卡，避免再切回来时仍呈展开态。
    LaunchedEffect(searchFocused, isSearchMode) {
        if (searchFocused || isSearchMode) {
            expandedPage = null
            onSummaryCollapsed()
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        focusManager.clearFocus()
        keyboardController?.hide()
        expandedPage = null
        onSummaryCollapsed()
        onSummaryPageChange(pagerState.currentPage)
    }

    LaunchedEffect(instantSummaryCollapseNonce) {
        if (instantSummaryCollapseNonce == 0) return@LaunchedEffect
        instantSummaryHeightCollapse = true
        expandedPage = null
        onSummaryCollapsed()
        delay(16)
        instantSummaryHeightCollapse = false
    }

    var wasPagerIndicatorVisible by remember { mutableStateOf(true) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { clip = false }
        ) {
            val summaryPagerStartExtra = listUnderNavigationRailStartPadding(
                LocalListExtendsUnderNavigationRail.current,
            )
            UnifiedHorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                // 每页左右各 16dp，pageSpacing=0 → 邻卡间距 32dp。
                // 横屏穿 Rail：Pager start 视口伸进左栏，用 contentPadding 而不是页 start 内边距。
                pageSpacing = 0.dp,
                startViewportExtra = summaryPagerStartExtra,
                beyondViewportPageCount = 0,
                heightFollowsCurrentPage = true,
            ) { page ->
                if (leadingCard != null && page == 0) {
                    leadingCard(instantSummaryHeightCollapse)
                    return@UnifiedHorizontalPager
                }
                val mappedPage = if (leadingCard != null) page - 1 else page
                when (mappedPage) {
                    0 -> CollapsibleBar(
                        modifier = Modifier.fillMaxWidth(),
                        summary = summary,
                        lastSummaryTopic = lastDailySummaryTopic,
                        isLoading = summaryLoading,
                        isWaiting = summaryWaiting,
                        lastRunFailed = summaryLastFailed,
                        summaryForDate = summaryForDate,
                        summaryGeneratedAt = summaryGeneratedAt,
                        selectedDateYmd = selectedDailyDateYmd,
                        onDateYmdSelect = { selectedDailyDateYmd = it },
                        onGenerateClick = onGenerateDaily,
                        expanded = expandedPage == 0,
                        onExpandedChange = { newExpanded ->
                            if (BuildConfig.DEBUG) {
                                if (newExpanded) Log.d("SummaryListDebug", "summary_expanded page=0 (每日简报) elapsedRealtime=${SystemClock.elapsedRealtime()}")
                                else Log.d("SummaryListDebug", "summary_collapsed page=0 (每日简报) elapsedRealtime=${SystemClock.elapsedRealtime()}")
                            }
                            if (!newExpanded) onSummaryCollapsed()
                            expandedPage = if (newExpanded) 0 else null
                        },
                        usedOnDevice = summaryUsedOnDevice,
                        onOpenTagPanel = onOpenTagPanel,
                        instantHeightCollapseWhenCollapsed = instantSummaryHeightCollapse,
                        cloudModelDisplayName = multiSummaryCloudModelDisplayName,
                    )
                    1 -> WeeklyOverviewBar(
                        modifier = Modifier.fillMaxWidth(),
                        weeklySummary = weeklySummary,
                        lastSummaryTopic = lastWeeklySummaryTopic,
                        isLoading = weeklySummaryLoading,
                        isWaiting = weeklySummaryWaiting,
                        lastRunFailed = weeklySummaryLastFailed,
                        weeklySummaryGeneratedAt = weeklySummaryGeneratedAt,
                        weeklySummaryDateLabel = weeklySummaryDateLabel,
                        onGenerateClick = onGenerateWeekly,
                        expanded = expandedPage == 1,
                        onExpandedChange = { newExpanded ->
                            if (BuildConfig.DEBUG) {
                                if (newExpanded) Log.d("SummaryListDebug", "summary_expanded page=1 (7天档案) elapsedRealtime=${SystemClock.elapsedRealtime()}")
                                else Log.d("SummaryListDebug", "summary_collapsed page=1 (7天档案) elapsedRealtime=${SystemClock.elapsedRealtime()}")
                            }
                            if (!newExpanded) onSummaryCollapsed()
                            expandedPage = if (newExpanded) 1 else null
                        },
                        usedOnDevice = weeklySummaryUsedOnDevice,
                        onOpenTagPanel = onOpenTagPanel,
                        instantHeightCollapseWhenCollapsed = instantSummaryHeightCollapse,
                        cloudModelDisplayName = multiSummaryCloudModelDisplayName,
                    )
                    else -> FavoriteSummaryBar(
                        modifier = Modifier.fillMaxWidth(),
                        favoriteSummary = favoriteSummary,
                        isLoading = favoriteSummaryLoading,
                        isWaiting = favoriteSummaryWaiting,
                        lastRunFailed = favoriteSummaryLastFailed,
                        favoriteSummaryGeneratedAt = favoriteSummaryGeneratedAt,
                        onGenerateClick = onGenerateFavorite,
                        expanded = expandedPage == 2,
                        onExpandedChange = { newExpanded ->
                            if (BuildConfig.DEBUG) {
                                if (newExpanded) Log.d("SummaryListDebug", "summary_expanded page=2 (收藏摘要) elapsedRealtime=${SystemClock.elapsedRealtime()}")
                                else Log.d("SummaryListDebug", "summary_collapsed page=2 (收藏摘要) elapsedRealtime=${SystemClock.elapsedRealtime()}")
                            }
                            if (!newExpanded) onSummaryCollapsed()
                            expandedPage = if (newExpanded) 2 else null
                        },
                        usedOnDevice = favoriteSummaryUsedOnDevice,
                        onOpenTagPanel = onOpenTagPanel,
                        instantHeightCollapseWhenCollapsed = instantSummaryHeightCollapse,
                        cloudModelDisplayName = favoriteSummaryCloudModelDisplayName,
                )
        }
        }
        }
        // 用 derivedStateOf 读取 currentPage，避免 pager 滚动时每帧触发圆点重组
        val currentPage by remember { derivedStateOf { pagerState.currentPage } }
        UnifiedPagerIndicator(
            pageCount = pageCount,
            currentPage = currentPage,
            pagerState = pagerState,
            activeDotSize = 8.dp,
            inactiveDotSize = 6.dp,
            inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .onGloballyPositioned { coords ->
                    val top = coords.boundsInWindow().top
                    val visible = top >= 0f
                    if (wasPagerIndicatorVisible && !visible) {
                        expandedPage = null
                        onSummaryCollapsed()
                    }
                    wasPagerIndicatorVisible = visible
                }
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = defaultDotsClick
                )
                )
    }
}

@Composable
private fun CollapsibleBar(
    summary: String,
    lastSummaryTopic: String?,
    isLoading: Boolean,
    isWaiting: Boolean = false,
    lastRunFailed: Boolean,
    summaryForDate: String?,
    summaryGeneratedAt: Long?,
    selectedDateYmd: String,
    onDateYmdSelect: (String) -> Unit,
    onGenerateClick: (customTopic: String?, dateYmd: String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier,
    usedOnDevice: Boolean = false,
    onOpenTagPanel: (
        currentKeyword: String,
        onTagPicked: (String) -> Unit,
        onPanelClosed: () -> Unit,
    ) -> Unit = { _, _, _ -> },
    instantHeightCollapseWhenCollapsed: Boolean = false,
    cloudModelDisplayName: String,
) {
    var customTopic by remember { mutableStateOf("") }
    val dailyDateOptionsYmd = remember { last7DaysDatesYmd() }
    val focusManager = LocalFocusManager.current
    val displaySummary = if (lastSummaryTopic != null && lastSummaryTopic.isNotBlank())
        "以下摘要以${lastSummaryTopic}为主题\n\n$summary" else summary
    SummaryCard(
        modifier = modifier,
        title = "每日简报",
        titleIcon = Icons.Default.Summarize,
        summaryText = displaySummary,
        isLoading = isLoading,
        isWaiting = isWaiting,
        generatedAtSuffix = dailySummarySourceDateSubtitle(summaryForDate, summaryGeneratedAt),
        generatedAt = summaryGeneratedAt,
        onGenerateClick = { onGenerateClick(customTopic.ifBlank { null }, selectedDateYmd) },
        generateCliId = "home.summary.daily",
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        showKeywordField = true,
        keywordPlaceholder = "输入关键词生成主题摘要⋯",
        keywordValue = customTopic,
        onKeywordChange = { customTopic = it },
        onTagSelected = { tag -> customTopic = com.xmankevin.lightspot.util.search.KeywordParser.appendKeywordsDedupe(customTopic, com.xmankevin.lightspot.util.search.KeywordParser.parseToKeywords(tag)) },
        showDateSelector = true,
        selectedDateYmd = selectedDateYmd,
        dailyDateOptionsYmd = dailyDateOptionsYmd,
        onDateYmdSelect = onDateYmdSelect,
        contentPaddingTop = 0.dp,
        focusManager = focusManager,
        lastRunFailed = lastRunFailed,
        generatedByOnDevice = usedOnDevice,
        cloudModelDisplayName = cloudModelDisplayName,
        onOpenTagPanel = onOpenTagPanel,
        instantHeightCollapseWhenCollapsed = instantHeightCollapseWhenCollapsed,
    )
}

@Composable
private fun WeeklyOverviewBar(
    weeklySummary: String,
    lastSummaryTopic: String?,
    isLoading: Boolean,
    isWaiting: Boolean = false,
    lastRunFailed: Boolean,
    weeklySummaryGeneratedAt: Long?,
    weeklySummaryDateLabel: String?,
    onGenerateClick: (customTopic: String?) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier,
    usedOnDevice: Boolean = false,
    onOpenTagPanel: (
        currentKeyword: String,
        onTagPicked: (String) -> Unit,
        onPanelClosed: () -> Unit,
    ) -> Unit = { _, _, _ -> },
    instantHeightCollapseWhenCollapsed: Boolean = false,
    cloudModelDisplayName: String,
) {
    var customTopic by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val displaySummary = if (lastSummaryTopic != null && lastSummaryTopic.isNotBlank())
        "以下摘要以${lastSummaryTopic}为主题\n\n$weeklySummary" else weeklySummary
    SummaryCard(
        modifier = modifier,
        title = "7 天档案",
        titleIcon = Icons.Default.CalendarMonth,
        summaryText = displaySummary,
        isLoading = isLoading,
        isWaiting = isWaiting,
        generatedAtSuffix = summaryCutoffDateSubtitle(weeklySummaryDateLabel, weeklySummaryGeneratedAt),
        generatedAt = weeklySummaryGeneratedAt,
        onGenerateClick = { onGenerateClick(customTopic.ifBlank { null }) },
        generateCliId = "home.summary.weekly",
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        showKeywordField = true,
        keywordPlaceholder = "输入关键词生成主题概览⋯",
        keywordValue = customTopic,
        onKeywordChange = { customTopic = it },
        onTagSelected = { tag -> customTopic = com.xmankevin.lightspot.util.search.KeywordParser.appendKeywordsDedupe(customTopic, com.xmankevin.lightspot.util.search.KeywordParser.parseToKeywords(tag)) },
        trailingContent = null,
        focusManager = focusManager,
        contentPaddingTop = 0.dp,
        lastRunFailed = lastRunFailed,
        generatedByOnDevice = usedOnDevice,
        cloudModelDisplayName = cloudModelDisplayName,
        onOpenTagPanel = onOpenTagPanel,
        instantHeightCollapseWhenCollapsed = instantHeightCollapseWhenCollapsed,
    )
}

@Composable
private fun FavoriteSummaryBar(
    favoriteSummary: String,
    isLoading: Boolean,
    isWaiting: Boolean = false,
    lastRunFailed: Boolean,
    favoriteSummaryGeneratedAt: Long?,
    onGenerateClick: (customTopic: String?) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier,
    usedOnDevice: Boolean = false,
    onOpenTagPanel: (
        currentKeyword: String,
        onTagPicked: (String) -> Unit,
        onPanelClosed: () -> Unit,
    ) -> Unit = { _, _, _ -> },
    instantHeightCollapseWhenCollapsed: Boolean = false,
    cloudModelDisplayName: String,
) {
    var customTopic by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    SummaryCard(
        modifier = modifier,
        title = "收藏摘要",
        titleIcon = Icons.Default.Star,
        summaryText = favoriteSummary,
        isLoading = isLoading,
        isWaiting = isWaiting,
        generatedAtSuffix = summaryCutoffDateSubtitle(null, favoriteSummaryGeneratedAt),
        generatedAt = favoriteSummaryGeneratedAt,
        onGenerateClick = { onGenerateClick(customTopic.ifBlank { null }) },
        generateCliId = "home.summary.favorite",
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        showKeywordField = true,
        keywordPlaceholder = "输入关键词生成发展轨迹摘要⋯",
        keywordValue = customTopic,
        onKeywordChange = { customTopic = it },
        onTagSelected = { tag -> customTopic = com.xmankevin.lightspot.util.search.KeywordParser.appendKeywordsDedupe(customTopic, com.xmankevin.lightspot.util.search.KeywordParser.parseToKeywords(tag)) },
        trailingContent = null,
        focusManager = focusManager,
        contentPaddingTop = 0.dp,
        lastRunFailed = lastRunFailed,
        generatedByOnDevice = usedOnDevice,
        cloudModelDisplayName = cloudModelDisplayName,
        onOpenTagPanel = onOpenTagPanel,
        instantHeightCollapseWhenCollapsed = instantHeightCollapseWhenCollapsed,
        requireKeywordForGenerate = true,
    )
}

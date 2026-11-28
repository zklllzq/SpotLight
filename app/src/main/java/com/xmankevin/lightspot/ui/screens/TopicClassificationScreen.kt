package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.rememberPagerState
import com.xmankevin.lightspot.ui.unified.TopicTagChipWithMenuGrid
import com.xmankevin.lightspot.ui.unified.UnifiedAnimateUnclippedContentHeight
import com.xmankevin.lightspot.ui.unified.UnifiedDeleteConfirmDialog
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor
import com.xmankevin.lightspot.ui.unified.shouldResetSelection
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.os.SystemClock
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_COMPLETED
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_FAILED
import com.xmankevin.lightspot.data.prefs.TOPIC_STATUS_RUNNING
import com.xmankevin.lightspot.ui.unified.ProvideDenseTagAppearMotionHold
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedDialog
import com.xmankevin.lightspot.ui.components.FollowTagSelectChipGrid
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.adaptive.collectAsStateWithBootstrap
import com.xmankevin.lightspot.ui.unified.UnifiedDialogContentPadding
import com.xmankevin.lightspot.ui.unified.UnifiedDialogFooterConfirmButton
import com.xmankevin.lightspot.ui.unified.UnifiedDialogFooterDismissButton
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedFormField
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.fade.TopicTagRowWithFadeAndBlur
import com.xmankevin.lightspot.ui.unified.TopBarFilterChipSpacing
import com.xmankevin.lightspot.ui.unified.TagPaginationStore
import com.xmankevin.lightspot.ui.components.LocalPanelCoordinator
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.UnifiedFilterTagItem
import com.xmankevin.lightspot.ui.unified.UnifiedTopBarFilterTagRow
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.SettingsSubpageSystemBack
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.paginateTagsByMaxRows
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetchItems
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.UnifiedPagerIndicator
import com.xmankevin.lightspot.ui.business.UnifiedCompareCard
import com.xmankevin.lightspot.ui.business.UnifiedTimelineCard
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
/** 重挂首帧 bootstrap：favoriteLinks / hiddenTags 避免空初值闪空列表。 */
private val topicFavoriteLinksHolder =
    com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder<Set<String>>(emptySet())
private val topicHiddenTagsHolder =
    com.xmankevin.lightspot.ui.adaptive.RotationBootstrapHolder<Set<String>>(emptySet())

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TopicClassificationScreen(
    onBack: () -> Unit,
    onOpenArticle: (String) -> Unit,
    onRetryClassification: () -> Unit = {},
    onRunIncrementalClassification: (List<String>) -> Unit = {},
    onReclassifyAll: () -> Unit = {},
    onRenameFavoriteTag: (String, String) -> Unit = { _, _ -> },
    listState: LazyListState,
    tagRowListState: LazyListState,
    viewModel: TopicClassificationViewModel = viewModel(factory = TopicClassificationViewModel.Factory()),
) {
    val remountSkipListMotion = remember {
        RotationPageStatePreserver.isPresented(
            RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION,
        )
    }
    val newsFeedScroll = rememberNewsFeedBackToTopSession()
    val isPaneActive = LocalPaneActive.current
    val status by viewModel.classificationStatus.collectAsStateWithLifecycle()
    val tagToTopic by viewModel.tagToTopic.collectAsStateWithLifecycle()
    val customTopics by viewModel.customTopics.collectAsStateWithLifecycle()
    val hiddenTagsLoaded by viewModel.hiddenTagsFlow
        .collectAsStateWithBootstrap(holder = topicHiddenTagsHolder, shouldCache = { true })
    val hiddenTags = hiddenTagsLoaded ?: topicHiddenTagsHolder.lastValue
    val favoriteLinksLoaded by viewModel.favoriteLinksFlow
        .collectAsStateWithBootstrap(holder = topicFavoriteLinksHolder, shouldCache = { it.isNotEmpty() })
    val favoriteLinks = favoriteLinksLoaded ?: topicFavoriteLinksHolder.lastValue
    val articleInsights by viewModel.articleInsights.collectAsStateWithLifecycle()
    val articlePodcastLinks by viewModel.articlePodcastLinks.collectAsStateWithLifecycle()
    SideEffect {
        TopicTagSelectionRepository.lastStatus = status
        TopicTagSelectionRepository.lastTagToTopic = tagToTopic
        TopicTagSelectionRepository.lastCustomTopics = customTopics
    }
    var selectedTopic by remember {
        mutableStateOf<String?>(RotationPageStatePreserver.topicSelectedTopic)
    }
    var selectedTags by remember {
        mutableStateOf(RotationPageStatePreserver.topicSelectedTags)
    }
    // 移除 SideEffect：仅在用户点击时写回 Preserver，避免 auto-reset 永久覆盖用户选择
    val selectedTopicKey = remember(selectedTopic) { selectedTopic ?: "全部" }
    LaunchedEffect(selectedTopicKey) { viewModel.setSelectedTopicKey(selectedTopicKey) }
    LaunchedEffect(selectedTopic) { viewModel.setSelectedTopic(selectedTopic) }
    LaunchedEffect(selectedTags) { viewModel.setSelectedTags(selectedTags) }
    LaunchedEffect(Unit) { viewModel.startSummarySubscription() }
    val topicInsight by viewModel.topicInsight.collectAsStateWithLifecycle()
    val globalPanelController = LocalPanelCoordinator.current
    var showAddTopicDialog by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var longPressedTag by remember { mutableStateOf<String?>(null) }
    var longPressedTopic by remember { mutableStateOf<String?>(null) }
    var topicPendingRemoval by remember { mutableStateOf<String?>(null) }
    var showReassignDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var tagToReassign by remember { mutableStateOf<String?>(null) }
    var tagToRename by remember { mutableStateOf<String?>(null) }
    var addTopicForTag by remember { mutableStateOf<String?>(null) }
    val summaryTagsByLink by viewModel.summaryTagsByLink.collectAsStateWithLifecycle()
    val cachedFeedByLink by viewModel.cachedFeedByLink.collectAsStateWithLifecycle()
    val tagSnapshot by viewModel.tagSnapshot.collectAsStateWithLifecycle()
    val density = LocalDensity.current

    val topics by viewModel.topics.collectAsStateWithLifecycle()

    LaunchedEffect(topics, selectedTopic, customTopics, tagToTopic) {
        // topics 恒含「全部」，不可用 topics.isNotEmpty() 作 settle；须等真实 tagToTopic 就绪
        if (shouldResetSelection(
                currentSelected = selectedTopic,
                validKeys = customTopics + topics,
                dataSettled = tagToTopic.isNotEmpty(),
                defaultValue = "全部",
            )
        ) {
            selectedTopic = "全部"
        }
    }

    // 主题显示的提及数 = 其分类下各标签的提及数之和（非标签个数）
    val topicToCount by viewModel.topicToCount.collectAsStateWithLifecycle()

    val tagsForTopic by viewModel.tagsForTopic.collectAsStateWithLifecycle()

    // 避免任务完成后立即再次触发增量：仅当「非从 RUNNING 刚变为 COMPLETED」且存在未分类标签时入队一次；仅考虑当前收藏列表中的文章对应的标签
    var lastStatus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(summaryTagsByLink, tagToTopic, status, favoriteLinks, hiddenTags) {
        if (status == TOPIC_STATUS_RUNNING) {
            lastStatus = TOPIC_STATUS_RUNNING
            return@LaunchedEffect
        }
        if (status != TOPIC_STATUS_COMPLETED) return@LaunchedEffect
        if (summaryTagsByLink.isEmpty()) return@LaunchedEffect
        // 刚从 RUNNING 变为 COMPLETED 时不再自动入队，避免推理任务列表中出现“又有一个主题分类任务”
        if (lastStatus == TOPIC_STATUS_RUNNING) {
            lastStatus = TOPIC_STATUS_COMPLETED
            return@LaunchedEffect
        }
        lastStatus = TOPIC_STATUS_COMPLETED

        val allTags = withContext(Dispatchers.Default) {
            summaryTagsByLink.filterKeys { it in favoriteLinks }.values
                .asSequence()
                .flatten()
                .map { it.trim() }
                .filter { it.isNotBlank() && it !in hiddenTags }
                .toSet()
        }
        if (allTags.isEmpty()) return@LaunchedEffect

        val unclassified = allTags
            .filter { it !in tagToTopic }
            .sorted()

        if (unclassified.isEmpty()) {
            TopicTagSelectionRepository.lastIncrementalRequestSignature = null
            viewModel.setLastIncrementalSignature(null)
            return@LaunchedEffect
        }

        // 签名基于 allTags 全量集合而非 unclassified（未归类子集）。
        //
        // 背景：上一版用 unclassified 作签名时，若本轮分类只归类了部分 tag（例如端侧输出截断导致
        // LLM 没覆盖全部输入标签），下次进页 unclassified 变小 → 签名不同 → 再次自动触发。用户反复
        // 进出「关注主题设置页」会看到主题分类任务反复入队。
        //
        // 改用 allTags：只要收藏列表里的全量标签集合没变，就不会再自动触发；新增收藏 → allTags 扩大
        // → 签名变 → 触发；删除收藏 → 同理。遗漏的未归类 tag 想要重跑，用页面内「重试主题分类」按钮
        // 显式触发，不再自动兜底造成重复。
        val signature = allTags.sorted().joinToString(separator = "\u0001")
        // DataStore 为权威：后台分类任务完成后写入签名；内存缓存仅作冷启动前的回退。
        val cachedSig = viewModel.lastIncrementalSignature()
            ?: TopicTagSelectionRepository.lastIncrementalRequestSignature
        if (cachedSig == signature) return@LaunchedEffect
        // 诊断日志：用户多次反馈「主题分类重复执行」，实际原因多为收藏新文章→新增标签→签名变→增量分类
        // 重新入队（属预期行为）。打印 diff 让验证时能分辨「真重复跑」vs「新 tag 触发」。
        val cachedTagCount = cachedSig?.split('\u0001')?.size ?: 0
        val newTags = if (cachedSig != null) {
            val cachedTags = cachedSig.split('\u0001').toSet()
            allTags.filter { it !in cachedTags }.take(5)
        } else emptyList()
        android.util.Log.i(
            "TopicClassify",
            "signature changed: prevTagCount=$cachedTagCount, nowTagCount=${allTags.size}, unclassifiedCount=${unclassified.size}, " +
                (if (newTags.isNotEmpty()) "newTagSample=$newTags" else "reason=初次或已清空缓存")
        )
        TopicTagSelectionRepository.lastIncrementalRequestSignature = signature
        viewModel.setLastIncrementalSignature(signature)
        viewModel.runIncrementalTopicClassification(unclassified)
    }

    val items by viewModel.items.collectAsStateWithLifecycle()
    val topicCardLazyKeys = remember(items) { items.map { it.link } }
    var tagPageHeightMoving by remember { mutableStateOf(false) }
    val topicCardMotion = rememberCardListSoftMotionPolicy(
        lazyKeys = topicCardLazyKeys,
        // 标签分页高度跟手时，下面资讯卡的 placement 必须是 null，否则弹簧会落后于高度。
        followContentHeight = tagPageHeightMoving,
        freezeToIdle = remountSkipListMotion,
        listState = listState,
    )
    val displayCopy = rememberFeedSidecarDisplayCopy(items)

    val hasExistingData = tagToTopic.isNotEmpty() || summaryTagsByLink.isNotEmpty()
    val remountSkipHeavyGate = RotationPageStatePreserver.isPresented(
        RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION,
    )
    // 重挂时 status 初值可能短暂 idle：有缓存/已展示过则仍挂列表，避免闪空占位
    val showFullListContent = status == TOPIC_STATUS_COMPLETED ||
        (status == TOPIC_STATUS_RUNNING && hasExistingData) ||
        (remountSkipHeavyGate && hasExistingData)
    // 有数据即标记：不依赖 heavy 门控，旋转前已进过页即可跳过空占位
    LaunchedEffect(hasExistingData, showFullListContent) {
        if (hasExistingData || showFullListContent) {
            RotationPageStatePreserver.markPresented(RotationPageStatePreserver.KEY_TOPIC_CLASSIFICATION)
        }
    }
    val topBarBackplateAlphaValue = topBarBackplateAlpha(
        contentOffsetPx = 0,
        thresholdPx = topBarBackplateThresholdPx(),
    )
    if (isPaneActive) {
        SettingsSubpageSystemBack(onBack = onBack)
    }
    UnifiedTopBarPageShell(
        backplateAlpha = topBarBackplateAlphaValue,
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                title = "关注主题",
                onBack = onBack,
                backCliHitId = "nav.settings.back",
                actions = {
                    if (status == TOPIC_STATUS_COMPLETED || status == TOPIC_STATUS_RUNNING) {
                        Box {
                            UnifiedCircleButton(
                                onClick = { moreMenuExpanded = true },
                                icon = Icons.Default.MoreVert,
                                contentDescription = "更多",
                                cliId = "settings.topic.more",
                            )
                            UnifiedMenu(
                                expanded = moreMenuExpanded,
                                onDismissRequest = { moreMenuExpanded = false },
                            ) {
                                UnifiedMenuItem(
                                    text = { DisplayText("添加主题") },
                                    cliId = "settings.topic.custom.add",
                                    leadingIcon = {
                                        UnifiedIcon(
                                            Icons.Default.Add,
                                            contentDescription = null,
                                            tint = LocalContentColor.current,
                                            size = UnifiedIconSize.Dp20,
                                        )
                                    },
                                    onClick = { showAddTopicDialog = true },
                                )
                                UnifiedMenuItem(
                                    text = { DisplayText("已隐藏的标签") },
                                    cliId = "panel.show.hidden_tags",
                                    leadingIcon = {
                                        UnifiedIcon(
                                            Icons.Default.VisibilityOff,
                                            contentDescription = null,
                                            tint = LocalContentColor.current,
                                            size = UnifiedIconSize.Dp20,
                                        )
                                    },
                                    onClick = { globalPanelController.showHiddenTags() },
                                )
                                UnifiedMenuItem(
                                    text = { DisplayText("重新分类") },
                                    cliId = "settings.topic.reclassify",
                                    leadingIcon = {
                                        UnifiedIcon(
                                            Icons.Default.SwapHoriz,
                                            contentDescription = null,
                                            tint = LocalContentColor.current,
                                            size = UnifiedIconSize.Dp20,
                                        )
                                    },
                                    onClick = { viewModel.reclassifyAllWithCustomTopics() },
                                )
                            }
                        }
                    }
                },
                belowToolbarContent = {
                    ComposeCostProbe("topic.topbarTags") {
                    Column(modifier = Modifier.fillMaxWidth().wrapContentHeight().measureCostProbe("topic.topbarTags")) {
                        if (topics.isNotEmpty() || status == TOPIC_STATUS_RUNNING) {
                            UnifiedTopBarFilterTagRow(
                                items = topics.map { topic ->
                                    val isCustom = topic in customTopics
                                    UnifiedFilterTagItem(
                                        key = topic,
                                        label = topic,
                                        selected = selectedTopic == topic,
                                        trailingCount = topicToCount[topic]?.takeIf { it > 0 },
                                        leadingIcon = if (isCustom) Icons.Default.Star else null,
                                        cliId = "settings.topic.select.$topic",
                                        onClick = {
                                            selectedTopic = topic
                                            selectedTags = emptySet()
                                            RotationPageStatePreserver.topicSelectedTopic = topic
                                            RotationPageStatePreserver.topicSelectedTags = emptySet()
                                        },
                                        onLongClick = if (isCustom) {
                                            { longPressedTopic = topic }
                                        } else null,
                                    )
                                },
                                itemOverlay = { item ->
                                    val isCustom = item.key in customTopics
                                    if (isCustom && longPressedTopic == item.key) {
                                        UnifiedMenu(
                                            expanded = true,
                                            onDismissRequest = { longPressedTopic = null },
                                        ) {
                                            UnifiedMenuItem(
                                                text = { DisplayText("移除主题") },
                                                cliId = "settings.topic.custom.remove.${item.key}",
                                                leadingIcon = {
                                                    UnifiedIcon(
                                                        Icons.Default.Delete,
                                                        contentDescription = null,
                                                        tint = unifiedDestructiveActionColor(),
                                                        size = UnifiedIconSize.Dp20,
                                                    )
                                                },
                                                onClick = {
                                                    topicPendingRemoval = item.key
                                                    longPressedTopic = null
                                                },
                                            )
                                        }
                                    }
                                },
                                listState = tagRowListState,
                            )
                        }
                    }
                    }
                },
            )
        },
        overlay = { _ ->
            if (isPaneActive && showFullListContent) {
                UnifiedBackToTop(
                    listState = listState,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp),
                    cliId = "list.top.topic_classification",
                    itemSizeLedgerKey = Triple(selectedTopicKey, selectedTags, showFullListContent),
                    onBackToTopScrollInProgressChange = { inProgress ->
                        newsFeedScroll.onBackToTopProgress(
                            inProgress,
                            if (inProgress) topFeedCoverUrlsForPrefetchItems(items) else emptyList(),
                        )
                    },
                )
            }
        },
        content = { topBarHeight ->
        val listPadding = PaddingValues(top = SettingsSubpageFirstContentTopGap, bottom = 16.dp + pageBottomEdgeClearance())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .measureCostProbe("topic.content")
                .background(com.xmankevin.lightspot.ui.theme.contentAreaBackground())
        ) {
            when {
                showFullListContent || remountSkipHeavyGate -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // 关注主题页使用与首页一致的快速滚动检测，驱动 LocalFastScrolling 以在快滑时降低图片等渲染成本
                        val coverPrefetchEntries = remember(items) {
                            { feedCoverPrefetchEntries(items) { it.link } }
                        }
                        ProvideNewsFeedListScroll(
                            listState = listState,
                            session = newsFeedScroll,
                            coverPrefetchEntries = coverPrefetchEntries,
                            surface = "topic_classification",
                        ) {
                        // Host 在 LazyColumn 硬裁之外，分页标签长按形变才能穿出区域上边缘
                        UnifiedInteractiveChromeClipEscapeHost(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { clip = false },
                        ) {
                        // 资讯是列表最后一段：前面的进度条 / 时间线 / 标签区个数随状态变，按总数倒推下标。
                        com.xmankevin.lightspot.ui.unified.RevealEntryOnReturn(listState) { link ->
                            val position = items.indexOfFirst { it.link == link }
                            if (position < 0) null else listState.layoutInfo.totalItemsCount - items.size + position
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().measureCostProbe("topic.lazy"),
                            // 水平不加 padding，避免 LazyList 裁剪；标签分页 item 占满宽以突破左右边距，其余 item 根节点加 padding(horizontal = 16.dp)
                            contentPadding = PaddingValues(
                                start = 0.dp,
                                top = topBarHeight + listPadding.calculateTopPadding(),
                                end = 0.dp,
                                bottom = listPadding.calculateBottomPadding()
                            )
                        ) {
                            if (status == TOPIC_STATUS_RUNNING) {
                                item(key = "classification_progress") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Spacer(Modifier.height(6.dp))
                                        DisplayText(
                                            "正在标签分类⋯",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }
                            }
                            item(key = "topic_insight_stack", contentType = "topic_insight") {
                                if (selectedTopic != null && selectedTopic != "全部" &&
                                    com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                        UnifiedTimelineCard(
                                            title = "主题时间线 / 事件跟进",
                                            timeline = topicInsight?.timelineSummary?.let { listOf(it) } ?: listOf("正在生成主题时间线⋯")
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        UnifiedCompareCard(
                                            title = "观点分歧卡 / 多源对照阅读",
                                            consensus = topicInsight?.consensus ?: listOf("待生成"),
                                            disagreements = topicInsight?.disagreements ?: listOf("待生成"),
                                            unknowns = topicInsight?.missingPerspectives ?: listOf("待生成")
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            // v14810 优化6：未启用功能仅 debug 可见
                                            if (com.xmankevin.lightspot.ui.FeatureFlags.showResearchTools) {
                                                UnifiedCapsuleButton(
                                                    onClick = {
                                                        val topicName = selectedTopic ?: return@UnifiedCapsuleButton
                                                        viewModel.addToWatchlist(topicName)
                                                    },
                                                    icon = Icons.Default.Add,
                                                    text = "加入关注对象",
                                                    cliId = selectedTopic?.let { "settings.topic.watchlist.add.$it" },
                                                )
                                                UnifiedCapsuleButton(
                                                    onClick = {
                                                        val topicName = selectedTopic ?: return@UnifiedCapsuleButton
                                                        viewModel.addBriefDraft(topicName, topicInsight)
                                                    },
                                                    icon = Icons.Default.AutoAwesome,
                                                    text = "生成研究简报",
                                                    cliId = selectedTopic?.let { "settings.topic.brief.add.$it" },
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(12.dp))
                                    }
                                }
                            }
                            item(key = "topics_and_tags", contentType = "topics_and_tags") {
                                ComposeCostProbe("topic.tagGrid") {
                                ProvideDenseTagAppearMotionHold {
                                // 禁止 animateContentSize：横滑跟高时它滞后裁切，下移的指示器会闪没。
                                // 本宿主横滑当帧跟高、切主题等变化按动画高度揭开（按压形变走列表外层逃逸层）。
                                UnifiedAnimateUnclippedContentHeight(clipToAnimatedHeight = true) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .measureCostProbe("topic.tagGrid")
                                        .padding(bottom = 20.dp)
                                ) {
                                    if (tagsForTopic.isNotEmpty()) {
                                        TopicTagChipWithMenuGrid(
                                            tags = tagsForTopic,
                                            selectedTags = selectedTags,
                                            tagMentionCounts = tagSnapshot.tagMentionCounts,
                                            longPressedTag = longPressedTag,
                                            onPageHeightMotion = { tagPageHeightMoving = it },
                                            onTagToggle = { tag ->
                                                selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
                                                RotationPageStatePreserver.topicSelectedTags = selectedTags
                                            },
                                            onTagLongClick = { tag -> longPressedTag = tag },
                                            onDismissMenu = { longPressedTag = null },
                                            onHideTag = { tag ->
                                                viewModel.addHiddenTag(tag)
                                                selectedTags = selectedTags - tag
                                                RotationPageStatePreserver.topicSelectedTags = selectedTags
                                            },
                                            onRenameTag = { tag ->
                                                tagToRename = tag
                                                showRenameDialog = true
                                            },
                                            onReassignTag = { tag ->
                                                tagToReassign = tag
                                                showReassignDialog = true
                                            },
                                        )
                                    }
                                }
                                }
                                }
                                }
                            }
                            if (items.isEmpty()) {
                                item(key = "empty", contentType = "empty") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .fillParentMaxHeight(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        UnifiedEmptyState(text = "暂无符合该主题的资讯")
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = items,
                                    key = { _, it -> it.link },
                                    contentType = { _, _ -> "feed_card" }
                                ) { index, item ->
                                    val itemModifier = cardListSoftAnimateItemModifier(
                                        motion = topicCardMotion.motionForKey(item.link),
                                        motionSuppress = newsFeedScroll.motionSuppress,
                                        base = Modifier.padding(horizontal = 16.dp),
                                    )
                                    ComposeCostProbe("topic.feed") {
                                    Column(modifier = itemModifier.measureCostProbe("topic.feed")) {
                                        TopicClassificationFeedItem(
                                            item = item,
                                            index = index,
                                            // 三.2：关注主题不表意已读。
                                            isRead = false,
                                            isFavorited = item.link in favoriteLinks,
                                            isHasPodcast = item.link in articlePodcastLinks,
                                            tags = summaryTagsByLink[item.link].orEmpty(),
                                            articleInsights = articleInsights,
                                            formattedTitle = displayCopy.rememberForLink(item.link).formattedTitle,
                                            modifier = Modifier,
                                            onOpenArticle = onOpenArticle
                                        )
                                    }
                                    }
                                }
                            }
                        }
                        }
                        }
                    }
                }
                status == TOPIC_STATUS_RUNNING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topBarHeight + SettingsSubpageFirstContentTopGap),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        UnifiedEmptyState(text = "标签主题分类中，请稍候")
                    }
                }
                status == TOPIC_STATUS_FAILED -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topBarHeight + SettingsSubpageFirstContentTopGap)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        UnifiedEmptyState(
                            text = "标签主题分类失败",
                            icon = Icons.Default.Error
                        )
                        Spacer(Modifier.height(24.dp))
                        UnifiedCapsuleButton(text = "重试", icon = Icons.Default.Refresh, onClick = { viewModel.retryTopicClassification() }, cliId = "settings.topic.retry")
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = topBarHeight + SettingsSubpageFirstContentTopGap),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (summaryTagsByLink.isEmpty() && tagToTopic.isEmpty()) {
                            UnifiedEmptyState(
                                text = "暂无收藏文章标签，收藏文章后自动生成",
                                icon = Icons.Outlined.BookmarkBorder
                            )
                        } else {
                            UnifiedEmptyState(text = "标签主题分类中，请稍候")
                        }
                    }
                }
            }
        }
        },
    )

    // Add custom topic dialog
    if (showAddTopicDialog) {
        var topicInput by remember { mutableStateOf("") }
        UnifiedDialog(
            onDismissRequest = {
                showAddTopicDialog = false
                addTopicForTag = null
            },
            title = "添加自定义主题",
            confirmText = "保存",
            onConfirm = {
                val trimmed = topicInput.trim()
                if (trimmed.isNotBlank()) {
                    viewModel.addCustomTopic(trimmed, addTopicForTag)
                    selectedTopic = trimmed
                    selectedTags = emptySet()
                    RotationPageStatePreserver.topicSelectedTopic = trimmed
                    RotationPageStatePreserver.topicSelectedTags = emptySet()
                    addTopicForTag = null
                }
            },
            content = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    UnifiedFormField(
                        value = topicInput,
                        onValueChange = { topicInput = it },
                        placeholder = "输入主题名称",
                        leadingIcon = Icons.Default.Category,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        elevated = false,
                        cliId = "settings.topic.custom.name",
                    )
                }
            }
        )
    }

    topicPendingRemoval?.let { topicKey ->
        UnifiedDeleteConfirmDialog(
            onDismissRequest = { topicPendingRemoval = null },
            text = "确定要移除主题「$topicKey」吗？",
            onConfirm = {
                val removing = topicKey
                topicPendingRemoval = null
                viewModel.removeCustomTopic(removing)
                if (selectedTopic == removing) {
                    selectedTopic = "全部"
                    selectedTags = emptySet()
                    RotationPageStatePreserver.topicSelectedTopic = "全部"
                    RotationPageStatePreserver.topicSelectedTags = emptySet()
                }
            },
        )
    }

    if (showReassignDialog && tagToReassign != null) {
        val tag = tagToReassign ?: return
        val existingTopics = topics.filter { it != "全部" }
        val currentTopic = tagToTopic[tag]
        var reassignMenuExpanded by remember { mutableStateOf(false) }
        var chosenTopic by remember(tag) { mutableStateOf(currentTopic) }
        UnifiedDialog(
            onDismissRequest = {
                showReassignDialog = false
                tagToReassign = null
            },
            title = "修改归属主题",
            showDismissButton = false,
            dismissContent = {
                UnifiedDialogFooterDismissButton(
                    onClick = {
                        // 取消：不写库，丢弃本次选择
                        showReassignDialog = false
                        tagToReassign = null
                    },
                )
            },
            confirmContent = {
                UnifiedDialogFooterConfirmButton(
                    text = "保存",
                    onClick = {
                        val topic = chosenTopic
                        if (topic != null && topic != currentTopic) {
                            viewModel.mergeTagToTopic(tag, topic)
                        }
                        showReassignDialog = false
                        tagToReassign = null
                    },
                )
            },
            content = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    UnifiedSectionLabel(
                        text = "标签「$tag」当前归属主题",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp),
                        isFirstSection = true,
                    )
                    UnifiedMenuSettingRow(
                        label = "已有主题",
                        selectedText = chosenTopic ?: "选择主题",
                        onCardClick = { reassignMenuExpanded = true },
                        containerColor = contentAreaBackground(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        UnifiedMenu(
                            expanded = reassignMenuExpanded,
                            onDismissRequest = { reassignMenuExpanded = false },
                        ) {
                            existingTopics.forEach { topic ->
                                UnifiedMenuItem(
                                    text = { DisplayText(topic) },
                                    cliId = "settings.topic.reassign.pick.$topic",
                                    onClick = {
                                        // 仅更新选中态并收起菜单；确认后才落库
                                        chosenTopic = topic
                                        reassignMenuExpanded = false
                                    },
                                    selected = chosenTopic == topic,
                                )
                            }
                        }
                    }
                }
            },
        )
    }

    if (showRenameDialog && tagToRename != null) {
        val tag = tagToRename ?: return
        var renameInput by remember(tag) {
            mutableStateOf(TextFieldValue(tag, TextRange(tag.length)))
        }
        val renameFocusRequester = remember(tag) { FocusRequester() }
        val renameScope = rememberCoroutineScope()
        val existingTags = remember(tagSnapshot, tag) {
            tagsAvailableForRename(tagSnapshot.tagMentionCounts, tag)
        }
        val selectedExistingTags = selectedRenameTagFromInput(renameInput.text, existingTags)
        UnifiedDialog(
            onDismissRequest = {
                showRenameDialog = false
                tagToRename = null
            },
            title = "重命名标签",
            confirmText = "保存",
            onConfirm = {
                val trimmed = renameInput.text.trim()
                if (trimmed.isNotBlank() && trimmed != tag) {
                    viewModel.renameFavoriteTag(tag, trimmed)
                }
                showRenameDialog = false
                tagToRename = null
            },
            content = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    UnifiedFormField(
                        value = renameInput,
                        onValueChange = { renameInput = it },
                        placeholder = "输入新标签名",
                        cliId = "settings.topic.tag.rename",
                        leadingIcon = Icons.AutoMirrored.Filled.Label,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(renameFocusRequester),
                        elevated = false,
                    )
                    if (existingTags.isNotEmpty()) {
                        FollowTagSelectChipGrid(
                            tags = existingTags,
                            selectedTags = selectedExistingTags,
                            tagMentionCounts = tagSnapshot.tagMentionCounts,
                            sectionLabel = "选择已有标签",
                            isFirstSection = false,
                            singleSelect = true,
                            // 与弹窗内容区 24dp 同值：静止对齐 FormField，横滑穿到弹窗卡片边缘
                            parentHorizontalPadding = UnifiedDialogContentPadding,
                            contentHorizontalPadding = UnifiedDialogContentPadding,
                            sectionLabelStartPadding = 8.dp,
                            onTagClick = { chosen ->
                                renameInput = TextFieldValue(chosen, TextRange(chosen.length))
                                renameScope.launch { renameFocusRequester.requestFocus() }
                            },
                            cliIdPrefix = "settings.topic.tags.",
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun TopicClassificationFeedItem(
    item: FeedItem,
    index: Int,
    isRead: Boolean,
    isFavorited: Boolean,
    isHasPodcast: Boolean = false,
    tags: List<String> = emptyList(),
    articleInsights: Map<String, ArticleInsight>,
    formattedTitle: String? = null,
    modifier: Modifier,
    onOpenArticle: (String) -> Unit
) {
    if (index > 0) Spacer(Modifier.height(12.dp))
    val insight = articleInsights[item.link]
    FeedCard(
        item = item,
        modifier = modifier.cliHit("article.card.${item.link}"),
        isRead = isRead,
        isFavorited = isFavorited,
        isHasPodcast = isHasPodcast,
        displayTags = null, // 关注主题页不展示收藏摘要生成的标签
        quickReadSummary = insight?.quickConclusion,
        relevanceReason = insight?.relevanceReason,
        changeSummary = insight?.changeSummary,
        formattedTitle = formattedTitle,
        onClick = { onOpenArticle(item.link) }
    )
}

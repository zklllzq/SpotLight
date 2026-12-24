package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead
import com.xmankevin.lightspot.data.insight.profile.hasPersistedProfile
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.data.prefs.displayLabel
import com.xmankevin.lightspot.data.prefs.AiProfileDailyCapTier
import com.xmankevin.lightspot.data.prefs.AiProfileDebounceTier
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.LocalHomeFeedSkipInitialListAnimations
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetchItems
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.ui.unified.UnifiedFlowTagRow
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.UnifiedMenuSettingRow
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelItem
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabelSpacerItem
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.UnifiedTipBanner
import com.xmankevin.lightspot.ui.unified.display.displayCopyForUi
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import com.xmankevin.lightspot.util.display.DisplayTextKind

private const val ReadingPreviewCount = 3

@Composable
fun MyAiProfileScreen(
    onBack: () -> Unit,
    onOpenArticle: (link: String) -> Unit = {},
    onOpenReadingMore: () -> Unit = {},
    listState: LazyListState,
    viewModel: MyAiProfileViewModel = viewModel(factory = MyAiProfileViewModel.Factory()),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resolvedListState = listState
    val newsFeedScroll = rememberNewsFeedBackToTopSession()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.onScreenVisible()
        viewModel.events.collect { event ->
            when (event) {
                is MyAiProfileUiEvent.OpenArticle -> onOpenArticle(event.link)
                MyAiProfileUiEvent.ArticleExpired ->
                    showDisplayToast(context, "资讯已过期", Toast.LENGTH_SHORT)
            }
        }
    }

    val profile = uiState.profile
    val persistedProfile = profile?.takeIf { it.hasPersistedProfile() }
    val cachedFeedItems by viewModel.cachedFeedItems.collectAsStateWithLifecycle()
    LaunchedEffect(persistedProfile) {
        if (persistedProfile != null) {
            RotationPageStatePreserver.markPresented(RotationPageStatePreserver.KEY_MY_AI_PROFILE)
        }
    }
    // 重挂首帧跳过列表位移动画；consumer 用 remember 锁定首帧，无需 480ms delay。
    val presentedOnEnter = remember {
        RotationPageStatePreserver.isPresented(RotationPageStatePreserver.KEY_MY_AI_PROFILE)
    }
    val cachedFeedByLink = remember(cachedFeedItems) {
        cachedFeedItems.associateBy { it.link }
    }
    val readLinks by viewModel.readLinks.collectAsStateWithLifecycle()
    val favoriteLinks by viewModel.favoriteLinks.collectAsStateWithLifecycle()
    val readingFeedEntries = remember(uiState.readingFacts, cachedFeedByLink) {
        uiState.readingFacts.mapNotNull { fact ->
            val link = fact.link.trim().ifBlank { return@mapNotNull null }
            cachedFeedByLink[link]?.let { feedItem ->
                MyAiProfileReadingFeedEntry(fact = fact, feedItem = feedItem)
            }
        }
    }
    // 本页只外露最新三条，展示副本和封面预热也只按这三条算。
    val readingPreview = remember(readingFeedEntries) { readingFeedEntries.take(ReadingPreviewCount) }
    val feedItemsForCopy = remember(readingPreview) { readingPreview.map { it.feedItem } }
    val displayCopy = rememberFeedSidecarDisplayCopy(feedItemsForCopy)
    val coverPrefetchEntries = remember(feedItemsForCopy) {
        { feedCoverPrefetchEntries(feedItemsForCopy) { "reading_${it.link}" } }
    }
    CompositionLocalProvider(
        LocalHomeFeedSkipInitialListAnimations provides presentedOnEnter,
    ) {
    ProvideNewsFeedListScroll(
        listState = resolvedListState,
        session = newsFeedScroll,
        coverPrefetchEntries = coverPrefetchEntries,
        surface = "my_ai_profile",
    ) {
    SettingsSubpageLazyScaffold(
        title = "我的习惯",
        onBack = onBack,
        listState = resolvedListState,
        modifier = Modifier.testTag("my_ai_profile_screen"),
        listModifier = Modifier.testTag("my_ai_profile_list"),
        overlay = { state, _ ->
            UnifiedBackToTop(
                listState = state,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.my_ai_profile",
                itemSizeLedgerKey = uiState.showDailyCapHint,
                onBackToTopScrollInProgressChange = { inProgress ->
                    newsFeedScroll.onBackToTopProgress(
                        inProgress,
                        if (inProgress) {
                            topFeedCoverUrlsForPrefetchItems(feedItemsForCopy)
                        } else {
                            emptyList()
                        },
                    )
                },
            )
        },
    ) {
            item(key = "settings_cap_hint") {
                UnifiedTipBanner(
                    visible = uiState.showDailyCapHint,
                    text = "今日自动刷新已达上限，待处理变更将合并至明日。",
                    modifier = Modifier.fillMaxWidth(),
                    bottomSpacing = 12.dp,
                    icon = Icons.Default.Schedule,
                )
            }
            item(key = "hero") {
                ProfileHeroCard(
                    profile = profile,
                    isRefreshing = uiState.isRefreshing,
                    loadingLabel = uiState.loadingLabel,
                    vectorCount = uiState.niVectorCount,
                    onRefresh = viewModel::refreshProfile,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            myAiProfileInsightItems(uiState, viewModel)
            persistedProfile?.let { p ->
                if (p.topFollowTopics.isNotEmpty()) {
                    item(key = "topics_spacer") {
                        UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
                    }
                    item(key = "topics_label") {
                        UnifiedSectionLabelItem(
                            text = "关注主题",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item(key = "topics") {
                        ProfileTagContentCard(
                            tags = p.topFollowTopics,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (p.topFollowTags.isNotEmpty()) {
                    item(key = "follow_tags_spacer") {
                        UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
                    }
                    item(key = "follow_tags_label") {
                        UnifiedSectionLabelItem(
                            text = "关注标签",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item(key = "follow_tags") {
                        ProfileTagContentCard(
                            tags = p.topFollowTags,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (p.notInterestedThemes.isNotEmpty()) {
                    item(key = "ni_themes_spacer") {
                        UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
                    }
                    item(key = "ni_themes_label") {
                        UnifiedSectionLabelItem(
                            text = "排斥主题",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item(key = "ni_themes") {
                        ProfileTagContentCard(
                            tags = p.notInterestedThemes,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (p.notInterestedSampleTitles.isNotEmpty()) {
                    item(key = "ni_samples_spacer") {
                        UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
                    }
                    item(key = "ni_samples_label") {
                        UnifiedSectionLabelItem(
                            text = "不感兴趣样例",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item(key = "ni_samples") {
                        ProfileNotInterestedSampleContentCard(
                            titles = p.notInterestedSampleTitles,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (readingFeedEntries.isNotEmpty()) {
                    item(key = "reading_spacer") {
                        UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
                    }
                    item(key = "reading_label") {
                        UnifiedSectionLabelItem(
                            text = "近期阅读",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    itemsIndexed(
                        items = readingPreview,
                        key = { _, entry -> "reading_${entry.feedItem.link}" },
                    ) { index, entry ->
                        MyAiProfileReadingFeedRow(
                            index = index,
                            entry = entry,
                            isRead = entry.feedItem.link in readLinks,
                            isFavorited = entry.feedItem.link in favoriteLinks,
                            formattedTitle = resolveReadingFactFormattedTitle(
                                sidecarTitle = displayCopy.rememberForLink(entry.feedItem.link).formattedTitle,
                                factTitle = entry.fact.title,
                                feedTitle = entry.feedItem.title,
                            ),
                            onClick = { viewModel.onReadingFactClick(entry.feedItem.link) },
                        )
                    }
                    if (readingFeedEntries.size > ReadingPreviewCount) {
                        item(key = "reading_more") {
                            Spacer(modifier = Modifier.height(12.dp))
                            UnifiedCard(
                                onClick = onOpenReadingMore,
                                modifier = Modifier.fillMaxWidth(),
                                groupPosition = UnifiedCardGroupPosition.Single,
                                anchorKey = "my_ai_profile_reading",
                                cliId = "settings.profile.reading.more",
                            ) {
                                UnifiedCardRow(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    leading = {
                                        DisplayText(
                                            text = "查看更多",
                                            kind = DisplayTextKind.Body,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    },
                                    trailing = {
                                        UnifiedIcon(
                                            image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            size = UnifiedIconSize.Dp20,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
            item(key = "settings_spacer") {
                UnifiedSectionLabelSpacerItem(modifier = Modifier.fillMaxWidth())
            }
            item(key = "settings_label") {
                UnifiedSectionLabelItem(
                    text = "画像刷新",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "settings_rows") {
                MyAiProfileRefreshSettingRows(
                    debounceLabel = uiState.debounceLabel,
                    dailyCapLabel = uiState.dailyCapLabel,
                    onDebounceSelected = viewModel::setDebounceTier,
                    onDailyCapSelected = viewModel::setDailyCapTier,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
    }
    }
    }
}

@Composable
private fun MyAiProfileRefreshSettingRows(
    debounceLabel: String,
    dailyCapLabel: String,
    onDebounceSelected: (AiProfileDebounceTier) -> Unit,
    onDailyCapSelected: (AiProfileDailyCapTier) -> Unit,
    modifier: Modifier = Modifier,
) {
    var debounceMenuExpanded by remember { mutableStateOf(false) }
    var capMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        UnifiedMenuSettingRow(
            label = "合并间隔",
            selectedText = debounceLabel,
            onCardClick = { debounceMenuExpanded = true },
            groupPosition = UnifiedCardGroupPosition.First,
            modifier = Modifier.fillMaxWidth(),
            cliId = "settings.profile.debounce",
        ) {
            UnifiedMenu(
                expanded = debounceMenuExpanded,
                onDismissRequest = { debounceMenuExpanded = false },
            ) {
                AiProfileDebounceTier.entries.forEach { tier ->
                    UnifiedMenuItem(
                        text = { DisplayText(tier.displayLabel(), kind = DisplayTextKind.Button) },
                        onClick = {
                            onDebounceSelected(tier)
                            debounceMenuExpanded = false
                        },
                        selected = tier.displayLabel() == debounceLabel,
                        cliId = "settings.profile.debounce.option.${tier.name}",
                    )
                }
            }
        }
        UnifiedMenuSettingRow(
            label = "每日自动上限",
            selectedText = dailyCapLabel,
            onCardClick = { capMenuExpanded = true },
            groupPosition = UnifiedCardGroupPosition.Last,
            modifier = Modifier.fillMaxWidth(),
            cliId = "settings.profile.daily_cap",
        ) {
            UnifiedMenu(
                expanded = capMenuExpanded,
                onDismissRequest = { capMenuExpanded = false },
            ) {
                AiProfileDailyCapTier.entries.forEach { tier ->
                    UnifiedMenuItem(
                        text = { DisplayText(tier.displayLabel(), kind = DisplayTextKind.Button) },
                        onClick = {
                            onDailyCapSelected(tier)
                            capMenuExpanded = false
                        },
                        selected = tier.displayLabel() == dailyCapLabel,
                        cliId = "settings.profile.daily_cap.option.${tier.name}",
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileTagContentCard(
    tags: List<String>,
    modifier: Modifier = Modifier,
) {
    UnifiedCard(
        onClick = {},
        modifier = modifier,
        groupPosition = UnifiedCardGroupPosition.Single,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            UnifiedFlowTagRow(items = tags.filter { it.isNotBlank() }) { tag ->
                UnifiedTag(
                    text = tag,
                    size = UnifiedTagSize.Normal,
                    displayOnly = true,
                )
            }
        }
    }
}

@Composable
private fun ProfileNotInterestedSampleContentCard(
    titles: List<String>,
    modifier: Modifier = Modifier,
) {
    UnifiedCard(
        onClick = {},
        modifier = modifier,
        groupPosition = UnifiedCardGroupPosition.Single,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            titles
                .filter { it.isNotBlank() }
                .take(10)
                .forEach { line ->
                    DisplayText(
                        text = "· $line",
                        kind = DisplayTextKind.Body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
        }
    }
}

internal data class MyAiProfileReadingFeedEntry(
    val fact: AiProfileReadingFactRecord,
    val feedItem: FeedItem,
)

/** sidecar 优先；缺失时用阅读事实 / FeedItem 标题经 Gateway 兜底（FeedCard 只认 formattedTitle）。 */
internal fun resolveReadingFactFormattedTitle(
    sidecarTitle: String?,
    factTitle: String,
    feedTitle: String,
): String {
    sidecarTitle?.takeIf { it.isNotBlank() }?.let { return it }
    val raw = factTitle.trim().ifBlank { feedTitle.trim() }
    if (raw.isBlank()) return ""
    return displayCopyForUi(raw, DisplayTextKind.Title)
}

internal fun buildReadingFactMetaPreview(fact: AiProfileReadingFactRecord): FeedCardMetaPreview {
    return FeedCardMetaPreview(
        label = triageLabelText(fact.triageLabel),
        body = "阅读深度 ${(fact.engagementRatio * 100).toInt()}%",
        icon = Icons.AutoMirrored.Outlined.MenuBook,
    )
}

@Composable
internal fun MyAiProfileReadingFeedRow(
    index: Int,
    entry: MyAiProfileReadingFeedEntry,
    isRead: Boolean,
    isFavorited: Boolean,
    formattedTitle: String,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (index > 0) {
            Spacer(modifier = Modifier.height(12.dp))
        }
        FeedCard(
            item = entry.feedItem,
            modifier = Modifier
                .fillMaxWidth()
                .cliHit("article.card.${entry.feedItem.link}"),
            isRead = isRead,
            isFavorited = isFavorited,
            formattedTitle = formattedTitle,
            cardMetaPreview = buildReadingFactMetaPreview(entry.fact),
            onClick = onClick,
        )
    }
}


private fun triageLabelText(label: InboxTriageLabelAtRead): String = when (label) {
    InboxTriageLabelAtRead.NOW -> "立即读"
    InboxTriageLabelAtRead.LATER -> "稍后"
    InboxTriageLabelAtRead.SKIP -> "跳过"
    InboxTriageLabelAtRead.UNKNOWN -> "未分流"
}

package com.xmankevin.lightspot.ui.screens

import android.widget.Toast
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xmankevin.lightspot.ui.adaptive.rememberShellLazyScroll
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetchItems
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.shell.AppShellScrollKeys
import com.xmankevin.lightspot.ui.unified.SettingsSubpageDefaultBackToTopOverlay
import com.xmankevin.lightspot.ui.unified.SettingsSubpageLazyScaffold
import com.xmankevin.lightspot.ui.unified.showDisplayToast

@Composable
fun MyAiProfileReadingMoreScreen(
    onBack: () -> Unit,
    onOpenArticle: (link: String) -> Unit,
    viewModel: MyAiProfileViewModel = viewModel(factory = MyAiProfileViewModel.Factory()),
) {
    val navVm: AppShellNavigationViewModel = viewModel()
    val listState = rememberShellLazyScroll(
        AppShellScrollKeys.profileReadingMore(AppShellScrollKeys.SETTINGS_CHILD_NS),
        navVm.scrollStore,
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cachedFeedItems by viewModel.cachedFeedItems.collectAsStateWithLifecycle()
    val readLinks by viewModel.readLinks.collectAsStateWithLifecycle()
    val favoriteLinks by viewModel.favoriteLinks.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val newsFeedScroll = rememberNewsFeedBackToTopSession()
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
    val cachedFeedByLink = remember(cachedFeedItems) { cachedFeedItems.associateBy { it.link } }
    val readingFeedEntries = remember(uiState.readingFacts, cachedFeedByLink) {
        uiState.readingFacts.mapNotNull { fact ->
            val link = fact.link.trim().ifBlank { return@mapNotNull null }
            cachedFeedByLink[link]?.let { feedItem ->
                MyAiProfileReadingFeedEntry(fact = fact, feedItem = feedItem)
            }
        }
    }
    val feedItemsForCopy = remember(readingFeedEntries) { readingFeedEntries.map { it.feedItem } }
    val displayCopy = rememberFeedSidecarDisplayCopy(feedItemsForCopy)
    val coverPrefetchEntries = remember(feedItemsForCopy) {
        { feedCoverPrefetchEntries(feedItemsForCopy) { "reading_more_${it.link}" } }
    }
    ProvideNewsFeedListScroll(
        listState = listState,
        session = newsFeedScroll,
        coverPrefetchEntries = coverPrefetchEntries,
        surface = "my_ai_profile_reading",
    ) {
        SettingsSubpageLazyScaffold(
            title = "近期阅读",
            onBack = onBack,
            listState = listState,
            listSurface = "my_ai_profile_reading",
            overlay = { state, _ ->
                SettingsSubpageDefaultBackToTopOverlay(
                    listState = state,
                    cliId = "list.top.my_ai_profile_reading",
                    onBackToTopScrollInProgressChange = { inProgress ->
                        newsFeedScroll.onBackToTopProgress(
                            inProgress,
                            if (inProgress) topFeedCoverUrlsForPrefetchItems(feedItemsForCopy) else emptyList(),
                        )
                    },
                )
            },
        ) {
            itemsIndexed(
                items = readingFeedEntries,
                key = { _, entry -> "reading_more_${entry.feedItem.link}" },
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
                    liveLabel = uiState.triageLabelsByLink[entry.feedItem.link],
                    onClick = { viewModel.onReadingFactClick(entry.feedItem.link) },
                )
            }
        }
    }
}

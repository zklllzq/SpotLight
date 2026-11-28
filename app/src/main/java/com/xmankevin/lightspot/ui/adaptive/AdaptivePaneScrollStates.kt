package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.ui.unified.resetToStartWithoutObserving
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import com.xmankevin.lightspot.ui.shell.AppShellScrollKeys
import com.xmankevin.lightspot.ui.shell.AppShellScrollStore

/**
 * 设置 Tab L2 子页滚动状态：由导航所有者进程内 [AppShellScrollStore] 记住。
 * 旋转可恢复；杀进程 / 再进入该子页回默认位置。横屏右栏与竖屏 overlay 共用。
 *
 * **身份必须稳定**：[rememberLightSpotAppChrome] 的 `remember` 只捕获第一份引用，
 * Host 一直读 chrome 里那份对象。禁止 Idle 单例、禁止按 epoch new 实例——
 * 那些对象到不了屏幕；epoch 抬升时对**同一** [LazyListState]/[ScrollState] 回顶。
 */
@Stable
class SettingsSubPageScrollStates internal constructor(
    val cloudLlm: ScrollState,
    val deepseek: ScrollState,
    val aiCapability: ScrollState,
    val configImportExport: ScrollState,
    val podcastPersonalization: ScrollState,
    val dataCleanup: ScrollState,
    val permissionCheck: ScrollState,
    val rss: LazyListState,
    val moreSettings: LazyListState,
    val debugSettings: LazyListState,
    val readLater: LazyListState,
    val readLaterCategoryRow: LazyListState,
    val watchlist: LazyListState,
    val questionBox: LazyListState,
    val notInterested: LazyListState,
    val briefBuilder: LazyListState,
    val readingInsights: LazyListState,
    val myAiProfile: LazyListState,
    val topicClassification: LazyListState,
    val topicClassificationTopicRow: LazyListState,
    val inferenceTasks: LazyListState,
    val aiSearchResult: LazyListState,
)

/**
 * [store.epochs] 的 collectAsState 会把初值 remember 住，要等下一帧才跟上 reset。
 * 回顶判定必须读 Store 现场 [AppShellScrollStore.epoch]；[observed] 只用来订阅。
 */
private fun liveScrollEpoch(store: AppShellScrollStore, observed: Map<String, Int>, key: String): Int {
    observed[key]
    return store.epoch(key)
}

/** 栏目 [ScrollState] 唯一真源：导航所有者进程内 Store。Screen 禁止再 rememberSaveable 或自建滚动记忆。 */
@Composable
fun rememberShellColumnScroll(key: String, store: AppShellScrollStore): ScrollState {
    val epochs by store.epochs.collectAsStateWithLifecycle()
    return restoredColumnScroll(key, store, liveScrollEpoch(store, epochs, key))
}

/** 栏目 [LazyListState] 唯一真源：与 [rememberShellColumnScroll] 同 Store。横竖屏 remount 读同一份下标。 */
@Composable
fun rememberShellLazyScroll(key: String, store: AppShellScrollStore): LazyListState {
    val epochs by store.epochs.collectAsStateWithLifecycle()
    return restoredLazyScroll(key, store, liveScrollEpoch(store, epochs, key))
}

@Composable
private fun restoredColumnScroll(key: String, store: AppShellScrollStore, epoch: Int): ScrollState {
    val state = remember(key) { ScrollState(store.columnPx(key)) }
    val appliedEpoch = remember(key) { mutableIntStateOf(epoch) }
    if (epoch > appliedEpoch.intValue) {
        state.resetToStartWithoutObserving()
    }
    SideEffect { appliedEpoch.intValue = epoch }
    LaunchedEffect(key, epoch, state) {
        snapshotFlow { state.value }.collect { store.putColumnPx(key, it, epoch) }
    }
    return state
}

@Composable
private fun restoredLazyScroll(key: String, store: AppShellScrollStore, epoch: Int): LazyListState {
    val state = remember(key) {
        LazyListState(
            firstVisibleItemIndex = store.lazyIndex(key),
            firstVisibleItemScrollOffset = store.lazyOffset(key),
        )
    }
    val appliedEpoch = remember(key) { mutableIntStateOf(epoch) }
    if (epoch > appliedEpoch.intValue) {
        state.requestScrollToItem(0)
    }
    SideEffect { appliedEpoch.intValue = epoch }
    LaunchedEffect(key, epoch, state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> store.putLazy(key, index, offset, epoch) }
    }
    return state
}

@Composable
fun rememberSettingsSubPageScrollStates(
    store: AppShellScrollStore,
): SettingsSubPageScrollStates {
    val epochs by store.epochs.collectAsStateWithLifecycle()
    val cloudLlm = restoredColumnScroll(
        "settings:cloud_llm",
        store,
        liveScrollEpoch(store, epochs, "settings:cloud_llm"),
    )
    val deepseek = restoredColumnScroll(
        "settings:deepseek",
        store,
        liveScrollEpoch(store, epochs, "settings:deepseek"),
    )
    val aiCapability = restoredColumnScroll(
        "settings:ai_capability",
        store,
        liveScrollEpoch(store, epochs, "settings:ai_capability"),
    )
    val configImportExport = restoredColumnScroll(
        "settings:config_import_export",
        store,
        liveScrollEpoch(store, epochs, "settings:config_import_export"),
    )
    val podcastPersonalization = restoredColumnScroll(
        "settings:podcast_personalization",
        store,
        liveScrollEpoch(store, epochs, "settings:podcast_personalization"),
    )
    val dataCleanup = restoredColumnScroll(
        "settings:data_cleanup",
        store,
        liveScrollEpoch(store, epochs, "settings:data_cleanup"),
    )
    val permissionCheck = restoredColumnScroll(
        "settings:permission_check",
        store,
        liveScrollEpoch(store, epochs, "settings:permission_check"),
    )
    val rss = restoredLazyScroll("settings:rss", store, liveScrollEpoch(store, epochs, "settings:rss"))
    val moreSettings = restoredLazyScroll(
        "settings:more_settings",
        store,
        liveScrollEpoch(store, epochs, "settings:more_settings"),
    )
    val debugSettings = restoredLazyScroll(
        "settings:debug_settings",
        store,
        liveScrollEpoch(store, epochs, "settings:debug_settings"),
    )
    val readLater = restoredLazyScroll(
        "settings:read_later",
        store,
        liveScrollEpoch(store, epochs, "settings:read_later"),
    )
    val readLaterCategoryRow = restoredLazyScroll(
        "settings:read_later_category_row",
        store,
        liveScrollEpoch(store, epochs, "settings:read_later_category_row"),
    )
    val watchlist = restoredLazyScroll(
        "settings:watchlist",
        store,
        liveScrollEpoch(store, epochs, "settings:watchlist"),
    )
    val questionBox = restoredLazyScroll(
        "settings:question_box",
        store,
        liveScrollEpoch(store, epochs, "settings:question_box"),
    )
    val notInterested = restoredLazyScroll(
        "settings:not_interested",
        store,
        liveScrollEpoch(store, epochs, "settings:not_interested"),
    )
    val briefBuilder = restoredLazyScroll(
        "settings:brief_builder",
        store,
        liveScrollEpoch(store, epochs, "settings:brief_builder"),
    )
    val readingInsights = restoredLazyScroll(
        "settings:reading_insights",
        store,
        liveScrollEpoch(store, epochs, "settings:reading_insights"),
    )
    val myAiProfile = restoredLazyScroll(
        "settings:my_ai_profile",
        store,
        liveScrollEpoch(store, epochs, "settings:my_ai_profile"),
    )
    val topicClassification = restoredLazyScroll(
        "settings:topic_classification",
        store,
        liveScrollEpoch(store, epochs, "settings:topic_classification"),
    )
    val topicClassificationTopicRow = restoredLazyScroll(
        "settings:topic_classification_topic_row",
        store,
        liveScrollEpoch(store, epochs, "settings:topic_classification_topic_row"),
    )
    val inferenceTasks = restoredLazyScroll(
        "settings:inference_tasks",
        store,
        liveScrollEpoch(store, epochs, "settings:inference_tasks"),
    )
    val aiSearchResult = restoredLazyScroll(
        AppShellScrollKeys.AI_SEARCH,
        store,
        liveScrollEpoch(store, epochs, AppShellScrollKeys.AI_SEARCH),
    )
    return remember(
        cloudLlm,
        deepseek,
        aiCapability,
        configImportExport,
        podcastPersonalization,
        dataCleanup,
        permissionCheck,
        rss,
        moreSettings,
        debugSettings,
        readLater,
        readLaterCategoryRow,
        watchlist,
        questionBox,
        notInterested,
        briefBuilder,
        readingInsights,
        myAiProfile,
        topicClassification,
        topicClassificationTopicRow,
        inferenceTasks,
        aiSearchResult,
    ) {
        SettingsSubPageScrollStates(
            cloudLlm = cloudLlm,
            deepseek = deepseek,
            aiCapability = aiCapability,
            configImportExport = configImportExport,
            podcastPersonalization = podcastPersonalization,
            dataCleanup = dataCleanup,
            permissionCheck = permissionCheck,
            rss = rss,
            moreSettings = moreSettings,
            debugSettings = debugSettings,
            readLater = readLater,
            readLaterCategoryRow = readLaterCategoryRow,
            watchlist = watchlist,
            questionBox = questionBox,
            notInterested = notInterested,
            briefBuilder = briefBuilder,
            readingInsights = readingInsights,
            myAiProfile = myAiProfile,
            topicClassification = topicClassification,
            topicClassificationTopicRow = topicClassificationTopicRow,
            inferenceTasks = inferenceTasks,
            aiSearchResult = aiSearchResult,
        )
    }
}

/** 播客 Tab 列表：横屏左栏与竖屏全屏共用。杀进程回顶；Tab 切换本次进程内记住。 */
@Composable
fun rememberPodcastTabListScrollState(store: AppShellScrollStore): LazyListState {
    val epochs by store.epochs.collectAsStateWithLifecycle()
    return restoredLazyScroll(
        AppShellScrollKeys.PODCAST_TAB,
        store,
        liveScrollEpoch(store, epochs, AppShellScrollKeys.PODCAST_TAB),
    )
}

/** 首页 Tab 资讯详情：横屏右栏与竖屏 overlay 共用，避免旋转后正文回顶。
 *  打开/换篇时回顶（MainActivity link 非 null 时 scrollToItem(0)）；关闭 Pop 时不回顶。 */
@Composable
fun rememberHomePaneArticleScrollState(store: AppShellScrollStore): LazyListState {
    val epochs by store.epochs.collectAsStateWithLifecycle()
    return restoredLazyScroll(
        AppShellScrollKeys.HOME_ARTICLE,
        store,
        liveScrollEpoch(store, epochs, AppShellScrollKeys.HOME_ARTICLE),
    )
}

/**
 * 大屏子栈 L3/L4 滚动：按栈顶路由在导航所有者进程内 Store 记住，横竖屏 [ChildPaneStackOverlay] 共用。
 * 再 push 同一类子页回默认位置；杀进程回默认位置。
 *
 * @param saveableNamespace 区分设置/播客等独立子栈，避免 key 冲突。
 */
@Stable
class ChildPaneScrollStates internal constructor(
    val saveableNamespace: String,
    val articleListState: LazyListState,
)

@Composable
fun rememberChildPaneScrollStates(
    stack: ChildPaneStackState,
    saveableNamespace: String,
    store: AppShellScrollStore,
): ChildPaneScrollStates {
    val epochs by store.epochs.collectAsStateWithLifecycle()
    val articleKey = "$saveableNamespace:article_pane"
    val articleListState = restoredLazyScroll(articleKey, store, liveScrollEpoch(store, epochs, articleKey))
    return remember(saveableNamespace, articleListState) {
        ChildPaneScrollStates(
            saveableNamespace = saveableNamespace,
            articleListState = articleListState,
        )
    }
}

/**
 * 推理详情栏目滚动键：路由 composable 内经 [rememberShellColumnScroll] 从导航所有者进程内 Store 记住
 * （禁止 rememberSaveable / Preserver 双轨）；pop 退场动画期间键不变，实例保持稳定。
 */
fun ChildPaneScrollStates.inferenceDetailScrollSaveKey(taskId: String): String =
    AppShellScrollKeys.inferenceDetail(saveableNamespace, taskId)

/** 子栈 overlay 若为设置/资讯文章，返回其 link。 */
fun ChildPaneStackState.overlayArticleLinkOrNull(): String? =
    when (val route = overlayRouteOrNull()) {
        is ChildPaneRoute.ArticleFromSettings -> route.articleLink
        else -> null
    }

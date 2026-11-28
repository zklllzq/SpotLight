package com.xmankevin.lightspot.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneDragSession
import com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackState
import com.xmankevin.lightspot.ui.adaptive.PaneNavDirection
import com.xmankevin.lightspot.ui.adaptive.RotationPageStatePreserver
import com.xmankevin.lightspot.ui.adaptive.decodeChildPaneRoute
import com.xmankevin.lightspot.ui.adaptive.encode
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Activity 级导航唯一写入点：tab、子页、子栈、页面内筛选/presented/expanded 保态。
 * 滚动只活在本次进程的 [scrollStore]；杀进程回默认位置，子页再进入也回默认位置。
 * CliHost.currentRoute 必须读这里的 typed state。开文章恢复仍走首页会话所有者的 SavedStateHandle。
 */
class AppShellNavigationViewModel(
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val scrollStore = AppShellScrollStore()
    private var rebuildStacksWithoutScrollReset = false

    /** 页面内筛选 / presented / expanded 保态；[RotationPageStatePreserver] 门面全部转发到这里。 */
    val pageStateStore = AppShellPageStateStore(savedStateHandle)

    /** 横屏分割线拖动会话（唯一实例）；经 `LightSpotShellRoot` 的 [com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag] 下发。 */
    val paneDrag = AdaptivePaneDragSession()

    init {
        RotationPageStatePreserver.attach(pageStateStore)
    }

    private val _selectedTab = MutableStateFlow(
        (savedStateHandle.get<Int>(KEY_TAB) ?: ArticlePresentationTab.HOME)
            .coerceIn(ArticlePresentationTab.HOME, ArticlePresentationTab.SETTINGS),
    )
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _subPage = MutableStateFlow(SubPageRoute.fromId(savedStateHandle.get<String>(KEY_SUB)))
    val subPage: StateFlow<SubPageRoute?> = _subPage.asStateFlow()

    val settingsChildStack: ChildPaneStackState = ChildPaneStackState(
        decodeStack(savedStateHandle.get<List<String>>(KEY_SETTINGS_STACK)),
    ) {
        resetEnteredChildScroll(AppShellScrollKeys.SETTINGS_CHILD_NS, settingsChildStack)
        persistStack(KEY_SETTINGS_STACK, settingsChildStack)
    }

    val podcastChildStack: ChildPaneStackState = ChildPaneStackState(
        decodeStack(savedStateHandle.get<List<String>>(KEY_PODCAST_STACK)),
    ) {
        resetEnteredChildScroll(AppShellScrollKeys.PODCAST_CHILD_NS, podcastChildStack)
        persistStack(KEY_PODCAST_STACK, podcastChildStack)
    }

    private val _homeNewsL2 = MutableStateFlow(readPersistedHomeNewsL2())
    val homeNewsL2: StateFlow<HomeNewsL2Route> = _homeNewsL2.asStateFlow()

    fun selectTab(tab: Int) {
        val dest = tab.coerceIn(ArticlePresentationTab.HOME, ArticlePresentationTab.SETTINGS)
        if (_selectedTab.value == dest) return
        _selectedTab.value = dest
        savedStateHandle[KEY_TAB] = dest
    }

    fun openSubPage(id: String?) {
        val route = SubPageRoute.fromId(id)
        if (_subPage.value == route) return
        route?.let { scrollStore.resetKeys(AppShellScrollKeys.forSubPage(it)) }
        _subPage.value = route
        savedStateHandle[KEY_SUB] = route?.id
    }

    /**
     * 从压在上面的同级子页（AI 搜索结果等）返回它的上一级：这是返回不是进入，
     * 上一级的滚动不清零，回到进入前的位置。
     */
    fun returnToSubPage(id: String?) {
        val route = SubPageRoute.fromId(id)
        if (_subPage.value == route) return
        _subPage.value = route
        savedStateHandle[KEY_SUB] = route?.id
    }

    fun open(route: SubPageRoute?) {
        openSubPage(route?.id)
    }

    /**
     * 文章所有者恢复 miss（缓存已被 prune）时，丢掉子栈里该 link 的文章路由。
     * 不改 tab / 设置 L2；面板不在此处理。
     */
    fun dropArticleRoute(link: String) {
        if (link.isBlank()) return
        rebuildStacksWithoutScrollReset = true
        try {
            // 只收当前栏目的子栏。别的栏目还开着同一篇或别的资讯时，不能一起拆掉。
            when (_selectedTab.value) {
                ArticlePresentationTab.PODCAST -> dropArticleRouteFrom(podcastChildStack, link)
                ArticlePresentationTab.SETTINGS -> dropArticleRouteFrom(settingsChildStack, link)
                else -> Unit
            }
        } finally {
            rebuildStacksWithoutScrollReset = false
        }
    }

    fun formatCliRoute(
        homeNewsL2Sub: String?,
        searchViewportVisible: Boolean,
        topicHeapVisible: Boolean,
    ): String {
        val pageId = _subPage.value?.id
        val searchShowing = homeNewsL2Sub == "ai_search_result" ||
            pageId == "ai_search_result" ||
            searchViewportVisible
        val sub = when {
            homeNewsL2Sub == "topic_heap" || topicHeapVisible -> "topic_heap"
            searchShowing -> "ai_search_result"
            else -> pageId
        }
        return "tab=${_selectedTab.value};sub=$sub"
    }

    fun openHomeNewsL2(route: HomeNewsL2Route) {
        if (route is HomeNewsL2Route.TopicHeap && route.heapId.isBlank()) return
        if (route is HomeNewsL2Route.AiSearch && _homeNewsL2.value !is HomeNewsL2Route.AiSearch) {
            scrollStore.reset(AppShellScrollKeys.AI_SEARCH)
        }
        persistHomeNewsL2(route)
        _homeNewsL2.value = route
    }

    fun closeHomeNewsL2() = openHomeNewsL2(HomeNewsL2Route.None)

    fun homeNewsL2CliSub(): String? = when (_homeNewsL2.value) {
        HomeNewsL2Route.AiSearch -> "ai_search_result"
        is HomeNewsL2Route.TopicHeap -> "topic_heap"
        HomeNewsL2Route.None -> null
    }

    private fun readPersistedHomeNewsL2(): HomeNewsL2Route {
        val kind = savedStateHandle.get<String>(KEY_NEWS_L2).orEmpty()
        return when (kind) {
            "ai_search" -> HomeNewsL2Route.AiSearch
            "topic_heap" -> {
                val id = savedStateHandle.get<String>(KEY_NEWS_L2_HEAP).orEmpty()
                if (id.isBlank()) HomeNewsL2Route.None else HomeNewsL2Route.TopicHeap(id)
            }
            else -> HomeNewsL2Route.None
        }
    }

    private fun persistHomeNewsL2(route: HomeNewsL2Route) {
        when (route) {
            HomeNewsL2Route.None -> {
                savedStateHandle.remove<String>(KEY_NEWS_L2)
                savedStateHandle.remove<String>(KEY_NEWS_L2_HEAP)
            }
            HomeNewsL2Route.AiSearch -> {
                savedStateHandle[KEY_NEWS_L2] = "ai_search"
                savedStateHandle.remove<String>(KEY_NEWS_L2_HEAP)
            }
            is HomeNewsL2Route.TopicHeap -> {
                savedStateHandle[KEY_NEWS_L2] = "topic_heap"
                savedStateHandle[KEY_NEWS_L2_HEAP] = route.heapId
            }
        }
    }

    private fun persistStack(key: String, stack: ChildPaneStackState) {
        savedStateHandle[key] = ArrayList<String>(stack.stack.map { it.encode() })
    }

    private fun resetEnteredChildScroll(namespace: String, stack: ChildPaneStackState) {
        if (rebuildStacksWithoutScrollReset) return
        val direction = stack.lastDirection
        if (direction != PaneNavDirection.Push && direction != PaneNavDirection.Replace) return
        scrollStore.resetKeys(AppShellScrollKeys.forChildRoute(namespace, stack.top))
    }

    companion object {
        const val KEY_TAB = "shell_tab"
        const val KEY_SUB = "shell_sub"
        const val KEY_SETTINGS_STACK = "shell_settings_child_stack"
        const val KEY_PODCAST_STACK = "shell_podcast_child_stack"
        const val KEY_NEWS_L2 = "shell_news_l2"
        const val KEY_NEWS_L2_HEAP = "shell_news_l2_heap"

        fun decodeStack(encoded: List<String>?): List<ChildPaneRoute> {
            if (encoded.isNullOrEmpty()) return listOf(ChildPaneRoute.None)
            val routes = encoded.map { decodeChildPaneRoute(it) }
            return routes.ifEmpty { listOf(ChildPaneRoute.None) }
        }

        fun dropArticleRouteFrom(stack: ChildPaneStackState, link: String) {
            val remaining = stack.stack.filterNot {
                it is ChildPaneRoute.ArticleFromSettings && it.articleLink == link
            }
            if (remaining == stack.stack) return
            stack.clear()
            remaining.filterNot { it is ChildPaneRoute.None }.forEach { stack.push(it) }
        }
    }
}

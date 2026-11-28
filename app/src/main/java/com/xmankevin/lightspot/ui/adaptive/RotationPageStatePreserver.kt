package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.ui.shell.AppShellPageStateStore

/**
 * 旋转重挂 / 杀进程恢复的页面内保态 —— **薄门面**，真相是导航所有者
 * [com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel] 的 SavedStateHandle（经 [AppShellPageStateStore]）。
 *
 * L2/L3/L4 在竖屏 overlay 与横屏右栏两套互斥 Compose 子树间整页 dispose/remount；本门面收编**页面内**非 saveable 状态：
 * - [PageState.selectedFilter]：单选筛选（如主题、分类）
 * - [PageState.selectedFilterTags]：多选标签集
 * - [PageState.presented]：重内容是否已挂载过（跳过进场门控 / 列表首帧动画抑制）
 * - [PageState.expanded]：可展开区块是否展开（如推理执行日志）
 *
 * 滚动不在此：栏目 / 列表滚动走进程内 [com.xmankevin.lightspot.ui.shell.AppShellScrollStore]（[rememberShellColumnScroll]）；杀进程与子页再进入回默认位置。
 *
 * 门面自身**不持有** Map / 状态字段；[attach] 前使用 [AppShellPageStateStore.ephemeral] 内存兜底
 * （不 new `@VisibleForTesting` 的 SavedStateHandle），导航所有者构造时即 [attach]，Screen 调用点 API 不变。
 */
object RotationPageStatePreserver {

    const val KEY_TOPIC_CLASSIFICATION = "topic_classification"
    const val KEY_READ_LATER = "read_later"
    const val KEY_NOT_INTERESTED = "not_interested"
    const val KEY_MY_AI_PROFILE = "my_ai_profile"

    private const val DEFAULT_FILTER = "全部"

    private const val FIELD_FILTER = "filter"
    private const val FIELD_FILTER_TAGS = "filter_tags"
    private const val FIELD_PRESENTED = "presented"
    private const val FIELD_EXPANDED = "expanded"
    /** 门面自身的「当前设置 L2」记录：与页面同一 store，杀进程恢复后离开子页仍能清 presented。 */
    private const val SHELL_PAGE_KEY = "_shell"
    private const val FIELD_ACTIVE_SUB_PAGE = "active_sub_page"

    @Volatile
    private var store: AppShellPageStateStore = AppShellPageStateStore.ephemeral()

    /** 导航所有者构造时绑定其 SavedStateHandle；之后所有读写落该 store。 */
    fun attach(pageStateStore: AppShellPageStateStore) {
        store = pageStateStore
    }

    /**
     * 单 pageKey 的页面内状态句柄：每个属性读写都直达 [AppShellPageStateStore]，句柄本身不缓存值。
     */
    class PageState internal constructor(private val pageKey: String) {
        var selectedFilter: String?
            get() = store.getString(pageKey, FIELD_FILTER)
            set(value) = store.putString(pageKey, FIELD_FILTER, value)

        var selectedFilterTags: Set<String>
            get() = store.getStringSet(pageKey, FIELD_FILTER_TAGS)
            set(value) = store.putStringSet(pageKey, FIELD_FILTER_TAGS, value)

        var presented: Boolean
            get() = store.getBoolean(pageKey, FIELD_PRESENTED)
            set(value) = store.putBoolean(pageKey, FIELD_PRESENTED, value)

        /** 可展开内容（执行日志等）是否处于展开态。 */
        var expanded: Boolean
            get() = store.getBoolean(pageKey, FIELD_EXPANDED)
            set(value) = store.putBoolean(pageKey, FIELD_EXPANDED, value)
    }

    /** 返回 [pageKey] 对应的状态句柄。 */
    fun stateFor(pageKey: String): PageState = PageState(pageKey)

    /** 测试/重置用：清空全部 pageKey 状态。 */
    internal fun resetAll() {
        store.clearAll()
    }

    /** 测试/重置用：清空指定 pageKey 状态。 */
    internal fun clear(pageKey: String) {
        store.clearPage(pageKey)
    }

    /** 关注主题：当前选中主题（默认「全部」）。 */
    var topicSelectedTopic: String
        get() = stateFor(KEY_TOPIC_CLASSIFICATION).selectedFilter ?: DEFAULT_FILTER
        set(value) {
            stateFor(KEY_TOPIC_CLASSIFICATION).selectedFilter = value
        }

    /** 关注主题：当前选中标签集。 */
    var topicSelectedTags: Set<String>
        get() = stateFor(KEY_TOPIC_CLASSIFICATION).selectedFilterTags
        set(value) {
            stateFor(KEY_TOPIC_CLASSIFICATION).selectedFilterTags = value
        }

    /** 稍后阅读：当前分类（默认「全部」）。 */
    var readLaterSelectedCategory: String
        get() = stateFor(KEY_READ_LATER).selectedFilter ?: DEFAULT_FILTER
        set(value) {
            stateFor(KEY_READ_LATER).selectedFilter = value
        }

    private var activeSubPage: String?
        get() = store.getString(SHELL_PAGE_KEY, FIELD_ACTIVE_SUB_PAGE)
        set(value) = store.putString(SHELL_PAGE_KEY, FIELD_ACTIVE_SUB_PAGE, value)

    fun onOpenSubPageChanged(openSubPage: String?) {
        val previous = activeSubPage
        if (openSubPage == previous) return
        activeSubPage = openSubPage
        if (previous != null && previous != openSubPage) {
            stateFor(previous).presented = false
        }
    }

    fun markPresented(key: String) {
        if (key.isNotBlank()) stateFor(key).presented = true
    }

    fun isPresented(key: String): Boolean =
        key.isNotBlank() && stateFor(key).presented

    fun clearPresented(key: String) {
        if (key.isNotBlank()) stateFor(key).presented = false
    }
}

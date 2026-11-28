package com.xmankevin.lightspot.cli

/**
 * 面模型：命令打的是面，不是整窗。
 * 直板机单面；大屏 rail 左栏=TAB 主列表，右栏=文章或设置子页（可残留）。
 * 新命令按前缀继承面，不必每条手写。禁止赋值路由。
 */
enum class CliPane {
    WINDOW,
    LEFT,
    RIGHT,
    OVERLAY,
}

data class CliLayout(
    val hitLayer: String,
    val tab: Int?,
    val sub: String?,
    val left: String?,
    val right: String?,
    val leftover: Boolean = false,
)

object CliPaneModel {
    const val LayerRail = "rail"
    const val HomeSearchSub = "ai_search_result"
    const val HomeTopicHeapSub = "topic_heap"
    const val SurfaceNews = "news"
    const val SurfaceArticle = "article"
    const val SurfacePodcast = "podcast"
    const val SurfaceSettings = "settings_main"

    fun parseTab(route: String?): Int? {
        val raw = route.orEmpty()
        if (!raw.startsWith("tab=")) return null
        return raw.substringAfter("tab=").substringBefore(';').trim().toIntOrNull()
    }

    fun parseSub(route: String?): String? = CliArrivePolicy.settingsSub(route.orEmpty())

    fun isHomeOwnedSub(sub: String?): Boolean =
        sub.isNullOrBlank() || sub == HomeSearchSub || sub == HomeTopicHeapSub

    fun inferPane(commandId: String): CliPane {
        val id = commandId
        return when {
            id.startsWith("dialog.") ||
                id.startsWith("panel.") ||
                id.startsWith("article.menu") -> CliPane.OVERLAY
            id.startsWith("list.scroll.") || id.startsWith("list.top.") -> listPane(id)
            id.startsWith("article.") -> CliPane.RIGHT
            id.startsWith("settings.") ||
                id.startsWith("nav.settings.") ||
                id.startsWith("data.cleanup.") ||
                id.startsWith("ai.settings.") ||
                id.startsWith("debug.hdr") ||
                id.startsWith("debug.live") ||
                id == "home.inbox.triage" -> CliPane.RIGHT
            id.startsWith("home.") ||
                id.startsWith("nav.tab.") ||
                id.startsWith("podcast.") -> CliPane.LEFT
            else -> CliPane.WINDOW
        }
    }

    fun layout(
        route: String?,
        hitLayer: String?,
        viewportNames: Set<String>,
        articleOpen: Boolean,
    ): CliLayout {
        val tab = parseTab(route)
        val sub = parseSub(route)
        val layer = hitLayer?.takeIf { it.isNotBlank() } ?: "bar"
        val split = layer == LayerRail
        val leftover = split && tab == CliTabIndex.HOME && !isHomeOwnedSub(sub)
        val left = leftSurface(tab, sub, viewportNames, split)
        val right = rightSurface(sub, viewportNames, articleOpen, leftover, split)
        return CliLayout(
            hitLayer = layer,
            tab = tab,
            sub = sub,
            left = left,
            right = right,
            leftover = leftover,
        )
    }

    fun homeListReady(layout: CliLayout): Boolean =
        layout.tab == CliTabIndex.HOME && layout.left == SurfaceNews

    fun searchSurfacesForArticle(link: String, layout: CliLayout): List<String> {
        val searchOpen = layout.left == HomeSearchSub ||
            layout.right == HomeSearchSub ||
            layout.sub == HomeSearchSub
        val heapOpen = layout.left == HomeTopicHeapSub ||
            layout.right == HomeTopicHeapSub ||
            layout.sub == HomeTopicHeapSub
        return when {
            link.isBlank() && searchOpen -> listOf(HomeSearchSub)
            link.isBlank() && heapOpen -> listOf(HomeTopicHeapSub)
            link.isBlank() -> listOf(SurfaceNews)
            searchOpen -> listOf(HomeSearchSub, SurfaceNews)
            heapOpen -> listOf(HomeTopicHeapSub, SurfaceNews)
            else -> listOf(SurfaceNews)
        }
    }

    private fun listPane(id: String): CliPane = when {
            id.contains(".home") ||
            id.contains(".podcast") ||
            id.contains(".ai_search") -> CliPane.LEFT
            id.contains(".topic_heap") -> CliPane.RIGHT
        else -> CliPane.RIGHT
    }

    private fun leftSurface(
        tab: Int?,
        sub: String?,
        viewports: Set<String>,
        split: Boolean,
    ): String? = when (tab) {
        CliTabIndex.HOME -> when {
            split -> SurfaceNews
            sub == HomeSearchSub || viewports.any { it.contains(HomeSearchSub) } -> HomeSearchSub
            sub == HomeTopicHeapSub || viewports.any { it.contains(HomeTopicHeapSub) } -> HomeTopicHeapSub
            viewports.any { it.contains(SurfaceNews) } || sub == null -> SurfaceNews
            else -> SurfaceNews
        }
        CliTabIndex.PODCAST -> SurfacePodcast
        CliTabIndex.SETTINGS -> if (split) SurfaceSettings else (sub ?: SurfaceSettings)
        else -> null
    }

    private fun rightSurface(
        sub: String?,
        viewports: Set<String>,
        articleOpen: Boolean,
        leftover: Boolean,
        split: Boolean,
    ): String? = when {
        articleOpen || viewports.any { it.contains(SurfaceArticle) } -> SurfaceArticle
        leftover -> sub
        split && !isHomeOwnedSub(sub) -> sub
        sub == HomeSearchSub && split -> HomeSearchSub
        sub == HomeTopicHeapSub && split -> HomeTopicHeapSub
        else -> null
    }
}

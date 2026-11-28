package com.xmankevin.lightspot.cli

/**
 * 到达只表示「确保已经在目标面」。所有页同一条：
 * 已在目标面 → 不点底栏/侧栏当前项，只甩列表；
 * 同 TAB 子页要回主列表 → 走产品返回，不点当前 TAB；
 * 换 TAB / 第一次进子页 → 仍走真手指完整链。禁止赋值路由。
 */
object CliArrivePolicy {
    fun alreadyOnTab(route: String, index: Int): Boolean =
        route.startsWith("tab=$index")

    fun alreadyOnSettingsMain(route: String): Boolean =
        alreadyOnTab(route, CliTabIndex.SETTINGS) && settingsSub(route) == null

    fun alreadyOnSettingsPage(route: String, key: String): Boolean {
        if (settingsSub(route) != key) return false
        if (alreadyOnTab(route, CliTabIndex.SETTINGS)) return true
        // 大屏右栏残留：TAB 仍在首页，子页还在右栏。看面，不赋值路由。
        return alreadyOnTab(route, CliTabIndex.HOME) && !CliPaneModel.isHomeOwnedSub(settingsSub(route))
    }

    fun settingsNeedsTabTap(route: String): Boolean =
        !alreadyOnTab(route, CliTabIndex.SETTINGS)

    fun settingsNeedsBackToMain(route: String): Boolean =
        alreadyOnTab(route, CliTabIndex.SETTINGS) && settingsSub(route) != null

    fun settingsNeedsBackToList(route: String, key: String): Boolean {
        if (!alreadyOnTab(route, CliTabIndex.SETTINGS)) return false
        if (alreadyOnSettingsPage(route, key)) return false
        val sub = settingsSub(route)
        return !sub.isNullOrBlank()
    }

    fun alreadyOnAiSearchResult(route: String): Boolean =
        alreadyOnTab(route, CliTabIndex.HOME) && settingsSub(route) == "ai_search_result"

    fun alreadyOnTopicHeap(route: String): Boolean =
        alreadyOnTab(route, CliTabIndex.HOME) && settingsSub(route) == "topic_heap"

    /** 目标列表视口已挂上：同一页再甩时不要再点「查看更多」等入口。 */
    fun alreadyOnListViewport(surface: String): Boolean =
        surface.isNotBlank() && CliHitTargets.viewport(surface) != null

    /**
     * 这条甩滑/回顶令的目标面是不是已经在眼前。
     * [viewportPresent] 由调用方读 [CliHitTargets]，单测可直接喂。
     */
    fun alreadyOnTargetSurface(
        route: String,
        rail: CliListScrollRail,
        viewportPresent: Boolean,
    ): Boolean {
        if (rail.viaCommand == "debug.hdr.verification" || rail.viaCommand == "debug.live.verification") {
            return viewportPresent
        }
        return when (rail.arrive) {
            CliArriveKind.NONE -> viewportPresent
            CliArriveKind.TAB_HOME -> {
                if (!alreadyOnTab(route, CliTabIndex.HOME)) return false
                if (rail.viaCommand == "nav.settings.ai_search_result") {
                    alreadyOnAiSearchResult(route) || viewportPresent
                } else if (rail.viaCommand == "home.heap.more") {
                    alreadyOnTopicHeap(route) || viewportPresent
                } else {
                    true
                }
            }
            CliArriveKind.TAB_PODCAST -> alreadyOnTab(route, CliTabIndex.PODCAST)
            CliArriveKind.SETTINGS -> {
                val page = rail.settingsPage
                if (page.isNullOrBlank()) {
                    alreadyOnSettingsMain(route)
                } else {
                    alreadyOnSettingsPage(route, page)
                }
            }
            CliArriveKind.ARTICLE_MENU -> false
        }
    }

    fun settingsSub(route: String): String? {
        val raw = route.substringAfter("sub=", missingDelimiterValue = "")
            .substringBefore(';')
            .trim()
        return raw.takeIf { it.isNotEmpty() && it != "null" }
    }

    /** 统一弹窗在最前：后面的卡仍登记命中，但不能当已点到。 */
    fun dialogIsBlocking(hitIds: Collection<String>): Boolean =
        hitIds.any { it == "dialog.dismiss" || it == "dialog.confirm" }

    fun articleChromePresent(hitIds: Collection<String>): Boolean =
        hitIds.any { it == "article.close" || it == "article.menu" }

    /**
     * 开文是否真的开着。有弹窗、没有关文/菜单钮，或指定链接对不上，都不算开着。
     * 直板机看 chrome；大屏 right=article 时 chrome 也会在。
     */
    fun articleOpenLooksDone(
        wantedLink: String,
        currentLink: String,
        hitIds: Collection<String>,
    ): Boolean {
        if (dialogIsBlocking(hitIds)) return false
        if (!articleChromePresent(hitIds)) return false
        if (wantedLink.isBlank()) return true
        return currentLink.isNotBlank() && currentLink == wantedLink
    }
}

package com.xmankevin.lightspot.ui.shell

/**
 * 文章所有者通知导航所有者丢掉子栈文章路由（恢复 miss / 用户关页）。
 * 避免 HomeViewModel / 会话 VM 直订 AppShellNavigationViewModel。
 * 关页必须先丢子栈再清会话，否则 [reconcileSettingsTabArticleWithStack] 会按残留
 * [com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute.ArticleFromSettings] 再打开同一篇。
 */
object HomeArticleRestoreBridge {
    @Volatile
    private var listener: ((String) -> Unit)? = null

    @Volatile
    private var pending: String? = null

    fun bind(next: ((String) -> Unit)?) {
        listener = next
        val missed = pending
        if (next != null && missed != null) {
            pending = null
            next(missed)
        }
    }

    fun notifyDropArticleRoute(link: String) {
        if (link.isBlank()) return
        val current = listener
        if (current != null) current(link) else pending = link
    }

    fun notifyMiss(link: String) = notifyDropArticleRoute(link)
}
